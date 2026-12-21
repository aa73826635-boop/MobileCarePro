package main

import (
	"bytes"
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	_ "embed"
	"encoding/hex"
	"encoding/json"
	"errors"
	"flag"
	"fmt"
	"io"
	"log"
	"math/big"
	"net"
	"net/http"
	"os"
	"os/exec"
	"os/signal"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"syscall"
	"time"
)

//go:embed interface.html
var page string

const inviteTTL = 3 * time.Minute
const maxPairAttempts = 5
const sessionTTL = 30 * time.Minute
const idleTTL = 20 * time.Second
const maxFrame = 2000000

func secret(n int) string {
	b := make([]byte, n)
	if _, e := rand.Read(b); e != nil {
		panic("secure random unavailable")
	}
	return hex.EncodeToString(b)
}

// Short, one-use pairing code; it is never used as a session token.
func inviteCode() string {
	n, err := rand.Int(rand.Reader, big.NewInt(10000000))
	if err != nil {
		panic("secure random unavailable")
	}
	return fmt.Sprintf("%07d", n.Int64())
}
func same(a, b string) bool {
	return a != "" && b != "" && subtle.ConstantTimeCompare([]byte(a), []byte(b)) == 1
}
func privateIPv4(ip net.IP) bool {
	p := ip.To4()
	return p != nil && (p[0] == 10 || p[0] == 127 || (p[0] == 172 && p[1] >= 16 && p[1] <= 31) || (p[0] == 192 && p[1] == 168) || (p[0] == 169 && p[1] == 254))
}
func detectIP() string {
	c, e := net.Dial("udp4", "192.0.2.1:9")
	if e == nil {
		a := c.LocalAddr().(*net.UDPAddr)
		c.Close()
		if privateIPv4(a.IP) && !a.IP.IsLoopback() {
			return a.IP.String()
		}
	}
	interfaces, _ := net.Interfaces()
	for _, i := range interfaces {
		if i.Flags&net.FlagUp == 0 || i.Flags&net.FlagLoopback != 0 {
			continue
		}
		as, _ := i.Addrs()
		for _, a := range as {
			p, _, e := net.ParseCIDR(a.String())
			if e == nil && privateIPv4(p) && !p.IsLoopback() {
				return p.String()
			}
		}
	}
	return "127.0.0.1"
}

func identity(ip net.IP, extra ...net.IP) (tls.Certificate, string, error) {
	key, e := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if e != nil {
		return tls.Certificate{}, "", e
	}
	serial, e := rand.Int(rand.Reader, new(big.Int).Lsh(big.NewInt(1), 128))
	if e != nil {
		return tls.Certificate{}, "", e
	}
	if serial.Sign() == 0 {
		serial = big.NewInt(1)
	}
	now := time.Now()
	template := &x509.Certificate{
		SerialNumber: serial, Subject: pkix.Name{CommonName: "MobileCare Pro LAN"},
		NotBefore: now.Add(-5 * time.Minute), NotAfter: now.Add(24 * time.Hour),
		KeyUsage: x509.KeyUsageDigitalSignature, ExtKeyUsage: []x509.ExtKeyUsage{x509.ExtKeyUsageServerAuth},
		BasicConstraintsValid: true, IPAddresses: append([]net.IP{ip}, extra...),
	}
	der, e := x509.CreateCertificate(rand.Reader, template, template, &key.PublicKey, key)
	if e != nil {
		return tls.Certificate{}, "", e
	}
	fp := sha256.Sum256(der)
	return tls.Certificate{Certificate: [][]byte{der}, PrivateKey: key}, hex.EncodeToString(fp[:]), nil
}

type state struct {
	mu                                               sync.Mutex
	address, fingerprint, admin, invite, token, note string
	addresses                                        []string
	inviteUntil, started, last                       time.Time
	pairAttempts                                     int
	info                                             map[string]any
	frame                                            []byte
	revision                                         uint64
	controlAllowed                                   bool
	controlAt, frameAt                               time.Time
	pendingTouch                                     *queuedTouch
	files                                            fileState
	keyboardReady                                    bool
	pc                                               pcState
}

