import importlib.util, json, plistlib, tempfile, unittest
from pathlib import Path
spec=importlib.util.spec_from_file_location("apple_receipt",Path(__file__).with_name("apple-receipt.py"))
r=importlib.util.module_from_spec(spec);spec.loader.exec_module(r)

class AppleReceiptTests(unittest.TestCase):
    def setUp(self):
        self.base={"CFBundleExecutable":"HypouKMP","CFBundleIdentifier":"app.hypou.kmp.dev","CFBundleSupportedPlatforms":["iPhoneSimulator"],"HypouStagingEnabled":"NO","NSMicrophoneUsageDescription":"explicit"}
        self.dev={"udid":"CDA576AC-15E9-4B4F-B3B2-6CB500F6E940","isAvailable":True,"deviceTypeIdentifier":"com.apple.CoreSimulator.SimDeviceType.iPhone-15"}
        self.key="com.apple.CoreSimulator.SimRuntime.iOS-26-0"
    def test_requires_available_iphone(self):
        def get(d,k=None):return r.simulator({"devices":{k or self.key:[d]}},self.dev["udid"].lower())
        self.assertEqual(get(self.dev),self.key)
        for extra in [{"udid":"other"},{"isAvailable":False},{"deviceTypeIdentifier":"com.apple.CoreSimulator.SimDeviceType.iPad-Pro"}]:
            with self.subTest(extra=extra),self.assertRaises(ValueError):get({**self.dev,**extra})
        with self.assertRaises(ValueError):get(self.dev,self.key.replace("iOS","tvOS"))
    def test_no_vacuous_or_skipped_result(self):
        good={"passedTests":1,"failedTests":0,"skippedTests":0,"totalTestCount":1}
        self.assertEqual(r.test_counts(good),good)
        for k,v in [("passedTests",0),("failedTests",1),("skippedTests",1),("totalTestCount",0),("passedTests",True)]:
            with self.subTest(k=k,v=v),self.assertRaises(ValueError):r.test_counts({**good,k:v})
    def test_offline_app_only(self):
        r.app_plist(self.base)
        for key,val in [("CFBundleSupportedPlatforms",["iPhoneOS"]),("HypouStagingEnabled","YES"),("HypouStagingPublicKey","x"),("HypouStagingHost","x"),("CFBundleURLTypes",[{}]),("NSMicrophoneUsageDescription","")]:
            with self.subTest(key=key),self.assertRaises(ValueError):r.app_plist({**self.base,key:val})
    def test_receipt_requires_matching_bundle_inputs(self):
        with tempfile.TemporaryDirectory() as t:
            p=Path(t);app=p/"HypouKMP.app";app.mkdir()
            (app/"Info.plist").write_bytes(plistlib.dumps(self.base));(app/"HypouKMP").write_bytes(b"synthetic")
            (p/"framework").write_bytes(b"synthetic");(p/"source.txt").write_text("e"*40);(p/"sdk.txt").write_text("fixture");(p/"xcode.txt").write_text("fixture")
            privacy={"NSPrivacyAccessedAPITypes":[{"NSPrivacyAccessedAPIType":"NSPrivacyAccessedAPICategoryUserDefaults","NSPrivacyAccessedAPITypeReasons":["CA92.1"]}]}
            (app/"PrivacyInfo.xcprivacy").write_bytes(plistlib.dumps(privacy))
            with self.assertRaises(ValueError):r.finish(p,"build",app,p/"framework","arm64")
            (p/"Result.xcresult").mkdir();r.finish(p,"build",app,p/"framework","arm64")
            data=json.loads((p/"receipt.json").read_text())
            self.assertIsNone(data["testCounts"]);self.assertFalse(data["simulatorUiTestExecuted"])
            (p/"runtime.txt").write_text(self.key);(p/"test-summary.json").write_text(json.dumps({"passedTests":1,"failedTests":0,"skippedTests":0,"totalTestCount":1}))
            r.finish(p,"test",app,p/"framework","arm64");self.assertTrue(json.loads((p/"receipt.json").read_text())["simulatorUiTestExecuted"])

if __name__=="__main__":unittest.main()
