#!/usr/bin/env python3
"""Runs MobSF's static scan against a MobSF server started in CI, saves the
JSON report and prints the high-severity findings and the security score.

Usage: python3 tools/security/mobsf_scan.py app.apk http://localhost:8000 API_KEY out.json
"""
import json
import sys
import time
import urllib.parse
import urllib.request
import uuid

apk, base, key, out = sys.argv[1:5]


def post(path, data=None, files=None):
    headers = {"Authorization": key}
    if files:
        boundary = uuid.uuid4().hex
        name, content = files
        body = (f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"{name}\"\r\n"
                f"Content-Type: application/octet-stream\r\n\r\n").encode() + content + f"\r\n--{boundary}--\r\n".encode()
        headers["Content-Type"] = f"multipart/form-data; boundary={boundary}"
    else:
        body = urllib.parse.urlencode(data or {}).encode()
        headers["Content-Type"] = "application/x-www-form-urlencoded"
    req = urllib.request.Request(base + path, body, headers)
    with urllib.request.urlopen(req, timeout=900) as r:
        return json.load(r)


for _ in range(60):
    try:
        urllib.request.urlopen(base + "/login/", timeout=5)
        break
    except Exception:
        time.sleep(5)

up = post("/api/v1/upload", files=("MailWail.apk", open(apk, "rb").read()))
h = up["hash"]
post("/api/v1/scan", {"hash": h})
report = post("/api/v1/report_json", {"hash": h})
json.dump(report, open(out, "w"), indent=1)
try:
    card = post("/api/v1/scorecard", {"hash": h})
    json.dump(card, open(out.replace(".json", "_scorecard.json"), "w"), indent=1)
    print("MobSF security score:", card.get("security_score"))
    for sev in ("high", "warning"):
        items = card.get(sev, [])
        print(f"{sev.upper()} ({len(items)}):")
        for it in items:
            print("  -", it.get("title"))
except Exception as e:  # scorecard is optional in older MobSF versions
    print("Scorecard unavailable:", e)
perms = report.get("permissions", {})
print("Permissions MobSF sees:", ", ".join(sorted(perms)))
if "android.permission.INTERNET" in perms:
    sys.exit("MobSF found the INTERNET permission")
