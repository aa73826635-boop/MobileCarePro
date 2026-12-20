package main

import (
	"crypto/sha256"
	"encoding/base64"
	"encoding/binary"
	"encoding/hex"
	"fmt"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"unicode/utf16"
)

const apkName = "MobileCarePro-Android.apk"

var exportAPKData = func() []byte { return embeddedAPK }

func apkMeta(data []byte) map[string]any {
	if len(data) == 0 {
		return map[string]any{"available": false, "name": apkName}
	}
	h := sha256.Sum256(data)
	return map[string]any{"available": true, "name": apkName, "bytes": len(data), "sha256": hex.EncodeToString(h[:])}
}

// Export only the file bundled into this executable, not a caller-provided path.
func exportAPK(data []byte) (string, error) {
	if len(data) == 0 {
		return "", fmt.Errorf("no embedded APK")
	}
	dir, err := os.MkdirTemp("", "MobileCarePro-APK-")
	if err != nil {
		return "", err
	}
	path := filepath.Join(dir, apkName)
	if err = os.WriteFile(path, data, 0600); err != nil {
		_ = os.RemoveAll(dir)
		return "", err
	}
	return path, nil
}

func selectInExplorer(path string) error {
	if runtime.GOOS != "windows" {
		return fmt.Errorf("Windows Explorer is only available on Windows")
	}
	return exec.Command("explorer.exe", "/select,"+path).Start()
}

func openWhatsApp(path string) error {
	if err := selectInExplorer(path); err != nil {
		return err
	}
	// The operator chooses the chat, attaches this file and confirms sending.
	return openBrowser("https://web.whatsapp.com/")
}

func utf16Base64(s string) string {
	units := utf16.Encode([]rune(s))
	raw := make([]byte, len(units)*2)
	for i, x := range units {
		binary.LittleEndian.PutUint16(raw[i*2:], x)
	}
	return base64.StdEncoding.EncodeToString(raw)
}

// The file transfer uses Windows Shell's normal MTP-aware folder picker and
// CopyHere, with a visible destination choice. No ADB, automatic installation,
// privilege escalation, or silent overwrites.
func openUSBTransfer(path string) error {
	if runtime.GOOS != "windows" {
		return fmt.Errorf("USB copy is only available on Windows")
	}
	const script = `
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms
try {
  $source = $env:MOBILECARE_APK_SOURCE
  if (-not (Test-Path -LiteralPath $source -PathType Leaf)) { throw "APK not found." }
  $shell = New-Object -ComObject Shell.Application
  $folder = $shell.BrowseForFolder(0, "Select the connected phone's Download folder (USB File Transfer / MTP).", 0, 17)
  if ($null -ne $folder) {
      $folder.CopyHere($source, 0)
      [void][System.Windows.Forms.MessageBox]::Show("Copy requested. Check the phone folder to confirm the APK finished transferring. Then safely disconnect or open the file on the phone.", "MobileCare Pro")
  }
} catch {
  [void][System.Windows.Forms.MessageBox]::Show("Automatic folder selection/copy could not be started. Use Windows Explorer to copy the APK to your phone manually. " + $_.Exception.Message, "MobileCare Pro")
  Start-Process explorer.exe -ArgumentList ('/select,"' + $env:MOBILECARE_APK_SOURCE + '"')
}
`
	cmd := exec.Command("powershell.exe", "-NoProfile", "-STA", "-EncodedCommand", utf16Base64(script))
	cmd.Env = append(os.Environ(), "MOBILECARE_APK_SOURCE="+path)
	return cmd.Start()
}

func distribute(w http.ResponseWriter, r *http.Request) bool {
	data := exportAPKData()
	switch {
	case r.Method == "GET" && r.URL.Path == "/apk/info":
		sendJSON(w, 200, apkMeta(data))
		return true
	case r.Method == "GET" && r.URL.Path == "/apk/download":
		if len(data) == 0 {
			problem(w, 404, "no embedded APK")
			return true
		}
		headers(w)
		w.Header().Set("Content-Type", "application/vnd.android.package-archive")
		w.Header().Set("Content-Disposition", `attachment; filename="MobileCarePro-Android.apk"`)
		_, _ = w.Write(data)
		return true
	case r.Method == "POST" && (r.URL.Path == "/apk/whatsapp" || r.URL.Path == "/apk/usb"):
		if len(data) == 0 {
			problem(w, 404, "no embedded APK")
			return true
		}
		if runtime.GOOS != "windows" {
			problem(w, 501, "Windows required")
			return true
		}
		path, err := exportAPK(data)
		if err != nil {
			problem(w, 500, "unable to export APK")
			return true
		}
		if r.URL.Path == "/apk/whatsapp" {
			err = openWhatsApp(path)
		} else {
			err = openUSBTransfer(path)
		}
		if err != nil {
			problem(w, 500, "unable to open transfer interface")
			return true
		}
		sendJSON(w, 200, map[string]any{"ok": true, "path": path, "note": "transfer interface opened; complete the transfer yourself"})
		return true
	}
	return false
}
