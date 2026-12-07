#!/usr/bin/env python3
"""Source scan: fails the build if MailWail's own code could reach the network,
run other programs, load code, log mail text or build SQL from strings.

Usage: python3 tools/security/scan_sources.py [repo_root]
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
SOURCES = [p for d in ("app/src/main", "core/src/main") for p in (ROOT / d).rglob("*") if p.suffix in (".kt", ".java", ".xml")]

ALLOWED_URLS = {
    "https://github.com/maggimagesh",
    "https://www.linkedin.com/in/magesh-kumar-a-t-35782b184/",
}
# XML namespace and schema URLs are not network calls.
URL_IGNORE = re.compile(r"^http://schemas\.android\.com/")

FORBIDDEN = [
    (r"\bjava\.net\.", "java.net networking"),
    (r"\bjavax\.net\.", "javax.net networking"),
    (r"\bSocket\b|\bDatagramSocket\b|\bServerSocket\b", "raw sockets"),
    (r"HttpURLConnection|HttpsURLConnection|\bURLConnection\b", "HTTP client"),
    (r"\bokhttp|\bretrofit|\bktor|\bvolley", "HTTP library"),
    (r"\bWebView\b|\bWebSettings\b", "WebView"),
    (r"\bDownloadManager\b", "DownloadManager"),
    (r"ACTION_SEND|ACTION_SENDTO|ACTION_SEND_MULTIPLE", "sharing intents"),
    (r"\bSmsManager\b|\bTelephonyManager\b", "SMS / telephony"),
    (r"Runtime\.getRuntime\(\)|ProcessBuilder", "running programs"),
    (r"DexClassLoader|PathClassLoader|InMemoryDexClassLoader|System\.load", "loading code"),
    (r"\bandroid\.util\.Log\b|\bLog\.[vdiwe]\(|\bprintln\(|\bprintStackTrace\(", "logging"),
    (r"rawQuery\s*\(", "raw SQL query"),
    (r"execSQL\s*\([^)]*\$", "SQL built from a string template"),
    (r"execSQL\s*\([^)]*\+\s*[a-z]", "SQL built by concatenation"),
    (r"MODE_WORLD_READABLE|MODE_WORLD_WRITEABLE", "world-readable files"),
    (r"getExternalStorage|Environment\.getExternal", "shared storage"),
    (r"ContentResolver|contentResolver\.query", "reading other apps' data"),
    (r"READ_CONTACTS|READ_SMS|ACCESS_FINE_LOCATION|ACCESS_COARSE_LOCATION|READ_PHONE_STATE|GET_ACCOUNTS|RECORD_AUDIO|CAMERA\"",
     "sensitive permission"),
    (r"addJavascriptInterface|setJavaScriptEnabled", "JavaScript bridge"),
    (r"FLAG_MUTABLE", "mutable PendingIntent"),
    (r"android:exported=\"true\"", "exported component (checked separately)"),
]
URL_RE = re.compile(r"https?://[^\s\"'<>)]+")

problems = []
for path in SOURCES:
    rel = path.relative_to(ROOT)
    text = path.read_text(encoding="utf-8", errors="replace")
    for n, line in enumerate(text.splitlines(), 1):
        stripped = line.strip()
        for pattern, why in FORBIDDEN:
            if re.search(pattern, line):
                # MainActivity and the restart receiver are the only exported components;
                # the APK check pins both, and the receiver's system-only broadcasts.
                if why.startswith("exported") and rel.name == "AndroidManifest.xml" and any(
                        c in text.splitlines()[n - 2] + line for c in (".MainActivity", ".alarm.BootReceiver")):
                    continue
                problems.append(f"{rel}:{n}: {why}: {stripped[:120]}")
        for url in URL_RE.findall(line):
            if url in ALLOWED_URLS or URL_IGNORE.match(url):
                continue
            problems.append(f"{rel}:{n}: unexpected web address: {url}")

print(f"Scanned {len(SOURCES)} source files.")
if problems:
    print("Source scan FAILED:")
    print("\n".join("  " + p for p in problems))
    sys.exit(1)
print("Source scan passed: no networking, no code loading, no logging, no string-built SQL, only the two profile links.")
