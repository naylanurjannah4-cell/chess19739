#!/bin/sh
# Bila dialog izin potret layar muncul, tekan "Start now" (hanya untuk tes CI).
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null
B=$(python3 - <<'PY'
import re
t=open('/tmp/ui.xml',errors='ignore').read()
for m in re.finditer(r'text="(Start now|Mulai sekarang|Allow|Izinkan)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',t):
    print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2); break
PY
)
echo "tombol izin: [$B]"
[ -n "$B" ] && adb shell input tap $B
exit 0
