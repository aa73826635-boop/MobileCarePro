set -euxo pipefail
mkdir -p smoke
adb install -r artifact/MobileCarePro-v0.9-Android-test.apk
adb shell am start -W -n com.mobilecare.pro/.MainActivity
adb shell wm dismiss-keyguard || true
sleep 3
adb shell uiautomator dump /sdcard/mc.xml
adb pull /sdcard/mc.xml smoke/home.xml
adb exec-out screencap -p > smoke/home.png
grep -q 'MobileCare Pro' smoke/home.xml
grep -q 'بحث تلقائي' smoke/home.xml
grep -q 'اتصال مباشر' smoke/home.xml
adb shell am start -W -n com.mobilecare.pro/.MainActivity
adb logcat -d -s AndroidRuntime > smoke/runtime.txt
! grep -q 'FATAL EXCEPTION' smoke/runtime.txt
