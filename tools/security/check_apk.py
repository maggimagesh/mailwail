#!/usr/bin/env python3
"""Checks the finished APK, not the source: permissions, exported parts,
manifest flags and whether any code in it can open a network connection.

Usage: python3 tools/security/check_apk.py path/to/app.apk
Needs aapt2 and dexdump from the Android build tools (found via ANDROID_HOME).
"""
import glob
import os
import re
import subprocess
import sys

APK = sys.argv[1]

ALLOWED_PERMISSIONS = {
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.USE_FULL_SCREEN_INTENT",
    "android.permission.SCHEDULE_EXACT_ALARM",
    "android.permission.USE_EXACT_ALARM",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
    "android.permission.WAKE_LOCK",
    "android.permission.VIBRATE",
    "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
    "android.permission.RECEIVE_BOOT_COMPLETED",
    # Added by AndroidX: a signature permission that keeps MailWail's own receivers private.
    "app.mailwail.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
}
NETWORK_APIS = [
    r"Ljava/net/URL;\.open(Connection|Stream)",
    r"Ljava/net/(Socket|ServerSocket|DatagramSocket|MulticastSocket|HttpURLConnection|URLConnection);",
    r"Ljavax/net/",
    r"Landroid/webkit/WebView;",
    r"Landroid/net/http/",
    r"Lokhttp3/|Lretrofit2/|Lio/ktor/",
    r"Ldalvik/system/(DexClassLoader|InMemoryDexClassLoader|PathClassLoader);-><init>",
    r"Ljava/lang/Runtime;\.exec",
    r"Ljava/lang/ProcessBuilder;",
    r"Landroid/telephony/SmsManager;",
]


def tool(name):
    home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    found = sorted(glob.glob(os.path.join(home or "/nonexistent", "build-tools", "*", name)))
    if not found:
        sys.exit(f"{name} not found under ANDROID_HOME/build-tools")
    return found[-1]


def run(*args):
    return subprocess.run(args, check=True, capture_output=True, text=True).stdout


problems = []

# 1. Permissions
perms = set(re.findall(r"uses-permission(?:-sdk-23)?: name='([^']+)'", run(tool("aapt2"), "dump", "permissions", APK)))
print("Permissions in the APK:")
for p in sorted(perms):
    print("  " + p)
if "android.permission.INTERNET" in perms:
    problems.append("INTERNET permission is present")
for p in sorted(perms - ALLOWED_PERMISSIONS):
    problems.append(f"permission not on the allowlist: {p}")

# 2. Manifest flags and exported components
tree = run(tool("aapt2"), "dump", "xmltree", "--file", "AndroidManifest.xml", APK)
components = []  # (kind, name, exported, depth)
stack = []
for line in tree.splitlines():
    m = re.match(r"^(\s*)E: (\S+)", line)
    if m:
        depth = len(m.group(1))
        while stack and stack[-1]["depth"] >= depth:
            stack.pop()
        node = {"tag": m.group(2), "depth": depth, "attrs": {}, "children": []}
        if stack:
            stack[-1]["children"].append(node)
        stack.append(node)
        if node["tag"] in ("activity", "activity-alias", "service", "receiver", "provider"):
            components.append(node)
        if node["tag"] == "application":
            app_node = node
        continue
    a = re.match(r"^\s*A: (?:http://schemas.android.com/apk/res/android:)?(\w+)\([^)]*\)=(.*)$", line)
    if a and stack:
        stack[-1]["attrs"][a.group(1)] = a.group(2)


def truthy(v):
    return v is not None and ("0xffffffff" in v or v.strip('"') == "true")


app_attrs = app_node["attrs"]
if truthy(app_attrs.get("debuggable")):
    problems.append("app is debuggable")
if app_attrs.get("allowBackup") is None or truthy(app_attrs.get("allowBackup")):
    problems.append("allowBackup is not false")
if truthy(app_attrs.get("usesCleartextTraffic")):
    problems.append("cleartext traffic allowed")

exported = []
for c in components:
    raw = c["attrs"].get("name", "?")
    m = re.search(r'"([^"]+)"', raw)
    name = m.group(1) if m else raw
    exp = c["attrs"].get("exported")
    has_filter = any(ch["tag"] == "intent-filter" for ch in c["children"])
    is_exported = truthy(exp) or (exp is None and has_filter)
    print(f"  {c['tag']:9} {name}  exported={'yes' if is_exported else 'no'}")
    if is_exported:
        exported.append(name)
# Only Android's own protected broadcasts may reach the restart receiver.
BOOT_ACTIONS = {"android.intent.action.BOOT_COMPLETED", "android.intent.action.MY_PACKAGE_REPLACED"}
for c in components:
    raw = c["attrs"].get("name", "?")
    m = re.search(r'"([^"]+)"', raw)
    if (m.group(1) if m else raw) != "app.mailwail.alarm.BootReceiver":
        continue
    actions = set()
    for f in c["children"]:
        if f["tag"] != "intent-filter":
            continue
        for ch in f["children"]:
            if ch["tag"] == "action":
                am = re.search(r'"([^"]+)"', ch["attrs"].get("name", ""))
                actions.add(am.group(1) if am else "?")
            else:
                problems.append(f"BootReceiver filter has an unexpected {ch['tag']}")
    if not actions or not actions <= BOOT_ACTIONS:
        problems.append(f"BootReceiver must listen only to {sorted(BOOT_ACTIONS)}, found {sorted(actions)}")

if sorted(exported) != ["app.mailwail.MainActivity", "app.mailwail.alarm.BootReceiver"]:
    problems.append(f"exported components should be only MainActivity and BootReceiver, found {exported}")

# 3. Network and code-loading APIs anywhere in the compiled code
dex = run(tool("dexdump"), "-d", APK)
for pattern in NETWORK_APIS:
    hits = sorted(set(re.findall(r"[^\s]*" + pattern + r"[^\s]*", dex)))
    for h in hits[:5]:
        problems.append(f"compiled code references {h}")

# The version CI picked (tools/version.py) must be the one inside the APK.
badging = run(tool("aapt2"), "dump", "badging", APK)
m = re.search(r"versionCode='(\d+)' versionName='([^']*)'", badging)
want_code, want_name = os.environ.get("VERSION_CODE"), os.environ.get("VERSION_NAME")
if not m:
    problems.append("could not read the APK's version")
elif want_code and (m.group(1), m.group(2)) != (want_code, want_name):
    problems.append(f"APK version is {m.group(2)} ({m.group(1)}), expected {want_name} ({want_code})")
else:
    print(f"version: {m.group(2)} (code {m.group(1)})")

if problems:
    print("\nAPK check FAILED:")
    print("\n".join("  " + p for p in problems))
    sys.exit(1)
print("\nAPK check passed: no INTERNET permission, only allowed permissions, only MainActivity and the"
      " restart receiver exported (system broadcasts only),"
      " backup off, not debuggable, and no network or code-loading calls in the compiled code.")
