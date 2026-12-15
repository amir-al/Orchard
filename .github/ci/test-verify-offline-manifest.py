#!/usr/bin/env python3
"""Exercise the same APK isolation gate used by CI, using representative aapt output."""
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

VERIFIER = Path(__file__).with_name("verify-offline-manifest.py")
PERMISSIONS = "package: io.github.amiral.orchard.offline\n"
MANIFEST = """N: android=http://schemas.android.com/apk/res/android
  E: manifest (line=2)
    A: package="io.github.amiral.orchard.offline"
    E: uses-sdk (line=3)
    E: application (line=4)
      A: android:name="org.telegram.messenger.ApplicationLoaderImpl"
      A: android:allowBackup=(type 0x12)0x0
      E: activity (line=5)
        A: android:name="uz.unnarsx.cherrygram.offline.OrchardOfflineActivity"
        E: intent-filter (line=6)
          E: action (line=7)
            A: android:name="android.intent.action.MAIN"
          E: category (line=8)
            A: android:name="android.intent.category.LAUNCHER"
"""

class IsolationTests(unittest.TestCase):
    def check(self, permissions=PERMISSIONS, manifest=MANIFEST, succeeds=True):
        with tempfile.TemporaryDirectory() as tmp:
            p, m = Path(tmp, "permissions"), Path(tmp, "manifest")
            p.write_text(permissions)
            m.write_text(manifest)
            result = subprocess.run([sys.executable, str(VERIFIER), str(p), str(m)],
                                    capture_output=True, text=True)
            self.assertEqual(result.returncode == 0, succeeds, result.stdout + result.stderr)

    def test_isolated(self):
        self.check()

    def test_reject_permission(self):
        for permission in ("android.permission.INTERNET", "android.permission.READ_CONTACTS"):
            self.check(permissions=PERMISSIONS + "uses-permission: name='" + permission + "'\n",
                       succeeds=False)

    def test_reject_wrong_package(self):
        self.check(permissions="package: io.github.amiral.orchard\n", succeeds=False)

    def test_reject_extra_components(self):
        for tag in ("provider", "service", "receiver", "activity", "activity-alias", "uses-permission"):
            self.check(manifest=MANIFEST + "      E: " + tag + " (line=9)\n", succeeds=False)

    def test_reject_wrong_launcher(self):
        self.check(manifest=MANIFEST.replace("OrchardOfflineActivity", "LaunchActivity"), succeeds=False)

    def test_reject_shared_identity(self):
        self.check(manifest=MANIFEST + '    A: android:sharedUserId="shared"\n', succeeds=False)

if __name__ == "__main__":
    unittest.main()
