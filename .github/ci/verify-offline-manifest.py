#!/usr/bin/env python3
"""Fail closed before uploading the independently packaged offline APK."""
import re
import sys
from pathlib import Path

permissions = Path(sys.argv[1]).read_text()
manifest = Path(sys.argv[2]).read_text()
if not re.search(r"package:\s+io\.github\.amiral\.orchard\.offline(?:\s|$)", permissions):
    raise SystemExit("Offline package not verified by aapt")
if re.search(r"uses-permission|permission:", permissions, re.IGNORECASE):
    raise SystemExit("Offline APK requests or defines permissions")
elements = re.findall(r"^\s*E:\s+([^\s(]+)", manifest, re.MULTILINE)
allowed = {"manifest", "uses-sdk", "application", "activity", "intent-filter", "action", "category"}
if set(elements) - allowed:
    raise SystemExit("Unexpected offline manifest elements: " + str(sorted(set(elements) - allowed)))
for name in ("manifest", "application", "activity", "intent-filter", "action", "category"):
    if elements.count(name) != 1:
        raise SystemExit("Expected exactly one offline " + name)
if "uz.unnarsx.cherrygram.offline.OrchardOfflineActivity" not in manifest:
    raise SystemExit("Offline launcher missing")
if "android.intent.action.MAIN" not in manifest or "android.intent.category.LAUNCHER" not in manifest:
    raise SystemExit("Offline launcher intent missing")
if re.search(r"sharedUserId|backupAgent|manageSpaceActivity|appComponentFactory", manifest):
    raise SystemExit("Unexpected shared identity or application startup hooks")
print("Offline APK isolation verified: no permissions and one launcher activity.")
