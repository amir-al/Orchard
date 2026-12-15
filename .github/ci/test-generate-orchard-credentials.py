#!/usr/bin/env python3
import importlib.util
import tempfile
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location("generator", Path(__file__).with_name("generate-orchard-credentials.py"))
g = importlib.util.module_from_spec(spec)
spec.loader.exec_module(g)

class CredentialTests(unittest.TestCase):
    def setUp(self):
        self.env = {"ORCHARD_TELEGRAM_API_ID": "1234567", "ORCHARD_TELEGRAM_API_HASH": "0123456789abcdef0123456789abcdef"}

    def test_release(self):
        self.assertEqual(g.credentials("arm64", self.env), (1234567, self.env["ORCHARD_TELEGRAM_API_HASH"]))

    def test_validation_ignores_environment(self):
        self.assertEqual(g.credentials("check-arm64", self.env), (12345678, "0" * 32))
        self.assertEqual(g.credentials("offline-arm64", self.env), (12345678, "0" * 32))

    def test_reject_invalid(self):
        for key, values in [
            ("ORCHARD_TELEGRAM_API_ID", ["", "-1", "0", "4", "2147483648", "1\n2", "1;"]),
            ("ORCHARD_TELEGRAM_API_HASH", ["", "not-a-hash", "0" * 32, "014b35b6184100b085b0d0572f9b5103", "x" * 32, "a" * 31 + '"']),
        ]:
            for value in values:
                with self.subTest(key=key, value=value):
                    env = dict(self.env, **{key: value})
                    with self.assertRaises(ValueError):
                        g.credentials("arm64", env)
        with self.assertRaises(ValueError):
            g.credentials("unknown", self.env)

    def test_sms_hash(self):
        self.assertEqual(g.sms_hash(g.PACKAGE, b"test certificate"), "cMs/5rS5IJa")
        self.assertNotEqual(g.sms_hash(g.PACKAGE, b"test certificate"), g.sms_hash(g.PACKAGE, b"other certificate"))
        with self.assertRaises(ValueError):
            g.sms_hash("wrong.package", b"certificate")

    def test_generated_file(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp, "OrchardBuildCredentials.kt")
            g.generate("arm64", g.PACKAGE, b"test certificate", path, self.env)
            data = path.read_text()
            self.assertIn("const val API_ID: Int = 1234567", data)
            self.assertIn(self.env["ORCHARD_TELEGRAM_API_HASH"], data)
            self.assertNotIn("\\n", data)
            self.assertEqual(path.stat().st_mode & 0o777, 0o600)
            g.generate("fast", g.PACKAGE, b"test certificate", path, self.env)
            self.assertNotIn(self.env["ORCHARD_TELEGRAM_API_HASH"], path.read_text())

    def test_firebase(self):
        data = {"project_info": {"project_number": "123456", "project_id": "test"},
                "client": [{"client_info": {"mobilesdk_app_id": "1:123456:android:abc",
                                            "android_client_info": {"package_name": g.PACKAGE}},
                            "api_key": [{"current_key": "AIza" + "A" * 35}]}]}
        g.validate_firebase("arm64", g.PACKAGE, data)
        data["project_info"]["project_id"] = "ci-compile-only"
        with self.assertRaises(ValueError):
            g.validate_firebase("arm64", g.PACKAGE, data)
        g.validate_firebase("check-arm64", g.PACKAGE, data)
        with self.assertRaises(ValueError):
            g.validate_firebase("arm64", g.PACKAGE, {})

if __name__ == "__main__":
    unittest.main()
