#!/usr/bin/env python3
"""End-to-end test of App Row on an Android TV emulator set to English. It reinstalls the app, so it refuses real devices.

test/emulator.sh && test/run.py            all checks, about 17 minutes
test/run.py style backup                   only these checks, on the app as it is
"""
import fcntl, os, re, subprocess, sys, tempfile, time
from xml.etree import ElementTree

SERIAL = "emulator-5600"
APP = "io.github.ronyeh2.approw"
APK = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/build/outputs/apk/release/app-release.apk")
STORE, YOUTUBE = "com.android.vending", "com.google.android.youtube.tv"
UP, DOWN, LEFT, RIGHT, OK, BACK, HOME = 19, 20, 21, 22, 23, 4, 3
failed = []

# Two runs at once press keys in each other's screens.
lock = open(os.path.join(tempfile.gettempdir(), "tv-app-row-test.lock"), "w")
try:
    fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
except BlockingIOError:
    sys.exit("another test is running on the emulator")


def adb(*args): return subprocess.run(["adb", "-s", SERIAL, *args], capture_output=True, text=True).stdout
def sh(command): return adb("shell", command)
def press(*keys): sh("input keyevent " + " ".join(map(str, keys))); time.sleep(0.5)
def tile(pkg): sh(f"am start -n {APP}/.OpenActivity -d approw:{pkg}"); time.sleep(2)
def service(): return "AutoService" in sh(f"dumpsys activity services {APP}")
def pid(pkg): return sh(f"pidof {pkg}").strip()


def check(name, ok, seen=""):
    print(("PASS  " if ok else "FAIL  ") + name + ("" if ok else f"   saw: {seen}"), flush=True)
    if not ok: failed.append(name)


# ---- What is on the screen

def front():
    m = re.search(r"topResumedActivity=.*? ([\w.]+)/", sh("dumpsys activity activities"))
    return m.group(1) if m else ""


def screens(pkg): return set(re.findall(r"ActivityRecord\{(\w+) u0 " + re.escape(pkg) + "/", sh("dumpsys activity activities")))


def nodes():
    """Everything on the screen that has a text: (text, x, y, focused, focusable)."""
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml; rm -f /data/local/tmp/u.xml")
    try:
        tree = ElementTree.fromstring(xml)
    except ElementTree.ParseError:  # the screen was moving
        return
    for node in tree.iter("node"):
        x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.get("bounds")))
        text = (node.get("content-desc") or node.get("text")).replace("\u200f", "")
        if text: yield text, (x1 + x2) // 2, (y1 + y2) // 2, node.get("focused") == "true", node.get("focusable") == "true"


def texts(): return [n[0] for n in nodes()]
def focused(): return next((n[0] for n in nodes() if n[3]), "")


def tap(text):
    for t, x, y, *_ in nodes():
        if t == text: sh(f"input tap {x} {y}"); time.sleep(1); return True
    return False


# ---- App Row, driven with the remote's keys

def app():
    """Opens App Row anew, without any panel."""
    sh(f"am start -W -f 0x10008000 -n {APP}/.MainActivity"); time.sleep(2.5)
    if not focused(): press(UP)


def go(text, *directions):
    """Moves the focus to the first thing whose text starts with the given one."""
    for _ in range(3):
        seen = [n for n in nodes() if n[4]]
        now = next((n for n in seen if n[3]), None)
        if now and now[0].startswith(text): return True
        goal = next((n for n in seen if n[0].startswith(text)), None)
        if not now or not goal: break
        # On one line or in one list, the number of things in between is the number of presses.
        if abs(now[2] - goal[2]) < 20:
            line = sorted(n[1] for n in seen if abs(n[2] - now[2]) < 20)
            steps, keys = line.index(goal[1]) - line.index(now[1]), (RIGHT, LEFT)
        elif abs(now[1] - goal[1]) < 20:
            line = sorted(n[2] for n in seen if abs(n[1] - now[1]) < 20)
            steps, keys = line.index(goal[2]) - line.index(now[2]), (DOWN, UP)
        else: break
        press(*[keys[steps < 0]] * abs(steps))
    for direction in directions or (DOWN, UP):
        for _ in range(16):
            now = focused()
            if now.startswith(text): return True
            press(direction)
    return False


