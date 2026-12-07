#!/usr/bin/env python3
"""Checks every library that ships inside MailWail against the public OSV
vulnerability database (osv.dev). Runs only in CI, never in the app.

Usage: ./gradlew -q :app:dependencies --configuration releaseRuntimeClasspath > deps.txt
       python3 tools/security/osv_check.py deps.txt
"""
import json
import re
import sys
import urllib.request

text = open(sys.argv[1], encoding="utf-8").read()
deps = set()
for line in text.splitlines():
    m = re.search(r"[-\\]--- ([\w.\-]+):([\w.\-]+):([\w.\-]+)(?: -> ([\w.\-]+))?", line)
    if m:
        group, artifact, version, resolved = m.groups()
        deps.add((group, artifact, resolved or version))
    m2 = re.search(r"[-\\]--- ([\w.\-]+):([\w.\-]+) -> ([\w.\-]+)", line)
    if m2:
        deps.add(m2.groups())
deps = sorted(d for d in deps if d[0] != "app.mailwail")
if not deps:
    sys.exit("No dependencies found; the dependency report looks wrong.")

queries = [{"package": {"ecosystem": "Maven", "name": f"{g}:{a}"}, "version": v} for g, a, v in deps]
found = []
for i in range(0, len(queries), 500):
    body = json.dumps({"queries": queries[i:i + 500]}).encode()
    req = urllib.request.Request("https://api.osv.dev/v1/querybatch", body, {"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=60) as r:
        results = json.load(r)["results"]
    for q, res in zip(queries[i:i + 500], results):
        for v in res.get("vulns", []):
            found.append(f"{q['package']['name']}:{q['version']} -> {v['id']}")

print(f"Checked {len(deps)} libraries against osv.dev.")
if found:
    print("Known vulnerabilities FOUND:")
    print("\n".join("  " + f for f in found))
    sys.exit(1)
print("No known vulnerabilities in any shipped library.")
