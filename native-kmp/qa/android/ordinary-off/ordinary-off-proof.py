#!/usr/bin/env python3
"""Ordinary debug compile OFF proof; checks one APK's actual manifest and selected Gradle graph."""
import hashlib
import json
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

FLAGS = {
    "hypou.enableStaging":"false",
    "hypou.stagingHost":"",
    "hypou.stagingPublicKey":"",
    "hypou.androidGoogleEnabled":"false",
    "hypou.androidGoogleWebClientId":"",
    "hypou.androidPreviewLinks":"false",
    "hypou.enableVoiceSdk":"false",
    "hypou.androidVoiceEnabled":"false",
    "hypou.androidLiveKitHost":"",
    "hypou.enableFcmSdk":"false",
    "hypou.androidFcmEnabled":"false",
    "hypou.androidFcmExpectedOrigin":"",
    "hypou.androidFcmProjectId":"",
    "hypou.androidFcmExpectedProjectId":"",
    "hypou.androidFcmSenderId":"",
    "hypou.androidFcmAppId":"",
    "hypou.androidFcmExpectedAppId":"",
    "hypou.androidFcmPublicClientKey":"",
}
BOOL = ("HYPOU_STAGING_ENABLED","HYPOU_ANDROID_GOOGLE_ENABLED","HYPOU_ANDROID_PREVIEW_LINKS",
        "HYPOU_ANDROID_VOICE_SDK","HYPOU_ANDROID_VOICE_ENABLED")
STR = ("HYPOU_STAGING_HOST","HYPOU_STAGING_KEY","HYPOU_ANDROID_GOOGLE_WEB_CLIENT_ID","HYPOU_ANDROID_LIVEKIT_HOST")
A = "{http://schemas.android.com/apk/res/android}"

# Exact, byte-identical duplicate reports observed in ordinary100's actual
# debugRuntimeClasspath module-artifact view (run 52483355207).
# Keep every row; any different hash, unrecognized repeat or third row fails.
OBSERVED_IDENTICAL_REPEATS = {
    ("androidx.core", "core", "1.15.0", "core-1.15.0.aar"):
        "432b85a1974076e14b487ece4a28c59a84f1b9efc3fc8be72cd7f05d32055e51",
    ("androidx.credentials", "credentials", "1.5.0", "credentials-1.5.0.aar"):
        "00162f3d0244a42a8b9527f3cc6fb3bf36d655960c65b979bef250e5116f1453",
    ("androidx.fragment", "fragment", "1.5.7", "fragment-1.5.7.aar"):
        "59c74110b99378885ed06242f8a26da305ea4dca53ed60163540dd0e2e3c6675",
}

def unique_object(items):
    out = {}
    for key,value in items:
        assert key not in out, "Duplicate receipt key"
        out[key]=value
    return out

def verify(manifest, receipt, config):
    assert set(receipt)=={"properties","artifacts"} and receipt["properties"]==FLAGS
    rows=receipt["artifacts"]
    assert isinstance(rows,list) and rows
    keys={}
    repeat_count=0
    for row in rows:
        assert set(row)=={"group","module","version","file","sha256"}
        assert all(isinstance(row[k],str) and row[k] for k in row)
        assert re.fullmatch(r"[0-9a-f]{64}",row["sha256"])
        assert "/" not in row["file"] and chr(92) not in row["file"]
        key=tuple(row[k] for k in ("group","module","version","file"))
        if key in keys:
            assert key in OBSERVED_IDENTICAL_REPEATS and keys[key]==(row["sha256"],1) \
                and row["sha256"]==OBSERVED_IDENTICAL_REPEATS[key], "Unexpected or conflicting duplicate resolved artifact"
            keys[key]=(row["sha256"],2)
            repeat_count+=1
        else:
            keys[key]=(row["sha256"],1)
        g,m=row["group"],row["module"]
        assert not (g=="io.livekit" or g.startswith("io.livekit.") or g=="io.github.webrtc-sdk"
                    or g=="com.google.firebase" or g.startswith("com.google.firebase.")
                    or (g,m)==("com.github.davidliu","audioswitch")
                    or (g,m)==("com.google.android.gms","play-services-cloud-messaging")), "Optional SDK resolved"
    for name in BOOL:
        assert re.findall(r"\bboolean\s+"+name+r"\s*=\s*([^;]+);",config)==["false"], "OFF BuildConfig mismatch"
    for name in STR:
        assert re.findall(r"\bString\s+"+name+r"\s*=\s*([^;]+);",config)==['""'], "Provider config not blank"
    # The reviewed original adapter has no app FCM host fields/settings entry.
    assert not re.search(r"\bHYPOU_ANDROID_FCM_[A-Z0-9_]+\b",config), "Unexpected FCM host config"
    root=ET.fromstring(manifest)
    assert root.tag=="manifest" and root.get("package")=="app.hypou.nativepreview"
    app=root.find("application")
    assert app is not None and app.get(A+"allowBackup")=="false" and app.get(A+"usesCleartextTraffic")=="false"
    permissions={e.get(A+"name") for e in root if e.tag.startswith("uses-permission")}
    assert not permissions.intersection({"android.permission.POST_NOTIFICATIONS","android.permission.CAMERA",
        "android.permission.FOREGROUND_SERVICE","android.permission.FOREGROUND_SERVICE_MICROPHONE",
        "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION","com.google.android.c2dm.permission.RECEIVE"}), "Optional capability"
    # RECORD_AUDIO is an existing ordinary chat-note permission, not proof of LiveKit.
    components={e.get(A+"name","") for e in app if e.tag in {"service","receiver","provider","activity","activity-alias"}}
    assert not any(x.startswith(("io.livekit.","com.google.firebase.","org.webrtc.","livekit.org.webrtc.")) for x in components)
    actions={e.get(A+"name") for e in root.iter("action")}
    assert not actions.intersection({"com.google.android.c2dm.intent.RECEIVE","com.google.firebase.MESSAGING_EVENT"})
    metadata=[e.get(A+"name","") for e in app.findall("meta-data")]
    assert len(metadata)==len(set(metadata)) and not any(x.startswith("firebase_") for x in metadata)
    return {"scope":"ordinary-android-compile-off","artifactRows":len(rows),"uniqueArtifactRows":len(keys),
            "identicalRepeatedArtifactRows":repeat_count,"manifestVerified":True,
            "voiceSdkResolved":False,"fcmSdkResolved":False,"staging":False,"providerConfig":False,
            "appLaunchedByThisCheck":False}

def sha(path):
    with pathlib.Path(path).open("rb") as stream:
        return hashlib.file_digest(stream,"sha256").hexdigest()

def main():
    manifest,resolved,config,apk=map(pathlib.Path,sys.argv[1:])
    receipt=json.loads(resolved.read_text(),object_pairs_hook=unique_object)
    result=verify(manifest.read_bytes(),receipt,config.read_text())
    result.update(manifestSha256=sha(manifest),resolutionSha256=sha(resolved),
                  buildConfigSha256=sha(config),apkSha256=sha(apk))
    print(json.dumps(result,sort_keys=True))

if __name__=="__main__":
    main()