def select(text, *directions):
    found = go(text, *directions)
    if not found: check(f"finds “{text}”", False, texts())
    press(OK); time.sleep(0.7)
    return found


def row(title):
    """Opens the settings of a row."""
    app(); press(*[UP] * 12); select(title, DOWN)


def option(name, value): select(name); select("○  " + value); time.sleep(1)


def app_tile(title, name):
    """Opens the menu of an app in a row."""
    app(); press(*[UP] * 12); go(title, DOWN); press(DOWN); select(name, RIGHT)


def write(text): sh(f"input text '{text}'"); time.sleep(0.5); tap("OK"); time.sleep(1.5)


def allow_row():
    """Says yes when the home screen asks whether it may show a new row."""
    for _ in range(20):
        if front() == "com.google.android.tvrecommendations": return tap("Add")
        time.sleep(0.5)
    return False


# ---- The home screen

TITLE = "(App Row|שורת אפליקציות): (.*)"
spacing = {}


def home_top():
    """Goes to the top of the home screen. Home alone can leave it scrolled down."""
    press(HOME); time.sleep(2)
    press(BACK); time.sleep(1)


def home_rows(*wanted):
    """Goes down the home screen until the wanted rows are found. Returns {row title: tile names}, first tile first."""
    home_top()
    rows = {}
    for _ in range(22):
        seen = list(nodes())
        for title, _x, top, *_ in seen:
            m = re.match(TITLE, title)
            if not m: continue
            tiles = sorted(((x, t) for t, x, y, *_ in seen if 60 < y - top < 200 and not re.match(TITLE + "|Actions Menu|תפריט פעולות", t)),
                           reverse=m.group(1) != "App Row")
            if tiles: rows[m.group(2)] = [t for _, t in tiles]
            if len(tiles) > 1: spacing[m.group(2)] = abs(tiles[-1][0] - tiles[-2][0])
        if all(w in rows for w in wanted): break
        press(DOWN)
    return rows


def remove_first_on_home(title):
    """Removes the first tile of a row with the home screen's own menu, which only listens to keys. The row in use is at the top."""
    home_top()
    for _ in range(14):
        if any(re.match(TITLE, t) and re.match(TITLE, t).group(2) == title and y < 175 for t, _x, y, *_ in nodes()): break
        press(DOWN)
    sh("input keyevent --longpress 23"); time.sleep(1.5)
    # Remove is the last choice. After a tap on the screen, the first press only shows where the focus is.
    press(DOWN); press(DOWN); press(OK); time.sleep(2)


def use(pkg):
    """Opens an app the normal way and stays in it for a moment."""
    sh(f"monkey -p {pkg} -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1")
    for _ in range(30):
        if front() == pkg: break
        time.sleep(0.5)
    time.sleep(5)


def wait_boot():
    time.sleep(8)
    for _ in range(60):
        if sh("getprop sys.boot_completed").strip() == "1": break
        time.sleep(1)
    time.sleep(10)


# ---- Checks. Each one can run alone after a complete run.

def setup():
    adb("uninstall", APP)
    # The home screen can crash when rows disappear while it is scrolled down to them. It starts again by itself.
    sh("am force-stop com.google.android.tvlauncher")
    check("installs", "Success" in adb("install", APK))
    # Kept on disk at once, so that it survives the reboot check.
    sh(f"appops set {APP} GET_USAGE_STATS allow; cmd appops write-settings; logcat -c")
    app(); press(*[UP] * 4); go("My apps", DOWN); press(DOWN)
    select("Add apps", RIGHT); time.sleep(3)
    for name in ("Google Play Store", "YouTube"): check(f"picks {name}", tap(name), texts())
    press(BACK); time.sleep(3)
    use(YOUTUBE); use(STORE)  # a new emulator has no history, and an empty row is not shown
    app(); press(*[UP] * 4); select("Add a row", LEFT); select("○  Recent apps")
    check("asks to show the recent row", allow_row(), texts())


