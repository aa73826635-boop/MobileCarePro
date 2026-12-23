package main

import (
	"archive/zip"
	"bytes"
	"context"
	"encoding/base64"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"runtime"
	"strings"
	"time"
)

func adbPath() string {
	name := "adb"
	if runtime.GOOS == "windows" {
		name += ".exe"
	}
	if p, e := exec.LookPath(name); e == nil {
		return p
	}
	if path, e := os.Executable(); e == nil {
		for _, p := range []string{filepath.Join(filepath.Dir(path), name), filepath.Join(filepath.Dir(path), "platform-tools", name)} {
			if st, e := os.Stat(p); e == nil && !st.IsDir() {
				return p
			}
		}
	}
	return ""
}
func adbRun(path string, args ...string) (string, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	cmd := exec.CommandContext(ctx, path, args...)
	b, e := cmd.CombinedOutput()
	if len(b) > 64*1024 {
		b = b[:64*1024]
	}
	return string(b), e
}

var packagePattern = regexp.MustCompile(`^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$`)
var serialPattern = regexp.MustCompile(`^[A-Za-z0-9._:-]{1,128}$`)

func adbAdmin(w http.ResponseWriter, r *http.Request) bool {
	if !strings.HasPrefix(r.URL.Path, "/adb/") {
		return false
	}
	path := adbPath()
	if r.Method == "GET" && r.URL.Path == "/adb/devices" {
		if path == "" {
			sendJSON(w, 200, map[string]any{"available": false, "devices": []string{}, "message": "ADB غير موجود؛ ضع منصة Android الرسمية بجانب البرنامج أو أضفها إلى PATH"})
			return true
		}
		out, e := adbRun(path, "devices", "-l")
		if e != nil {
			problem(w, 502, "ADB devices failed")
			return true
		}
		rows := []map[string]string{}
		for _, line := range strings.Split(out, "\n") {
			f := strings.Fields(line)
			if len(f) >= 2 && serialPattern.MatchString(f[0]) && (f[1] == "device" || f[1] == "unauthorized" || f[1] == "offline") {
				rows = append(rows, map[string]string{"serial": f[0], "state": f[1]})
			}
		}
		sendJSON(w, 200, map[string]any{"available": true, "devices": rows})
		return true
	}
	if r.Method != "POST" || r.URL.Path != "/adb/action" {
		problem(w, 404, "not found")
		return true
	}
	if path == "" {
		problem(w, 404, "ADB not available")
		return true
	}
	m, ok := jsonLimited(w, r, maxFileJSON)
	if !ok {
		return true
	}
	serial, _ := m["serial"].(string)
	action, _ := m["action"].(string)
	if !serialPattern.MatchString(serial) {
		problem(w, 400, "select device")
		return true
	}
	// Do not expose arbitrary ADB shell commands. Each operation is fixed.
	status, e := adbRun(path, "-s", serial, "get-state")
	if e != nil || strings.TrimSpace(status) != "device" {
		problem(w, 409, "device must authorize USB debugging")
		return true
	}
	if action == "install" {
		if m["confirm"] != true {
			problem(w, 400, "installation confirmation required")
			return true
		}
		encoded, _ := m["data"].(string)
		if len(encoded) > base64.StdEncoding.EncodedLen(maxFile) {
			problem(w, 413, "APK too large")
			return true
		}
		apk, e := base64.StdEncoding.DecodeString(encoded)
		if e != nil || len(apk) > maxFile {
			problem(w, 400, "invalid APK")
			return true
		}
		z, e := zip.NewReader(bytes.NewReader(apk), int64(len(apk)))
		if e != nil {
			problem(w, 400, "invalid APK archive")
			return true
		}
		manifest := false
		for _, f := range z.File {
			if f.Name == "AndroidManifest.xml" {
				manifest = true
			}
		}
		if !manifest {
			problem(w, 400, "missing Android manifest")
			return true
		}
		dir, e := os.MkdirTemp("", "MobileCare-Install-")
		if e != nil {
			problem(w, 500, "temporary file")
			return true
		}
		defer os.RemoveAll(dir)
		apkPath := filepath.Join(dir, "selected.apk")
		if os.WriteFile(apkPath, apk, 0600) != nil {
			problem(w, 500, "write failed")
			return true
		}
		out, e := adbRun(path, "-s", serial, "install", "-r", apkPath)
		if e != nil {
			sendJSON(w, 502, map[string]any{"error": installFailureAdvice(out), "output": out})
			return true
		}
		sendJSON(w, 200, map[string]any{"output": out, "ok": true})
		return true
	}
	if action == "uninstall" {
		pkg, _ := m["package"].(string)
		if m["confirm"] != true || !packagePattern.MatchString(pkg) {
			problem(w, 400, "select and confirm third-party package")
			return true
		}
		out, e := adbRun(path, "-s", serial, "shell", "pm", "list", "packages", "-3")
		found := false
		for _, line := range strings.Split(out, "\n") {
			if strings.TrimSpace(line) == "package:"+pkg {
				found = true
			}
		}
		if e != nil || !found {
			problem(w, 400, "third-party package not listed")
			return true
		}
		out, e = adbRun(path, "-s", serial, "uninstall", pkg)
		if e != nil {
			sendJSON(w, 502, map[string]any{"error": "uninstall failed", "output": out})
			return true
		}
		sendJSON(w, 200, map[string]any{"output": out, "ok": true})
		return true
	}
	commands := map[string][]string{
		"model":    {"shell", "getprop", "ro.product.model"},
		"android":  {"shell", "getprop", "ro.build.version.release"},
        "platform": {"shell", "getprop", "ro.board.platform"},
        "build": {"shell", "getprop", "ro.build.display.id"},
        "screen": {"shell", "wm", "size"},
        "cpu": {"shell", "getprop", "ro.product.cpu.abi"},
		"battery":  {"shell", "dumpsys", "battery"},
		"storage":  {"shell", "df", "-h", "/data"},
		"apps":     {"shell", "pm", "list", "packages", "-3"},
		"reboot":   {"reboot"},
		"recovery": {"reboot", "recovery"},
	}
	args, found := commands[action]
	if !found {
		problem(w, 400, "unsupported operation")
		return true
	}
	if (action == "reboot" || action == "recovery") && m["confirm"] != true {
		problem(w, 400, "confirm reboot")
		return true
	}
	out, e := adbRun(path, append([]string{"-s", serial}, args...)...)
	if e != nil {
		sendJSON(w, 502, map[string]any{"error": "ADB operation failed", "output": out})
		return true
	}
	sendJSON(w, 200, map[string]any{"output": out, "ok": true})
	return true
}

func installFailureAdvice(out string) string {
 switch {
 case strings.Contains(out,"INSTALL_FAILED_UPDATE_INCOMPATIBLE"): return "توقيع النسخة المثبتة مختلف. استخدم تحديثًا من مصدر النسخة الأصلية؛ لا تحذف التطبيق قبل حفظ بياناتك."
 case strings.Contains(out,"INSTALL_FAILED_VERSION_DOWNGRADE"): return "إصدار النسخة المثبتة أعلى من هذا الملف. استخدم تحديثًا أحدث."
 case strings.Contains(out,"INSTALL_FAILED_INSUFFICIENT_STORAGE"): return "مساحة التخزين غير كافية."
 case strings.Contains(out,"INSTALL_FAILED_OLDER_SDK"): return "إصدار Android غير مدعوم."
 case strings.Contains(out,"INSTALL_FAILED_USER_RESTRICTED"): return "لم يسمح النظام بالتثبيت. راجع موافقة صاحب الجهاز وسياسة التثبيت."
 default: return "تعذر التثبيت؛ راجع نتيجة Android أدناه."
 }
}
