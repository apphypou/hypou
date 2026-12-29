#!/usr/bin/env python3
"""Synthetic test of actual ordinary proof checker, no APK, Android or provider."""
import copy
import pathlib
import sys
import xml.etree.ElementTree as ET

# Import source only, no pycache or artifact writes.
src=pathlib.Path(__file__).with_name("ordinary-off-proof.py").read_text()
ns={"__name__":"ordinary_off_test_import"}
exec(compile(src,"ordinary-off-proof.py","exec"),ns)
verify=ns["verify"]; flags=ns["FLAGS"]; a=ns["A"]
root=ET.Element("manifest",{"package":"app.hypou.nativepreview"})
ET.SubElement(root,"uses-permission",{a+"name":"android.permission.RECORD_AUDIO"})
app=ET.SubElement(root,"application",{a+"allowBackup":"false",a+"usesCleartextTraffic":"false"})
cfg="\n".join(["public static final boolean "+n+" = false;" for n in ns["BOOL"]]+
                ["public static final String "+n+' = "";' for n in ns["STR"]])
def row(g,m):
    return dict(group=g,module=m,version="1",file=m+".aar",sha256="0"*64)
receipt=dict(properties=copy.deepcopy(flags),artifacts=[row("androidx.credentials","credentials"),row("com.google.android.gms","play-services-tasks")])
def expect(xml,body,config,valid):
    try:
        verify(ET.tostring(xml),body,config)
        good=True
    except AssertionError:
        good=False
    assert good==valid
    return 1
total=expect(root,receipt,cfg,True)
for flag,bad in [("hypou.enableVoiceSdk","true"),("hypou.enableFcmSdk","true"),("hypou.androidFcmEnabled","true"),
                  ("hypou.androidVoiceEnabled","true"),("hypou.androidFcmPublicClientKey","unexpected"),("hypou.stagingHost","unexpected")]:
    r=copy.deepcopy(receipt);r["properties"][flag]=bad;total+=expect(root,r,cfg,False)
for g,m in [("io.livekit","livekit-android"),("io.github.webrtc-sdk","android-prefixed"),("com.github.davidliu","audioswitch"),
            ("com.google.firebase","firebase-messaging"),("com.google.android.gms","play-services-cloud-messaging")]:
    r=copy.deepcopy(receipt);r["artifacts"].append(row(g,m));total+=expect(root,r,cfg,False)
r=copy.deepcopy(receipt);r["artifacts"].append(copy.deepcopy(r["artifacts"][0]));total+=expect(root,r,cfg,False)
for changed in [cfg.replace("HYPOU_ANDROID_VOICE_SDK = false","HYPOU_ANDROID_VOICE_SDK = true"),
                cfg.replace('HYPOU_STAGING_KEY = ""','HYPOU_STAGING_KEY = "unexpected"'),
                cfg+'\npublic static final boolean HYPOU_ANDROID_FCM_SDK = false;']:
    total+=expect(root,receipt,changed,False)
for key in ("android.permission.POST_NOTIFICATIONS","android.permission.CAMERA","android.permission.FOREGROUND_SERVICE_MICROPHONE"):
    item=ET.SubElement(root,"uses-permission",{a+"name":key})
    total+=expect(root,receipt,cfg,False);root.remove(item)
for kind,name in [("provider","com.google.firebase.provider.FirebaseInitProvider"),
                  ("receiver","com.google.firebase.iid.FirebaseInstanceIdReceiver"),
                  ("service","io.livekit.android.room.track.screencapture.ScreenCaptureService")]:
    item=ET.SubElement(app,kind,{a+"name":name})
    total+=expect(root,receipt,cfg,False);app.remove(item)
# Every allowlisted duplicate must retain the actual observed bytes and at
# most two reports; all unknown, differing, and third reports remain invalid.
for key,digest in ns["OBSERVED_IDENTICAL_REPEATS"].items():
    exact=dict(zip(("group","module","version","file"),key),sha256=digest)
    r=copy.deepcopy(receipt);r["artifacts"] += [exact,copy.deepcopy(exact)]
    total+=expect(root,r,cfg,True)
    proof=verify(ET.tostring(root),r,cfg)
    assert proof["artifactRows"]==4 and proof["uniqueArtifactRows"]==3 and proof["identicalRepeatedArtifactRows"]==1
    conflicting=copy.deepcopy(r);conflicting["artifacts"][-1]["sha256"]="f"*64
    total+=expect(root,conflicting,cfg,False)
    conflicting["artifacts"][-2]["sha256"]="f"*64
    total+=expect(root,conflicting,cfg,False)
    conflicting["artifacts"][-1]["sha256"]=digest
    total+=expect(root,conflicting,cfg,False)
    third=copy.deepcopy(r);third["artifacts"].append(copy.deepcopy(exact))
    total+=expect(root,third,cfg,False)
print("PASS",total,"synthetic ordinary OFF-proof checker cases; no actual APK/provider.")
