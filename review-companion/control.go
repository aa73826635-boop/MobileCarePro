package main

import (
	"math"
	"net/http"
	"time"
)

const controlFresh = 3 * time.Second
const commandTTL = 2 * time.Second

// Only short, explicit pointer gestures and navigation are accepted.
// This is not a general-purpose command execution facility.
type touchCommand struct {
	Kind     string  `json:"kind"`
	X        float64 `json:"x"`
	Y        float64 `json:"y"`
	X2       float64 `json:"x2"`
	Y2       float64 `json:"y2"`
	Duration int     `json:"duration"`
	Text     string  `json:"text,omitempty"`
}
type queuedTouch struct {
	Command  touchCommand
	Until    time.Time
	Revision uint64
}

func normalized(v any) (float64, bool) {
	n, ok := v.(float64)
	return n, ok && !math.IsNaN(n) && !math.IsInf(n, 0) && n >= 0 && n <= 1
}
func parseTouch(m map[string]any) (touchCommand, uint64, bool) {
	kind, _ := m["kind"].(string)
	r, ok := m["revision"].(float64)
	if !ok || r < 0 || r > 1<<53 || r != math.Trunc(r) {
		return touchCommand{}, 0, false
	}
	c := touchCommand{Kind: kind}
	if kind == "type" || kind == "erase" {
		if kind == "type" {
			txt, ok := m["text"].(string)
			if !ok || len([]rune(txt)) == 0 || len([]rune(txt)) > 500 {
				return c, 0, false
			}
			c.Text = txt
		}
		return c, uint64(r), true
	}
	if kind == "back" || kind == "home" {
		return c, uint64(r), true
	}
	if kind != "tap" && kind != "swipe" && kind != "hold" {
		return c, 0, false
	}
	x, xok := normalized(m["x"])
	y, yok := normalized(m["y"])
	if !xok || !yok {
		return c, 0, false
	}
	c.X = x
	c.Y = y
	c.X2 = x
	c.Y2 = y
	switch kind {
	case "tap":
		c.Duration = 75
	case "hold":
		c.Duration = 600
	case "swipe":
		x2, ok1 := normalized(m["x2"])
		y2, ok2 := normalized(m["y2"])
		if !ok1 || !ok2 {
			return c, 0, false
		}
		c.X2 = x2
		c.Y2 = y2
		c.Duration = 350
	}
	return c, uint64(r), true
}
func (s *state) controlReadyLocked() bool {
	now := time.Now()
	return s.token != "" && s.controlAllowed && len(s.frame) > 0 && now.Sub(s.controlAt) < controlFresh && now.Sub(s.frameAt) < controlFresh
}
func (s *state) clearControlLocked() {
	s.controlAllowed = false
	s.keyboardReady = false
	s.controlAt = time.Time{}
	s.frameAt = time.Time{}
	s.pendingTouch = nil
}
func adminControl(s *state, w http.ResponseWriter, r *http.Request) bool {
	if r.Method != "POST" || r.URL.Path != "/control" {
		return false
	}
	m, ok := jsonBody(w, r)
	if !ok {
		return true
	}
	c, rev, ok := parseTouch(m)
	if !ok {
		problem(w, 400, "invalid gesture")
		return true
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	s.expireLocked()
	if !s.controlReadyLocked() {
		problem(w, 409, "control not authorized or screen not fresh")
		return true
	}
	if (c.Kind == "type" || c.Kind == "erase") && !s.keyboardReady {
		problem(w, 409, "keyboard not ready")
		return true
	}
	if rev > s.revision || s.revision-rev > 4 {
		problem(w, 409, "screen changed; refresh")
		return true
	}
	if s.pendingTouch != nil && time.Now().Before(s.pendingTouch.Until) {
		problem(w, 429, "gesture pending")
		return true
	}
	s.pendingTouch = &queuedTouch{Command: c, Until: time.Now().Add(commandTTL), Revision: rev}
	sendJSON(w, 200, map[string]bool{"queued": true})
	return true
}
func phoneControl(s *state, w http.ResponseWriter, r *http.Request, tok string) bool {
	if r.Method != "POST" || r.URL.Path != "/control/poll" {
		return false
	}
	m, ok := jsonBody(w, r)
	if !ok {
		return true
	}
	ready, _ := m["ready"].(bool)
	s.mu.Lock()
	defer s.mu.Unlock()
	s.expireLocked()
	if !same(tok, s.token) {
		problem(w, 401, "session ended")
		return true
	}
	s.controlAllowed = ready
	s.keyboardReady, _ = m["keyboard"].(bool)
	s.controlAt = time.Now()
	var command *touchCommand
	if !s.controlReadyLocked() {
		s.pendingTouch = nil
	} else if q := s.pendingTouch; q != nil {
		if time.Now().Before(q.Until) && q.Revision <= s.revision && s.revision-q.Revision <= 4 {
			c := q.Command
			if (c.Kind != "type" && c.Kind != "erase") || s.keyboardReady {
				command = &c
			}
		}
		s.pendingTouch = nil
	}
	sendJSON(w, 200, map[string]any{"command": command})
	return true
}
