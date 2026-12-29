#!/usr/bin/env python3
"""Check actual APK manifest output and exact SDK resolution; never install or open APK."""
import json
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

variant, manifest, receipt, build_config = sys.argv[1:]
assert variant in {"voice", "fcm"}
a = "{http://schemas.android.com/apk/res/android}"
xml = ET.parse(manifest).getroot()
assert xml.tag == "manifest" and xml.get("package") == "app.hypou.nativepreview"
app = xml.find("application")
assert app is not None
assert app.get(a+"allowBackup") == "false" and app.get(a+"usesCleartextTraffic") == "false"
permissions = {e.get(a+"name") for e in xml if e.tag.startswith("uses-permission")}
components = {e.get(a+"name") for e in app if e.tag in {"service","receiver","provider","activity","activity-alias"}}
actions = {e.get(a+"name") for e in xml.iter("action")}
all_metadata = {}
for e in app.findall("meta-data"):
    key = e.get(a+"name"); value=e.get(a+"value")
    assert key not in all_metadata, f"duplicate metadata {key}"
    all_metadata[key]=value
assert "android.permission.CAMERA" not in permissions
assert "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION" not in permissions
assert "io.livekit.android.room.track.screencapture.ScreenCaptureService" not in components
assert "com.google.firebase.provider.FirebaseInitProvider" not in components
assert "com.google.firebase.iid.FirebaseInstanceIdReceiver" not in components
assert "com.google.firebase.messaging.FirebaseMessagingService" not in components
assert "com.google.android.c2dm.intent.RECEIVE" not in actions
assert "com.google.firebase.MESSAGING_EVENT" not in actions
rows=json.loads(pathlib.Path(receipt).read_text())
assert isinstance(rows,list) and rows
by={}
for row in rows:
    assert re.fullmatch(r"[0-9a-f]{64}",row["sha256"])
    by.setdefault(f'{row["group"]}:{row["module"]}',[]).append(row)
def require(coordinate,version,digest):
    found=by.get(coordinate,[])
    # Exact original artifact receipt: a correct AAR cannot mask duplicate or
    # foreign artifacts for the same Maven coordinate, even at the same version.
    assert len(found)==1, f"missing/duplicate critical artifact {coordinate}"
    row=found[0]
    assert row["version"]==version, f"unresolved/unexpected version {coordinate}"
    assert row["file"].endswith(".aar") and row["sha256"]==digest, f"unexpected original AAR bytes {coordinate}"
if variant=="voice":
    assert "android.permission.RECORD_AUDIO" in permissions
    assert "android.permission.FOREGROUND_SERVICE" not in permissions
    require("io.livekit:livekit-android","2.32.0","716cc74675800ed288a12a52e456c0773e8676a4c44cb56bd2aef29ccc178a76")
    require("io.livekit:livekit-ffi-android","0.13.2","609596d670d175819bdcdb4874f3281885f39b1512765399f142e68026a5b0fb")
    require("io.github.webrtc-sdk:android-prefixed","150.7871.10","7f397209478d71e922b8d7458449899bf1e205ac11dead655d5807468878cd55")
    require("com.github.davidliu:audioswitch","039a35aefab7747c557242fa216c9ea11743b604","c8240221daa9a96d4ea01a4dc6f6f6b10b4903d2a71f9b57f838bdfeb6c3fcbc")
    assert "com.google.firebase:firebase-messaging" not in by
else:
    assert "android.permission.POST_NOTIFICATIONS" in permissions
    for name in ("firebase_messaging_auto_init_enabled","firebase_analytics_collection_enabled",
                 "firebase_data_collection_default_enabled","firebase_messaging_notification_delegation_enabled",
                 "firebase_messaging_installation_id_enabled"):
        assert all_metadata.get(name)=="false", f"gate missing {name}"
    require("com.google.firebase:firebase-messaging","26.0.3","ba602eaf3086ec20423470d32936899e00ce18ef981bf64c658c7a6c0869a886")
    require("com.google.firebase:firebase-common","23.0.0","f8595dd404aa37bb4a92824ffd7b0325428432079ce4908ea3f97af1c6b33f0f")
    require("com.google.firebase:firebase-installations","20.0.0","30b9c50a81e706bbe7fcac0f112a11cb151afd74f339b522631b8fd2b485e82e")
    require("com.google.firebase:firebase-components","20.0.0","1a39e0a88fe34ee4c911cb10da88488c487714692cbdfacac6015ddeffa0029b")
    require("com.google.android.gms:play-services-tasks","18.4.1","e8e3a012e50209f80ce2d988ad3b31927d20fee155d0b6538859bc0d903673d2")
    require("com.google.android.gms:play-services-cloud-messaging","17.4.0","c525314ab50fb6bb915da1dab99ea71b45fdb2aeb5ea6b857e7b9562ebbb8c85")
    assert "io.livekit:livekit-android" not in by
cfg=pathlib.Path(build_config).read_text()
for name in ["HYPOU_STAGING_ENABLED","HYPOU_ANDROID_GOOGLE_ENABLED","HYPOU_ANDROID_PREVIEW_LINKS","HYPOU_ANDROID_VOICE_ENABLED"]:
    assert re.search(r"\bboolean\s+"+name+r"\s*=\s*false\s*;",cfg),f"runtime gate not false: {name}"
for name in ["HYPOU_STAGING_HOST","HYPOU_STAGING_KEY","HYPOU_ANDROID_GOOGLE_WEB_CLIENT_ID","HYPOU_ANDROID_LIVEKIT_HOST"]:
    assert re.search(r"\bString\s+"+name+r'\s*=\s*""\s*;',cfg),f"unexpected provider config: {name}"
assert re.search(r"\bboolean\s+HYPOU_ANDROID_VOICE_SDK\s*=\s*"+("true" if variant=="voice" else "false")+r"\s*;",cfg)
print(json.dumps({"variant":variant,"mergedApkManifestVerified":True,"resolvedSdkAarsVerified":True,
                  "runtimeStaging":False,"providerConfig":False,"deviceInstalled":False,"appLaunched":False,
                  "providerActivity":False,"sdkDeliveryOrCallVerified":False},indent=2))
