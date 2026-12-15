#!/usr/bin/env python3
"""Reject malformed or wrongly targeted native APKs before artifact publication."""
import sys
import zipfile
from pathlib import Path

mode, *apks = sys.argv[1:]
if not apks or mode not in {"arm64", "full", "check-arm64", "check-full", "offline-arm64"}:
    raise SystemExit("Expected an APK packaging mode and at least one APK")
actual = []
for apk in apks:
    with zipfile.ZipFile(apk) as archive:
        native = {n.split("/")[1] for n in archive.namelist()
                  if n.startswith("lib/") and n.endswith(".so") and len(n.split("/")) == 3}
        if not native or not native <= {"arm64-v8a", "armeabi-v7a"}:
            raise SystemExit(f"{apk}: unexpected native ABIs {sorted(native)}")
        for arch in native:
            if f"lib/{arch}/libtmessages.49.so" not in archive.namelist():
                raise SystemExit(f"{apk}: missing Telegram native library for {arch}")
        print(f"{Path(apk).name}: native ABIs {sorted(native)}")
        actual.append(frozenset(native))
arm = frozenset({"arm64-v8a"})
arm32 = frozenset({"armeabi-v7a"})
expected = {arm} if mode.endswith("arm64") else {arm, arm32, arm | arm32}
if set(actual) != expected or len(actual) != len(expected):
    raise SystemExit(f"APK native ABI outputs did not match {mode}: {actual}")
print("Native ABI verification passed.")
