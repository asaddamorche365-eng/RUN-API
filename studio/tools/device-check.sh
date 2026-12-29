# Runs inside the CI emulator: install, drive the Studio screen, pull what it exported
set -e
gradle installDebug installDebugAndroidTest --no-daemon -q
adb shell am instrument -w com.zcode.app.test/com.zcode.app.StudioCheck | tee check.txt
mkdir -p exported
for f in $(adb shell ls /sdcard/Download/); do adb pull "/sdcard/Download/$f" exported/; done
cp check.txt exported/
grep -q "RESULT OK" check.txt
for f in exported/*.mp4; do ffprobe -v error -show_entries stream=codec_name,width,height,duration,nb_frames -of compact "$f" | tee -a exported/check.txt; done
