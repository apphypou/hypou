"""Isolated real gateway synthetic Android/JVM tests; not an ordinary Android gate."""
import hashlib,json,os,re,sys,xml.etree.ElementTree as ET
from pathlib import Path

BRANCH="refs/heads/kmp-native/android-read-receipt-unit-diagnostic"
PARENT="1c353c3000a8f3be2f83f2c71ebe344e730e9b36"
SCOPE="optional-android-read-receipt-outcome-synthetic-unit"
EXPECTED={
    "app.hypou.comms.AndroidBulkArchiveTest": [
        "actualGatewayScopeAndReceiptThroughSyntheticTransport",
        "ambiguousReceiptStopsRemainderWithConfirmedCount",
        "deniedWriteNeverUsesReadAsSuccessOrTouchesFollowingRows",
        "lostReceiptOnlyReadsAndConfirmsNeverReplays",
        "malformedOrForeignReceiptNeverDispatchesWrite",
        "oneWritePerUnarchivedRowAndNoWriteForExistingReceipt",
        "partialHttpReadNeverWrites",
        "routeRetirementAfterWriteStopsReadAndFurtherWrites",
        "selectsUniqueVisibleIdsAndBoundsSelection"
    ],
    "app.hypou.comms.AndroidChatTextRecoveryTest": [
        "absentCaptureCannotClaimErasureAndStaleCaptureCannotEraseNewerScope",
        "attemptedTextRestoresOnlySameScopeAndExactRequestAcrossRecreation",
        "authoritativeDenialBeforeAdmissionRetiresExactPersistedAttempt",
        "capturedSessionDriftRefusesBeforeGatewayRead",
        "epochFlipAtDeniedStatusIsNotAuthoritative",
        "epochFlipAtOpenOrBodyAcquisitionNeverWritesOrRequestsStatus",
        "epochFlipBetweenInitialIdentityAndIoPreventsConnectionOpening",
        "exactDiscardCannotClearNewOrOtherAttempt",
        "exactReadBeforeExplicitRetryAvoidsDuplicateSendIfAlreadyConfirmed",
        "failedErasureBlocksOldLeaseAndRequiresActualDeletionBeforeNewAdmission",
        "foreignMalformedPartialOrWrongSessionNeverDispatches",
        "logoutRetiresGenerationAndOldWriterCannotRecreate",
        "malformedOversizedAndForeignRecordsFailClosed",
        "preAdmissionDenialForeignPersistedScopeNeverErased",
        "providerSessionChangeAfterStatusIsNotDenialButSameSessionIs",
        "reducerRestoreRequiresTermsAndNeverPreparesDifferentRequest",
        "sameOwnerNewSessionAndDifferentOwnerCannotRestorePriorText",
        "unconfirmedExplicitAttemptWritesOnceAndOnlyReadsAfterLostResponse"
    ],
    "app.hypou.comms.AndroidMissedCallReaderTest": [
        "boundedUtf8AndActualTimeOrdering",
        "duplicateUnorderedMalformedOrOverLimitCallsFailClosed",
        "exactReadsOnlyCalleeMissedDeclinedAndUniquePublicNames",
        "foreignOutgoingOrLiveRowsNeverReturnOrFetchPublicProfiles",
        "gatewayRequiresHttp200BeforeReadingHistoryBody",
        "nullOrBlankPublicNameIsGenericNotInvented",
        "partialProfileLookupDoesNotPublishCallsOrInventNames",
        "profileForeignDuplicateOrMalformedRowsFailClosed",
        "retiredRouteNeverDispatchesOrPublishesStaleRows",
        "strictGrammarRejectsLenientDuplicateAndEscapedEquivalentFields",
        "transportFailureCannotMasqueradeAsEmptyHistory",
        "trulyEmptyCallsNeverFetchProfiles",
        "validJsonEscapedNamesAndWhitespaceStillWork"
    ],
    "app.hypou.comms.AndroidMessageReadOutcomeTest": [
        "confirmed401And403AreTypedOnlyOnExactCurrentMessageRead",
        "emptyAndCanonicalSuccessfulRowsStayAllowedWithoutExtraFetches",
        "explicitAndInFlightCancellationNeverBecomeDenied",
        "injectedChatReadDeniedExceptionRemainsExceptionalNotHttpOutcome",
        "legacyMessagesApisStillThrowForConfirmedDenial",
        "malformedSuccessfulPayload404500AndTimeoutRemainDistinctFailures",
        "preexistingWrongCredentialFenceRefusesBeforeNetworkFixture",
        "routeAndHeadRetirementBeforeOrDuringDeniedResponseAreCancellation",
        "staleDifferentOwnerAndSameOwnerCredentialReplacementNeverBecomeDenied",
        "successfulPayloadRetiredDuringBodyReadIsNotAllowedOrDenied",
        "termsRemainSeparateLegacyReadBeforeMessageOutcomeAndNeverWrite",
        "tokenRotationWithinSameOwnerSessionCannotAuthorizeOldBearerDenial"
    ],
    "app.hypou.comms.AndroidReadReceiptOutcomeTest": [
        "rejected503ReceiptIsTypedWithOrWithoutLegacyScreenFence",
        "authenticated401And403StayDistinctFromOtherRejectedReceiptStatus",
        "invalidAndNonfinalStatusRemainExceptionalNotHttpRejection",
        "successful204And200RequireSamePayloadBoundaryAndNeverRetry",
        "legacyReadAndScopedReadStillThrowForExpectedHttpFailures",
        "staleRouteAndHeadBeforeDispatchOpenNoConnection",
        "routeHeadAndCredentialRetirementDuringStatusNeverReturnAnOutcome",
        "routeOnlyFenceRetirementAfterIoBeforeCallerResumeCannotReturnAResult",
        "successfulBodyRetirementCannotConfirmReceipt",
        "injectedTransportAndDenialExceptionsRemainExceptional",
        "explicitAndInflightCancellationCannotBecomeReceiptResult"
    ]
}
NEW="app.hypou.comms.AndroidReadReceiptOutcomeTest"
MAX_XML=1_000_000

