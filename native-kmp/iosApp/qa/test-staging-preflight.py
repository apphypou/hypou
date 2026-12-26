import importlib.util
import plistlib
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

SCRIPT = Path(__file__).with_name("staging-preflight.py")
spec = importlib.util.spec_from_file_location("staging_preflight", SCRIPT)
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)

class StagingPreflightTests(unittest.TestCase):
    def setUp(self):
        self.host = "sandbox-hypou.example"
        self.key = "sb_publishable_syntheticfixture"
        self.base = {
            "CFBundleExecutable": "HypouKMP",
            "CFBundleIdentifier": "app.hypou.kmp.dev",
            "CFBundlePackageType": "APPL",
            "CFBundleSupportedPlatforms": ["iPhoneSimulator"],
            "HypouStagingEnabled": "YES",
            "HypouStagingHost": self.host,
            "HypouStagingPublicKey": self.key,
        }
        self.links = {
            "HypouPreviewEmailLinks": True,
            "CFBundleURLTypes": [{
                "CFBundleURLName": "app.hypou.nativepreview.auth",
                "CFBundleURLSchemes": ["app.hypou.nativepreview"],
            }],
        }

    def verify(self, plist=None, mode="otp", platform="iPhoneSimulator", host=None):
        return gate.check_bundle(self.base if plist is None else plist, self.host if host is None else host, platform, mode)

    def test_explicit_otp_simulator_and_device(self):
        self.assertTrue(self.verify())
        self.assertTrue(self.verify({**self.base, "CFBundleSupportedPlatforms": ["iPhoneOS"]}, platform="iPhoneOS"))

    def test_non_debug_artifacts_and_wrong_platform_are_rejected(self):
        for key, value in (
            ("CFBundleIdentifier", "app.hypou.native.dev"),
            ("CFBundleExecutable", "Other"),
            ("CFBundlePackageType", "FMWK"),
            ("CFBundleSupportedPlatforms", ["iPhoneOS"]),
            ("CFBundleSupportedPlatforms", ["iPhoneSimulator", "iPhoneOS"]),
        ):
            with self.subTest(key=key, value=value), self.assertRaises(ValueError):
                self.verify({**self.base, key: value})

    def test_staging_must_be_opt_in(self):
        for value in ("NO", "", True, None):
            with self.subTest(value=value), self.assertRaises(ValueError):
                self.verify({**self.base, "HypouStagingEnabled": value})

    def test_embedded_host_must_match_independent_expected_host(self):
        with self.assertRaises(ValueError):
            self.verify({**self.base, "HypouStagingHost": "wrong.example"})
        with self.assertRaises(ValueError):
            self.verify(host="wrong.example")

    def test_hostname_grammar_matches_native_host_and_pkce_limits(self):
        for host in ("", "https://sandbox.example", "sandbox.example/", "sandbox.example:443",
                     "sandbox..example", "sandbox.-example", "sandbox.example-", "SANDBOX.example",
                     "sandbox.example?other=1", "éxample.pt", "a" * 64):
            with self.subTest(host=host), self.assertRaises(ValueError):
                self.verify({**self.base, "HypouStagingHost": host}, host=host)
        self.assertTrue(self.verify({**self.base, "HypouStagingHost": "a" * 63}, host="a" * 63))
        self.assertTrue(self.verify({**self.base, **self.links, "HypouStagingHost": "a" * 61}, mode="preview-links", host="a" * 61))
        with self.assertRaises(ValueError):
            self.verify({**self.base, **self.links, "HypouStagingHost": "a" * 62}, mode="preview-links", host="a" * 62)

    def test_only_publishable_keys_accepted(self):
        for value in ("", "sb_secret_syntheticfixture", "eyJdemo.jwt.demo", "sb_publishable_short",
                      "sb_publishable_" + "a" * 257, "sb_publishable_has spaces", "sb_publishable_aaaaaaa\n", 123):
            with self.subTest(value=value), self.assertRaises(ValueError):
                self.verify({**self.base, "HypouStagingPublicKey": value})
        for suffix in ("A_b-1234", "x" * 256):
            self.assertTrue(self.verify({**self.base, "HypouStagingPublicKey": "sb_publishable_" + suffix}))

    def test_callback_modes_do_not_silently_interchange(self):
        self.assertTrue(self.verify({**self.base, **self.links}, mode="preview-links"))
        for plist, mode in (
            ({**self.base, **self.links}, "otp"),
            ({**self.base, "HypouPreviewEmailLinks": False}, "otp"),
            ({**self.base, "CFBundleURLTypes": []}, "otp"),
            (self.base, "preview-links"),
            ({**self.base, **self.links, "HypouPreviewEmailLinks": 1}, "preview-links"),
        ):
            with self.subTest(plist=plist, mode=mode), self.assertRaises(ValueError):
                self.verify(plist, mode=mode)

    def test_preview_rejects_production_or_extra_scheme(self):
        for schemes in (["hypou"], ["app.hypou.nativepreview", "hypou"], ["google"], []):
            types = [{"CFBundleURLName": "app.hypou.nativepreview.auth", "CFBundleURLSchemes": schemes}]
            with self.subTest(schemes=schemes), self.assertRaises(ValueError):
                self.verify({**self.base, **self.links, "CFBundleURLTypes": types}, mode="preview-links")
        with self.assertRaises(ValueError):
            self.verify({**self.base, **self.links, "CFBundleURLTypes": self.links["CFBundleURLTypes"] * 2}, mode="preview-links")

    def test_both_current_source_plists_expand_to_expected_contract(self):
        # Synthetic substitutions emulate Xcode’s known configuration fields.
        # This validates repository templates, not Xcode processing or a live project.
        for filename, mode in (("Info.plist", "otp"), ("Info-PreviewLinks.plist", "preview-links")):
            plist = plistlib.loads((SCRIPT.parent.parent / filename).read_bytes())
            substitutions = {
                "CFBundleExecutable": ("$(EXECUTABLE_NAME)", "HypouKMP"),
                "CFBundleIdentifier": ("$(PRODUCT_BUNDLE_IDENTIFIER)", "app.hypou.kmp.dev"),
                "HypouStagingEnabled": ("$(HYPOU_STAGING_ENABLED)", "YES"),
                "HypouStagingHost": ("$(HYPOU_STAGING_HOST)", self.host),
                "HypouStagingPublicKey": ("$(HYPOU_STAGING_PUBLIC_KEY)", self.key),
            }
            for field, (variable, value) in substitutions.items():
                self.assertEqual(plist[field], variable)
                plist[field] = value
            plist["CFBundleSupportedPlatforms"] = ["iPhoneSimulator"]
            self.assertTrue(self.verify(plist, mode=mode))

    def test_cli_reads_actual_binary_and_xml_plists_without_printing_values(self):
        with tempfile.TemporaryDirectory() as tmp:
            app = Path(tmp) / "HypouKMP.app"
            app.mkdir()
            args = [sys.executable, str(SCRIPT), str(app), "--approved-host", self.host, "--platform", "iPhoneSimulator"]
            for fmt in (plistlib.FMT_XML, plistlib.FMT_BINARY):
                (app / "Info.plist").write_bytes(plistlib.dumps(self.base, fmt=fmt))
                run = subprocess.run(args, capture_output=True, text=True)
                self.assertEqual(run.returncode, 0)
                self.assertIn("ainda não comprovada", run.stdout)
                self.assertNotIn(self.key, run.stdout + run.stderr)
                self.assertNotIn(self.host, run.stdout + run.stderr)
            marker = "sb_secret_SYNTHETIC_REJECTED_VALUE"
            (app / "Info.plist").write_bytes(plistlib.dumps({**self.base, "HypouStagingPublicKey": marker}))
            run = subprocess.run(args, capture_output=True, text=True)
            self.assertEqual(run.returncode, 1)
            self.assertNotIn(marker, run.stdout + run.stderr)
            self.assertNotIn(self.host, run.stdout + run.stderr)
            for malformed in (b"not a plist ", b"<?xml version='1.0'?><plist><dict><string>"):
                (app / "Info.plist").write_bytes(malformed + marker.encode())
                run = subprocess.run(args, capture_output=True, text=True)
                self.assertEqual(run.returncode, 1)
                self.assertNotIn(marker, run.stdout + run.stderr)
                self.assertNotIn("Traceback", run.stderr)

