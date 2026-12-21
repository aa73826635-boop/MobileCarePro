package main

import (
	"bytes"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"encoding/hex"
	"encoding/json"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"regexp"
	"strings"
	"testing"
	"time"
)

func req(t *testing.T, c *http.Client, method, url string, body []byte, header, value string) (int, []byte) {
	t.Helper()
	r, e := http.NewRequest(method, url, bytes.NewReader(body))
	if e != nil {
		t.Fatal(e)
	}
	if header != "" {
		r.Header.Set(header, value)
	}
	response, e := c.Do(r)
	if e != nil {
		t.Fatal(e)
	}
	defer response.Body.Close()
	b, e := io.ReadAll(response.Body)
	if e != nil {
		t.Fatal(e)
	}
	return response.StatusCode, b
}
func must(t *testing.T, got, want int) {
	t.Helper()
	if got != want {
		t.Fatalf("HTTP got %d want %d", got, want)
	}
}
func TestSessionTLS(t *testing.T) {
	cert, fp, e := identity(net.ParseIP("127.0.0.1"))
	if e != nil {
		t.Fatal(e)
	}
	s := makeState("127.0.0.1:8765", fp)
	pc := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { adminHandler(s, r.Host).ServeHTTP(w, r) }))
	defer pc.Close()
	mobile := httptest.NewUnstartedServer(phoneHandler(s))
	mobile.TLS = &tls.Config{Certificates: []tls.Certificate{cert}, MinVersion: tls.VersionTLS12}
	mobile.StartTLS()
	defer mobile.Close()
	leaf, e := x509.ParseCertificate(cert.Certificate[0])
	if e != nil {
		t.Fatal(e)
	}
	roots := x509.NewCertPool()
	roots.AddCert(leaf)
	client := &http.Client{Transport: &http.Transport{TLSClientConfig: &tls.Config{RootCAs: roots, MinVersion: tls.VersionTLS12,
		VerifyConnection: func(cs tls.ConnectionState) error {
			got := sha256.Sum256(cs.PeerCertificates[0].Raw)
			if hex.EncodeToString(got[:]) != fp {
				t.Fatal("fingerprint mismatch")
			}
			return nil
		}}}, Timeout: 3 * time.Second}
	if leaf.VerifyHostname("127.0.0.1") != nil {
		t.Fatal("certificate hostname invalid")
	}
	code, _ := req(t, pc.Client(), "GET", pc.URL+"/status", nil, "", "")
	must(t, code, 403)
	code, html := req(t, pc.Client(), "GET", pc.URL+"/?key="+s.admin, nil, "", "")
	must(t, code, 200)
	if !strings.Contains(string(html), "MobileCare Pro") || strings.Contains(string(html), "__ADMIN_TOKEN__") {
		t.Fatal("bad UI")
	}
	code, _ = req(t, client, "GET", mobile.URL+"/status", nil, "", "")
	must(t, code, 404)
	code, _ = req(t, client, "POST", mobile.URL+"/pair", []byte(`{"code":"wrong"}`), "", "")
	must(t, code, 403)
	pair, _ := json.Marshal(map[string]any{"code": s.invite, "info": map[string]any{"model": "Test", "private_note": "ignore"}})
	code, b := req(t, client, "POST", mobile.URL+"/pair", pair, "", "")
	must(t, code, 200)
	var result map[string]any
	if json.Unmarshal(b, &result) != nil {
		t.Fatal("bad pair response")
	}
	tok := result["token"].(string)
	code, _ = req(t, client, "POST", mobile.URL+"/pair", pair, "", "")
	must(t, code, 403)
	frame := []byte{255, 216, 1, 2, 255, 217}
	code, _ = req(t, client, "POST", mobile.URL+"/frame", frame, "", "")
	must(t, code, 401)
	code, _ = req(t, client, "POST", mobile.URL+"/frame", []byte("bad"), "Authorization", "Bearer "+tok)
	must(t, code, 400)
	code, _ = req(t, client, "POST", mobile.URL+"/frame", frame, "Authorization", "Bearer "+tok)
	must(t, code, 200)
	code, b = req(t, pc.Client(), "GET", pc.URL+"/frame", nil, "X-MC-Admin", s.admin)
	must(t, code, 200)
	if !bytes.Equal(b, frame) {
		t.Fatal("frame mismatch")
	}
	code, b = req(t, pc.Client(), "GET", pc.URL+"/status", nil, "X-MC-Admin", s.admin)
	must(t, code, 200)
	if strings.Contains(string(b), "private_note") || !strings.Contains(string(b), "Test") {
		t.Fatal("diagnostic allowlist")
	}
	code, _ = req(t, pc.Client(), "POST", pc.URL+"/stop", nil, "X-MC-Admin", s.admin)
	must(t, code, 200)
	code, _ = req(t, client, "POST", mobile.URL+"/frame", frame, "Authorization", "Bearer "+tok)
	must(t, code, 401)
	code, _ = req(t, pc.Client(), "GET", pc.URL+"/frame", nil, "X-MC-Admin", s.admin)
	must(t, code, 404)
}
func TestExpiry(t *testing.T) {
	s := makeState("127.0.0.1:8765", "fp")
	s.inviteUntil = time.Now().Add(-time.Second)
	if s.status()["pair"] != "" {
		t.Fatal("invite expired")
	}
	s.token = "old"
	s.started = time.Now()
	s.last = time.Now().Add(-idleTTL - time.Second)
	s.frame = []byte{1}
	st := s.status()
	if st["connected"] != false || st["has_frame"] != false {
		t.Fatal("session expired")
	}
}
func TestLan(t *testing.T) {
	if !privateIPv4(net.ParseIP("192.168.1.1")) || privateIPv4(net.ParseIP("1.1.1.1")) || privateIPv4(net.ParseIP("::1")) {
		t.Fatal("invalid LAN selection")
	}
}

