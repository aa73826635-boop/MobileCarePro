package main

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"
)

func TestPCConsentAndAllowlist(t *testing.T) {
	prior, priorLaunch := pcAvailable, pcLaunch
	pcAvailable = func() bool { return true }
	defer func() { pcAvailable = prior; pcLaunch = priorLaunch }()
	launches := 0
	pcLaunch = func(a string) error {
		if a != "storage" {
			t.Fatal("unauthorized launch", a)
		}
		launches++
		return nil
	}
	s := makeState("192.168.1.2:8765", "0000000000000000000000000000000000000000000000000000000000000000")
	admin := adminHandler(s, "127.0.0.1:8765")
	phone := phoneHandler(s)
	post := func(h http.Handler, path, auth string, v map[string]any, local bool) (int, map[string]any) {
		b, _ := json.Marshal(v)
		r := httptest.NewRequest("POST", "http://127.0.0.1:8765"+path, bytes.NewReader(b))
		if local {
			r.Header.Set("X-MC-Admin", auth)
		} else {
			r.Header.Set("Authorization", "Bearer "+auth)
		}
		w := httptest.NewRecorder()
		h.ServeHTTP(w, r)
		var m map[string]any
		_ = json.Unmarshal(w.Body.Bytes(), &m)
		return w.Code, m
	}
	if code, _ := post(phone, "/pc/pair", "", map[string]any{"code": s.invite}, false); code != 403 {
		t.Fatal("reverse pair without local invitation", code)
	}
	if code, _ := post(admin, "/pc/new", s.admin, map[string]any{}, true); code != 200 {
		t.Fatal(code)
	}
	if code, _ := post(phone, "/pair", "", map[string]any{"code": s.invite}, false); code != 403 {
		t.Fatal("wrong direction", code)
	}
	code, reply := post(phone, "/pc/pair", "", map[string]any{"code": s.invite}, false)
	if code != 200 {
		t.Fatal(code, reply)
	}
	tok := reply["token"].(string)
	if tok == "" || s.invite != "" {
		t.Fatal("invitation not consumed")
	}
	if code, data := post(phone, "/pc/status", tok, map[string]any{}, false); code != 200 || data["metrics"] != nil || data["approved"] != false {
		t.Fatal("pre-consent metrics", code, data)
	}
	if code, _ := post(phone, "/pc/request", tok, map[string]any{"action": "storage"}, false); code != 403 {
		t.Fatal("pre-consent request", code)
	}
	if code, _ := post(admin, "/pc/approve", s.admin, map[string]any{}, true); code != 400 {
		t.Fatal("nonexplicit approval", code)
	}
	if code, _ := post(admin, "/pc/approve", s.admin, map[string]any{"confirm": true}, true); code != 200 {
		t.Fatal(code)
	}
	if code, _ := post(phone, "/pc/request", tok, map[string]any{"action": "cmd"}, false); code != 403 {
		t.Fatal("arbitrary action", code)
	}
	if code, _ := post(phone, "/pc/request", tok, map[string]any{"action": "storage"}, false); code != 200 {
		t.Fatal(code)
	}
	if launches != 0 {
		t.Fatal("launched before local approval")
	}
	if code, _ := post(admin, "/pc/action", s.admin, map[string]any{"request_id": "bad", "confirm": true}, true); code != 409 {
		t.Fatal("stale request", code)
	}
	if code, _ := post(admin, "/pc/action", s.admin, map[string]any{"request_id": s.pc.requestID, "confirm": true}, true); code != 200 {
		t.Fatal(code)
	}
	if launches != 1 {
		t.Fatal("action not launched")
	}
	if code, _ := post(phone, "/pc/request", tok, map[string]any{"action": "storage"}, false); code != 200 {
		t.Fatal(code)
	}
	if code, _ := post(admin, "/pc/action", s.admin, map[string]any{"request_id": s.pc.requestID, "confirm": false}, true); code != 200 {
		t.Fatal(code)
	}
	if launches != 1 {
		t.Fatal("denial was ineffective")
	}
	s.pc.last = time.Now().Add(-idleTTL - time.Second)
	if code, _ := post(phone, "/pc/status", tok, map[string]any{}, false); code != 403 {
		t.Fatal("expired token", code)
	}
}
