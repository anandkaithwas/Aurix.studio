#!/usr/bin/env python3
"""The phone's videos on a device, through adb: made-up files of many formats are listed by folder, each is opened and must
play on or say why not; one is come back to where it was left, and one floats. Needs ffmpeg here and the debug app there.
Prints its pictures as `PIC name base64` lines."""
import base64
import io
import os
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

from PIL import Image

PKG = sys.argv[1] if len(sys.argv) > 1 else "com.aurix.studio"
bad = []


def adb(*a, t=60, raw=False):
    try:
        out = subprocess.run(["adb", *a], capture_output=True, timeout=t).stdout
    except subprocess.TimeoutExpired:
        out = b""
    return out if raw else out.decode(errors="replace")


def said(ok, what):
    print(("ok: " if ok else "FAILED: ") + what, flush=True)
    if not ok:
        bad.append(what)
    return ok


def shot(name):
    try:
        im = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", raw=True))).convert("RGB")
    except Exception as e:
        return print("no picture of", name, e)
    im.thumbnail((900, 1000))
    b = io.BytesIO()
    im.save(b, "JPEG", quality=70)
    t = base64.b64encode(b.getvalue()).decode()
    for i in range(0, len(t), 4000):
        print(f"PIC device-{name} {t[i:i + 4000]}")
    sys.stdout.flush()


def nodes():
    for _ in range(4):
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        x = adb("exec-out", "cat", "/sdcard/ui.xml")
        if x.startswith("<?xml"):
            return list(ET.fromstring(x).iter("node"))
        time.sleep(1)
    return []


def words():
    return " | ".join(n.get("text") for n in nodes() if n.get("text"))[:500]


def tap(label, wait=25):
    end = time.time() + wait
    while time.time() < end:
        for n in nodes():
            if label in (n.get("text"), n.get("content-desc")):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
                return True
        time.sleep(1)
    return False


def place():
    """What the video's own session says: playing or not, and how far (ms)."""
    s = adb("shell", "dumpsys", "media_session")
    m = re.search(r"aurix-video.*?state=PlaybackState \{state=(\w+)(?:\((\d)\))?, position=(\d+)", s, re.S)
    return ((m.group(2) or m.group(1)) in ("3", "PLAYING"), int(m.group(3))) if m else (False, -1)


if not adb("get-state", t=20).startswith("device"):
    print("FAILED: no device to check on")
    sys.exit(1)

FILES = {
    # name: how it's made, and whether every Android plays it
    "H264 film.mp4": (["-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-c:a", "aac"], True),
    "Two voices.mkv": (["-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-c:a", "aac", "-c:s", "srt"], True),
    "VP9 clip.webm": (["-c:v", "libvpx-vp9", "-deadline", "realtime", "-cpu-used", "8", "-c:a", "libopus"], True),
    "HEVC film.mkv": (["-c:v", "libx265", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-c:a", "aac"], True),
    "Old Xvid.avi": (["-c:v", "mpeg4", "-vtag", "XVID", "-c:a", "libmp3lame"], True),
    "MPEG2 disc.mpg": (["-c:v", "mpeg2video", "-c:a", "mp2"], True),
    "Flash.flv": (["-c:v", "flv", "-q:v", "3", "-c:a", "libmp3lame", "-ar", "44100"], True),
    "HD in AVI.avi": (["-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-c:a", "ac3"], True),
    "Windows.wmv": (["-c:v", "wmv2", "-c:a", "wmav2"], True),
}

with tempfile.TemporaryDirectory() as d:
    srt = os.path.join(d, "H264 film.srt")
    with open(srt, "w") as f:
        f.write("".join(f"{i + 1}\n00:{i * 2 // 60:02d}:{i * 2 % 60:02d},000 --> 00:{(i * 2 + 2) // 60:02d}:{(i * 2 + 2) % 60:02d},000\nनमस्ते, line {i + 1}\n\n" for i in range(60)))
    adb("shell", "mkdir", "-p", "/sdcard/Movies/Formats", "/sdcard/DCIM/Camera")
    for name, (how, _) in FILES.items():
        out = os.path.join(d, name)
        two = name == "Two voices.mkv"
        src = ["-f", "lavfi", "-i", "testsrc2=size=1280x720:rate=25:duration=120", "-f", "lavfi", "-i", "sine=frequency=330:duration=120"]
        if two:
            src += ["-f", "lavfi", "-i", "sine=frequency=550:duration=120", "-i", srt, "-map", "0:v", "-map", "1:a", "-map", "2:a", "-map", "3:s",
                    "-metadata:s:a:0", "language=hin", "-metadata:s:a:1", "language=eng", "-metadata:s:s:0", "language=hin"]
        r = subprocess.run(["ffmpeg", "-v", "error", "-y", *src, *how, out], capture_output=True, text=True)
        if r.returncode:
            print("couldn't make", name, r.stderr[-400:])
        else:
            adb("push", out, f"/sdcard/Movies/Formats/{name}", t=120)
    # Real's files aren't videos to Android: opened by hand, here from the app's own folder.
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "testsrc2=size=640x352:rate=25:duration=60", "-f", "lavfi", "-i", "sine=frequency=330:duration=60", "-c:v", "rv20", "-b:v", "1500k", "-c:a", "ac3", os.path.join(d, "Real.rm")])
    adb("push", os.path.join(d, "Real.rm"), "/data/local/tmp/Real.rm")
    adb("push", srt, "/sdcard/Movies/Formats/H264 film.srt")
    up = os.path.join(d, "VID_1.mp4")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "testsrc2=size=720x1280:rate=25:duration=40", "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", up])
    adb("push", up, "/sdcard/DCIM/Camera/VID_1.mp4")
adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary")
for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    adb("shell", "settings", "put", "global", s, "0")
adb("shell", "settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
adb("shell", "pm", "clear", PKG)
adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
adb("logcat", "-b", "all", "-c")
adb("shell", "am", "start", "-W", "-n", f"{PKG}/com.aurix.studio.MainActivity", t=120)
if not tap("Continue without an account", 90):
    said(False, "the app's first screen: " + words())
    if not adb("get-state", t=20).startswith("device"):
        print("the emulator is gone")
        sys.exit(1)
time.sleep(10)
shot("quick-start")
for _ in range(4):
    tap("Switch to video", 30)
    time.sleep(4)
    if "On this phone" in words():
        break
    # Quick Start lies over Home on a first start, and isn't in what's read from the screen: its Skip key.
    w, h = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])
    adb("shell", "input", "tap", str(int(w * 0.905)), str(int(h * 0.087)))
    time.sleep(3)
said("On this phone" in words(), "the key to the video side")
shot("allow")
said("See the videos on this phone" in words(), "it asks before it looks")
adb("shell", "pm", "grant", PKG, "android.permission.READ_MEDIA_VIDEO")
# Granted from outside: seen as the app comes back to the front.
adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(2)
adb("shell", "am", "start", "-n", f"{PKG}/com.aurix.studio.MainActivity")
time.sleep(6)
if "Music or video?" in words():
    tap("Video")
    time.sleep(4)