func makeState(address, fingerprint string) *state {
	s := &state{address: address, addresses: []string{address}, fingerprint: fingerprint, admin: secret(32)}
	s.newInvite()
	return s
}
func (s *state) clearLocked(note string) {
	s.token = ""
	s.started = time.Time{}
	s.last = time.Time{}
	s.info = map[string]any{}
	s.frame = nil
	s.revision++
	s.clearControlLocked()
	s.clearFilesLocked()
	s.clearPCLocked()
	s.note = note
}
func (s *state) newInvite() {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.clearLocked("في انتظار موافقة الجوال")
	s.invite = inviteCode()
	s.pairAttempts = 0
	s.inviteUntil = time.Now().Add(inviteTTL)
}
func (s *state) expireLocked() {
	now := time.Now()
	if s.token != "" && (now.Sub(s.started) >= sessionTTL || now.Sub(s.last) >= idleTTL) {
		s.clearLocked("انتهت الجلسة أو انقطع الاتصال")
	}
	if !now.Before(s.inviteUntil) {
		s.invite = ""
	}
	s.expirePCLocked()
}
func remaining(until time.Time) int {
	left := int(time.Until(until).Seconds())
	if left < 0 {
		return 0
	}
	return left
}
func (s *state) status() map[string]any {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.expireLocked()
	invite := ""
	pairSeconds := 0
	sessionSeconds := 0
	if s.invite != "" {
		invite = s.invite
		pairSeconds = remaining(s.inviteUntil)
	}
	if s.token != "" {
		sessionSeconds = remaining(s.started.Add(sessionTTL))
	}
	return map[string]any{"connected": s.token != "", "control_ready": s.controlReadyLocked(), "keyboard_ready": s.controlReadyLocked() && s.keyboardReady, "info": s.info, "revision": s.revision, "has_frame": len(s.frame) > 0, "note": s.note, "address": s.address, "addresses": s.addresses, "pair": invite, "verification": verificationLabel(s.fingerprint), "pair_seconds": pairSeconds, "session_seconds": sessionSeconds, "pc": s.pcStatusLocked(), "pc_supported": pcSupported()}
}
func safeInfo(v any) map[string]any {
	m, _ := v.(map[string]any)
	out := map[string]any{}
	for _, k := range []string{"manufacturer", "model", "android", "sdk", "battery", "charging", "storage_total", "storage_free", "screen"} {
		switch x := m[k].(type) {
		case string:
			rr := []rune(x)
			if len(rr) > 120 {
				rr = rr[:120]
			}
			out[k] = string(rr)
		case float64, bool:
			out[k] = x
		}
	}
	return out
}
func body(w http.ResponseWriter, r *http.Request, max int64) ([]byte, bool) {
	if r.ContentLength > max {
		problem(w, 413, "too large")
		return nil, false
	}
	b, e := io.ReadAll(http.MaxBytesReader(w, r.Body, max))
	if e != nil {
		problem(w, 400, "invalid body")
		return nil, false
	}
	return b, true
}
func jsonBody(w http.ResponseWriter, r *http.Request) (map[string]any, bool) {
	b, ok := body(w, r, 8192)
	if !ok {
		return nil, false
	}
	var m map[string]any
	if json.Unmarshal(b, &m) != nil || m == nil {
		problem(w, 400, "invalid json")
		return nil, false
	}
	return m, true
}
func headers(w http.ResponseWriter) {
	h := w.Header()
	h.Set("Cache-Control", "no-store")
	h.Set("X-Content-Type-Options", "nosniff")
	h.Set("X-Frame-Options", "DENY")
	h.Set("Referrer-Policy", "no-referrer")
	h.Set("Content-Security-Policy", "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src blob: data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'")
}
func sendJSON(w http.ResponseWriter, code int, obj any) {
	headers(w)
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(obj)
}
func problem(w http.ResponseWriter, code int, msg string) {
	sendJSON(w, code, map[string]string{"error": msg})
}
func adminHandler(s *state, expectedHost string) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Host != expectedHost {
			problem(w, 403, "host")
			return
		}
		if r.Method == "GET" && (r.URL.Path == "/" || r.URL.Path == "/ultimate") && same(r.URL.Query().Get("key"), s.admin) {
			headers(w)
			w.Header().Set("Content-Type", "text/html; charset=utf-8")
			content := page
			if r.URL.Path == "/ultimate" { content = ultimatePage }
			_, _ = io.WriteString(w, strings.ReplaceAll(content, "__ADMIN_TOKEN__", s.admin))
			return
		}
		if !same(r.Header.Get("X-MC-Admin"), s.admin) {
			problem(w, 403, "forbidden")
			return
		}
		if ultimateAdmin(w, r) || onlineAdmin(w, r) || adminPC(s, w, r) || distribute(w, r) || adminControl(s, w, r) || adminFiles(s, w, r) || adbAdmin(w, r) {
			return
		}
		switch {
		case r.Method == "GET" && r.URL.Path == "/status":
			sendJSON(w, 200, s.status())
		case r.Method == "GET" && r.URL.Path == "/frame":
			s.mu.Lock()
			s.expireLocked()
			b := s.frame
			s.mu.Unlock()
			if len(b) == 0 {
				problem(w, 404, "no frame")
				return
			}
			headers(w)
			w.Header().Set("Content-Type", "image/jpeg")
			_, _ = w.Write(b)
		case r.Method == "POST" && r.URL.Path == "/new":
			s.newInvite()
			sendJSON(w, 200, s.status())
		case r.Method == "POST" && r.URL.Path == "/stop":
			s.mu.Lock()
			s.invite = ""
			s.clearLocked("تم إنهاء الجلسة")
			s.mu.Unlock()
			sendJSON(w, 200, s.status())
		default:
			problem(w, 404, "not found")
		}
	})
}
func phoneHandler(s *state) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Method != "POST" {
			problem(w, 404, "not found")
			return
		}
		if phonePC(s, w, r) {
			return
		}
		if r.URL.Path == "/pair" {
			m, ok := jsonBody(w, r)
			if !ok {
				return
			}
			code, _ := m["code"].(string)
			s.mu.Lock()
			defer s.mu.Unlock()
			s.expireLocked()
			if s.pc.enabled || s.token != "" || s.invite == "" {
				problem(w, 403, "invalid or expired invitation")
				return
			}
			if !same(code, s.invite) {
				s.pairAttempts++
				if s.pairAttempts >= maxPairAttempts {
					s.invite = ""
					s.note = "انتهت الدعوة بسبب محاولات غير صحيحة. أنشئ رمزًا جديدًا."
				}
				problem(w, 403, "invalid or expired invitation")
				return
			}
			s.token = secret(32)
			s.invite = ""
			s.started = time.Now()
			s.last = s.started
			s.info = safeInfo(m["info"])
			s.note = "جلسة مشاركة الشاشة نشطة"
			sendJSON(w, 200, map[string]any{"token": s.token, "expires_in": int(sessionTTL.Seconds())})
			return
		}
		s.mu.Lock()
		s.expireLocked()
		tok := s.token
		allowed := tok != "" && same(r.Header.Get("Authorization"), "Bearer "+tok)
		s.mu.Unlock()
		if !allowed {
			problem(w, 401, "session ended")
			return
		}
		if phoneControl(s, w, r, tok) || phoneFiles(s, w, r, tok) {
			return
		}
		switch r.URL.Path {
		case "/frame":
			b, ok := body(w, r, maxFrame)
			if !ok {
				return
			}
			if len(b) < 4 || !bytes.HasPrefix(b, []byte{255, 216}) || !bytes.HasSuffix(b, []byte{255, 217}) {
				problem(w, 400, "invalid jpeg")
				return
			}
			s.mu.Lock()
			defer s.mu.Unlock()
			s.expireLocked()
			if !same(tok, s.token) {
				problem(w, 401, "session ended")
				return
			}
			s.frame = b
			s.frameAt = time.Now()
			s.last = time.Now()
			s.revision++
			sendJSON(w, 200, map[string]bool{"ok": true})
		case "/info":
			m, ok := jsonBody(w, r)
			if !ok {
				return
			}
			s.mu.Lock()
			defer s.mu.Unlock()
			s.expireLocked()
			if !same(tok, s.token) {
				problem(w, 401, "session ended")
				return
			}
			s.info = safeInfo(m)
			s.last = time.Now()
			sendJSON(w, 200, map[string]bool{"ok": true})
		case "/stop":
			s.mu.Lock()
			if same(tok, s.token) {
				s.clearLocked("أنهى صاحب الجوال المشاركة")
			}
			s.mu.Unlock()
			sendJSON(w, 200, map[string]bool{"ok": true})
		default:
			problem(w, 404, "not found")
		}
	})
}
func server(handler http.Handler) *http.Server {
	return &http.Server{Handler: handler, ReadHeaderTimeout: 4 * time.Second, ReadTimeout: 30 * time.Second, WriteTimeout: 45 * time.Second, IdleTimeout: 10 * time.Second, MaxHeaderBytes: 8192, ErrorLog: log.New(io.Discard, "", 0)}
}
func openBrowser(url string) error {
	if runtime.GOOS == "windows" {
		return exec.Command("rundll32.exe", "url.dll,FileProtocolHandler", url).Start()
	}
	if runtime.GOOS == "darwin" {
		return exec.Command("open", url).Start()
	}
	return exec.Command("xdg-open", url).Start()
}

