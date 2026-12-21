//go:build embeddedapk

package main

import (
	"archive/zip"
	"bytes"
	"crypto/sha256"
	"encoding/hex"
	"net/http/httptest"
	"os"
	"testing"
)

func TestVerifiedAPKEmbedded(t *testing.T) {
	if len(embeddedAPK) < 1000 {
		t.Fatal("missing or invalid APK")
	}
	original, e := os.ReadFile("assets/MobileCarePro-Android.apk")
	if e != nil || !bytes.Equal(original, embeddedAPK) {
		t.Fatal("embedded APK differs from compiled file")
	}
	z, e := zip.NewReader(bytes.NewReader(embeddedAPK), int64(len(embeddedAPK)))
	if e != nil {
		t.Fatal(e)
	}
	manifest, dex := false, false
	for _, f := range z.File {
		if f.Name == "AndroidManifest.xml" {
			manifest = true
		}
		if f.Name == "classes.dex" {
			dex = true
		}
	}
	if !manifest || !dex {
		t.Fatal("Android package is missing manifest or DEX")
	}
	h := sha256.Sum256(embeddedAPK)
	t.Logf("Embedded APK SHA256: %s", hex.EncodeToString(h[:]))
	s := makeState("192.168.1.2:8765", "example")
	r := httptest.NewRequest("GET", "http://127.0.0.1:7777/apk/download", nil)
	r.Header.Set("X-MC-Admin", s.admin)
	w := httptest.NewRecorder()
	adminHandler(s, "127.0.0.1:7777").ServeHTTP(w, r)
	if w.Code != 200 || !bytes.Equal(w.Body.Bytes(), original) {
		t.Fatal("APK download is not the verified build")
	}
}