def require(ok):
    if not ok: raise ValueError("synthetic gateway gate held")

def source_identity(env):
    src=env.get("GITHUB_SHA","");run=env.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",src) and src!=PARENT and
            re.fullmatch("[1-9][0-9]{0,20}",run) and env.get("GITHUB_RUN_ATTEMPT")=="1" and
            env.get("GITHUB_REPOSITORY")=="apphypou/hypou" and env.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"source":src,"parent":PARENT,"runId":run,"runAttempt":"1",
            "scope":SCOPE,"task":":feature-comms:testDebugUnitTest","diagnosticOnly":True,
            "ordinaryGateValidated":False,"fullAndroidValidated":False,"screenActivated":False,
            "trancheBActivationAllowed":False,"provider":False,"production":False,
            "staging":False,"emulator":False,"physical":False,"legacyExpected":52,"newExpected":11,
            "receiptKind":"derived-local-exact-Gradle-XML-fixed-statuses"}

def no_symlinks(p):
    return not any(q.is_symlink() for q in (p,*p.parents))

def checked_file(p,maximum):
    require(no_symlinks(p) and p.is_file() and 0<p.stat().st_size<=maximum)
    raw=p.read_bytes()
    require(0<len(raw)<=maximum)
    return raw

def digest(raw): return hashlib.sha256(raw).hexdigest()
def unique_object(pairs):
    result={}
    for key,val in pairs:
        require(key not in result);result[key]=val
    return result