func TestPortFallback(t *testing.T) {
	occupied, err := net.Listen("tcp4", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer occupied.Close()
	preferred := occupied.Addr().(*net.TCPAddr).Port
	listener, fallback, err := listenMobile("127.0.0.1", preferred)
	if err != nil {
		t.Fatal(err)
	}
	defer listener.Close()
	if !fallback || listener.Addr().(*net.TCPAddr).Port == preferred {
		t.Fatal("did not choose a free alternate port")
	}
	s := makeState(listener.Addr().String(), "fingerprint")
	if s.status()["address"] != listener.Addr().String() || !regexp.MustCompile(`^[0-9]{7}$`).MatchString(s.status()["pair"].(string)) {
		t.Fatal("invalid short invitation or fallback address")
	}
}

func TestShortCodeAndDiscovery(t *testing.T) {
	_, fp, e := identity(net.ParseIP("192.168.1.7"))
	if e != nil {
		t.Fatal(e)
	}
	s := makeState("192.168.1.7:8765", fp)
	code := s.invite
	if !regexp.MustCompile(`^[0-9]{7}$`).MatchString(code) {
		t.Fatal("not seven digit code")
	}
	nonce := "00112233445566778899aabbccddeeff"
	r := string(discoveryResponse(s, []byte("MC2?|"+nonce), net.ParseIP("192.168.1.12")))
	if r != "MC2!|"+nonce+"|192.168.1.7:8765|"+fp {
		t.Fatal("incorrect response")
	}
	if strings.Contains(r, "|"+code+"|") || strings.HasSuffix(r, "|"+code) {
		t.Fatal("discovery disclosed invitation")
	}
	if len(discoveryResponse(s, []byte("MC2?|"+nonce), net.ParseIP("8.8.8.8"))) != 0 {
		t.Fatal("accepted nonlocal probe")
	}
	if verificationLabel(fp) == "" {
		t.Fatal("missing verification label")
	}
	server := httptest.NewServer(phoneHandler(s))
	defer server.Close()
	for i := 0; i < maxPairAttempts; i++ {
		got, _ := req(t, server.Client(), "POST", server.URL+"/pair", []byte(`{"code":"wrong"}`), "", "")
		must(t, got, 403)
	}
	if s.status()["pair"] != "" {
		t.Fatal("short code not revoked after failed attempts")
	}
	payload, _ := json.Marshal(map[string]any{"code": code})
	got, _ := req(t, server.Client(), "POST", server.URL+"/pair", payload, "", "")
	must(t, got, 403)
	s.newInvite()
	if s.status()["pair"] == "" || s.pairAttempts != 0 {
		t.Fatal("no new invitation or attempt budget")
	}
}
