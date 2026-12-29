#!/usr/bin/env python3
"""Synthetic receipts exercise the proof checker, not Android or a provider."""
import copy
import json
import pathlib
import re
import subprocess
import tempfile
import xml.etree.ElementTree as ET

proof = pathlib.Path(__file__).with_name("optional-sdk-manifest-proof.py")
src = proof.read_text()
# The separately reviewed official AAR digest list is the proof checker's pin set.
pins = re.findall(r'require\("([^"]+)","([^"]+)","([0-9a-f]{64})"\)', src)
assert len(pins) == 10
ns = "{http://schemas.android.com/apk/res/android}"


def fixture(directory, variant):
    xml = ET.Element("manifest", {"package": "app.hypou.nativepreview"})
    permissions = ["RECORD_AUDIO"] + (["POST_NOTIFICATIONS"] if variant == "fcm" else [])
    for p in permissions:
        ET.SubElement(xml, "uses-permission", {ns + "name": "android.permission." + p})
    app = ET.SubElement(xml, "application", {ns+"allowBackup":"false", ns+"usesCleartextTraffic":"false"})
    if variant == "fcm":
        for k in ("firebase_messaging_auto_init_enabled", "firebase_analytics_collection_enabled",
                  "firebase_data_collection_default_enabled", "firebase_messaging_notification_delegation_enabled",
                  "firebase_messaging_installation_id_enabled"):
            ET.SubElement(app, "meta-data", {ns+"name":k, ns+"value":"false"})
    expected = pins[:4] if variant == "voice" else pins[4:]
    records = []
    for coord, version, sha in expected:
        group, module = coord.split(":")
        records.append({"group":group, "module":module, "version":version, "file":module+"-"+version+".aar", "sha256":sha})
    cfg = "\n".join(["public static final boolean "+n+" = false;" for n in
                     ("HYPOU_STAGING_ENABLED","HYPOU_ANDROID_GOOGLE_ENABLED","HYPOU_ANDROID_PREVIEW_LINKS","HYPOU_ANDROID_VOICE_ENABLED")]
                    + ["public static final String "+n+' = "";' for n in
                       ("HYPOU_STAGING_HOST","HYPOU_STAGING_KEY","HYPOU_ANDROID_GOOGLE_WEB_CLIENT_ID","HYPOU_ANDROID_LIVEKIT_HOST")]
                    + ["public static final boolean HYPOU_ANDROID_VOICE_SDK = "+str(variant=="voice").lower()+";"])
    return xml, app, records, cfg


def check(directory, variant, xml, records, cfg, should_accept, label):
    manifest=directory/"manifest.xml"; receipt=directory/"resolved.json"; config=directory/"BuildConfig.java"
    ET.ElementTree(xml).write(manifest)
    receipt.write_text(json.dumps(records))
    config.write_text(cfg)
    result=subprocess.run(["python3",str(proof),variant,str(manifest),str(receipt),str(config)],
                          text=True,capture_output=True)
    assert (result.returncode==0)==should_accept, (variant,label,result.stdout,result.stderr)


total=0
for variant in ("voice","fcm"):
    with tempfile.TemporaryDirectory() as tmp:
        d=pathlib.Path(tmp)
        xml, app, rows, cfg=fixture(d,variant)
        check(d,variant,xml,rows,cfg,True,"exact single artifact per critical coordinate");total+=1
        cases=[
            ("duplicate exact AAR", rows+[copy.deepcopy(rows[0])]),
            ("conflicting foreign AAR same coordinate/version",rows+[dict(rows[0],file="unexpected.aar",sha256="0"*64)]),
            ("unexpected extra jar same coordinate/version",rows+[dict(rows[0],file="unexpected.jar")]),
            ("wrong selected version", [dict(rows[0],version="0.0.0")]+rows[1:]),
            ("wrong original SHA", [dict(rows[0],sha256="0"*64)]+rows[1:]),
            ("missing critical artifact", rows[1:]),
        ]
        for label, changed in cases:
            check(d,variant,xml,changed,cfg,False,label);total+=1
        other=pins[4] if variant=="voice" else pins[0]
        group,module=other[0].split(":")
        check(d,variant,xml,rows+[{"group":group,"module":module,"version":other[1],
                                  "file":module+".aar","sha256":other[2]}],cfg,False,"other SDK present");total+=1
        receiver=ET.SubElement(app,"receiver",{ns+"name":"com.google.firebase.iid.FirebaseInstanceIdReceiver"})
        check(d,variant,xml,rows,cfg,False,"message receiver present");total+=1
        app.remove(receiver)
        check(d,variant,xml,rows,cfg.replace("HYPOU_STAGING_ENABLED = false","HYPOU_STAGING_ENABLED = true"),
              False,"runtime staging accidentally enabled");total+=1
        check(d,variant,xml,rows,cfg.replace('HYPOU_STAGING_KEY = ""','HYPOU_STAGING_KEY = "synthetic-placeholder"'),
              False,"provider config accidentally supplied");total+=1
        if variant=="fcm":
            item=next(e for e in app.findall("meta-data") if e.get(ns+"name")=="firebase_messaging_notification_delegation_enabled")
            item.set(ns+"value","true")
            check(d,variant,xml,rows,cfg,False,"notification delegation enabled");total+=1
print(f"PASS {total} synthetic SDK-proof cases (including duplicate-exact and conflicting foreign AAR for both variants). No actual APK or provider.")