// Bind to the preferred port; ask the OS for an available port on address conflicts.
// The chosen address is then embedded in each pairing invitation.
func listenMobile(bind string, preferred int) (net.Listener, bool, error) {
	l, err := net.Listen("tcp4", net.JoinHostPort(bind, strconv.Itoa(preferred)))
	if err == nil {
		return l, false, nil
	}
	conflict := errors.Is(err, syscall.EADDRINUSE) || (runtime.GOOS == "windows" && errors.Is(err, syscall.Errno(10048)))
	if preferred == 0 || !conflict {
		return nil, false, err
	}
	l, fallbackErr := net.Listen("tcp4", net.JoinHostPort(bind, "0"))
	if fallbackErr != nil {
		return nil, false, fmt.Errorf("preferred port unavailable (%v); fallback failed: %w", err, fallbackErr)
	}
	return l, true, nil
}

// Each listener is bound to a concrete private interface, never to a public
// or wildcard address. Explicit --bind still restricts the server to one IP.
func lanIPs() []net.IP {
	interfaces, _ := net.Interfaces()
	out := []net.IP{}
	seen := map[string]bool{}
	for _, iface := range interfaces {
		if iface.Flags&net.FlagUp == 0 || iface.Flags&net.FlagLoopback != 0 {
			continue
		}
		addresses, _ := iface.Addrs()
		for _, address := range addresses {
			ip, _, err := net.ParseCIDR(address.String())
			if err != nil || !privateIPv4(ip) || ip.IsLoopback() || seen[ip.String()] {
				continue
			}
			out = append(out, ip)
			seen[ip.String()] = true
			if len(out) >= 12 {
				return out
			}
		}
	}
	return out
}
func run(bind string, port int, noBrowser bool) error {
	automatic := bind == ""
	if automatic {
		bind = detectIP()
	}
	ip := net.ParseIP(bind)
	if ip == nil || !privateIPv4(ip) || port < 0 || port > 65535 {
		return errors.New("choose a valid local IPv4 address and port")
	}
	phone, fallback, e := listenMobile(bind, port)
	if e != nil {
		return e
	}
	defer phone.Close()
	listeners := []net.Listener{phone}
	endpoints := []string{phone.Addr().String()}
	extra := []net.IP{}
	boundPort := phone.Addr().(*net.TCPAddr).Port
	if automatic {
		for _, candidate := range lanIPs() {
			if candidate.Equal(ip) {
				continue
			}
			l, err := net.Listen("tcp4", net.JoinHostPort(candidate.String(), strconv.Itoa(boundPort)))
			if err != nil {
				continue
			}
			defer l.Close()
			listeners = append(listeners, l)
			endpoints = append(endpoints, l.Addr().String())
			extra = append(extra, candidate)
		}
	}
	cert, fp, e := identity(ip, extra...)
	if e != nil {
		return e
	}
	admin, e := net.Listen("tcp4", "127.0.0.1:0")
	if e != nil {
		return e
	}
	defer admin.Close()
	s := makeState(phone.Addr().String(), fp)
	s.addresses = endpoints
	discovery, err := listenDiscovery(s)
	if err != nil {
		fmt.Printf("Automatic discovery unavailable (UDP %d); use direct address and verification shown in the dashboard.\n", discoveryPort)
	} else {
		defer discovery.Close()
	}
	phoneServer := server(phoneHandler(s))
	phoneServer.TLSConfig = &tls.Config{Certificates: []tls.Certificate{cert}, MinVersion: tls.VersionTLS12}
	adminServer := server(adminHandler(s, admin.Addr().String()))
	defer phoneServer.Close()
	defer adminServer.Close()
	errs := make(chan error, len(listeners)+1)
	for _, l := range listeners {
		go func(l net.Listener) { errs <- phoneServer.ServeTLS(l, "", "") }(l)
	}
	go func() { errs <- adminServer.Serve(admin) }()
	url := "http://" + admin.Addr().String() + "/?key=" + s.admin
	fmt.Println("MobileCare Pro Ultimate 0.11 | Windows portable")
	if fallback {
		fmt.Printf("Preferred port %d is busy. Using a free port automatically.\n", port)
	}
	for _, endpoint := range endpoints {
		fmt.Println("LAN:", endpoint)
	}
	fmt.Println("Verification:", verificationLabel(fp))
	if ip.IsLoopback() {
		fmt.Println("No Wi-Fi LAN IP detected. Run with --bind YOUR_LOCAL_IP, or connect to Wi-Fi first.")
	}
	fmt.Println("Open on this PC:", url)
	fmt.Println("Keep this window open. Press Ctrl+C to stop.")
	if !noBrowser {
		if e := openBrowser(url); e != nil {
			fmt.Println("Could not open browser automatically.")
		}
	}
	ticker := time.NewTicker(time.Second)
	defer ticker.Stop()
	stop := make(chan os.Signal, 1)
	signal.Notify(stop, os.Interrupt)
	defer signal.Stop(stop)
	for {
		select {
		case <-ticker.C:
			s.mu.Lock()
			s.expireLocked()
			s.mu.Unlock()
		case <-stop:
			return nil
		case e := <-errs:
			if e != nil && !errors.Is(e, http.ErrServerClosed) {
				return e
			}
			return nil
		}
	}
}
func main() {
	bind := flag.String("bind", "", "private LAN IPv4 address (default: available private interfaces)")
	port := flag.Int("port", 8765, "preferred mobile HTTPS port (auto fallback if occupied; 0 for automatic)")
	noBrowser := flag.Bool("no-browser", false, "do not open browser")
	flag.Parse()
	if e := run(*bind, *port, *noBrowser); e != nil {
		fmt.Fprintln(os.Stderr, "MobileCare could not start:", e)
		if runtime.GOOS == "windows" {
			fmt.Println("Press Enter to exit.")
			_, _ = fmt.Scanln()
		}
		os.Exit(1)
	}
}
