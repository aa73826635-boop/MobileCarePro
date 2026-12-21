//go:build embeddedapk

package main

import _ "embed"

// This file is compiled only after an actual verified Android APK is available.
//
//go:embed assets/MobileCarePro-Android.apk
var embeddedAPK []byte