def rows():
    seen = home_rows("My apps")
    check("my row is on the home screen", seen.get("My apps") == ["Google Play Store", "YouTube"], seen)
    app_tile("My apps", "YouTube"); select("Move"); press(LEFT); press(OK); time.sleep(2)
    seen = home_rows("My apps")
    check("moves an app with the arrow keys", seen.get("My apps") == ["YouTube", "Google Play Store"], seen)
    row("My apps"); option("Order", "A to Z")
    seen = home_rows("My apps")
    check("sorts A to Z", seen.get("My apps") == ["Google Play Store", "YouTube"], seen)
    row("My apps"); option("Order", "My order")


def more():
    app(); press(*[UP] * 12); select("Add a row", LEFT); select("○  A row of my own"); write("Games"); time.sleep(3)
    tap("Settings"); tap("YouTube"); press(BACK)
    check("asks to show the second row", allow_row(), texts())
    seen = home_rows("My apps", "Games")
    check("two rows of my own", seen.get("Games") == ["Settings", "YouTube"] and seen.get("My apps") == ["Google Play Store", "YouTube"], seen)
    use(YOUTUBE); time.sleep(10)  # apps count as used after 10 seconds
    app(); press(*[UP] * 12); select("Add a row", LEFT); select("○  Most used apps")
    check("asks to show the most used row", allow_row(), texts())
    seen = home_rows("Most used apps")
    check("most used apps", "Settings" not in seen.get("Most used apps", ["Settings"]), seen)
    row("Most used apps"); select("Delete row"); tap("Delete"); time.sleep(2)
    check("deletes a row", "Most used apps" not in texts(), texts())


def removed():
    remove_first_on_home("My apps")
    seen = home_rows("My apps")
    check("a tile removed on the home screen leaves my row", seen.get("My apps") == ["YouTube"], seen)
    app(); go("My apps", UP); press(DOWN); select("Add apps", RIGHT); time.sleep(3); tap("Google Play Store"); press(BACK); time.sleep(2)
    app_tile("My apps", "Google Play Store"); select("Move"); press(LEFT); press(OK); time.sleep(2)
    use(STORE); use(YOUTUBE); remove_first_on_home("Recent apps")
    seen = home_rows("Recent apps")
    check("and the recent row", "YouTube" not in seen.get("Recent apps", ["YouTube"]), seen)
    use(YOUTUBE); seen = home_rows("Recent apps")
    check("until it is opened again", seen.get("Recent apps", [""])[0] == "YouTube", seen)


def style():
    home_rows("My apps"); wide = spacing.get("My apps", 0)
    row("My apps"); option("Tile shape", "Square"); option("Tile picture", "Icon and name"); option("Tile color", "Blue")
    time.sleep(2); home_rows("My apps"); square = spacing.get("My apps", 0)
    check("square tiles on the home screen", 0 < square < wide * 0.7, (wide, square))
    row("My apps"); option("Tile shape", "Wide"); option("Tile picture", "The app's banner"); option("Tile color", "From the icon")
    time.sleep(2); home_rows("My apps")
    check("wide tiles again", spacing.get("My apps") == wide, (wide, spacing))


def names():
    app_tile("My apps", "YouTube"); select("Name on the tile"); write("Videos")
    seen = home_rows("My apps")
    check("an app's own name on the tile", "Videos" in seen.get("My apps", []), seen)
    app_tile("My apps", "Videos"); select("Use the app's own name"); time.sleep(2)
    seen = home_rows("My apps")
    check("the original name again", "YouTube" in seen.get("My apps", []), seen)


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
    seen = home_rows("Recent apps")
    check("recent apps, newest first", seen.get("Recent apps", [])[:2] == ["Google Play Store", "YouTube"], seen)
    app_tile("Recent apps", "YouTube"); select("Hide from automatic rows"); time.sleep(2)
    seen = home_rows("Recent apps")
    check("a hidden app is not in the recent row", "YouTube" not in seen.get("Recent apps", ["YouTube"]), seen)
    app(); press(*[UP] * 12); select("Settings", RIGHT); select("Hidden from automatic rows"); time.sleep(3); tap("YouTube"); press(BACK); time.sleep(2)
    seen = home_rows("Recent apps")
    check("and is back when it is shown again", "YouTube" in seen.get("Recent apps", []), seen)


