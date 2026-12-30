"""Host-only synthetic fixture tests for the guest shell. Never invoke ADB."""
import base64, importlib.util, os, subprocess, unittest
from pathlib import Path

spec=importlib.util.spec_from_file_location("monitor",Path(__file__).with_name("monitor.py"))
monitor=importlib.util.module_from_spec(spec)
spec.loader.exec_module(monitor)
PACKAGE="app.hypou.explore.kmp"
CURRENT="Window{123abc u0 unrelated PRIVATE_SENTINEL title}"
APP="ActivityRecord{bcdef1 u0 app.hypou.explore.kmp/androidx.activity.ComponentActivity t4}"

def display(current=CURRENT, focused=APP):
    return f"Display: mDisplayId=0\n    mCurrentFocus={current}\n    mFocusedApp={focused}\n"

def owner_meta(uid="12345",package="secret.foreign.owner"):
    return f"    mOwnerUid={uid} showForAllUsers=false package={package} appop=SYSTEM_ALERT_WINDOW\n"

def detail(current=CURRENT, attrs="    mAttrs={(0,0)(fillxfill) sim={adjust=pan} ty=SYSTEM_ERROR fmt=TRANSLUCENT}\n",owner=None):
    owner=owner_meta() if owner is None else owner
    return f"WINDOW MANAGER WINDOWS (dumpsys window windows)\n  Window #0 {current}:\n{owner}{attrs}    mCurrentFocus=Window{{deadc0 u0 excluded global footer PRIVATE_SENTINEL}}\n"

# Mock exact allowed dumpsys calls with an inherited synthetic input pipe.
# No ADB, files, real device, or shell from external data.
MOCK=r"""
exec 9<&0
dumpsys() {
    [ "$#" = 4 ] && [ "$1" = -t ] && [ "$2" = 1 ] && [ "$3" = window ] || exit 99
    IFS='|' read -r expected payload <&9 || exit 98
    [ "$4" = "$expected" ] || exit 97
    printf '%s\n' "$4" >&8
    printf '%s' "$payload" | base64 -d
}
"""

