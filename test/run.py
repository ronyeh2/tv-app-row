#!/usr/bin/env python3
"""End-to-end test of App Row on an Android TV emulator set to English. It reinstalls the app, so it refuses real devices.

test/emulator.sh && test/run.py            all checks, about 4 minutes
test/run.py rows recent                    only these checks, without reinstalling
"""
import os, re, subprocess, sys, time
from xml.etree import ElementTree

SERIAL = "emulator-5600"
APP = "io.github.ronyeh2.approw"
APK = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/build/outputs/apk/release/app-release.apk")
STORE, YOUTUBE = "com.android.vending", "com.google.android.youtube.tv"
DOWN, LEFT, OK, BACK, HOME = 20, 21, 23, 4, 3
failed = []


def adb(*args): return subprocess.run(["adb", "-s", SERIAL, *args], capture_output=True, text=True).stdout
def sh(command): return adb("shell", command)
def press(*keys): sh("input keyevent " + " ".join(map(str, keys))); time.sleep(0.5)
def app(): sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(2)
def tile(pkg): sh(f"am start -n {APP}/.OpenActivity -d approw:{pkg}"); time.sleep(2)
def service(): return "RecentService" in sh(f"dumpsys activity services {APP}")
def pid(pkg): return sh(f"pidof {pkg}").strip()


def front():
    m = re.search(r"topResumedActivity=.*? ([\w.]+)/", sh("dumpsys activity activities"))
    return m.group(1) if m else ""


def use(pkg):
    """Opens an app the normal way and stays in it for a moment."""
    sh(f"monkey -p {pkg} -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1")
    for _ in range(30):
        if front() == pkg: break
        time.sleep(0.5)
    time.sleep(5)


def screens(pkg): return set(re.findall(r"ActivityRecord\{(\w+) u0 " + re.escape(pkg) + "/", sh("dumpsys activity activities")))


def nodes():
    """Everything on the screen that has a text: (text, x, y)."""
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml; rm -f /data/local/tmp/u.xml")
    try:
        tree = ElementTree.fromstring(xml)
    except ElementTree.ParseError:  # the screen was moving
        return
    for node in tree.iter("node"):
        x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.get("bounds")))
        text = (node.get("content-desc") or node.get("text")).replace("\u200f", "")
        if text: yield text, (x1 + x2) // 2, (y1 + y2) // 2


def texts(): return [n[0] for n in nodes()]


def tap(text):
    for t, x, y in nodes():
        if t == text: sh(f"input tap {x} {y}"); time.sleep(1); return True
    return False


def home_rows():
    """Scrolls the home screen until both rows are visible and returns {row title: tile names}, first tile first."""
    press(HOME); time.sleep(2.5)
    rows = {}
    for _ in range(14):
        seen = list(nodes())
        rows = {}
        for title, _x, top in seen:
            m = re.match("(App Row|שורת אפליקציות): (.*)", title)
            if not m: continue
            tiles = [(x, t) for t, x, y in seen if 60 < y - top < 200 and not re.match("App Row: |שורת אפליקציות: |Actions Menu|תפריט פעולות", t)]
            rows[m.group(2)] = [t for x, t in sorted(tiles, reverse=m.group(1) != "App Row")]
        if len(rows) == 2 and all(rows.values()): break
        press(DOWN)
    return rows


def wait_boot():
    time.sleep(8)
    for _ in range(60):
        if sh("getprop sys.boot_completed").strip() == "1": break
        time.sleep(1)
    time.sleep(10)


def check(name, ok, seen=""):
    print(("PASS  " if ok else "FAIL  ") + name + ("" if ok else f"   saw: {seen}"), flush=True)
    if not ok: failed.append(name)


def setup():
    adb("uninstall", APP)
    check("installs", "Success" in adb("install", APK))
    # Kept on disk at once, so that it survives the reboot check.
    sh(f"appops set {APP} GET_USAGE_STATS allow; cmd appops write-settings; logcat -c")
    app()
    check("adds apps", tap("Google Play Store") and tap("YouTube"), texts())
    tap("Add a recent apps row")
    for _ in range(20):
        if front() == "com.google.android.tvrecommendations": break
        time.sleep(0.5)
    check("asks to show the recent row", tap("Add"), texts())


def rows():
    seen = home_rows()
    check("my row is on the home screen", seen.get("My apps", [])[:2] == ["Google Play Store", "YouTube"], seen)
    for first, second in (("YouTube", "Google Play Store"), ("Google Play Store", "YouTube")):
        app()
        tap(first); tap("Move to the start"); time.sleep(1)
        seen = home_rows()
        check(f"{first} moved to the start", seen.get("My apps", [])[:2] == [first, second], seen)


def launch():
    press(HOME); tile(YOUTUBE)
    check("a tile opens its app", front() == YOUTUBE, front())
    before, process = screens(YOUTUBE), pid(YOUTUBE)
    sh(f"am force-stop {APP}"); time.sleep(1)
    check("the app keeps running without App Row", pid(YOUTUBE) == process and front() == YOUTUBE, front())
    press(HOME); tile(YOUTUBE)
    check("a second press resumes it", screens(YOUTUBE) == before, (before, screens(YOUTUBE)))
    press(HOME); sh(f"pm disable-user --user 0 {YOUTUBE}"); tile(YOUTUBE)
    check("an unavailable app does not crash App Row", "launcher" in front(), front())
    sh(f"pm enable {YOUTUBE}"); app()
    # The home screen misses the first change of an app that was force-stopped, so let it start again.
    sh("am force-stop com.google.android.tvlauncher"); time.sleep(3)


def recent():
    use(STORE); use(YOUTUBE); use(STORE)
    check("Play Store is in front", front() == STORE, front())
    seen = home_rows()
    check("recent apps, newest first", seen.get("Recent apps", [])[:2] == ["Google Play Store", "YouTube"], seen)


def reboot():
    sh("svc power reboot"); wait_boot()
    check("starts by itself after a reboot", service())
    use(YOUTUBE)
    seen = home_rows()
    check("the recent row is current after a reboot", seen.get("Recent apps", [""])[0] == "YouTube", seen)


def choose_language(name, region=None):
    sh("am force-stop com.android.tv.settings; am start -a android.settings.LOCALE_SETTINGS"); time.sleep(2)
    for _ in range(60):
        if tap(name): break
        press(*[DOWN] * 8)
    if region:
        time.sleep(1)
        tap(next((t for t in texts() if re.search(region, t)), ""))
    time.sleep(6)


def language():
    choose_language("עברית")
    seen = home_rows()
    check("Hebrew rows", list(seen)[:2] == ["האפליקציות שלי", "אפליקציות אחרונות"], seen)
    check("Hebrew tile names", "חנות Google Play" in seen.get("האפליקציות שלי", []), seen)
    choose_language("English", "United States|ארצות הברית")
    seen = home_rows()
    check("English again", list(seen)[:2] == ["My apps", "Recent apps"] and "Google Play Store" in seen["My apps"], seen)


CHECKS = [rows, launch, recent, reboot, language]
if "emulator" not in sh("getprop ro.product.name; getprop ro.hardware").replace("ranchu", "emulator"):
    sys.exit(f"{SERIAL} is not a running emulator. Start one with test/emulator.sh")
wanted = sys.argv[1:]
if not wanted: setup()
for c in CHECKS:
    if not wanted or c.__name__ in wanted: c()
crash = sh(f"logcat -d -s AndroidRuntime:E | grep -A3 'Process: {APP}'")
check("no crashes", not crash, crash)
print(f"{len(failed)} failed" if failed else "all passed")
sys.exit(bool(failed))
