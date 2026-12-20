package main

import (
	"encoding/base64"
	"encoding/json"
	"fmt"
	"mime"
	"net/http"
	"strings"
	"time"
	"unicode/utf8"
)

const maxFile = 10 * 1024 * 1024
const maxFileJSON = 15 * 1024 * 1024

type fileEntry struct {
	ID   string `json:"id"`
	Name string `json:"name"`
	Size int64  `json:"size"`
}
type fileJob struct {
	ID        string    `json:"id"`
	Kind      string    `json:"kind"`
	FileID    string    `json:"file_id,omitempty"`
	Name      string    `json:"name,omitempty"`
	Data      string    `json:"data,omitempty"`
	Until     time.Time `json:"-"`
	Delivered bool      `json:"-"`
}
type fileState struct {
	allowed      bool
	at           time.Time
	job          *fileJob
	entries      []fileEntry
	message      string
	download     []byte
	downloadName string
	downloadID   string
}

func (s *state) clearFilesLocked() { s.files = fileState{} }
func (s *state) fileReadyLocked() bool {
	return s.token != "" && s.files.allowed && time.Since(s.files.at) < 20*time.Second
}
func (s *state) expireFilesLocked() {
	if !s.fileReadyLocked() {
		s.clearFilesLocked()
		return
	}
	if s.files.job != nil && time.Now().After(s.files.job.Until) {
		s.files.job = nil
		s.files.message = "انتهت مهلة العملية؛ تحقق من الجوال"
	}
}
func fileNameOK(s string) bool {
	return s != "" && s != "." && s != ".." && utf8.ValidString(s) && len([]rune(s)) <= 180 && !strings.ContainsAny(s, "/\\\x00\r\n\t")
}
func jsonLimited(w http.ResponseWriter, r *http.Request, limit int64) (map[string]any, bool) {
	b, ok := body(w, r, limit)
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
func findEntry(entries []fileEntry, id string) (fileEntry, bool) {
	for _, f := range entries {
		if f.ID == id {
			return f, true
		}
	}
	return fileEntry{}, false
}
func adminFiles(s *state, w http.ResponseWriter, r *http.Request) bool {
	if !strings.HasPrefix(r.URL.Path, "/files/") {
		return false
	}
	if r.Method == "GET" && r.URL.Path == "/files/state" {
		s.mu.Lock()
		defer s.mu.Unlock()
		s.expireLocked()
		s.expireFilesLocked()
		sendJSON(w, 200, map[string]any{"ready": s.fileReadyLocked(), "busy": s.files.job != nil, "entries": s.files.entries, "message": s.files.message, "download_id": s.files.downloadID, "download_name": s.files.downloadName, "max_bytes": maxFile})
		return true
	}
	if r.Method == "GET" && r.URL.Path == "/files/download" {
		s.mu.Lock()
		s.expireLocked()
		s.expireFilesLocked()
		if !s.fileReadyLocked() || s.files.downloadID == "" || !same(r.URL.Query().Get("id"), s.files.downloadID) {
			s.mu.Unlock()
			problem(w, 404, "no download")
			return true
		}
		data, name := s.files.download, s.files.downloadName
		s.files.download = nil
		s.files.downloadID = ""
		s.files.downloadName = ""
		s.mu.Unlock()
		headers(w)
		w.Header().Set("Content-Type", "application/octet-stream")
		w.Header().Set("Content-Disposition", mime.FormatMediaType("attachment", map[string]string{"filename": name}))
		_, _ = w.Write(data)
		return true
	}
	if r.Method != "POST" || r.URL.Path != "/files/request" {
		problem(w, 404, "not found")
		return true
	}
	m, ok := jsonLimited(w, r, maxFileJSON)
	if !ok {
		return true
	}
	kind, _ := m["kind"].(string)
	name, _ := m["name"].(string)
	id, _ := m["file_id"].(string)
	encoded, _ := m["data"].(string)
	if kind != "list" && kind != "upload" && kind != "download" && kind != "rename" && kind != "delete" {
		problem(w, 400, "invalid job")
		return true
	}
	if (kind == "upload" || kind == "rename") && !fileNameOK(name) {
		problem(w, 400, "invalid name")
		return true
	}
	if kind == "upload" {
		if len(encoded) > base64.StdEncoding.EncodedLen(maxFile) {
			problem(w, 413, "file too large")
			return true
		}
		decoded, e := base64.StdEncoding.DecodeString(encoded)
		if e != nil || len(decoded) > maxFile {
			problem(w, 400, "invalid payload")
			return true
		}
	} else {
		encoded = ""
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	s.expireLocked()
	s.expireFilesLocked()
	if !s.fileReadyLocked() {
		problem(w, 409, "file access not authorized")
		return true
	}
	if s.files.job != nil {
		problem(w, 429, "another file job")
		return true
	}
	if kind == "download" || kind == "rename" || kind == "delete" {
		if _, exists := findEntry(s.files.entries, id); !exists {
			problem(w, 400, "select a listed file")
			return true
		}
	}
	if kind == "delete" && m["confirm"] != true {
		problem(w, 400, "confirmation required")
		return true
	}
	s.files.job = &fileJob{ID: secret(12), Kind: kind, Name: name, FileID: id, Data: encoded, Until: time.Now().Add(45 * time.Second)}
	s.files.download = nil
	s.files.downloadID = ""
	s.files.message = "الطلب قيد التنفيذ"
	sendJSON(w, 200, map[string]bool{"queued": true})
	return true
}
func phoneFiles(s *state, w http.ResponseWriter, r *http.Request, tok string) bool {
	if r.Method != "POST" || !strings.HasPrefix(r.URL.Path, "/files/") {
		return false
	}
	limit := int64(8192)
	if r.URL.Path == "/files/result" {
		limit = maxFileJSON
	}
	m, ok := jsonLimited(w, r, limit)
	if !ok {
		return true
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	s.expireLocked()
	if !same(tok, s.token) {
		problem(w, 401, "session ended")
		return true
	}
	if r.URL.Path == "/files/poll" {
		allowed, _ := m["ready"].(bool)
		if !allowed {
			s.clearFilesLocked()
			sendJSON(w, 200, map[string]any{"job": nil})
			return true
		}
		s.files.allowed = true
		s.files.at = time.Now()
		s.last = time.Now()
		s.expireFilesLocked()
		var job *fileJob
		if j := s.files.job; j != nil && !j.Delivered {
			j.Delivered = true
			job = j
		}
		sendJSON(w, 200, map[string]any{"job": job})
		return true
	}
	if r.URL.Path != "/files/result" {
		problem(w, 404, "not found")
		return true
	}
	id, _ := m["id"].(string)
	j := s.files.job
	if !s.fileReadyLocked() || j == nil || !j.Delivered || time.Now().After(j.Until) || !same(id, j.ID) {
		problem(w, 409, "file job expired")
		return true
	}
	s.files.at = time.Now()
	s.last = time.Now()
	success, _ := m["ok"].(bool)
	s.files.job = nil
	if !success {
		s.files.message = "تعذر تنفيذ العملية على الهاتف؛ تحقق من صلاحية المجلد"
		sendJSON(w, 200, map[string]bool{"ok": true})
		return true
	}
	if j.Kind == "download" {
		raw, _ := m["data"].(string)
		if len(raw) > base64.StdEncoding.EncodedLen(maxFile) {
			problem(w, 413, "large result")
			return true
		}
		data, e := base64.StdEncoding.DecodeString(raw)
		f, found := findEntry(s.files.entries, j.FileID)
		if e != nil || len(data) > maxFile || !found {
			problem(w, 400, "bad download")
			return true
		}
		s.files.download = data
		s.files.downloadName = f.Name
		s.files.downloadID = secret(12)
		s.files.message = "الملف جاهز للحفظ على الكمبيوتر"
	} else {
		var entries []fileEntry
		b, _ := json.Marshal(m["entries"])
		if json.Unmarshal(b, &entries) != nil || len(entries) > 150 {
			problem(w, 400, "invalid entries")
			return true
		}
		cleaned := make([]fileEntry, 0, len(entries))
		for _, f := range entries {
			if len(f.ID) <= 64 && fileNameOK(f.Name) && f.Size >= 0 {
				cleaned = append(cleaned, f)
			}
		}
		s.files.entries = cleaned
		s.files.message = fmt.Sprintf("تمت العملية؛ %d ملف", len(cleaned))
	}
	sendJSON(w, 200, map[string]bool{"ok": true})
	return true
}