def bind_off(p,apk):
    raw=checked_file(p,200_000)
    j=json.loads(raw,object_pairs_hook=unique_object)
    require(isinstance(j,dict) and j.get("scope")=="ordinary-android-compile-off" and
            j.get("manifestVerified") is True and j.get("artifactRows")==110 and j.get("uniqueArtifactRows")==107 and j.get("identicalRepeatedArtifactRows")==3 and all(j.get(k) is False for k in
            ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    require(no_symlinks(apk) and apk.is_file() and apk.stat().st_size>0)
    with apk.open("rb") as f: app=hashlib.file_digest(f,"sha256").hexdigest()
    require(j.get("apkSha256")==app and all(re.fullmatch("[0-9a-f]{64}",j.get(k,"")) for k in
            ("manifestSha256","resolutionSha256","buildConfigSha256")))
    return digest(raw),app

def blank(cls):
    return {"class":cls,"expected":len(EXPECTED[cls]),"xmlStatus":"NOT_OBSERVED","rawSha256":None,
            "cases":{name:"NOT_OBSERVED" for name in EXPECTED[cls]},"passed":0,"failed":0,"skipped":0,"missing":len(EXPECTED[cls])}

def parse_xml(raw,cls):
    j=blank(cls);j["xmlStatus"]="HELD";j["rawSha256"]=digest(raw) if raw else None
    try:
        require(type(raw) is bytes and 0<len(raw)<=MAX_XML and b"<!DOCTYPE" not in raw and b"<!ENTITY" not in raw)
        suite=ET.fromstring(raw)
        require(suite.tag=="testsuite" and suite.get("name")==cls)
        counts={}
        for k in ("tests","failures","errors","skipped"):
            n=suite.get(k,"")
            require(re.fullmatch("0|[1-9][0-9]?",n));counts[k]=int(n)
        cases=suite.findall("testcase")
        require(list(suite.iter("testcase"))==cases and len(cases)==counts["tests"]<=len(EXPECTED[cls]))
        observed={}
        totals={"failures":0,"errors":0,"skipped":0}
        for c in cases:
            n=c.get("name")
            require(n in j["cases"] and n not in observed and c.get("classname")==cls)
            direct=[x.tag for x in c if x.tag in ("failure","error","skipped")]
            allstate=[x.tag for x in c.iter() if x.tag in ("failure","error","skipped")]
            require(direct==allstate and len(direct)<=1)
            if direct:
                a=direct[0];totals[{"failure":"failures","error":"errors","skipped":"skipped"}[a]]+=1
                observed[n]={"failure":"FAILED","error":"FAILED","skipped":"SKIPPED"}[a]
            else:observed[n]="PASSED"
        require(all(totals[k]==counts[k] for k in totals))
        require(all(len(list(suite.iter(k)))==totals[v] for k,v in
                    (("failure","failures"),("error","errors"),("skipped","skipped"))))
        j["cases"].update(observed)
        j["passed"]=sum(v=="PASSED" for v in observed.values())
        j["failed"]=sum(v=="FAILED" for v in observed.values())
        j["skipped"]=sum(v=="SKIPPED" for v in observed.values())
        j["missing"]=j["expected"]-len(observed)
        j["xmlStatus"]="EXACT_SET" if j["missing"]==0 else "PARTIAL_SET"
        return j
    except (ValueError,ET.ParseError,TypeError):return j

def summarize(identity,off,gradle_ok,rows,inventory_exact):
    require(set(rows)==set(EXPECTED))
    legacy=sum(r["passed"] for c,r in rows.items() if c!=NEW)
    new=rows[NEW]["passed"]
    counts={k:sum(row[k] for row in rows.values()) for k in ("passed","failed","skipped","missing")}
    require(sum(counts.values())==63)
    valid=bool(off is not None and gradle_ok and inventory_exact and legacy==52 and new==11 and
               all(r["xmlStatus"]=="EXACT_SET" for r in rows.values()) and counts=={"passed":63,"failed":0,"skipped":0,"missing":0})
    return {**identity,"offVerified":off is not None,"offReceiptSha256":off[0] if off else None,
            "offlineAppSha256":off[1] if off else None,"gradleResult":"EXIT_ZERO" if gradle_ok else "EXIT_NONZERO",
            "xmlFileInventoryExact":inventory_exact,"legacyObservedPasses":legacy,"newObservedPasses":new,
            "counts":counts,"classes":[rows[c] for c in EXPECTED],"valid":valid,
            "result":"SYNTHETIC_READ_RECEIPT_UNIT_63_EXACT_PASS" if valid else "HELD_SYNTHETIC_READ_RECEIPT_UNIT"}

def main(argv):
    require(len(argv)==1 and argv[0] in ("0","1"))
    identity=source_identity(os.environ)
    root=Path(os.environ["RUNNER_TEMP"])/"hypou-read-receipt-unit-proof"
    require(root.is_absolute() and no_symlinks(root) and root.is_dir())
    out=root/"read-receipt-unit.json"
    require(not out.exists() and not out.is_symlink())
    try:off=bind_off(root/"ordinary-off.json",Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk"))
    except (ValueError,OSError,TypeError,AttributeError):off=None
    xml=Path("feature-comms/build/test-results/testDebugUnitTest")
    files=[]
    if no_symlinks(xml) and xml.is_dir(): files=sorted(xml.glob("TEST-*.xml"))
    expected_names={"TEST-"+cls+".xml" for cls in EXPECTED}
    inventory_exact={p.name for p in files}==expected_names and len(files)==len(EXPECTED)
    rows={cls:blank(cls) for cls in EXPECTED}
    for cls in EXPECTED:
        p=xml/("TEST-"+cls+".xml")
        try:rows[cls]=parse_xml(checked_file(p,MAX_XML),cls)
        except (ValueError,OSError):pass
    j=summarize(identity,off,argv[0]=="0",rows,inventory_exact)
    with out.open("x",encoding="utf-8") as file:
        json.dump(j,file,sort_keys=True,separators=(",",":"));file.write("\n")
    print(j["result"],"legacy",j["legacyObservedPasses"],"/52; new",j["newObservedPasses"],"/11; ordinary unchanged.")
    return 0 if j["valid"] else 2
if __name__=="__main__":
    try:sys.exit(main(sys.argv[1:]))
    except (ValueError,OSError,KeyError,TypeError,AttributeError):
        print("HELD_SYNTHETIC_READ_RECEIPT_UNIT");sys.exit(2)