def clock():
    def check_at(name, days, pkg, label):
        sh(f"cmd alarm set-time {int((time.time() + days * 86400) * 1000)}"); time.sleep(6)
        use(pkg); seen = home_rows("Recent apps")
        check(f"the recent row with a clock that is {name}", seen.get("Recent apps", [""])[0] == label, seen)
    use(YOUTUBE); sh("settings put global auto_time 0")
    check_at("a day behind, as after a power cut", -1, STORE, "Google Play Store")
    check_at("right again", 0, YOUTUBE, "YouTube")
    check_at("a day ahead", 1, STORE, "Google Play Store")
    check_at("right again after that", 0, YOUTUBE, "YouTube")
    sh("settings put global auto_time 1")


def backup():
    # As if an earlier installation had left its backup: Android does not let the app replace that file.
    sh("echo {} > /sdcard/Download/app-row-backup.json; content call --uri content://media --method scan_volume --arg external_primary")
    before = home_rows("My apps", "Games", "Recent apps")
    app(); press(*[UP] * 12); select("Settings", RIGHT); select("Back up"); time.sleep(2); press(BACK)
    row("Games"); select("Delete row"); tap("Delete"); time.sleep(2)
    row("My apps"); option("Tile shape", "Tall")
    app(); press(*[UP] * 12); select("Settings", RIGHT); select("Restore a backup"); tap("Restore a backup"); time.sleep(3)
    allow_row()
    after = home_rows("My apps", "Games", "Recent apps")
    check("restores rows and settings", after == before, (before, after))
    row("My apps"); check("restores the tile shape", any(t == "Tile shape: Wide" for t in texts()), texts()); press(BACK)


def reboot():
    sh("svc power reboot"); wait_boot()
    check("starts by itself after a reboot", service())
    use(YOUTUBE)
    seen = home_rows("Recent apps")
    check("the recent row is current after a reboot", seen.get("Recent apps", [""])[0] == "YouTube", seen)


def choose_tv_language(name, region=None):
    sh("am force-stop com.android.tv.settings; am start -a android.settings.LOCALE_SETTINGS"); time.sleep(2)
    for _ in range(60):
        if tap(name): break
        press(*[DOWN] * 8)
    if region:
        time.sleep(1)
        tap(next((t for t in texts() if re.search(region, t)), ""))
    time.sleep(6)


HEBREW = ("האפליקציות שלי", "אפליקציות אחרונות")


def language():
    choose_tv_language("עברית")
    seen = home_rows(*HEBREW)
    for _ in range(8):  # on a new emulator, Play Store first has to download its Hebrew texts
        right = all(r in seen for r in HEBREW) and "חנות Google Play" in seen[HEBREW[0]] and "חנות Google Play" in seen[HEBREW[1]]
        if right: break
        time.sleep(10)
        seen = home_rows(*HEBREW)
    check("rows follow the TV to Hebrew", right, seen)
    choose_tv_language("English", "United States|ארצות הברית")
    seen = home_rows("My apps", "Recent apps")
    check("and back to English", "Google Play Store" in seen.get("My apps", []), seen)
    app(); press(*[UP] * 12); select("Settings", RIGHT); option("Language", "עברית"); time.sleep(4)
    seen = texts()
    check("App Row in Hebrew on an English TV", "הוספת שורה" in seen and "חנות Google Play" in seen, seen)
    seen = home_rows(*HEBREW)
    check("and its rows", all(r in seen for r in HEBREW), seen)
    app(); press(*[UP] * 12); select("הגדרות", LEFT); option("שפה", "כמו בטלוויזיה"); time.sleep(4)
    check("the TV's language again", "Add a row" in texts(), texts())


CHECKS = [rows, more, removed, style, names, launch, recent, clock, backup, reboot, language]
if __name__ == "__main__":
    if "emulator" not in sh("getprop ro.product.name; getprop ro.hardware").replace("ranchu", "emulator"):
        sys.exit(f"{SERIAL} is not a running emulator. Start one with test/emulator.sh")
    wanted = sys.argv[1:]
    if not wanted: setup()
    for c in CHECKS:
        if not wanted or c.__name__ in wanted: c()
    crash = sh(f"logcat -d -s AndroidRuntime:E | grep -A12 'Process: {APP}'; logcat -d -s AppRow:E | grep -v 'beginning of'")
    check("no crashes or errors", not crash.strip(), crash[:1500])
    print(f"{len(failed)} failed" if failed else "all passed")
    sys.exit(bool(failed))
