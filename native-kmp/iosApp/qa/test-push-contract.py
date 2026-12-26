"""Offline source contract gates. Not a substitute for executing AccountTest or a signed iPhone."""
import plistlib
import unittest
from pathlib import Path

IOS = Path(__file__).resolve().parents[1]
ROOT = IOS.parents[1]
def code(p):return p.read_text()
ACCOUNT=code(ROOT/"native-kmp/feature-account/src/commonMain/kotlin/app/hypou/account/Account.kt")
APP=code(IOS/"HypouKMPApp.swift")
HOST=code(IOS/"AuthenticatedHost.swift")
SETTINGS=code(IOS/"Features/Account/AccountScreen.swift")
class PushContract(unittest.TestCase):
    def test_debug_config_never_enables_by_default(self):
        for p in ("Info.plist","Info-PreviewLinks.plist"):
            self.assertEqual(plistlib.loads((IOS/p).read_bytes())["HypouStagingPushEnabled"],"$(HYPOU_STAGING_PUSH_ENABLED)")
        self.assertNotIn("HYPOU_STAGING_PUSH_ENABLED = YES",code(IOS/"HypouConfig.xcconfig"))
        self.assertRegex(HOST,r'#if DEBUG\s+pushEnabled=bundle.object\(forInfoDictionaryKey:"HypouStagingPushEnabled"\) as\? String == "YES"\s+#endif')
        self.assertIn("static let defaultValue=false",SETTINGS)
    def test_ui_requires_tap_in_authenticated_settings(self):
        self.assertIn("if pushEnabled,let action=hostPushAction",SETTINGS)
        self.assertIn('Button("Ativar ou atualizar notificações"){setPush(true,action)}',SETTINGS)
        self.assertIn('current.member.userID == owner',HOST)
        self.assertIn('callbacks.route.accepts(renderedRoute) && selected == 3',HOST)
        self.assertEqual(HOST.count("NativePushEnrollment.shared.token("),1)
        self.assertNotIn("NativePushEnrollment.shared.token(",APP)
        self.assertIn('guard isCurrent(),!data.isEmpty,data.count<=128',HOST)
    def test_apple_callbacks_are_single_flight_and_not_replayed(self):
        self.assertIn("guard reservation==nil,stillCurrent()",APP)
        self.assertIn("private var waiting:CheckedContinuation<Data,Error>?",APP)
        self.assertIn('case .notDetermined:',APP)
        self.assertLess(APP.index('case .notDetermined:'),APP.index('requestAuthorization(options:'))
        self.assertIn("guard stillCurrent(),!Task.isCancelled",APP)
        self.assertIn("pending?.resume(throwing:PushEnrollmentIssue.unavailable)",APP)
        self.assertIn("guard waiting != nil || timeout != nil else{return}",APP)
    def test_network_writes_linked_to_durable_owner_receipt(self):
        r=ACCOUNT.split('suspend fun registerNativePush',1)[1].split('private var recovery',1)[0]
        for a,b in [('active(expectedOwner)','checkedPushRecord()'),('prior.first!=s.account.userId','removePush(s)'),('removePush(s)','slot.store('),('slot.store(','rest/v1/rpc/register_device_token')]:
            self.assertLess(r.index(a),r.index(b))
        self.assertIn('obj("p_platform" to "ios","p_token" to tokenHex)',r)
        f=ACCOUNT.split('private suspend fun removePush',1)[1].split('suspend fun disableNativePush',1)[0]
        for a,b in [('record.first!=s.account.userId','unregister_device_token'),('unregister_device_token','pushVault!!.store(null)')]:
            self.assertLess(f.index(a),f.index(b))
        self.assertIn('requireVoidPushReceipt(call',r);self.assertIn('requireVoidPushReceipt(call',f)
    def test_rollback_never_clears_after_failed_logout_deregistration(self):
        out=ACCOUNT.split('internal suspend fun logoutFor',1)[1].split('suspend fun deleteAccount',1)[0]
        self.assertLess(out.index('removePush(s)'),out.index('auth/v1/logout'))
        self.assertLess(out.index('auth/v1/logout'),out.index('install(s.account.userId,null)'))
        self.assertIn('if(old!=null && next!=null && old!=next.account.userId && checkedPushRecord()?.first==old)',ACCOUNT)
    def test_private_project_keychain_not_settings_or_defaults(self):
        v=code(IOS/"Features/Account/AccountKeychain.swift")
        self.assertIn('"app.hypou.native.push."',v);self.assertIn("kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly",v)
        self.assertIn('pushJournal:true)',HOST)
        self.assertNotIn('UserDefaults',APP)
if __name__=="__main__":unittest.main()