shot("folders")
said(tap("Formats"), "the folder of the made-up films")
time.sleep(3)
tap("Name")
time.sleep(2)
shot("folder")
for name, (_, must) in FILES.items():
    title = name.rsplit(".", 1)[0]
    for _ in range(3):
        if tap(title, 8):
            break
        adb("shell", "input", "swipe", "500", "1700", "500", "1000", "300")
    time.sleep(9)
    playing, at = place()
    time.sleep(3)
    still, later = place()
    shot(title.replace(" ", "-").lower())
    seen = words()
    told = next((m for m in ("can't decode", "can't be read") if m in seen), None)
    goes = playing and (later > at or still)
    if must:
        said(goes and not told, f"{name} plays (from {at} to {later} ms; {seen})")
    else:
        said(goes or told is not None, f"{name}: " + ("plays" if goes and not told else f"says: {seen}"))
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(3)
# From one to the next inside the player: from the engine's decoders to the phone's and back, on one screen.
def key(dx_dp):
    w, h = sorted(map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1]), reverse=True)
    dot = int(re.findall(r"\d+", adb("shell", "wm", "density"))[-1]) / 160
    adb("shell", "input", "tap", str(w // 2), str(h // 5))  # the controls
    time.sleep(1.5)
    adb("shell", "input", "tap", str(int(w / 2 + dx_dp * dot)), str(h // 2))


for _ in range(3):
    if tap("MPEG2 disc", 8):
        break
    adb("shell", "input", "swipe", "500", "1700", "500", "1000", "300")
time.sleep(9)
def switched(name, way):
    """On to [name] by its key: how long until it plays, and what the system said where it doesn't."""
    key(way)
    return started(f"{'on' if way > 0 else 'back'} to {name} without leaving the player", name)


def started(what, name, most=30):
    begun = time.time()
    first = None
    busy = ""
    while time.time() - begun < most + 10:
        time.sleep(1)
        if not busy and time.time() - begun > 5:
            pid = adb("shell", "pidof", PKG).strip()
            busy = "; ".join(" ".join(l.split()[8:9] + l.split()[11:12]) for l in adb("shell", "top", "-H", "-b", "-n", "1", "-m", "8", "-p", pid).splitlines()[-8:] if len(l.split()) > 11)
        playing, at = place()
        if playing and first is not None and at != first:
            break
        first = at if playing else None
    took = time.time() - begun
    shot(f"start-{name.replace(' ', '-').lower()}")
    said(playing and took < most, f"{what}: after {took:.0f} s ({at} ms); busy at 5 s: {busy}")
    time.sleep(5)
    return took


for name in ("Old Xvid", "Two voices", "VP9 clip", "Windows"):
    switched(name, 86)
for name in ("VP9 clip", "Two voices", "Old Xvid"):
    switched(name, -86)
# The same film from the same kind of place, switched to and opened afresh: an emulator goes slowly from the key frame before
# to where it was left, and switching must not make it slower.
by_key = switched("Two voices", 86)
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(4)
tap("Two voices", 15)
afresh = started("the same film opened afresh", "Two voices")
said(by_key < afresh + 15, f"switching takes no longer than opening: {by_key:.0f} s and {afresh:.0f} s")
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(3)
for _ in range(2):
    adb("shell", "input", "swipe", "500", "1000", "500", "1900", "300")
# Left in the middle, come back to there.
tap("H264 film")
time.sleep(25)
_, left = place()
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(3)
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(3)
shot("continue")
said("Continue watching" in words(), "the film left last is on its deck")
tap("H264 film")
time.sleep(5)
_, at = place()
said(at >= max(left - 12_000, 10_000), f"it goes on where it was left: {left} then {at} ms")
# Once the film has turned the screen on its side.
time.sleep(10)
adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(6)
pinned = "mode=pinned" in adb("shell", "dumpsys", "activity", "activities") or "windowingMode=pinned" in adb("shell", "dumpsys", "activity", "activities")
shot("floating")
said(pinned, "it floats over the launcher")
adb("root")
time.sleep(5)
adb("wait-for-device")
adb("shell", f"run-as {PKG} cp /data/local/tmp/Real.rm /data/data/{PKG}/files/Real.rm")
adb("shell", "am", "start", "-n", f"{PKG}/com.aurix.studio.ui.video.VideoPlayerActivity", "-d", f"file:///data/data/{PKG}/files/Real.rm")
time.sleep(12)
playing, at = place()
shot("real")
said(playing and at > 1_000, f"RealMedia, opened by hand ({at} ms)")
# YouTube's side: its page and search must answer. Its films are often refused to GitHub's machines (taken for bots), so
# whether one plays is only told; that the player says why where it's refused is checked.
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(2)
adb("shell", "am", "start", "-n", f"{PKG}/com.aurix.studio.MainActivity")
time.sleep(6)
if "Music or video?" in words():
    tap("Video")
    time.sleep(4)
tap("YouTube")
seen = ""
for _ in range(12):
    time.sleep(4)
    seen = words()
    if " views" in seen or "didn't answer" in seen:
        break
shot("youtube")
said(" views" in seen, "YouTube's front: " + seen)
tap("News")
time.sleep(15)
shot("youtube-news")
print("news:", words())
if said(tap("Search all of YouTube"), "the search field"):
    adb("shell", "input", "text", "big%sbuck%sbunny")
    time.sleep(5)
    shot("youtube-suggestions")
    print("suggestions:", words())
    adb("shell", "input", "keyevent", "KEYCODE_ENTER")
    time.sleep(15)
    shot("youtube-found")
    seen = words()
    said("unny" in seen and " views" in seen, "search: " + seen)
    first = next((n for n in nodes() if "Bunny" in n.get("text", "") and "EditText" not in n.get("class", "")), None)
    if first is not None:
        tap(first.get("text"))
        time.sleep(25)
        playing, at = place()
        shot("youtube-player")
        seen = words()
        print(f"YouTube's film {'plays' if playing and at > 0 else 'does not play here'} ({at} ms): {seen}")
        said(playing and at > 0 or "Try again" in seen, "a film of YouTube's plays, or the player says why not")
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(3)
crash = adb("logcat", "-d", "-b", "crash", "-v", "brief")
said(PKG not in crash, "no crash" + (crash[-3000:] if PKG in crash else ""))
print("\n".join(l for l in adb("logcat", "-d", "-s", "AurixVideos").splitlines()[-30:]))
sys.exit(1 if bad else 0)
