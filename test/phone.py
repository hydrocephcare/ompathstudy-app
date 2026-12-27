"""Uses the real app on an emulated phone: every step must show the text it should, and leaves a screenshot in screens/."""
import re, subprocess, sys, time, os
import xml.etree.ElementTree as ET
APP = "com.ompathstudy.app"
os.makedirs("screens", exist_ok=True)
failed = []; n = 0
def adb(*a, t=60, raw=False):
    try: r = subprocess.run(["adb", *a], capture_output=True, timeout=t); return r.stdout if raw else r.stdout.decode(errors="replace")
    except subprocess.TimeoutExpired: return b"" if raw else ""
def sh(c, t=60): return adb("shell", c, t=t)
def nodes():
    sh("rm -f /sdcard/w.xml; uiautomator dump /sdcard/w.xml", 40)
    x = adb("exec-out", "cat", "/sdcard/w.xml", raw=True)
    try: return [e.attrib for e in ET.fromstring(x).iter("node")]
    except ET.ParseError: return []
def find(text, all_nodes=None):
    r = re.compile(text, re.I)
    for a in all_nodes if all_nodes is not None else nodes():
        if r.search(a.get("text", "")) or r.search(a.get("content-desc", "")):
            b = list(map(int, re.findall(r"\d+", a["bounds"])))
            if len(b) == 4 and b[2] > b[0] and b[3] > b[1]: return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
def shot(name):
    global n; n += 1
    open(f"screens/{n:02d}-{name}.png", "wb").write(adb("exec-out", "screencap", "-p", raw=True))
def see(name, text, wait=45):
    end = time.time() + wait; ok = None
    while time.time() < end and not ok: ok = find(text); time.sleep(0 if ok else 1)
    time.sleep(1.5); shot(name); print("ok  " if ok else "FAIL", name, flush=True)
    if not ok:
        failed.append(name); print("     on screen:", [a.get("text") or a.get("content-desc") for a in nodes() if a.get("text") or a.get("content-desc")][:40], flush=True)
    return ok
def tap(text, wait=20):
    end = time.time() + wait
    while time.time() < end:
        p = find(text)
        if p: sh(f"input tap {p[0]} {p[1]}"); time.sleep(2); return True
        time.sleep(1)
    print("     could not find to tap:", text, flush=True); return False
def back(): sh("input keyevent 4"); time.sleep(2)

import json, urllib.request
ask = urllib.request.Request("https://www.ompathstudy.com/api/offline?year=1&kind=articles&page=0", headers={"User-Agent": "Mozilla/5.0 OmpathApp-test"})
NOTE = json.load(urllib.request.urlopen(ask, timeout=60))["rows"][5]["slug"]; print("note never opened before:", NOTE)
print(adb("install", "-r", "OmpathStudy.apk", t=180))
sh("logcat -c")
for _ in range(8):  # a freshly started emulator can be too busy to open anything, or show "Pixel Launcher isn't responding"
    if find("isn't responding"): tap("^Wait$", 3)
    sh(f"am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n {APP}/.MainActivity", 90); time.sleep(3)
    if APP in sh("dumpsys activity activities | grep -m1 -i ResumedActivity") and not find("isn't responding"): break
    time.sleep(10)
shot("start")
web = re.search(r"\((?:com\.google\.android\.webview|com\.android\.webview|com\.android\.chrome), (\d+)", sh("dumpsys webviewupdate"))
print("web component:", web and web.group(1))
if web and int(web.group(1)) < 90:  # an emulator that never updated: the app must say what to do, not show a blank page
    see("too-old-message", "Update needed", 60); print("FAILED:" if failed else "everything passed", failed); sys.exit(1 if failed else 0)
see("home", "Good (morning|afternoon|evening)", 90)
tap("^Notes$"); see("notes", "Study notes")
tap("^Practice$"); see("practice", "five questions")
tap("^MCQ banks"); see("mcqs", "MCQ")
back(); see("back-to-practice", "Cards due today")
tap("^Papers$"); see("papers", "Past papers and CATs")
tap("^Me$"); see("me", "Keep your progress")
back(); see("back-goes-home", "Good (morning|afternoon|evening)")
tap("^Me$"); tap("^Sign in$"); see("sign-in", "Continue with Google")
tap("Use email instead"); tap("^Email"); sh("input text test@example.com"); see("typing", "Email")
if find("^Practice$"): failed.append("tabs hide behind keyboard")
back(); tap("Continue with Google"); time.sleep(12); shot("google-page")
top = sh("dumpsys activity activities | grep -m1 -i ResumedActivity"); print("in front after Google:", top.strip())
if APP in top: failed.append("Google opens the browser")
sh(f"am start -a android.intent.action.VIEW -d 'ompathstudy://auth/callback?error=access_denied' {APP}"); see("sign-in-refused", "Continue with Google|not finish|try again|cancel", 25)
sh(f"am start -a android.intent.action.VIEW -d 'https://www.ompathstudy.com/news' {APP}"); see("link-from-whatsapp", "news")
sh(f"am start -a android.intent.action.VIEW -d 'https://www.ompathstudy.com/contribute' -n {APP}/.MainActivity"); see("upload", "paper")
sh(f"am start -n {APP}/.MainActivity --es path /me"); see("me-again", "Keep your progress")
sh("input swipe 500 1700 500 500 400"); time.sleep(1); sh("input swipe 500 1700 500 900 400"); see("settings", "Daily reminder")
tap("^Reminder time$", 6) or tap("^Off$"); time.sleep(1); shot("reminder-times"); tap("^(20:00|19:00|21:00|18:00)$"); time.sleep(2)
if find("^Allow$"): shot("reminder-permission"); tap("^Allow$")
see("reminder-on", "Every day|Daily reminder")
alarm = sh(f"dumpsys alarm | grep -c {APP}.RING"); print("     alarms set:", alarm.strip())
if alarm.strip() in ("", "0"): failed.append("reminder alarm")
tap("^Dark mode$"); time.sleep(2); see("dark", "Dark mode")
sh("input swipe 500 900 500 1500 400"); tap("Study without internet"); see("year-saved", "is on this phone", 90)
sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(3); see("sideways", "Practice")
sh("settings put system user_rotation 0"); time.sleep(2)
sh("svc wifi disable; svc data disable"); time.sleep(4)
sh(f"am force-stop {APP}"); sh(f"monkey -p {APP} -c android.intent.category.LAUNCHER 1"); see("opened-offline", "No internet|Good (morning|afternoon|evening)|offline", 40)
tap("^Practice$"); see("practice-offline", "Cards due today|No internet"); tap("^Papers$"); see("papers-offline", "Past papers|No internet"); tap("^Notes$"); see("notes-offline", "Study notes")
sh(f"am start -a android.intent.action.VIEW -d 'https://www.ompathstudy.com/blog/{NOTE}' {APP}"); see("note-offline", "On this page|min read"); tap("^Home$"); time.sleep(1)
sh("svc wifi enable; svc data enable"); time.sleep(6); see("online-again", "Good (morning|afternoon|evening)", 60)
crash = [l for l in sh("logcat -d -b crash").splitlines() if APP in l]
if crash: failed.append("crash"); print("\n".join(crash[:40])); print(sh("logcat -d -b crash")[:4000])
print(sh(f"dumpsys package {APP} | grep -E 'versionName|versionCode'"))
print("FAILED:" if failed else "everything passed", failed)
sys.exit(1 if failed else 0)
