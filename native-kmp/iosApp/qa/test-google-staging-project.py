#!/usr/bin/env python3
import importlib.util
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
import xml.etree.ElementTree as ET

spec = importlib.util.spec_from_file_location("policy", Path(__file__).with_name("google-staging-project.py"))
policy = importlib.util.module_from_spec(spec)
spec.loader.exec_module(policy)
root = Path(__file__).resolve().parents[1]
base_graph = (root / policy.BASE / "project.pbxproj").read_text()
base_scheme = (root / policy.BASE / policy.SCHEME).read_text()


class ProjectTest(unittest.TestCase):
    def test_graph_links_only_application_target(self):
        actual = policy.google_project(base_graph)
        objs = {line.split(" = ", 1)[0].strip(): line for line in actual.splitlines() if " = { isa =" in line}
        self.assertIn(policy.PACKAGE, objs["000000000000000000000001"])
        self.assertIn(policy.BUILD, objs["00000000000000000000000A"])
        self.assertIn(policy.PRODUCT, objs["00000000000000000000000B"])
        self.assertIn(policy.URL, objs[policy.PACKAGE])
        self.assertIn("kind = exactVersion; version = " + policy.VERSION, objs[policy.PACKAGE])
        self.assertIn(policy.PACKAGE, objs[policy.PRODUCT])
        self.assertIn(policy.PRODUCT, objs[policy.BUILD])
        for key in ("000000000000000000000014", "000000000000000000000104"):
            self.assertNotIn("A120261226", objs[key])
            self.assertNotIn("HYPOU_GOOGLE_SDK_LINKED", objs[key])
        self.assertIn("HYPOU_GOOGLE_SDK_LINKED", objs["000000000000000000000013"])
        self.assertNotIn("HYPOU_STAGING_GOOGLE_LOGIN", actual)
        self.assertNotIn(policy.URL, base_graph)

    def test_template_drift_or_collision_refused(self):
        for changed in (base_graph.replace("packageProductDependencies = (", "changed = ("), policy.google_project(base_graph),
                        base_graph.replace("HYPOU_BRAND_VISUAL", "MISSING")):
            with self.assertRaises(ValueError):
                policy.google_project(changed)

    def test_scheme_references_only_generated_project(self):
        root = ET.fromstring(policy.google_scheme(base_scheme))
        for ref in root.iter("BuildableReference"):
            self.assertEqual(ref.attrib["ReferencedContainer"], "container:" + policy.GENERATED)
        self.assertTrue(all(e.attrib["buildForArchiving"] == "NO" for e in root.iter("BuildActionEntry")))

    def test_generator_preserves_input_and_does_not_copy_local_data(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            src = root / policy.BASE
            (src / policy.SCHEME).parent.mkdir(parents=True)
            (src / policy.SCHEME).write_text(base_scheme)
            (src / "project.pbxproj").write_text(base_graph)
            (src / "local-private.txt").write_text("fixture")
            dest = policy.create(root)
            self.assertEqual((src / "project.pbxproj").read_text(), base_graph)
            self.assertEqual((src / policy.SCHEME).read_text(), base_scheme)
            self.assertFalse((dest / "local-private.txt").exists())
            saved = (dest / "project.pbxproj").read_text()
            with self.assertRaises(ValueError):
                policy.create(root)
            self.assertEqual((dest / "project.pbxproj").read_text(), saved)

    def test_independent_voice_and_google_projects_preserve_base(self):
        import shutil, subprocess, sys
        with TemporaryDirectory() as tmp:
            r = Path(tmp) / "iosApp"
            (r / "qa").mkdir(parents=True)
            shutil.copytree(root / policy.BASE, r / policy.BASE)
            script = "prepare-voice-staging-project.py"
            shutil.copy(root / "qa" / script, r / "qa" / script)
            voice = r / "HypouKMP-VoiceStaging.xcodeproj"
            subprocess.run([sys.executable, str(r / "qa" / script)], check=True, capture_output=True)
            saved = (voice / "project.pbxproj").read_text()
            google = policy.create(r)
            self.assertIn("HypouLiveKitRooms", saved)
            self.assertNotIn("GoogleSignIn", saved)
            self.assertNotIn("HypouLiveKitRooms", (google / "project.pbxproj").read_text())
            self.assertEqual((voice / "project.pbxproj").read_text(), saved)
            self.assertEqual((r / policy.BASE / "project.pbxproj").read_text(), base_graph)
            self.assertEqual((r / policy.BASE / policy.SCHEME).read_text(), base_scheme)
            voice_scheme = ET.parse(voice / policy.SCHEME)
            self.assertTrue(all(e.attrib["buildForArchiving"] == "NO" for e in voice_scheme.iter("BuildActionEntry")))
            self.assertTrue(all(e.attrib["ReferencedContainer"] == "container:" + voice.name for e in voice_scheme.iter("BuildableReference")))
            with self.assertRaises(subprocess.CalledProcessError):
                subprocess.run([sys.executable, str(r / "qa" / script)], check=True, capture_output=True)
            self.assertEqual((voice / "project.pbxproj").read_text(), saved)

    def test_official_lock_and_negative_controls(self):
        good = {"identity":"googlesignin-ios", "kind":"remoteSourceControl", "location":policy.URL,
                "state":{"revision":policy.REVISION, "version":policy.VERSION}}
        with TemporaryDirectory() as tmp:
            path = Path(tmp) / "Package.resolved"
            path.write_text(json.dumps({"pins":[good]}))
            self.assertEqual(policy.check_lock(path), 1)
            for pins in ([], [good, good], [dict(good,location="https://example.invalid/GoogleSignIn-iOS.git")],
                         [dict(good,state=dict(good["state"], revision="0"*40))],
                         [dict(good,state=dict(good["state"],version="9.0.0"))]):
                path.write_text(json.dumps({"pins":pins}))
                with self.assertRaises(ValueError):
                    policy.check_lock(path)


if __name__=="__main__":
    unittest.main()