class GuestMonitorTests(unittest.TestCase):
    def sample(self, first=None, second=None, selected=None, expected_id="123abc"):
        first=display() if first is None else first
        second=first if second is None else second
        selected=detail() if selected is None else selected
        payload="".join(key+"|"+base64.b64encode(value.encode()).decode()+"\n"
            for key,value in (("displays",first),(expected_id,selected),("displays",second)))
        read_fd,write_fd=os.pipe()
        try:
            try:
                script='exec 8>&"$TRACE_FD"\n'+MOCK+monitor.guest_script(PACKAGE)
                out=subprocess.run(["bash","-c",script],env=dict(os.environ,TRACE_FD=str(write_fd)),
                    input=payload.encode(),stdout=subprocess.PIPE,stderr=subprocess.PIPE,
                    pass_fds=(write_fd,),check=True,timeout=4)
            finally:
                os.close(write_fd)
            raw_calls=os.read(read_fd,128).decode().splitlines()
        finally:
            os.close(read_fd)
        calls=["before" if index==0 and call=="displays" else "after" if call=="displays"
            else "detail" if call==expected_id else "unexpected" for index,call in enumerate(raw_calls)]
        self.assertEqual(out.stderr,b"")
        self.assertLessEqual(len(out.stdout),256)
        self.assertRegex(out.stdout,rb"^[A-Z_= ]+\n$")
        for secret in (b"PRIVATE_SENTINEL",b"secret.foreign.owner",b"123abc",b"12345",b"deadc0",b"app.hypou",b"com.android.systemui",b"com.android.inputmethod.latin",b"com.google.android.inputmethod.latin",b"UnsupportedDisplaySizeDialog",b"UnsupportedCompileSdkDialog",b"DeprecatedTargetSdkVersionDialog",b"DeprecatedAbiDialog"):
            self.assertNotIn(secret,out.stdout)
        return monitor.classify(out.stdout),calls

    def test_exact_system_error_but_not_a_cause_claim(self):
        result,calls=self.sample()
        self.assertEqual(result,dict(currentFocus="OTHER_TITLE",focusedApp="EXPECTED_COMPONENT",currentType="SYSTEM_ERROR",currentOwnerClass="OTHER",currentOwnerUidClass="OTHER",currentSystemPhoneClass="NOT_SYSTEM_PHONE"))
        self.assertEqual(calls,["before","detail","after"])

    def test_known_type_and_own_component(self):
        own="Window{123abc u0 app.hypou.explore.kmp/androidx.activity.ComponentActivity}"
        result,calls=self.sample(display(own),selected=detail(own,"    mAttrs={(0,0)(fillxfill) ty=BASE_APPLICATION}\n"))
        self.assertEqual(result["currentFocus"],"EXPECTED_COMPONENT")
        self.assertEqual(result["currentType"],"BASE_APPLICATION")
        self.assertEqual(calls,["before","detail","after"])

    def test_changed_focus_fails_type_closed(self):
        result,calls=self.sample(second=display("Window{999aaa u0 another PRIVATE_SENTINEL title}"))
        self.assertEqual(result["currentType"],"HELD_FOCUS_CHANGED")
        self.assertEqual(calls,["before","detail","after"])

    def test_changed_app_fails_type_closed(self):
        result,calls=self.sample(second=display(focused="null"))
        self.assertEqual(result["currentType"],"HELD_FOCUS_CHANGED")

    def test_duplicate_headers_and_attributes_hold(self):
        for selected in (detail()+f"  Window #1 {CURRENT}:\n",
                         detail()+"    mAttrs={ty=INPUT_METHOD}\n",
                         detail(attrs="    mAttrs={ ty=SYSTEM_ERROR ty=INPUT_METHOD}\n")):
            with self.subTest(selected=selected):
                result,calls=self.sample(selected=selected)
                self.assertEqual(result["currentType"],"HELD_DETAIL_SHAPE")
                self.assertEqual(calls,["before","detail"])

    def test_different_current_identity_holds(self):
        result,calls=self.sample(selected=detail("Window{999aaa u0 unrelated PRIVATE_SENTINEL title}"))
        self.assertEqual(result["currentType"],"HELD_DETAIL_SHAPE")
        self.assertEqual(calls,["before","detail"])

    def test_noncanonical_identity_never_queries_window(self):
        for bad in ("0","0123abc","f123abcd","abcdabcde"):
            with self.subTest(bad=bad):
                result,calls=self.sample(display(f"Window{{{bad} u0 unrelated PRIVATE_SENTINEL title}}"))
                self.assertEqual(result["currentType"],"HELD_ID")
                self.assertEqual(calls,["before"])

    def test_null_and_bad_display_never_query_window(self):
        result,calls=self.sample(display("null"))
        self.assertEqual(result["currentType"],"NONE")
        self.assertEqual(calls,["before"])
        result,calls=self.sample(display()+display())
        self.assertEqual(result["currentType"],"HELD_DISPLAY_OR_SHAPE")
        self.assertEqual(calls,["before"])

    def test_unknown_type_only_fixed_enum(self):
        for token,expected in (("9876","HELD_UNMAPPED_DECIMAL"),("UNKNOWN","HELD_UNMAPPED_SYMBOL")):
            result,calls=self.sample(selected=detail(attrs=f"    mAttrs={{ ty={token}}}\n"))
            self.assertEqual(result["currentType"],expected)
            self.assertEqual(calls,["before","detail","after"])


    def test_all_official_api35_symbols_and_decimal_fallback(self):
        # Official WindowManager.LayoutParams @IntToString mappings and
        # exact FIRST_SUB_WINDOW=1000/FIRST_SYSTEM_WINDOW=2000 constants.
        expected=(
            ("BASE_APPLICATION",1),
            ("APPLICATION",2),
            ("APPLICATION_STARTING",3),
            ("DRAWN_APPLICATION",4),
            ("APPLICATION_PANEL",1000),
            ("APPLICATION_MEDIA",1001),
            ("APPLICATION_SUB_PANEL",1002),
            ("APPLICATION_ABOVE_SUB_PANEL",1005),
            ("APPLICATION_ATTACHED_DIALOG",1003),
            ("APPLICATION_MEDIA_OVERLAY",1004),
            ("STATUS_BAR",2000),
            ("SEARCH_BAR",2001),
            ("PHONE",2002),
            ("SYSTEM_ALERT",2003),
            ("KEYGUARD",2004),
            ("TOAST",2005),
            ("SYSTEM_OVERLAY",2006),
            ("PRIORITY_PHONE",2007),
            ("SYSTEM_DIALOG",2008),
            ("KEYGUARD_DIALOG",2009),
            ("SYSTEM_ERROR",2010),
            ("INPUT_METHOD",2011),
            ("INPUT_METHOD_DIALOG",2012),
            ("WALLPAPER",2013),
            ("STATUS_BAR_PANEL",2014),
            ("SECURE_SYSTEM_OVERLAY",2015),
            ("DRAG",2016),
            ("STATUS_BAR_SUB_PANEL",2017),
            ("POINTER",2018),
            ("NAVIGATION_BAR",2019),
            ("VOLUME_OVERLAY",2020),
            ("BOOT_PROGRESS",2021),
            ("INPUT_CONSUMER",2022),
            ("NAVIGATION_BAR_PANEL",2024),
            ("DISPLAY_OVERLAY",2026),
            ("MAGNIFICATION_OVERLAY",2027),
            ("PRESENTATION",2037),
            ("PRIVATE_PRESENTATION",2030),
            ("VOICE_INTERACTION",2031),
            ("ACCESSIBILITY_OVERLAY",2032),
            ("VOICE_INTERACTION_STARTING",2033),
            ("DOCK_DIVIDER",2034),
            ("QS_DIALOG",2035),
            ("SCREENSHOT",2036),
            ("APPLICATION_OVERLAY",2038),
            ("ACCESSIBILITY_MAGNIFICATION_OVERLAY",2039),
            ("NOTIFICATION_SHADE",2040),
            ("STATUS_BAR_ADDITIONAL",2041),
        )
        self.assertEqual(len(expected),48)
        self.assertEqual(len({n for n,_ in expected}),48)
        self.assertEqual(len({v for _,v in expected}),48)
        for name,value in expected:
            for token in (name,str(value)):
                with self.subTest(token=token):
                    result,calls=self.sample(selected=detail(attrs=f"    mAttrs={{ ty={token}}}\n"))
                    self.assertEqual(result["currentType"],name)
                    self.assertEqual(calls,["before","detail","after"])

    def test_exact_decimal_bounds_and_invalid_type_syntax_never_export_token(self):
        for token,expected in (
            ("0","HELD_UNMAPPED_DECIMAL"),("-1","HELD_UNMAPPED_DECIMAL"),
            ("2147483647","HELD_UNMAPPED_DECIMAL"),("-2147483648","HELD_UNMAPPED_DECIMAL"),
            ("2023","HELD_UNMAPPED_DECIMAL"),("2147483648","HELD_TYPE_SYNTAX"),
            ("-2147483649","HELD_TYPE_SYNTAX"),("99999999999","HELD_TYPE_SYNTAX"),
            ("-0","HELD_TYPE_SYNTAX"),("02010","HELD_TYPE_SYNTAX"),("+2010","HELD_TYPE_SYNTAX"),
            ("0x7da","HELD_TYPE_SYNTAX"),("secret.foreign.owner","HELD_TYPE_SYNTAX"),
            ("FOREIGN_UNKNOWN","HELD_UNMAPPED_SYMBOL"),("SYSTEM_ERROR2","HELD_TYPE_SYNTAX"),
        ):
            with self.subTest(token=token):
                result,calls=self.sample(selected=detail(attrs=f"    mAttrs={{ ty={token}}}\n"))
                self.assertEqual(result["currentType"],expected)
                self.assertEqual(calls,["before","detail","after"])


    def test_current_matched_owner_metadata_fixed_classes_only(self):
        for uid,package,expected,expected_uid in (
            ("1000","android","SYSTEM_UID","SYSTEM_UID"),
            ("1000","com.android.systemui","SYSTEMUI","SYSTEM_UID"),
            ("18887","com.android.systemui","SYSTEMUI","OTHER"),
            ("18888","com.google.android.inputmethod.latin","INPUT","OTHER"),
            ("18889","com.android.inputmethod.latin","INPUT","OTHER"),
            ("18890","app.hypou.explore.kmp","OWN","OTHER"),
            ("18891","app.hypou.explore.kmp.test","OTHER","OTHER"),
            ("18892","secret.foreign.owner","OTHER","OTHER"),
            ("2147483647","secret.foreign.owner","OTHER","OTHER"),
        ):
            with self.subTest(uid=uid,package=package):
                result,calls=self.sample(selected=detail(owner=owner_meta(uid,package)))
                self.assertEqual(result["currentOwnerClass"],expected)
                self.assertEqual(result["currentOwnerUidClass"],expected_uid)
                self.assertEqual(result["currentType"],"SYSTEM_ERROR")
                self.assertEqual(calls,["before","detail","after"])

    def test_owner_metadata_malformed_missing_duplicated_or_outside_record_held(self):
        invalid=[
            "",owner_meta("01000"),owner_meta("-1"),owner_meta("2147483648"),
            owner_meta("1000x"),owner_meta("1000","null"),owner_meta("1000","invalid.package/name"),
            owner_meta("1000","com.android.systemui injected"),owner_meta().replace("showForAllUsers=false ",""),
            owner_meta().replace("appop=SYSTEM_ALERT_WINDOW",""),owner_meta()+owner_meta("1000","android"),
        ]
        for line in invalid:
            with self.subTest(line=line):
                result,calls=self.sample(selected=detail(owner=line))
                self.assertEqual(result["currentOwnerClass"],"HELD")
                self.assertEqual(result["currentOwnerUidClass"],"HELD")
                self.assertEqual(result["currentType"],"SYSTEM_ERROR")
                self.assertEqual(calls,["before","detail","after"])
        for selected in (owner_meta()+detail(owner=""),detail(owner="")+owner_meta()):
            result,calls=self.sample(selected=selected)
            self.assertEqual(result["currentOwnerClass"],"HELD")
            self.assertEqual(result["currentOwnerUidClass"],"HELD")
            self.assertEqual(result["currentType"],"SYSTEM_ERROR")
            self.assertEqual(calls,["before","detail","after"])

    def test_owner_class_observation_revoked_when_same_window_fence_fails(self):
        for after in (display("Window{999aaa u0 another PRIVATE_SENTINEL title}"),display(focused="null")):
            result,calls=self.sample(second=after,selected=detail(owner=owner_meta("1000","com.android.systemui")))
            self.assertEqual(result["currentOwnerClass"],"HELD")
            self.assertEqual(result["currentOwnerUidClass"],"HELD")
            self.assertEqual(result["currentType"],"HELD_FOCUS_CHANGED")
            self.assertEqual(calls,["before","detail","after"])
        result,calls=self.sample(display("null"))
        self.assertEqual(result["currentOwnerClass"],"NONE")
        self.assertEqual(result["currentOwnerUidClass"],"NONE")
        self.assertEqual(calls,["before"])

    def test_owner_receipt_parser_rejects_inconsistent_fixed_enums(self):
        for raw in (
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=SYSTEM_UID OWNER_UID=OTHER PHONE_CLASS=OTHER_SYSTEM_PHONE\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=OTHER OWNER_UID=SYSTEM_UID PHONE_CLASS=OTHER_SYSTEM_PHONE\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=NONE OWNER_UID=NONE PHONE_CLASS=OTHER_SYSTEM_PHONE\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=HELD OWNER_UID=OTHER PHONE_CLASS=OTHER_SYSTEM_PHONE\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=HELD_FOCUS_CHANGED OWNER=OWN OWNER_UID=OTHER PHONE_CLASS=OTHER_SYSTEM_PHONE\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=HELD_DETAIL_SHAPE OWNER=SYSTEMUI OWNER_UID=SYSTEM_UID PHONE_CLASS=OTHER_SYSTEM_PHONE\n",
            b"FOCUS=HELD_UNRECOGNIZED APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=SYSTEM_UID OWNER_UID=SYSTEM_UID PHONE_CLASS=OTHER_SYSTEM_PHONE\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=FOREIGN_RAW OWNER_UID=OTHER PHONE_CLASS=OTHER_SYSTEM_PHONE\n",
        ):
            self.assertEqual(monitor.classify(raw)["currentType"],"HELD_GUEST_OUTPUT")
            self.assertEqual(monitor.classify(raw)["currentOwnerClass"],"HELD")

    def test_exact_cts_app_warning_titles_only_same_system_window(self):
        cases=(("UnsupportedDisplaySizeDialog","APP_WARNING_DISPLAY_SIZE"),
               ("UnsupportedCompileSdkDialog","APP_WARNING_COMPILE_SDK"),
               ("DeprecatedTargetSdkVersionDialog","APP_WARNING_TARGET_SDK"),
               ("DeprecatedAbiDialog","APP_WARNING_ABI"))
        for title,expected in cases:
            current=f"Window{{123abc u0 {title}}}"
            for token in ("PHONE","2002"):
                with self.subTest(title=title,token=token):
                    result,calls=self.sample(display(current),selected=detail(current,
                        f"    mAttrs={{ ty={token}}}\n",owner=owner_meta("1000","android")))
                    self.assertEqual(result["currentSystemPhoneClass"],expected)
                    self.assertEqual(result["currentFocus"],"OTHER_TITLE")
                    self.assertEqual(calls,["before","detail","after"])
        for title in ("DeprecatedAbiDialog PRIVATE_SENTINEL","PRIVATE_SENTINEL DeprecatedAbiDialog",
                      "DeprecatedAbiDialogX","unknown PRIVATE_SENTINEL"):
            current=f"Window{{123abc u0 {title}}}"
            result,calls=self.sample(display(current),selected=detail(current,
                "    mAttrs={ ty=PHONE}\n",owner=owner_meta("1000","android")))
            self.assertEqual(result["currentSystemPhoneClass"],"OTHER_SYSTEM_PHONE")
            self.assertEqual(calls,["before","detail","after"])

    def test_phone_title_category_requires_exact_type_owner_package_and_same_window(self):
        current="Window{123abc u0 DeprecatedAbiDialog}"
        for token,meta,expected in (
            ("SYSTEM_ERROR",owner_meta("1000","android"),"NOT_SYSTEM_PHONE"),
            ("PHONE",owner_meta("12345","android"),"NOT_SYSTEM_PHONE"),
            ("PHONE",owner_meta("1000","com.android.systemui"),"OTHER_SYSTEM_PHONE"),
            ("PHONE",owner_meta("1000","secret.foreign.owner"),"OTHER_SYSTEM_PHONE"),
            ("PHONE",owner_meta("01000","android"),"HELD"),
            ("PHONE",owner_meta("1000","android")*2,"HELD"),
            ("PHONE","", "HELD"),
            ("9000",owner_meta("1000","android"),"HELD"),
        ):
            result,calls=self.sample(display(current),selected=detail(current,
                f"    mAttrs={{ ty={token}}}\n",owner=meta))
            self.assertEqual(result["currentSystemPhoneClass"],expected)
            self.assertEqual(calls,["before","detail","after"])
        selected=detail(current,"    mAttrs={ ty=PHONE}\n",owner=owner_meta("1000","android"))
        for after in (display("Window{999aaa u0 DeprecatedAbiDialog}"),display(current,focused="null")):
            result,calls=self.sample(display(current),second=after,selected=selected)
            self.assertEqual(result["currentSystemPhoneClass"],"HELD")
            self.assertEqual(calls,["before","detail","after"])
        result,calls=self.sample(display("null"))
        self.assertEqual(result["currentSystemPhoneClass"],"NONE")
        self.assertEqual(calls,["before"])

    def test_phone_receipt_strict_cross_field_consistency(self):
        for raw in (
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=SYSTEM_UID OWNER_UID=SYSTEM_UID PHONE_CLASS=APP_WARNING_ABI\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=SYSTEMUI OWNER_UID=SYSTEM_UID PHONE_CLASS=OTHER_SYSTEM_PHONE\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=OTHER OWNER_UID=OTHER PHONE_CLASS=NOT_SYSTEM_PHONE\n",
        ):
            self.assertNotEqual(monitor.classify(raw)["currentType"],"HELD_GUEST_OUTPUT")
        for raw in (
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=SYSTEM_UID OWNER_UID=SYSTEM_UID PHONE_CLASS=HELD\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=SYSTEM_ERROR OWNER=SYSTEM_UID OWNER_UID=SYSTEM_UID PHONE_CLASS=APP_WARNING_ABI\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=OTHER OWNER_UID=OTHER PHONE_CLASS=APP_WARNING_ABI\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=SYSTEMUI OWNER_UID=SYSTEM_UID PHONE_CLASS=APP_WARNING_ABI\n",
            b"FOCUS=OTHER_COMPONENT APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=SYSTEM_UID OWNER_UID=SYSTEM_UID PHONE_CLASS=APP_WARNING_ABI\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=PHONE OWNER=SYSTEM_UID OWNER_UID=SYSTEM_UID PHONE_CLASS=RAW_FOREIGN\n",
            b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=HELD_RECHECK OWNER=HELD OWNER_UID=HELD PHONE_CLASS=OTHER_SYSTEM_PHONE\n",
            b"FOCUS=NONE APP=EXPECTED_COMPONENT TYPE=NONE OWNER=NONE OWNER_UID=NONE PHONE_CLASS=HELD\n",
        ):
            self.assertEqual(monitor.classify(raw)["currentType"],"HELD_GUEST_OUTPUT")

    def test_output_parser_rejects_extra_or_unknown_output(self):
        for bad in (b"PRIVATE", b"x"*257, b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=MALICIOUS\n",b"FOCUS=OTHER_TITLE APP=EXPECTED_COMPONENT TYPE=SYSTEM_ERROR\nPRIVATE\n"):
            self.assertEqual(monitor.classify(bad)["currentType"],"HELD_GUEST_OUTPUT")
        with self.assertRaises(ValueError): monitor.guest_script("secret.foreign.owner")

if __name__=="__main__": unittest.main()
