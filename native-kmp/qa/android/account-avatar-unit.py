"""Isolated actual Android profile-avatar synthetic JVM tests; not an ordinary Android gate."""
import hashlib,json,os,re,sys,xml.etree.ElementTree as ET
from pathlib import Path

BRANCH="refs/heads/kmp-native/android-account-avatar-diagnostic"
PARENT="47fd81774a7418f496277c0a8107f14e0a287e96"
SCOPE="optional-android-account-avatar-unit"
EXPECTED={"app.hypou.account.AndroidLogoutParityTest":["exactGlobal204OnlyAfterEveryKnownPushDetach","actualPreHeaderNetworkFailureFallsBackLocallyOnlyAfterDetach","everyNon204HttpResponseRetainsSessionAndNeverFallsBack","unconfirmedDetachNeverAllowsFallbackAndRetainsJournal","httpDenialWithBrokenChannelAndMalformed204HeadersNeverFallback","tlsProtocolGenericIoAndSecurityErrorsNeverFallback","cancellationDuringGlobalRequestPropagatesAndNeverClears","lateNetworkFailureCannotClearForeignOrSameOwnerReplacementSession","exactRouteRetirementAndOldLeaseNeverRearmDuringResponse","routeRetiredOrForeignOwnerCannotStartPushOrRemoteRequest","controllerActualLocalOnlyReceiptDoesNotClaimOtherDevicesRevoked","incompleteAccountCanLocallyLogoutOnlyFromItsExactVisiblePage","secondOrLegacyDetachFailureRetainsUnconfirmedRecordAndNeverRevokes","foreignPushJournalsAreNeverDetachedOrClearedByLocalFallback","retiredRefreshSuccessCannotChangeVaultOrDispatchSecurityAction","retiredRefreshUnauthorizedCannotClearVaultOrDispatchSecurityAction","committedLocalClearAfterRetirementReconcilesWithoutOldReceiptOrReplacementMutation","currentCleanupFailureAfterCommittedClearNeverLeavesPrivateScreenOrClaimsSuccess","legacyGenericWireNetworkFailureCannotFallbackEvenWithPermissiveClassifier"],"app.hypou.account.AccountTest":["localCredentialComparisonNeverRefreshesOrReturnsForeignSession","pushOptInRefusesInvalidInputOrMissingSecureSlot","pushRetryStoresBeforeRpcAndLogoutRemovesFirst","pushRotationRejectsInconclusiveReceiptAndPreservesOldSlot","pushJournalNeverReboundOrClearedByForeignMember","pushMalformedStoredRecordFailsBeforeAnyRequest","passwordRulesAndOtpMatchSource","signupReservedDomainsMatchLegacyAndNeverTouchTransport","resendAcknowledgementIsNotSetOnFailureOrUnrelatedActions","badSignupMakesNoRequests","duplicateSignupHasNoSessionOrResend","signupReceiptRequiresCode","switchClearsPreviousIdentityAndRefreshesOnlySameUser","refreshRejectsIdentityChange","transientRefreshFailurePreservesSession","recoveryTokenNeverAuthenticatesBeforePasswordReceipt","profileEditorCopyTracksConfirmedProfileNotNavigationCallback","signupVerificationUsesExactPurpose","failedDeviceDetachRetainsSessionAndDoesNotRevoke","logoutDetachesBeforeRevokingThenClears","deletionRequiresAppleCodeAndSuccessReceipt","appleDeletionReceiptIsBoundToOwnerPageAndExplicitConsent","lateAppleReceiptCannotDeleteAnotherOwnersPendingAccount","foreignProfileFailsClosed","onboardingDoesNotCompleteAfterInterestFailure","completeOnboardingChecksConfirmedProfileReceipt","stringSuccessDoesNotDeleteAccountLocally","providerTokensInBackendReceiptAreNeverKeptInAccountVault","nativeGoogleRejectsMissingNonceBeforeExchange","nativeGoogleSendsRawNonceAndOptionalAccessNotAuthCode","completedNativeProviderCannotReplaceAnotherSignedInIdentity","appleNativeDoesNotForwardGoogleAccessOrPersistProviderReceipts","nativeProviderExchangeChecksNonceAndForwardsRawNonce","invalidatedRestoreClearsStaleProfileFromController","tokenForRejectsStaleOwnerWithoutRefreshingTheirReplacement","staleOwnerCannotDeleteCurrentUser","signupLoginProfileLogoutSharedWorkflow"],"app.hypou.account.AndroidScheduledDeletionTest":["appleAndroidSchedulesWithEmptyBodyAndManualGuidanceWithoutProvider","ordinaryAndroidRequiresNotApplicableScheduledReceipt","fixedReceiptAcceptsReorderedWhitespaceButNeverDuplicatesForeignOrMalformed","non200AndUnconfirmedProviderStateNeverClearLocalSession","noConsentRetiredRouteAndForeignOwnerNeverDispatch","routeLossAfterPermittedRefreshNeverDispatchesDeletion","lateReceiptCannotRetireReplacementAccountOrRotatedSameOwnerSession","lateSchedulingAfterUiRouteLossDoesNotClearOrClaimVerifiedReceipt","controllerRequiresExactPageOwnerConsentAndReportsScheduledNotDeleted","controllerUnconfirmedReceiptNeverEncouragesBlindRetry","cancelledDeletionDoesNotRetryOrClaimScheduling","legacyAppleDeletionStillRejectsAbsentCodeAndKeepsStrictPath"],"app.hypou.account.AccountWorkflowIsolationTest":["settingsRequestDeleteRequiresCurrentHomeAndNeverDeletes","staleSettingsCannotLogOutReplacementOrRestoreFromItsCallback","settingsPasswordOnlyMovesCurrentOwnerToPasswordPage","oldProfileScreenCannotLogOutNewOwner","oldPasswordScreenSendsNoPasswordForNewOwner","oldEditorCannotOverwriteProfileAfterIdentitySwitch","sameOwnerRefreshDoesNotEraseActiveRecoveryLink","recoveryOwnerChangeRequiresNewProof"],"app.hypou.account.AndroidTypedRegionProfileTest":["brazilCityNeighborhoodOnlyRoundedBeforeRetainingAndDeduplicated","malformedExcessiveDuplicateEscapedKeysNeverBecomeSuggestions","suggestionsCappedAndQueryGenerationCannotRearm","establishedTypedSelectionSavesOnlyExactApproximatePair","initialExistingUsesFalseScopedPatchAndNewUsesPlainInsertNeverMerge","changedManualIncompleteLocationClearsBothAndUnchangedOmitsExistingPair","manualInitialKnownAbsentPlainInsertAndStaleEstablishedProfileNeverOverwritten","malformedForeignExactCoordinatesOrCompletedOnboardingReceiptNeverAdmitted","lostReceiptSameIntentOnlyReadbackAndManualOrChangedSelectionCannotSupersede","retiredRouteOrReplacementCannotDispatchOrPublishTypedWrite","retiredRefreshCannotMutateVaultOrDispatchTypedProfile"],"app.hypou.account.AndroidProfileLocationEditTest":["changedTextClearsBothCoordinatesWithExactOwnerAndReceipt","unchangedTextDoesNotWriteOrReadCoordinatesAndPreservesExistingPair","malformedOrForeignCoordinateEvidenceNeverExposesHome","lostWriteReceiptUsesReadOnlyVerificationNeverASecondPatch","staleRouteOrReplacedSessionCannotDispatchOrAdmitResult","repeatedUnconfirmedEditOnlyReadsSameIntentAndBlocksChangedDraft","silentSessionReplacementCannotRetireHoldButExplicitLogoutAndLoginCan"],"app.hypou.account.AndroidProfileAvatarTest":["metadataSegmentsRemovedAndBaselineDimensionsAndTrailingBytesStrict","homeExactSelectedObjectAndOwnerPatchWipesTemporaryCopy","noPortForeignRouteAndWrongUrlCannotUpload","unknownUploadNeverRetriesSameObjectOrPatchesAndNewSelectionIsDistinct","wrongReturnedObjectNeverPatches","ambiguousProfilePatchOnlyExactReadbackNeverSecondPatchOrChangedSelection","retiredUploadCannotDispatchProfileAndFreshExplicitSameSelectionCanContinueOnce","retiredPatchCannotPublishAndRetryOnlyReads","replacementSessionDuringUploadCannotPatchForeignOrSameOwner","onboardingAvatarRequiresExactConfirmedIncompleteProfileAndSession","actualStorageAdapterRequiresExactKeyNoUpsertAndNoDuplicateOnMalformedReceipt"]}
MAX_XML=1_000_000

