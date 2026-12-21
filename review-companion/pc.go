package main

import (
	"net/http"
	"time"
)

const pcSessionTTL = 15 * time.Minute
const pcRequestTTL = 45 * time.Second

type pcState struct {
	enabled, approved                bool
	token, action, requestID, result string
	started, last, requested         time.Time
}

var pcAvailable = pcSupported
var pcLaunch = openPCMaintenance

var maintenanceActions = map[string]string{
	"system":      "معلومات النظام",
	"storage":     "التخزين",
	"network":     "الشبكة والإنترنت",
	"updates":     "تحديثات Windows",
	"taskmanager": "إدارة المهام",
	"display":     "العرض",
	"sound":       "الصوت",
}

func (s *state) clearPCLocked() { s.pc = pcState{} }
func (s *state) expirePCLocked() {
	p := &s.pc
	now := time.Now()
	if p.token != "" && (now.Sub(p.started) > pcSessionTTL || now.Sub(p.last) > idleTTL) {
		s.clearPCLocked()
		s.invite = ""
		s.note = "انتهت جلسة صيانة الكمبيوتر"
		return
	}
	if p.action != "" && now.Sub(p.requested) > pcRequestTTL {
		p.action = ""
		p.requestID = ""
		p.result = "انتهت مهلة الطلب دون موافقة"
	}
	if p.enabled && p.token == "" && s.invite == "" {
		p.enabled = false
	}
}
func (s *state) pcStatusLocked() map[string]any {
	p := &s.pc
	return map[string]any{
		"enabled": p.enabled, "pending": p.token != "" && !p.approved, "approved": p.approved,
		"action": p.action, "action_label": maintenanceActions[p.action],
		"request_id": p.requestID, "result": p.result,
		"seconds": remaining(p.started.Add(pcSessionTTL)),
	}
}
func (s *state) newPCInvite() {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.clearLocked("دعوة صيانة الكمبيوتر — الموافقة مطلوبة من الكمبيوتر")
	s.pc.enabled = true
	s.invite = inviteCode()
	s.inviteUntil = time.Now().Add(inviteTTL)
	s.pairAttempts = 0
}
func adminPC(s *state, w http.ResponseWriter, r *http.Request) bool {
	if r.URL.Path == "/pc/new" && r.Method == "POST" {
		if !pcAvailable() {
			problem(w, 501, "Windows only")
			return true
		}
		s.newPCInvite()
		sendJSON(w, 200, s.status())
		return true
	}
	if r.URL.Path != "/pc/approve" && r.URL.Path != "/pc/deny" && r.URL.Path != "/pc/action" {
		return false
	}
	if r.Method != "POST" {
		problem(w, 405, "method")
		return true
	}
	m, ok := jsonBody(w, r)
	if !ok {
		return true
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	s.expireLocked()
	p := &s.pc
	if !p.enabled || p.token == "" {
		problem(w, 409, "no PC request")
		return true
	}
	switch r.URL.Path {
	case "/pc/approve":
		if p.approved {
			problem(w, 409, "already approved")
			return true
		}
		if m["confirm"] != true {
			problem(w, 400, "explicit consent required")
			return true
		}
		p.approved = true
		p.result = "تمت الموافقة على التشخيص"
		s.note = "جلسة صيانة Windows نشطة"
	case "/pc/deny":
		s.invite = ""
		s.clearLocked("انتهت جلسة صيانة الكمبيوتر")
	case "/pc/action":
		id, _ := m["request_id"].(string)
		if !p.approved || p.action == "" || !same(id, p.requestID) {
			problem(w, 409, "stale request")
			return true
		}
		action := p.action
		p.action = ""
		p.requestID = ""
		if m["confirm"] == true {
			if err := pcLaunch(action); err != nil {
				p.result = "تعذر فتح أداة الصيانة"
			} else {
				p.result = "تم فتح " + maintenanceActions[action] + " على الكمبيوتر"
			}
		} else {
			p.result = "رفض صاحب الكمبيوتر تنفيذ الطلب"
		}
	}
	sendJSON(w, 200, s.pcStatusLocked())
	return true
}
func phonePC(s *state, w http.ResponseWriter, r *http.Request) bool {
	if r.URL.Path != "/pc/pair" && r.URL.Path != "/pc/status" && r.URL.Path != "/pc/request" && r.URL.Path != "/pc/stop" {
		return false
	}
	if r.Method != "POST" {
		problem(w, 405, "method")
		return true
	}
	m, ok := jsonBody(w, r)
	if !ok {
		return true
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	s.expireLocked()
	p := &s.pc
	if !p.enabled || !pcAvailable() {
		problem(w, 403, "PC maintenance mode unavailable")
		return true
	}
	if r.URL.Path == "/pc/pair" {
		c, _ := m["code"].(string)
		if p.token != "" || s.invite == "" {
			problem(w, 403, "invalid or expired invitation")
			return true
		}
		if !same(c, s.invite) {
			s.pairAttempts++
			if s.pairAttempts >= maxPairAttempts {
				s.invite = ""
				s.note = "انتهت الدعوة بسبب محاولات غير صحيحة"
			}
			problem(w, 403, "invalid or expired invitation")
			return true
		}
		p.token = secret(32)
		p.started = time.Now()
		p.last = p.started
		s.invite = ""
		s.note = "طلب صيانة وارد من الهاتف — يجب الموافقة هنا"
		sendJSON(w, 200, map[string]any{"token": p.token, "pending": true})
		return true
	}
	if p.token == "" || !same(r.Header.Get("Authorization"), "Bearer "+p.token) {
		problem(w, 401, "PC session ended")
		return true
	}
	p.last = time.Now()
	switch r.URL.Path {
	case "/pc/status":
		result := s.pcStatusLocked()
		if p.approved {
			result["metrics"] = pcMetrics()
		}
		sendJSON(w, 200, result)
	case "/pc/request":
		action, _ := m["action"].(string)
		if !p.approved || maintenanceActions[action] == "" {
			problem(w, 403, "not approved")
			return true
		}
		if p.action != "" {
			problem(w, 409, "request pending")
			return true
		}
		p.action = action
		p.requestID = secret(16)
		p.requested = time.Now()
		p.result = "بانتظار موافقة صاحب الكمبيوتر"
		sendJSON(w, 200, s.pcStatusLocked())
	case "/pc/stop":
		s.invite = ""
		s.clearLocked("أنهى صاحب الهاتف جلسة صيانة الكمبيوتر")
		sendJSON(w, 200, map[string]bool{"ok": true})
	}
	return true
}