class DeviceSignatureTests(unittest.TestCase):
    team = "TEAMTEST01"
    bid = "app.hypou.kmp.dev"
    aid = "APPTEST001." + bid   # legacy app prefix need not equal Team ID
    host = "links.sandbox.example"
    core = {"application-identifier": aid, "com.apple.developer.team-identifier": team,
            "get-task-allow": True, "keychain-access-groups": [aid]}
    apns = {"aps-environment": "development"}
    apple = {"com.apple.developer.applesignin": ["Default"]}
    links = {"com.apple.developer.associated-domains": ["applinks:" + host]}

    def check(self, ent, caps=("push",), hosts=(), **overrides):
        params = dict(bundle=self.bid, team=self.team, app_id=self.aid, hosts=list(hosts))
        gate.check_device_entitlements({**self.core, **ent}, caps=caps, **{**params, **overrides})

    def test_exact_independent_and_combined_capabilities(self):
        self.check(self.apns)
        self.check(self.apple, ["apple-login"])
        self.check(self.links, ["universal-links"], [self.host])
        self.check({**self.apple, **self.links, **self.apns},
                   ["push", "apple-login", "universal-links"], [self.host])

    def test_unsigned_release_other_team_and_groups_blocked(self):
        for ent in [{"application-identifier": self.aid + ".other"}, {"get-task-allow": 1},
                    {"com.apple.developer.team-identifier": "OTHER12345"},
                    {"keychain-access-groups": [self.aid, self.team + ".shared"]}]:
            with self.subTest(ent=ent), self.assertRaises(ValueError):
                self.check({**self.apns, **ent})
        for override in [dict(team=None), dict(app_id=None), dict(bundle="app.hypou.mobile")]:
            with self.subTest(override=override), self.assertRaises(ValueError):
                self.check(self.apns, **override)

    def test_missing_extra_or_production_capabilities_blocked(self):
        for ent, caps, hosts in [
            ({}, [], []), ({}, ["apple-login"], []), ({}, ["other"], []),
            ({"aps-environment": "production"}, ["push"], []),
            ({**self.apns, **self.apple}, ["push"], []),
            (self.links, ["universal-links"], [self.host, self.host]),
            (self.links, ["universal-links"], []),
            (self.links, ["universal-links"], ["another.sandbox.example"]),
            ({**self.apns, **self.links}, ["push"], []),
            ({"com.apple.developer.associated-domains":["applinks:app.hypou.app"]},
             ["universal-links"], ["app.hypou.app"])
        ]:
            with self.subTest(ent=ent, caps=caps), self.assertRaises(ValueError):
                self.check(ent, caps, hosts)

    def test_cli_refuses_device_checks_on_simulator(self):
        fixture = StagingPreflightTests()
        fixture.setUp()
        with tempfile.TemporaryDirectory() as tmp:
            (Path(tmp) / "Info.plist").write_bytes(plistlib.dumps(fixture.base))
            args = [sys.executable, str(SCRIPT), tmp, "--approved-host", fixture.host,
                    "--platform", "iPhoneSimulator"]
            for extra in [["--require-capability", "push"], ["--approved-team-id", self.team]]:
                r = subprocess.run(args + extra, capture_output=True, text=True)
                self.assertEqual(r.returncode, 1)
                self.assertNotIn(fixture.key, r.stderr)

    def test_cli_only_accepts_explicit_staging_push_opt_in(self):
        fixture = StagingPreflightTests()
        fixture.setUp()
        import contextlib, io
        with tempfile.TemporaryDirectory() as tmp, contextlib.redirect_stderr(io.StringIO()), contextlib.redirect_stdout(io.StringIO()):
            device = {**fixture.base, "CFBundleSupportedPlatforms":["iPhoneOS"]}
            opts = [tmp, "--approved-host", fixture.host, "--platform", "iPhoneOS",
                    "--require-capability","push","--approved-team-id",self.team,
                    "--approved-app-id",self.aid]
            with patch.object(gate, "signed_entitlements", return_value={**self.core, **self.apns}) as read:
                for delta in [{}, {"HypouStagingPushEnabled":"NO"}, {"HypouStagingPushEnabled":True}]:
                    (Path(tmp) / "Info.plist").write_bytes(plistlib.dumps({**device, **delta}))
                    self.assertEqual(gate.main(opts), 1)
                read.assert_not_called()
                (Path(tmp) / "Info.plist").write_bytes(plistlib.dumps({**device, "HypouStagingPushEnabled":"YES"}))
                self.assertEqual(gate.main(opts), 0)
                read.assert_called_once_with(Path(tmp))

    def test_codesign_uses_exact_artifact_and_no_input_plist(self):
        app = Path("/synthetic/Debug.app")
        r = subprocess.CompletedProcess([], 0, plistlib.dumps(self.core))
        with patch.object(gate.sys, "platform", "darwin"), patch.object(gate.subprocess, "run", return_value=r) as run:
            self.assertEqual(gate.signed_entitlements(app), self.core)
            self.assertEqual([call.args[0] for call in run.call_args_list],
                             [["/usr/bin/codesign","--verify","--strict",str(app.resolve())],
                              ["/usr/bin/codesign","--display","--entitlements","-",str(app.resolve())]])
        for result in [subprocess.CompletedProcess([], 1, b"fixture"), subprocess.CompletedProcess([], 0, b"fixture")]:
            with patch.object(gate.sys, "platform", "darwin"), patch.object(gate.subprocess, "run", return_value=result):
                with self.assertRaises(ValueError) as caught:
                    gate.signed_entitlements(app)
                self.assertNotIn("fixture", str(caught.exception))

    def test_private_overrides_apply_after_all_default_assignments(self):
        # Read only tracked public defaults, not the private override.
        lines = (SCRIPT.parent.parent / "HypouConfig.xcconfig").read_text().splitlines()
        settings = [line.strip() for line in lines if line.strip() and not line.strip().startswith("//")]
        self.assertEqual(settings[-1], '#include? "HypouConfig.local.xcconfig"')
        self.assertIn("HYPOU_STAGING_ENABLED = NO", settings)
        self.assertIn("HYPOU_PREVIEW_INFO_PLIST = Info.plist", settings)

if __name__ == "__main__":
    unittest.main()