def require(ok):
    if not ok: raise ValueError("synthetic Android profile avatar unit gate held")

def source_identity(env):
    src=env.get("GITHUB_SHA","");run=env.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",src) and src!=PARENT and
            re.fullmatch("[1-9][0-9]{0,20}",run) and env.get("GITHUB_RUN_ATTEMPT")=="1" and
            env.get("GITHUB_REPOSITORY")=="apphypou/hypou" and env.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"source":src,"parent":PARENT,"runId":run,"runAttempt":"1",
            "scope":SCOPE,"task":":feature-account:testDebugUnitTest","diagnosticOnly":True,
            "ordinaryGateValidated":False,"fullAndroidValidated":False,"stagedVideoStatusActivated":False,"videoDeliveryValidated":False,"syntheticProfileAvatar":True,"actualAvatarUpload":False,"actualPersonalImage":False,"actualAccountWrite":False,"runtimeEnabled":False,
            "provider":False,"production":False,"staging":False,"emulator":False,"physical":False,"expected":105,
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
            j.get("manifestVerified") is True and [j.get(k) for k in ("artifactRows","uniqueArtifactRows","identicalRepeatedArtifactRows")]==[110,107,3] and all(j.get(k) is False for k in
            ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    require(no_symlinks(apk) and apk.is_file() and apk.stat().st_size>0)
    with apk.open("rb") as f: app=hashlib.file_digest(f,"sha256").hexdigest()
    require(j.get("apkSha256")==app and all(re.fullmatch("[0-9a-f]{64}",j.get(k,"")) for k in
            ("manifestSha256","resolutionSha256","buildConfigSha256")))
    configs=[q for q in Path("androidApp/build/generated").rglob("BuildConfig.java")
        if str(q).endswith("/app/hypou/nativepreview/BuildConfig.java")]
    require(len(configs)==1)
    config=checked_file(configs[0],200000)
    require(digest(config)==j["buildConfigSha256"] and
            re.findall(r"\bboolean\s+HYPOU_ANDROID_LISTING_VIDEO_STATUS\s*=\s*([^;]+);",
                       config.decode("utf-8"))==["false"])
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
    counts={k:sum(row[k] for row in rows.values()) for k in ("passed","failed","skipped","missing")}
    require(sum(counts.values())==105)
    valid=bool(off is not None and gradle_ok and inventory_exact and
               all(r["xmlStatus"]=="EXACT_SET" for r in rows.values()) and counts=={"passed":105,"failed":0,"skipped":0,"missing":0})
    return {**identity,"offVerified":off is not None,"generatedFlagFalse":off is not None,"offReceiptSha256":off[0] if off else None,
            "offlineAppSha256":off[1] if off else None,"gradleResult":"EXIT_ZERO" if gradle_ok else "EXIT_NONZERO",
            "xmlFileInventoryExact":inventory_exact,
            "counts":counts,"classes":[rows[c] for c in EXPECTED],"valid":valid,
            "result":"SYNTHETIC_ANDROID_PROFILE_AVATAR_UNIT_105_EXACT_PASS" if valid else "HELD_SYNTHETIC_ANDROID_PROFILE_AVATAR_UNIT"}

def main(argv):
    require(len(argv)==1 and argv[0] in ("0","1"))
    identity=source_identity(os.environ)
    root=Path(os.environ["RUNNER_TEMP"])/"hypou-android-account-avatar-proof"
    require(root.is_absolute() and no_symlinks(root) and root.is_dir())
    out=root/"account-avatar-unit.json"
    require(not out.exists() and not out.is_symlink())
    try:off=bind_off(root/"ordinary-off.json",Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk"))
    except (ValueError,OSError,TypeError,AttributeError):off=None
    xml=Path("feature-account/build/test-results/testDebugUnitTest")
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
    print(j["result"],j["counts"]["passed"],"/105; ordinary gate unchanged; no real avatar upload, personal image, or account write.")
    return 0 if j["valid"] else 2
if __name__=="__main__":
    try:sys.exit(main(sys.argv[1:]))
    except (ValueError,OSError,KeyError,TypeError,AttributeError):
        print("HELD_SYNTHETIC_ANDROID_PROFILE_AVATAR_UNIT");sys.exit(2)
