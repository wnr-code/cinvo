#!/usr/bin/env bash
set -u
mkdir -p emulator-observation
adb shell settings put system screen_off_timeout 600000
adb shell wm size 1080x1920
adb shell input keyevent 82
adb shell am start -a android.intent.action.VIEW -d 'https://dramadunyam.com/series/the-billionaires-lost-matriarch/episode-1' > emulator-observation/launch.txt
sleep 12
adb shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1 || true
adb pull /sdcard/window.xml emulator-observation/onboarding.xml >/dev/null 2>&1 || true
python3 - <<'PY'
import re,xml.etree.ElementTree as E,subprocess
try:
 root=E.parse('emulator-observation/onboarding.xml').getroot()
 for e in root.iter():
  if e.attrib.get('text','').strip()=='Use without an account':
   bounds=list(map(int,re.findall(r'\d+',e.attrib['bounds'])));x=(bounds[0]+bounds[2])//2;y=(bounds[1]+bounds[3])//2
   subprocess.run(['adb','shell','input','tap',str(x),str(y)],check=True);print('Selected normal Chrome first-run option: Use without an account');break
except Exception as exc: print('Onboarding inspection:',type(exc).__name__)
PY
sleep 35
adb shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1 || true
adb pull /sdcard/window.xml emulator-observation/window-1.xml >/dev/null 2>&1 || true
adb exec-out screencap -p > emulator-observation/screen-1.png || true
sleep 20
adb shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1 || true
adb pull /sdcard/window.xml emulator-observation/window-2.xml >/dev/null 2>&1 || true
adb exec-out screencap -p > emulator-observation/screen-2.png || true
adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' > emulator-observation/activity.txt || true
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as E
for f in sorted(Path('emulator-observation').glob('window-*.xml')):
 try:
  root=E.parse(f).getroot(); text=[e.attrib.get('text','') or e.attrib.get('content-desc','') for e in root.iter()];print(f.name, ' | '.join(x for x in text if x)[:2500])
 except Exception as e: print(f.name, type(e).__name__)
PY
