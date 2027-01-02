"""Exact Android class-isolated functional coverage 1341; native failure and stress unresolved."""
import hashlib,json,os,re,runpy,secrets,shutil,subprocess,sys,time
from pathlib import Path
from xml.etree import ElementTree as ET
ROOT=Path("qa/android")
PARENT="07f39854a70cec576dc965fdf17594acd29df6ed"
PREVIOUS_SHARDED="784964036e26e1d51fda08a3ae1a08f24fe46ea2"
PRIOR_1213_ZIP="b782a271e879835ac596019da544fba4169b652465c65671c606a337916a7a00"
PREVIOUS_COPROCESS="5e484af632bd89e242680302a2f3eb0f1107abaf"
PRIOR_FIRST_FINAL_SOURCE="64b5dbe75b8d5f6ac54eb59a26b76a2f3e8e087c"
SUPPLEMENTAL_SOURCE="e7c15a80bb08421b047174be0c1e65c53d40fa26"
BASELINE="d1d3f3fef709bf5c699020f23be2654d06e93cc6"
SUPPLEMENTAL_SHA="6f64a2b070c847822c71a5e9a53f3007c430a521340b8c5c4ef9ad684b7108f2"
SUPPLEMENTAL_ZIP="04c8b456329069143a989810abca96a4f7c0f98be39e1347c2b28ad0378ab896"
DONORS={"legacyHost5":{"source":"c319ef19512ad8a435944472a776263b69fc286d","run":53036170129,"artifact":18359152486,"zipSha256":"46432a3dae0c81b512a246284d9a6354b2cd643baa581d8b43dec262123b540e"},"media165":{"source":"3593bad7a8a46a335072fbc44eae974d9f62c3bf","run":53038083048,"artifact":18361145000,"zipSha256":"0dc179fca7fd58298a2a5662d3d3fc4d562932933a9609f32ea713e9abd892f8"},"logout":{"source":"59a11807198a700455fb45f73951deaf7e29d9f4","run":53035323694,"zipSha256":"b91d13fea90bb7f86660f37a8dada88a03050e51d63207918325899d42f8b9b8"},"region":{"source":"47fd81774a7418f496277c0a8107f14e0a287e96","run":53038629837,"artifact":18360885327,"zipSha256":"ea9bb98fb0ff0755c118802a0968378de8c88ab04713120d82d86feb7114296f"},"cross185":{"source":"e00d829e0bcb7b90254b26a19fcd806af90f9fd9","run":53043585257,"artifact":18361518355,"zipSha256":"40dc67a47a5cb1b68be2f08ad8530209c9f0b9dcabe56c759a0ae6b7e5c778e4"},"avatar125":{"source":"08d86e8c0397b34b6ead38b216975aef9379f81f","run":53042341501,"artifact":18362655351,"zipSha256":"4849da7b1f036388da0b9631728cf09f67c9a623f810ef9c07a1387d130f99c3"}}
BRANCH="refs/heads/kmp-native/android-final-integrated-diagnostic"
SCOPE="offline-android-class-isolated-functional-coverage-1341"
TARGET_SHA="100771a81bc50692e6a943fd440d7666cb6ab77816fb9ab4d1f89db0f66300b1"
API_SHA="e61f63fb509756bbfe33de5973e4ec660a3358e8220cb271cf6cb8297ca594c3"
FULL_SHA="251e30186e72986ebce0104bc4de75bc0a783d595dfa51054b28af2e504256f8"
ORDER=("feature-explore","androidApp","feature-account","feature-comms","feature-market")
EXECUTION_ORDER=("feature-comms","feature-explore","androidApp","feature-account","feature-market")
API_COUNTS={"androidApp":53,"feature-account":60,"feature-comms":163,"feature-explore":58,"feature-market":101}
HOST_COUNTS={"bridge:jvmTest":24,"feature-account:jvmTest":188,"feature-comms:jvmTest":59,"feature-comms:testDebugUnitTest":163,"feature-explore:jvmTest":123,"feature-market:jvmTest":202,"feature-market:testDebugUnitTest":105,"shared:jvmTest":10,"bridge:testDebugUnitTest":13,"feature-account:testDebugUnitTest":19}
FULL_COUNTS={"androidApp":33,"feature-account":32,"feature-comms":49,"feature-explore":55,"feature-market":78}
HOST_TOTAL=906
API_TOTAL=435
PATTERN=re.compile(r"[A-Za-z][A-Za-z0-9_.]*#[A-Za-z][A-Za-z0-9_]*")
JVM_PATTERN=re.compile(r"[A-Za-z][A-Za-z0-9_.]*#[A-Za-z][A-Za-z0-9_]*\[jvm\]")
TEST_MANIFESTS={"androidApp":("app.hypou.nativepreview.test","app.hypou.nativepreview","androidx.test.runner.AndroidJUnitRunner"),"feature-account":("app.hypou.account.kmp.test","app.hypou.account.kmp.test","androidx.test.runner.AndroidJUnitRunner"),"feature-market":("app.hypou.market.kmp.test","app.hypou.market.kmp.test","androidx.test.runner.AndroidJUnitRunner"),"feature-comms":("app.hypou.comms.kmp.test","app.hypou.comms.kmp.test","app.hypou.comms.HypouOwnedCommsTestRunner"),"feature-explore":("app.hypou.explore.kmp.test","app.hypou.explore.kmp.test","androidx.test.runner.AndroidJUnitRunner")}
FLAGS=("-Phypou.enableStaging=false","-Phypou.stagingHost=","-Phypou.stagingPublicKey=",
    "-Phypou.androidGoogleEnabled=false","-Phypou.androidGoogleWebClientId=","-Phypou.androidPreviewLinks=false","-Phypou.androidListingVideoStatus=false",
    "-Phypou.enableVoiceSdk=false","-Phypou.androidVoiceEnabled=false","-Phypou.androidLiveKitHost=",
    "-Phypou.enableFcmSdk=false","-Phypou.androidFcmEnabled=false","-Phypou.androidFcmExpectedOrigin=",
    "-Phypou.androidFcmProjectId=","-Phypou.androidFcmExpectedProjectId=","-Phypou.androidFcmSenderId=",
    "-Phypou.androidFcmAppId=","-Phypou.androidFcmExpectedAppId=","-Phypou.androidFcmPublicClientKey=")
def require(v):
    if not v:raise ValueError("supplemental integration gate held")
def regular_path(path):
    return path.is_file() and not any(p.is_symlink() for p in (path,*path.parents))

def sha(path):
    require(regular_path(path))
    with path.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()

def load(path):
    require(regular_path(path) and path.stat().st_size<=2000000)
    return json.loads(path.read_text(encoding="utf-8"))

def write(path,value):
    require(path.parent.is_dir() and not path.parent.is_symlink() and not path.exists() and not path.is_symlink())
    with path.open("x",encoding="utf-8") as f:json.dump(value,f,separators=(",",":"),sort_keys=True);f.write("\n")

def identity():
    s=os.environ.get("GITHUB_SHA","");r=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",s) and s!=PARENT and re.fullmatch("[1-9][0-9]{0,20}",r) and os.environ.get("GITHUB_RUN_ATTEMPT")=="1" and os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    require(re.fullmatch("[0-9a-f]{64}",PRIOR_1213_ZIP))
    return {"schema":1,"source":s,"parent":PARENT,"runId":r,"runAttempt":"1","scope":SCOPE,"diagnosticOnly":True,"releaseCandidateValidation":False,"sameProcessStressValidated":False,"sameProcessStressUnresolved":True,"isolatedCoverageOnly":True,"ordinaryGateValidated":False,"production":False,"provider":False,"staging":False,"physical":False,
            "baselineSource":BASELINE,"baselineRun":"53037120492","baselineZipSha256":"ea933b95cda0a10a9bff7a6a848caacd4e278c89ee541f0bd80afd01ae41a8ef","baseline860Validated":True,"supplementalSource":SUPPLEMENTAL_SOURCE,"supplementalRun":"53038753221","supplementalZipSha256":SUPPLEMENTAL_ZIP,"supplemental900Validated":True,"donors":DONORS,"priorFinalSource":PRIOR_FIRST_FINAL_SOURCE,"priorFinalRun":"53040906601","priorFinalZipSha256":"bd950284176da6ad4a1fdc4521b4eadd61a4d42dc5c14b68bb5ae0e90b42a30a","priorFinal1122Of1213Held":True,"priorCoprocessSource":PREVIOUS_COPROCESS,"priorCoprocessRun":"53043760070","priorCoprocessZipSha256":"cabb181164d2344b1791a1d562390b7d2b29710c870a63ddb45b29e3f7c99bc3","priorCoprocess1115Of1213Held":True,"commsFreshCohorts":True,"priorIsolatedCoverage1213Source":"e91b93f9d5b7f6f27bda428341fa6e3ceb0f691a","priorIsolatedCoverage1213Run":"53207506190","priorIsolatedCoverage1213Job":"164768503029","priorIsolatedCoverage1213Artifact":"18429636785","priorIsolatedCoverage1213ZipSha256":PRIOR_1213_ZIP,"priorIsolatedCoverage1213Validated":True,"priorShardedSource":PREVIOUS_SHARDED,"priorShardedRun":"53046761989","priorShardedZipSha256":"bbc08726b864555841c08590eb7e268dbc8c7dfbe3559d06398dd0785d3ef206","priorSharded1196Of1213Held":True,"priorTimelineV4Source":"b9cc69c23b58441c2bc7921153ebaf079c08595b","priorTimelineV4Run":"53196460640","priorTimelineV4ZipSha256":"aa6170e04df7c99ee8fbc6c6655ef6c24f468a93659b084333ccc1275ae2f7d5","priorTimelineV4_1196Of1213Held":True,"priorFocusedSource":"8807854c375855ad696d7343ab0e06b1e2ae6492","priorFocusedRun":"53201888449","priorFocusedZipSha256":"468b82899ebac5ad43ef85e08e47864e33a5599dc6edfbbf8bb4eccc2a17a5db","priorFocusedOneOnlyValidated":True,"commsFirstControlledComparison":True,"priorCommsFirstSource":"fe75a9100bd744e963ec7b84bf880bad8943d735","priorCommsFirstRun":"53204244670","priorCommsFirstZipSha256":"5dca7a9d72289d65566ffae3fc1fad45417d7c5bdd6b15bb30fd91c70951dd07","priorCommsFirst1196Of1213Held":True,"priorPredecessorClassRun":"53207506102","priorPredecessorClassZipSha256":"6d2aedadc668d44ff793316abd7409eb79b565b1ba7ca19f8d3f2077f3c8827c","priorImmediatePredecessorRun":"53209002557","priorImmediatePredecessorZipSha256":"e9d9e598e5cd4593a381c695d5a53e937e8e33feb0ce53e446e31f90cc4366d1","priorImmediatePredecessorTimelineNotRun":True,"priorIsolated1251Source":"3ddc66f9db388c6abbd0064089e01206b74a38ac","priorIsolated1251Run":"53211469906","priorIsolated1251Job":"164781070271","priorIsolated1251Artifact":"18431390836","priorIsolated1251ZipSha256":"ff54f10296cf7bea83ed844d14d921df6a07ae1baaa5aa3620bd6068f7f9a543","priorIsolated1250Of1251Held":True,"newHypeExactMockDisconnectAckRequired":True,"priorAckRetrySource":"d70b9bc735b921c7ad74f6031cb54309e99ee750","priorAckRetryRun":"53214213680","priorAckRetryJob":"164789805207","priorAckRetryArtifact":"18432072291","priorAckRetryZipSha256":"ef26ac5bcfe5cee8442336f27fa1d72e7075fcba753ac9725a4d948c3530dc8f","priorAckRetry1250Of1251Held":True,"priorAckRetryNativeCrashObserved":True,"priorAckRetryNativeCategoryHeld":True,"priorIsolated1251Validated":False,"nativeFailureRootCauseUnresolved":True,"prior1280AssemblyHeldSource":"d76883707e5db66bf0ab4d6abd120e380145165e","prior1280AssemblyHeldRun":"53218528518","prior1280AssemblyHeldJob":"164803447914","prior1280AssemblyHeldArtifact":"18432633519","prior1280AssemblyHeldZipSha256":"4c1b26eccce5d8ac8a64f1a0fa2a516302fccf34ea91b3d9892f80fd905b357c","prior1280HostApiNotRun":True,"prior1280BindPhaseSource":"cb0d4ec5eed1c39a801686338a1c71af95ef9c23","prior1280BindPhaseRun":"53220119545","prior1280BindPhaseJob":"164808471709","prior1280BindPhaseArtifact":"18434166682","prior1280BindPhaseZipSha256":"7e97dde2d8c94454a34a500ea34cee6d2fe9b8ff53523be80497d91ee79dbe3d","prior1280BindPhase":"LAUNCHER_AAPT2_VERSION_EXIT","prior1280BindPhaseNoTests":True,"prior1280Source":"6a2dac4550cc8e0527b852ac8a15d924da971225","prior1280Run":"53221584379","prior1280Job":"164813274784","prior1280Artifact":"18434283670","prior1280ZipSha256":"482e095e4d72ca4aaf618261134acd1e3075d1cbf1a9fcac812fc2425cdb9c99","prior1280HostPassed":866,"prior1280ApiPassed":411,"prior1280ApiAllRan":True,"prior1280Validated":False,"prior1277Of1280Held":True,"focusedCorrectionDonors":{"profile7":{"source":"cf8194bb42690146bedf7f10e3f3e6aaa9c25633","run":"53223389071","job":"164819156542","artifact":"18435356073","zipSha256":"fb73075dc7502d60c3821da1cc03531c9114be86052f16ad5ef6fd54978b01e5","observationSha256":"15f6dfbafaeccfbf066bd9358cb7fd17e6a615cbdaca4e286e07502a6f8c31fb","expected":7,"passed":7},"childChrome4":{"source":"ae6fdeeb0df2df8565ad19f037bb16e4827978b0","run":"53224911115","job":"164824080766","artifact":"18436086567","zipSha256":"f9bb284484c91b8453e465082673ec41c8f13928f9a542d9141c4345b031de46","observationSha256":"5047e3c0ab1b70063543cb5505031bad821abef6b05b738325fe79c64943f5d3","expected":4,"passed":4},"accountSecurity7":{"source":"981f6bb12c2a1a2a7e8ed82952967924f8fd17a9","run":"53224992101","job":"164824342720","artifact":"18435722466","zipSha256":"4d0af24cc54620e489f158b35f313b8d3657fee2d405b3d8017bc1b8c1117949","observationSha256":"210c08f1b3a303c7862b50a9879bda12c2b949b7de1bab0981c2276eab6cdd28","expected":7,"passed":7}},"focusedCorrectionDonorsVerified":True,"globalIncomingFocusedIncluded":False,"mediaPost1280Included":True,"prior1288Partial":{'source': '6abaac9ae25f3db5572342eb4baf2c15c2575bd2', 'tree': '0da1ae7e9cf51cf1771975c39efeca1ac79abe5b', 'run': '53226425343', 'job': '164829057601', 'artifact': '18438085482', 'zipSha256': '8d93bbca9b6dc5688d341cc795cce903559f06c6ef1652578f5c692a60d784b9', 'observationSha256': '447eb56e35c3e268cbc0e2c058dbeb3ad163038af57ac1900d685e92eccba040', 'hostExpected': 866, 'hostPassed': 866, 'apiExpected': 422, 'apiPassed': 418, 'combinedExpected': 1288, 'combinedPassed': 1284, 'validated': False, 'failedId': 'app.hypou.comms.AndroidRealMessageOutcomeScreenProof#exceptionalReadDeniedIsTransientAndNeverRetiresPersistedAttempt', 'notRunIds': ['app.hypou.comms.AndroidRealMessageOutcomeScreenProof#exactCurrent401RetiresPersistedAttemptOnlyAfterHttpDenial', 'app.hypou.comms.AndroidRealMessageOutcomeScreenProof#lateDeniedReadAfterBackDoesNotErasePersistedAttempt', 'app.hypou.comms.AndroidRealMessageOutcomeScreenProof#sameSessionRotatedBearerDoesNotAuthorizeOld403'], 'cohort': 'typed_head', 'compositionDisposalFailureObserved': True, 'sameProcessStressUnresolved': True},"listingMediaFocused40":{'source': '87a4582d415b13920a00f3bb319f04685ee68bb4', 'tree': '9f0cbea6df08ffdfa23a2ccd7149b8b9aaee18d7', 'run': '53226124520', 'job': '164828051208', 'artifact': '18436342843', 'zipSha256': 'cb54b034dd35526377f4b8d17c65d8b5e1ae4969352602e0103c56daa233331b', 'observationSha256': '39bd46f45698644cd7b12f8a8b867230d7cfbf72920e73813962b81d38b5ff27', 'expected': 40, 'passed': 40, 'newHost': 26, 'newApi': 8, 'retainedApi': 6},"prior1322Partial":{"source":"07f39854a70cec576dc965fdf17594acd29df6ed","tree":"7284f93b428a5abb2ed51373ed79a045d6cab7ff","run":"53230729829","job":"164842956743","artifact":"18438737874","zipSha256":"d2380533fa3cb951e9375bff77e6218158afbe2eb582ab1a97df76faead5cffe","observationSha256":"a05e99a135931f2b98ad3517cb3cf2d19ea3c46a5f1a33f57a653d105a8fdbb9","hostExpected":892,"hostPassed":892,"apiExpected":430,"apiPassed":428,"combinedExpected":1322,"combinedPassed":1320,"validated":False,"failedIds":["app.hypou.comms.AndroidNewHypeProof#backDuringHeldMembershipCannotDispatchMarker","app.hypou.comms.ChatPrivatePlaybackUiProof#fullscreenPhotoPinchChangesRealZoomAndKeepsExplicitClose"],"notRunIds":[],"nativeCrashObserved":True,"nativeCategoryHeld":True,"pinchComposeTimeoutObserved":True,"sameProcessStressUnresolved":True},"globalHostFocused19":{"source":"52cee4d424e84f5e826d02cf4e5c412a964931c1","tree":"952c811edc9dcd8a6eeefa7cf14ff3d1a7acd213","run":"53230135094","job":"164841047918","artifact":"18436754569","zipSha256":"03703a36a10fd8939d00abd8624002e507c6d76e223cc3553d602e3fdb4a4776","observationSha256":"1986549f5d68ebf5a455859b1235a9c48cc3348ec222d40babf56a430f8ff761","host":14,"api":5,"expected":19,"passed":19,"syntheticHostOnly":True,"productionHostValidated":False},"typedHeadFocused8":{"source":"e5d604e421c7df96023da898c77ddf25b3272cb5","tree":"5229237fbceb55d5fbfce8e73372d93619fe1105","run":"53230543362","job":"164842357140","artifact":"18438276514","zipSha256":"e8f0fc913099d2e25fb335ccbaae9062656a89965ddfb790cff6a66aa42bdf26","observationSha256":"76325c3bba001c31cd3df2ba7961c6eb5df0aa46e68bcbe016af412d4195509d","expected":8,"passed":8,"newIds":0,"diagnosticOnly":True,"noCauseClaim":True}}
def proof():
    p=Path(os.environ["RUNNER_TEMP"])/"hypou-combined-final-proof"
    require(p.is_absolute() and p.is_dir() and not p.is_symlink());return p
def same(j):
    return isinstance(j,dict) and all(j.get(k)==v for k,v in identity().items())
def plan():
    f=ROOT/"expected-instrumentation.json";s=ROOT/"combined-supplemental-inventory.json"
    t=ROOT/"combined-isolated-1341-inventory.json";p=ROOT/"combined-isolated-1341-api-inventory.json"
    require(sha(f)==FULL_SHA and sha(s)==SUPPLEMENTAL_SHA and sha(t)==TARGET_SHA and sha(p)==API_SHA)
    full=load(f);prior=load(s);j=load(t)
    require(j.get("schema")==1 and j.get("mandatoryRun")==53037120492 and j.get("mandatoryZipSha256")==identity()["baselineZipSha256"] and j.get("supplementalRun")==53038753221 and j.get("supplementalZipSha256")==SUPPLEMENTAL_ZIP and j.get("donors")==DONORS)
    require(set(full)==set(FULL_COUNTS) and all(len(v)==FULL_COUNTS[k] and len(set(v))==len(v) for k,v in full.items()))
    require(set(j["host"])==set(HOST_COUNTS) and set(j["api"])==set(API_COUNTS) and set(j["api"])==set(ORDER))
    for section,counts in ((j["host"],HOST_COUNTS),(j["api"],API_COUNTS)):
        for k,v in section.items():
            pat=JVM_PATTERN if section is j["host"] and k.endswith(":jvmTest") else PATTERN
            require(type(v) is list and len(v)==counts[k] and len(set(v))==len(v) and all(type(x) is str and pat.fullmatch(x) for x in v))
    require(sum(map(len,j["host"].values()))==HOST_TOTAL and sum(map(len,j["api"].values()))==API_TOTAL)
    # The unchanged old supplemental inventory already independently retained
    # every original mandatory host identity; retain it entirely, not only counts.
    require(sum(map(len,prior["host"].values()))==799 and sum(map(len,prior["api"].values()))==101)
    require(all(k in j["host"] and set(v)<=set(j["host"][k]) for k,v in prior["host"].items()))
    require(all(k in j["api"] and set(v)<=set(j["api"][k]) for k,v in prior["api"].items()))
    require(sum(map(len,full.values()))==247 and all(set(v)<=set(j["api"][k]) for k,v in full.items()))
    # Preserve the entire previously attempted 1280 inventory, including the native
    # NewHype failure and the two independently corrected assertion identities.
    prior1280=ROOT/"combined-isolated-1280-inventory.json";priorApi=ROOT/"combined-isolated-1280-api-inventory.json"
    require(sha(prior1280)=="5d400b835c52f2ee7ee92663a17a1b3a60cd841a0edb26fc8074640eb4849bd2" and sha(priorApi)=="e66a63b4e4c1eff4794b49f24a42c01d4e9a0c234a859dce3fbc95227a767635")
    prior1288=ROOT/"combined-isolated-1288-inventory.json";prior1288Api=ROOT/"combined-isolated-1288-api-inventory.json"
    require(sha(prior1288)=="3c818cd42a77e9ed22e154c203d7cfa80989e8f68c9863a4171317e5f8ed9231" and sha(prior1288Api)=="7733c364c0f4febd7c1f52a035908fce5d09bab60c8edc931a7e27cab5c8fcda")
    prev=load(prior1288);require(load(prior1288Api)==prev["api"] and sum(map(len,prev["host"].values()))==866 and sum(map(len,prev["api"].values()))==422)
    old=load(prior1280);require(load(priorApi)==old["api"] and old["host"]==prev["host"] and set(old["api"])==set(prev["api"]) and sum(map(len,old["api"].values()))==414)
    additions={"androidApp":["app.hypou.nativepreview.PublicProfileLinkRouteTest#internalHostGuestAndSelfKeepNoPendingProfileOrNetworkReplay","app.hypou.nativepreview.PublicProfileLinkRouteTest#internalHostForeignAndBlockedCloseRetiresExactTicketAndOldRoute","app.hypou.nativepreview.PublicProfileLinkRouteTest#internalHostHeldReadRetiresSynchronouslyOnRouteReplacement","app.hypou.nativepreview.PublicProfileLinkRouteTest#reentrantHolderDisposalDuringLoadingNeverDispatchesAdvertiserOrRetainsReader"],"feature-explore":["app.hypou.explore.ExploreInternalPublicProfileUiTest#internalTapShowsOnlyExactBasicProfileAndBackRetiresRead","app.hypou.explore.ExploreInternalPublicProfileUiTest#guestInternalTapRequestsSignInWithoutProfileReadOrPendingData","app.hypou.explore.ExploreInternalPublicProfileUiTest#internalProfileUnavailableNeverShowsSellerOrAdmittedActions"],"feature-account":["app.hypou.account.AndroidSettingsSecurityNavigationProof#pausedSecurityButtonCallbacksStayRetiredWhileFreshControlsRemainAdmitted"]}
    for m,ids in old["api"].items():
        extra=additions.get(m,[]);require(len(ids)==len(set(ids)) and not set(ids)&set(extra) and ids+extra==prev["api"][m])
    require(sum(map(len,additions.values()))==8)
    prior1322=ROOT/"combined-isolated-1322-inventory.json";prior1322Api=ROOT/"combined-isolated-1322-api-inventory.json"
    require(sha(prior1322)=="05aee8e99e2ac7422bccb7c6e43bc8974590cb2724856db471920812948a3d27" and sha(prior1322Api)=="8e68fd8acb6b8a691f3279c12b4e709e882884890fd8dca00644370f9b870f96")
    base1322=load(prior1322)
    require(load(prior1322Api)==base1322["api"] and sum(map(len,base1322["host"].values()))==892 and sum(map(len,base1322["api"].values()))==430)
    require(base1322["donors"]==DONORS and base1322.get("schema")==1)
    # Preserve every U1288 identity in original order, including one failed and
    # three unrun typed_head methods; append only exact isolated media donor IDs.
    mediaHost={'feature-market:jvmTest': ['app.hypou.market.ListingVideoCompletionV4Test#exactFallbackAndAllPhasesRetainImmutableV3Manifest[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#freshSnapshotRejectsPhotoRowReplacementMissingBytesOrOwnerChange[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#presentSnapshotRequiresExactOwnedVideoAndCanonicalFirstPhoto[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#phaseTransitionsRejectCrossPlanProofAndNeverReclaimRestoredIntent[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#terminalRequiresRealReceiptExactStatusRowsPhotosAndSameVideoBytes[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#crossPhaseCrossReadAndCrossCasReceiptsCannotAdvanceEvenWithSameRaw[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#sameKeyCasClaimsOnceAndRestoredIntentNeverIssuesAnotherTicket[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#restoredReadAttemptExpiresAnUntakenFreshEffectTicket[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#reentrantReadDuringCommitCannotMintOrDispatchStaleAuthority[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#lostCasReadbackOrRetiredLeaseNeverGrantsEffectAndNeverRollsBack[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#ticketChecksExactCurrentRawAndCannotBeRearmed[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#canceledOrFailedNewReadNeverRearmsPreviousWitness[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#decoderRejectsScopeCorruptionOldVersionAndImpossibleFields[jvm]', 'app.hypou.market.ListingVideoMixedV4OutboxTest#allSevenV4PhasesAreHeldBesideV1V2V3AndNeverUseOrdinaryMutation[jvm]', 'app.hypou.market.ListingVideoMixedV4OutboxTest#v1AcknowledgementRetainsAllSharedV2V3V4JpegsIncludingTerminal[jvm]', 'app.hypou.market.ListingVideoMixedV4OutboxTest#v1FreshRevisionKeepsV4PhotoRefsAndOldCanonicalProtection[jvm]', 'app.hypou.market.ListingVideoMixedV4OutboxTest#malformedForeignWrongKeyOrInvalidNestedV3BlocksInventoryAndEveryCleanup[jvm]', 'app.hypou.market.ListingVideoMixedV4OutboxTest#defaultOptOutAndRetiredOrVanishedV4ReadFailClosedWithoutCleanup[jvm]'], 'feature-market:testDebugUnitTest': ['app.hypou.market.AndroidListingRemovalAdmissionTest#everyOccupiedCanonicalJournalIsHeldWithoutAnyMutation', 'app.hypou.market.AndroidListingRemovalAdmissionTest#absentTargetPermitIsOneShotAndAnyLaterOccupancyRetiresGuard', 'app.hypou.market.AndroidListingRemovalAdmissionTest#danglingLinkDirectoryAndBlankRegularAreOccupiedNotAbsence', 'app.hypou.market.AndroidListingRemovalAdmissionTest#callbackOccupancyAfterFirstAbsenceCannotGrantPermit', 'app.hypou.market.AndroidListingRemovalAdmissionTest#ordinaryCurrentPredicateFailureRetiresTakenGuardPermanently', 'app.hypou.market.AndroidListingRemovalAdmissionTest#exactOwnerProcessLeaseExcludesCompetingInstanceAndExpiresAtExit', 'app.hypou.market.AndroidListingVideoCompletionBridgeTest#missingExactPrivateVideoCannotUpgradeV3OrClaimObject', 'app.hypou.market.AndroidListingVideoCompletionBridgeTest#exactLocalVaultAndSameOwnerLeaseAreRequiredAndTicketExpiresAtExit']}
    mediaApi={'feature-market': ['app.hypou.market.AndroidListingVideoFrameDecodeTest#genuineLocalPreviewVerifiesOneStreamAndRemovesOnlyItsPrivateSnapshot', 'app.hypou.market.ListingFormLocalVideoInspectionProof#defaultOffDoesNotMountInspectionAndOrdinarySubmitRemains', 'app.hypou.market.ListingFormLocalVideoInspectionProof#explicitLocalInspectionHasNoOrdinarySaveAndNeverAutoLaunches', 'app.hypou.market.ListingFormLocalVideoInspectionProof#mismatchedRepositoryCannotAcquireInspectionOrFallbackToPhotoSave', 'app.hypou.market.ListingFormLocalVideoInspectionProof#retiredOrRemovedBindingNeverDowngradesMountedFormToOrdinarySave', 'app.hypou.market.ListingFormLocalVideoInspectionProof#explicitSyntheticPickerResultRetainsLocalOnlySelectionUntilRemoved', 'app.hypou.market.ListingFormLocalVideoInspectionProof#lateExplicitRequestCanOnlyTombstoneOrdinarySubmitNotAcquireANewForm', 'app.hypou.market.ListingFormLocalVideoInspectionProof#exactAdmissionIsOneShotAndRejectsExistingListing']}
    for section,added,total in (("host",mediaHost,26),("api",mediaApi,8)):
        require(set(prev[section])==set(base1322[section]) and sum(map(len,added.values()))==total)
        for k,ids in prev[section].items():
            extra=added.get(k,[]);require(len(ids)==len(set(ids)) and len(extra)==len(set(extra)) and not set(ids)&set(extra) and ids+extra==base1322[section][k])
    held=identity()["prior1288Partial"]
    require(held["failedId"] in prev["api"]["feature-comms"] and all(x in prev["api"]["feature-comms"] for x in held["notRunIds"]))
    frames="app.hypou.market.AndroidListingVideoFrameDecodeTest#"
    require(sum(x.startswith(frames) for x in prev["api"]["feature-market"])==6 and sum(x.startswith(frames) for x in j["api"]["feature-market"])==7)
    # Preserve every U1322 selector, including both failed identities, then
    # append only the independently tested read-only synthetic Global host IDs.
    globalHost={"feature-comms:jvmTest":["app.hypou.comms.GlobalIncomingCallDiscoveryTest#globalOwnerReadAndCanonicalConfirmationUseOnlyExactAuthenticatedGet[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#noOrAmbiguousOrForeignOrMalformedGlobalHintNeverCanonicalFetches[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#changedCanonicalStatusIdentityOrThreadNeverPublishesRinging[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#ownerRetiredDuringHeldGlobalReadNeverConfirmsOrPublishes[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#replacementRefreshCannotBeClearedOrOverwrittenByOlderHeldCanonicalRead[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#localDismissAndInspectRequireExactCurrentNoticeAndDoNotWrite[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#reentrantCurrentnessRetirementCannotReleaseOldThreadAndClosedInstanceNeverRearms[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#unavailableOrCanceledReadClearsPreviouslyPresentedCallWithoutNewAction[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#duplicateDecodedListKeysAndNestedValuesAreHeldBeforeCanonicalRead[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#synchronousCancellationOfAnyInitialOrConsumedPredicateRetiresOnlyItsNotice[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#cancellationAfterReentrantReplacementOrCloseNeverRetiresReplacement[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#liveEnabledLeaseDeniesGestureAndHeldRefreshWithoutAnotherRead[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#readOnlyHostFactoryNeedsNoRoomConfigurationAndUsesCanonicalParticipantGet[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#readOnlyHostFactoryRejectsMalformedCanonicalBeforeSharedDecoder[jvm]"]}
    globalApi={"feature-comms":["app.hypou.comms.GlobalIncomingCallAlertProof#incomingAlertOutsideChatSurvivesTabChangeAndOnlyExplicitInspectReleasesThread","app.hypou.comms.GlobalIncomingCallAlertProof#disabledOrBackgroundAlertNeverReadsAndDismissDoesNotDecline"],"androidApp":["app.hypou.nativepreview.HostGlobalIncomingCallAlertProof#globalRootTabsAndExplicitInspectOpenExistingThreadAndSameHintAgain","app.hypou.nativepreview.HostGlobalIncomingCallAlertProof#defaultOffAndOldForegroundOrOwnerSemanticsCannotRetargetFreshAlert","app.hypou.nativepreview.HostGlobalIncomingCallAlertProof#pausedHeldListCannotConfirmStaleThreadAndFreshForegroundReadsOnlyExactGet"]}
    for section,added,total in (("host",globalHost,14),("api",globalApi,5)):
        require(set(base1322[section])==set(j[section]) and sum(map(len,added.values()))==total)
        for k,ids in base1322[section].items():
            extra=added.get(k,[]);require(len(ids)==len(set(ids)) and len(extra)==len(set(extra)) and not set(ids)&set(extra) and ids+extra==j[section][k])
    held1322=identity()["prior1322Partial"]
    require(held1322["validated"] is False and held1322["notRunIds"]==[] and all(x in base1322["api"]["feature-comms"] for x in held1322["failedIds"]))
    require(load(p)==j["api"]);return j
def fixed_capture(argv,timeout=25,limit=200000):
    p=subprocess.run(argv,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=timeout)
    require(p.returncode==0 and 0<len(p.stdout)<=limit)
    return p.stdout

def manifest_ok(raw,module):
    a="{http://schemas.android.com/apk/res/android}";m=ET.fromstring(raw);sdk=m.findall("uses-sdk");inst=m.findall("instrumentation");pkg,target,runner=TEST_MANIFESTS[module]
    require(m.tag=="manifest" and m.get("package")==pkg and len(sdk)==1 and len(inst)==1)
    require(sdk[0].get(a+"minSdkVersion")=="24" and sdk[0].get(a+"targetSdkVersion")=="35" and inst[0].get(a+"name")==runner and inst[0].get(a+"targetPackage")==target)
    return {"package":pkg,"targetPackage":target,"runner":runner,"minSdk":24,"targetSdk":35}
def apk_path(module):
    paths=list((Path(module)/"build/outputs/apk/androidTest/debug").glob("*.apk"))
    require(len(paths)==1 and regular_path(paths[0]))
    return paths[0]

def off_receipt(proof):
    off=load(proof/"selection-off.json")
    require(off.get("scope")=="ordinary-android-compile-off" and off.get("manifestVerified") is True and off.get("artifactRows")==110 and off.get("uniqueArtifactRows")==107 and off.get("identicalRepeatedArtifactRows")==3 and all(off.get(k) is False for k in ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    app=Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")
    require(sha(app)==off.get("apkSha256"))
    require(all(re.fullmatch("[0-9a-f]{64}",off.get(k,"")) for k in ("manifestSha256","resolutionSha256","buildConfigSha256")))
    configs=[p for p in Path("androidApp/build/generated").rglob("BuildConfig.java")
        if str(p).endswith("/app/hypou/nativepreview/BuildConfig.java")]
    require(len(configs)==1 and sha(configs[0])==off.get("buildConfigSha256"))
    require(re.findall(r"\bboolean\s+HYPOU_ANDROID_LISTING_VIDEO_STATUS\s*=\s*([^;]+);",configs[0].read_text())==["false"])
    return off,app

def camera_apk_binding(path,analyzer,aapt2,package):
    # Existing V2 strict table/path primitives are loaded unchanged, in a
    # separate private namespace for each exact package (never dynamic input).
    require(package in ("app.hypou.nativepreview","app.hypou.comms.kmp.test"))
    before=sha(path)
    m=fixed_capture([str(analyzer),"manifest","print",str(path)],limit=1_000_000)
    p=fixed_capture([str(analyzer),"resources","xml","--file","/res/xml/hypou_chat_camera_paths.xml",str(path)],limit=65536)
    t=fixed_capture([str(aapt2),"dump","resources",str(path)],limit=8*1024*1024)
    v=runpy.run_path(str(ROOT/"camera-compiled-proof.py"),run_name="_exact_camera_table")
    require(v["PACKAGE"]=="app.hypou.nativepreview")
    table=v["exact_resource_table"]
    # The app manifest gate stays byte-for-byte original. Only the isolated
    # test APK's expected package changes for the strict resource table.
    if package=="app.hypou.comms.kmp.test":table.__globals__["PACKAGE"]=package
    rid=table(t)
    require(v["verified_paths"](p))
    if package=="app.hypou.nativepreview":
        binding=v["verified_manifest"](m,rid)
    else:
        root=v["parse"](m);a=v["A"]
        require(root.tag=="manifest" and root.get("package")==package)
        apps=root.findall("application");require(len(apps)==1)
        require(not any(e.get(a+"name") in v["FORBIDDEN"] for e in root if e.tag.startswith("uses-permission")))
        authority=package+".hypou.comms.camera"
        matches=[q for q in root.iter("provider") if q.get(a+"name")==v["PROVIDER"] or authority in q.get(a+"authorities","").split(";")]
        require(len(matches)==1 and matches[0] in apps[0].findall("provider"))
        q=matches[0]
        require(q.attrib=={a+"name":v["PROVIDER"],a+"authorities":authority,a+"exported":"false",a+"grantUriPermissions":"true"})
        children=list(q);require(len(children)==1 and children[0].tag=="meta-data" and len(children[0])==0)
        meta=children[0].attrib
        require(set(meta)=={a+"name",a+"resource"} and meta[a+"name"]=="android.support.FILE_PROVIDER_PATHS")
        require(re.fullmatch(r"0x7f[0-9a-f]{6}",rid))
        if meta[a+"resource"] in ("@xml/hypou_chat_camera_paths","@app.hypou.comms.kmp.test:xml/hypou_chat_camera_paths"):
            binding="EXACT_NAMED_RESOURCE_TABLE"
        else:
            require(meta[a+"resource"]=="@ref/"+rid)
            binding="EXACT_ID_RESOURCE_TABLE"
    decoded,resource=v["apk_receipt"](path)
    require(before==decoded==sha(path))
    return m,{"resourceBinding":binding,"apkSha256":decoded,"manifestXmlSha256":hashlib.sha256(m).hexdigest(),
        "pathsXmlSha256":hashlib.sha256(p).hexdigest(),"resourceTableSha256":hashlib.sha256(t).hexdigest(),
        "binaryPathsEntrySha256":resource,"narrowUriProviderVerified":True,"broadPermissionsAbsent":True}
def camera_binding_ok(j,apk_sha):
    require(type(j) is dict and set(j)=={"resourceBinding","apkSha256","manifestXmlSha256","pathsXmlSha256","resourceTableSha256",
        "binaryPathsEntrySha256","narrowUriProviderVerified","broadPermissionsAbsent"})
    require(j["apkSha256"]==apk_sha and all(re.fullmatch("[0-9a-f]{64}",j[k]) for k in ("manifestXmlSha256","pathsXmlSha256","resourceTableSha256","binaryPathsEntrySha256")))
    require(j["resourceBinding"] in ("EXACT_NAMED_RESOURCE_TABLE","EXACT_ID_RESOURCE_TABLE") and j["narrowUriProviderVerified"] is True and j["broadPermissionsAbsent"] is True)

_SYNTHETIC_ACTIVITY_NAMES=frozenset(("app.hypou.comms.CaptureRegistryHostActivity","app.hypou.comms.SyntheticMediaReturnActivity"))
def synthetic_activity_binding(raw,expected,source_only=False):
    root=ET.fromstring(raw);a="{http://schemas.android.com/apk/res/android}"
    require(root.tag=="manifest")
    apps=root.findall("application");require(len(apps)==1)
    app=apps[0]
    matched=[x for x in app.findall("activity") if x.get(a+"name") in _SYNTHETIC_ACTIVITY_NAMES]
    require(not any(x.get(a+"targetActivity") in _SYNTHETIC_ACTIVITY_NAMES or x.get(a+"name") in _SYNTHETIC_ACTIVITY_NAMES for x in app.findall("activity-alias")))
    if expected:
        require(len(matched)==2 and {x.get(a+"name") for x in matched}==_SYNTHETIC_ACTIVITY_NAMES)
        require(all(x.get(a+"exported")=="false" and x.get(a+"permission") is None and x.get(a+"process") is None and
                    x.get(a+"taskAffinity") is None and x.get(a+"isolatedProcess") is None and not x.findall("intent-filter")
                    for x in matched))
    else:require(not matched)
    if source_only:
        require(expected and list(root)==apps and list(app)==matched and
                all(set(x.attrib)=={a+"name",a+"exported",a+"theme"} and
                    x.get(a+"theme")=="@android:style/Theme.Material.Light.NoActionBar" and not list(x) for x in matched))
    return True

def bound_source_activities():
    test_manifest=Path("feature-comms/src/androidInstrumentedTest/AndroidManifest.xml")
    require(sha(test_manifest)=="5872102d966ff5867455f2013aa81611c077c5ac78c2b1bf33f2476e391e77f7" and synthetic_activity_binding(test_manifest.read_bytes(),True,source_only=True))

BIND_PHASES=frozenset(["BIND_PLAN","BIND_PROOF","BIND_OFF","BIND_SDK_PATHS","BIND_SOURCE_ACTIVITIES","BIND_APP_CAMERA","BIND_APP_MANIFEST","BIND_LAUNCHER_LOAD","BIND_LAUNCHER","BIND_TEST_APP","BIND_TEST_ACCOUNT","BIND_TEST_COMMS","BIND_TEST_EXPLORE","BIND_TEST_MARKET","BIND_RECEIPT","PHASE_UNAVAILABLE","LAUNCHER_ROOT_ADMISSION","LAUNCHER_SOURCE_PINS","LAUNCHER_PARSER_LOAD","LAUNCHER_OWNED_APK","LAUNCHER_SDK_ROOT","LAUNCHER_SDK_AAPT2","LAUNCHER_SDK_ANALYZER","LAUNCHER_JAVA","LAUNCHER_TEMP_CREATE","LAUNCHER_COPY_BIND","LAUNCHER_RESOURCE_TABLE_PARSE","LAUNCHER_ZIP_MEMBERS","LAUNCHER_MANIFEST_SHA","LAUNCHER_MANIFEST_PROJECTION","LAUNCHER_TYPED_CLOSURE","LAUNCHER_PIXELS","LAUNCHER_FINAL_STABLE","LAUNCHER_FINAL_SOURCE","LAUNCHER_PRIVATE_CLEANUP","LAUNCHER_FINAL_RECEIPT","LAUNCHER_AAPT2_VERSION_PRE","LAUNCHER_AAPT2_VERSION_CAPTURE","LAUNCHER_AAPT2_VERSION_POST","LAUNCHER_AAPT2_VERSION_EXIT","LAUNCHER_AAPT2_VERSION_UTF8","LAUNCHER_RESOURCE_TABLE_PRE","LAUNCHER_RESOURCE_TABLE_CAPTURE","LAUNCHER_RESOURCE_TABLE_POST","LAUNCHER_RESOURCE_TABLE_EXIT","LAUNCHER_RESOURCE_TABLE_UTF8","LAUNCHER_TYPED_MANIFEST_PRE","LAUNCHER_TYPED_MANIFEST_CAPTURE","LAUNCHER_TYPED_MANIFEST_POST","LAUNCHER_TYPED_MANIFEST_EXIT","LAUNCHER_TYPED_MANIFEST_UTF8","LAUNCHER_ANALYZER_MANIFEST_PRE","LAUNCHER_ANALYZER_MANIFEST_CAPTURE","LAUNCHER_ANALYZER_MANIFEST_POST","LAUNCHER_ANALYZER_MANIFEST_EXIT","LAUNCHER_ANALYZER_MANIFEST_UTF8","LAUNCHER_ADAPTIVE_ICON_PRE","LAUNCHER_ADAPTIVE_ICON_CAPTURE","LAUNCHER_ADAPTIVE_ICON_POST","LAUNCHER_ADAPTIVE_ICON_EXIT","LAUNCHER_ADAPTIVE_ICON_UTF8","LAUNCHER_ADAPTIVE_ROUND_PRE","LAUNCHER_ADAPTIVE_ROUND_CAPTURE","LAUNCHER_ADAPTIVE_ROUND_POST","LAUNCHER_ADAPTIVE_ROUND_EXIT","LAUNCHER_ADAPTIVE_ROUND_UTF8","LAUNCHER_ADAPTIVE_INSET_PRE","LAUNCHER_ADAPTIVE_INSET_CAPTURE","LAUNCHER_ADAPTIVE_INSET_POST","LAUNCHER_ADAPTIVE_INSET_EXIT","LAUNCHER_ADAPTIVE_INSET_UTF8"])
BIND_TEST_PHASES={"androidApp":"BIND_TEST_APP","feature-account":"BIND_TEST_ACCOUNT","feature-comms":"BIND_TEST_COMMS","feature-explore":"BIND_TEST_EXPLORE","feature-market":"BIND_TEST_MARKET"}
def bind_apks():
    # Optional fixed diagnostic only. Preserve primary exception and return.
    phase="BIND_PLAN";completed=False;off=None;app=None
    def mark(value):
        nonlocal phase
        phase=value if type(value) is str and value in BIND_PHASES else "PHASE_UNAVAILABLE"
    try:
        mark("BIND_PLAN");plan()
        mark("BIND_PROOF");p=proof()
        mark("BIND_OFF");off,app=off_receipt(p)
        mark("BIND_SDK_PATHS")
        analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer";aapt2=Path(os.environ["ANDROID_HOME"])/"build-tools/35.0.0/aapt2"
        require(all(x.is_absolute() and x.is_file() for x in (analyzer,aapt2)))
        mark("BIND_SOURCE_ACTIVITIES");bound_source_activities()
        mark("BIND_APP_CAMERA")
        app_manifest,app_camera=camera_apk_binding(app,analyzer,aapt2,"app.hypou.nativepreview");require(app_camera["manifestXmlSha256"]==off["manifestSha256"])
        mark("BIND_APP_MANIFEST");require(synthetic_activity_binding(app_manifest,False))
        mark("BIND_LAUNCHER_LOAD")
        launcher=runpy.run_path(str(ROOT/"hypou-launcher-apk-adapter-held.py"),run_name="_launcher_adapter")
        mark("BIND_LAUNCHER")
        app_launcher=launcher["bind"](Path.cwd(),p,identity(),Path.cwd()/app,off,analyzer,aapt2,mark)
        apks={}
        for m in ORDER:
            mark(BIND_TEST_PHASES.get(m,"PHASE_UNAVAILABLE"))
            path=apk_path(m);before=sha(path)
            if m=="feature-comms":
                raw,camera=camera_apk_binding(path,analyzer,aapt2,"app.hypou.comms.kmp.test");camera_binding_ok(camera,before)
            else:raw=fixed_capture([str(analyzer),"manifest","print",str(path)]);camera=None
            require(synthetic_activity_binding(raw,m=="feature-comms"))
            meta=manifest_ok(raw,m);require(sha(path)==before)
            apks[m]={**meta,"sha256":before,"camera":camera}
        mark("BIND_RECEIPT")
        write(p/"selection-apks.json",{**identity(),"inventorySha256":TARGET_SHA,"appSha256":sha(app),"offReceiptSha256":sha(p/"selection-off.json"),"appCamera":app_camera,"appLauncher":app_launcher,"listingVideoStatusFlagFalse":True,"testApks":apks,"syntheticTestActivitiesExact":True,"appSyntheticActivitiesAbsent":True,"otherTestApksSyntheticActivitiesAbsent":True})
        completed=True
    finally:
        try:
            p=proof();i=identity();bound=False;off_fields={}
            if off is not None and app is not None:
                try:
                    current,current_app=off_receipt(p)
                    if current==off and current_app==app:
                        off_fields={"offReceiptSha256":sha(p/"selection-off.json"),"appSha256":off["apkSha256"],"manifestSha256":off["manifestSha256"]}
                        bound=True
                except BaseException:pass
            write(p/"selection-bind-stage.json",{"schema":1,"scope":"optional-android-isolated-coverage-bind-stage","diagnosticOnly":True,"source":i["source"],"parent":i["parent"],"runId":i["runId"],"runAttempt":i["runAttempt"],"phase":phase,"completed":completed,"offBound":bound,**off_fields})
        except BaseException:pass
def check_apks():
    bound_source_activities()
    p=proof();off,app=off_receipt(p);j=load(p/"selection-apks.json")
    require(all(j.get(k) is True for k in ("syntheticTestActivitiesExact","appSyntheticActivitiesAbsent","otherTestApksSyntheticActivitiesAbsent")))
    require(same(j) and j.get("inventorySha256")==TARGET_SHA and j.get("appSha256")==sha(app) and j.get("offReceiptSha256")==sha(p/"selection-off.json") and set(j.get("testApks",{}))==set(ORDER))
    require(j.get("listingVideoStatusFlagFalse") is True);camera_binding_ok(j["appCamera"],sha(app));require(j["appCamera"]["manifestXmlSha256"]==off["manifestSha256"])
    launcher=runpy.run_path(str(ROOT/"hypou-launcher-apk-adapter-held.py"),run_name="_launcher_adapter")
    require(launcher["check"](Path.cwd(),p,identity(),Path.cwd()/app,off,j["appLauncher"]) is True)
    for m in ORDER:
        t=j["testApks"][m];pkg,target,runner=TEST_MANIFESTS[m]
        require(t.get("sha256")==sha(apk_path(m)) and [t.get(k) for k in ("package","targetPackage","runner","minSdk","targetSdk")]==[pkg,target,runner,24,35])
        if m=="feature-comms":camera_binding_ok(t["camera"],t["sha256"])
        else:require(t["camera"] is None)
    return j
def owner_lib():
    return runpy.run_path(str(ROOT/"comms-diagnostic/fresh-process.py"),run_name="_feature_owner")

def owner_args(adb,serial,pid,shell,generation):
    require(Path(adb).is_absolute() and serial=="emulator-5556" and re.fullmatch("[1-9][0-9]{0,8}",pid) and re.fullmatch("[1-9][0-9]{0,8}",shell) and re.fullmatch("[1-9][0-9]{0,18}",generation))
    return adb,serial,int(pid),int(shell),generation

def owner_checked(args):
    return owner_lib()["owner"](*owner_args(*args))=="OWNER_EXACT"

def host_state(args):
    adb,serial,pid,shell,generation=owner_args(*args)
    if not (Path("/proc")/str(pid)).exists():return "HOST_ABSENT"
    return "HOST_EXACT" if owner_lib()["host_binding"](pid,shell)==generation else "HOST_HELD"

# Host ADB retires its transport asynchronously after the owned emulator exits.
# Only the exact old singleton may still be retiring; no additional emulator
# or device command, no new signal, and never accept a nonempty list.
_EMPTY_DEVICES=b"List of devices attached\n\n"
_RETIRING_OWNED_DEVICES=frozenset((b"List of devices attached\nemulator-5556\tdevice\n\n",
                                    b"List of devices attached\nemulator-5556\toffline\n\n"))
def confirm_empty_after_owned_exit(a,p,F):
    deadline=time.monotonic()+4
    for attempt in range(4):
        if p.exists():return 5
        remaining=deadline-time.monotonic()
        if remaining<=0:return 6
        devices=F["fixed_command"]([a[0],"devices"],timeout=min(1.0,remaining),maximum=128).replace(b"\r",b"")
        if p.exists():return 5
        if time.monotonic()>deadline:return 6
        if devices==_EMPTY_DEVICES:return 0
        if devices not in _RETIRING_OWNED_DEVICES or attempt==3:return 6
        remaining=deadline-time.monotonic()
        if remaining<=0:return 6
        time.sleep(min(.2,remaining))
    return 6
CLEANUP_CATEGORIES={0:"VERIFIED",5:"HELD_PROCESS",6:"HELD_DEVICE_LIST",7:"HELD_TRANSPORT"}
def cleanup_list(args):
    a=owner_args(*args)
    require(os.environ.get("ANDROID_SERIAL")==a[1] and not any(os.environ.get(k) for k in ("ADB_SERVER_SOCKET","ANDROID_ADB_SERVER_ADDRESS","ANDROID_ADB_SERVER_PORT")))
    return CLEANUP_CATEGORIES[confirm_empty_after_owned_exit(a,Path("/proc")/str(a[2]),owner_lib())]


def host_paths(k):
    m,task=k.split(":");p=Path(m)/"build/test-results"/task
    require(not any(x.is_symlink() for x in (p,*p.parents)))
    if not p.exists():return []
    require(p.is_dir() and not any(q.is_symlink() for q in p.iterdir()))
    files=sorted(p.glob("TEST-*.xml"));require(len(files)<=128 and all(x.is_file() and 0<x.stat().st_size<=2000000 for x in files));return files
def collect_host(task,ids):
    states={};hashes={};unexpected=0;duplicates=0;issues=0;valid=set(ids)
    for p in host_paths(task):
        raw=p.read_bytes();require(b"<!DOCTYPE" not in raw.upper() and b"<!ENTITY" not in raw.upper())
        hashes[str(p)]=hashlib.sha256(raw).hexdigest();root=ET.fromstring(raw);require(root.tag=="testsuite")
        tc=list(root.iter("testcase"));cls=root.get("name")
        require(type(cls) is str and p.name=="TEST-"+cls+".xml" and root.get("tests")==str(len(tc)) and all(c.get("classname")==cls for c in tc))
        require(all(root.get(attr)==str(len(list(root.iter(tag)))) for attr,tag in (("failures","failure"),("errors","error"),("skipped","skipped"))))
        for c in tc:
            name=str(c.get("classname"))+"#"+str(c.get("name"))
            if name not in valid:unexpected+=1;continue
            flags=[x for x in ("failure","error","skipped") if next(c.iter(x),None) is not None]
            if len(flags)>1:issues+=1;continue
            if name in states:duplicates+=1;continue
            states[name]=flags[0] if flags else "passed"
    result={"expected":len(ids),"passed":sum(v=="passed" for v in states.values()),"notRun":len(valid-set(states)),"unexpected":unexpected,"duplicate":duplicates,"issues":issues,"nonpassing":{x:v for x,v in states.items() if v!="passed"},"rawXmlSha256":hashes}
    result["exact"]=result["passed"]==len(ids) and not unexpected and not duplicates and not issues and result["notRun"]==0 and not result["nonpassing"];return result
def host_results():return {k:collect_host(k,v) for k,v in plan()["host"].items()}
def host_runs():
    check_apks();tasks=plan()["host"];require(not any(host_paths(k) for k in tasks))
    groups=[("jvm",sorted(k for k in tasks if k.endswith(":jvmTest")))]
    groups += [(k,[k]) for k in sorted(tasks) if k.endswith(":testDebugUnitTest")]
    statuses={}
    for key,ks in groups:
        if key=="jvm":args=["-PjvmOnly=true",*[":"+k for k in ks]]
        else:
            args=[":"+key]
            for c in sorted(set(x.split("#")[0] for x in tasks[key])):args.extend(["--tests",c])
        try:rc=subprocess.run(["timeout","--kill-after=10s","540s","bash","gradlew","--continue","--console=plain","--no-build-cache",*FLAGS,*args],stdin=subprocess.DEVNULL).returncode
        except OSError:rc=125
        for k in ks:statuses[k]=rc
    j={**identity(),"inventorySha256":TARGET_SHA,"gradleExit":statuses,"tasks":host_results()}
    j["valid"]=set(statuses)==set(tasks) and all(v==0 for v in statuses.values()) and all(v["exact"] for v in j["tasks"].values());write(proof()/"selection-host.json",j)
    return 0 if j["valid"] else 1
def host_verified():
    p=proof()/"selection-host.json"
    if not regular_path(p):return False
    j=load(p);tasks=plan()["host"];require(same(j) and j.get("inventorySha256")==TARGET_SHA and set(j["gradleExit"])==set(j["tasks"])==set(tasks))
    require(j["tasks"]==host_results() and type(j.get("valid")) is bool)
    exact=all(type(v) is int and v==0 for v in j["gradleExit"].values()) and all(v["exact"] for v in j["tasks"].values())
    require(j["valid"]==exact);return exact
def xml_paths(module):
    root=Path(module)/"build/outputs/androidTest-results/connected"
    for p in (root,*root.parents):
        require(not p.is_symlink())
    if not root.exists():return []
    require(root.is_dir())
    require(not any(p.is_symlink() for p in root.rglob("*")))
    paths=sorted(root.rglob("TEST-*.xml"))
    require(len(paths)<=128 and all(p.is_file() and 0<p.stat().st_size<=2000000 for p in paths))
    for p in paths:
        raw=p.read_bytes().upper();require(b"<!DOCTYPE" not in raw and b"<!ENTITY" not in raw)
    return paths

# Fixed class cohorts preserve all original49 as ten classes and all original
# 139 Comms IDs; exact supplemental donors extend the original groups.
# Same-process 49 stress remains unresolved; distinct coverage only.
# No adaptive retry, omissions, or test changes; one owned AVD, Comms first.
COMMS_COHORT_CLASSES=(
    ("typed_write_inbox",("AndroidChatWriteAuthorityProof","AndroidInboxEmptyDiscoveryTest","ChatMessageReadabilityUiTest","ChatTimelineBubbleProof")),
    ("typed_head",("AndroidRealMessageOutcomeScreenProof",)),
    ("voice_native",("AndroidPrivateVoiceReadinessProof",)),
    ("voice_attachment_metadata",("BoundVoiceCaptureUiProof","ChatAttachmentNativeMetadataProof")),
    ("attachment_selection",("ChatAttachmentSelectionUiProof",)),
    ("camera",("ChatCameraLocalCallerProof","ChatCameraSelectionCoordinatorProof")),
    ("gallery",("ChatGallerySelectionExchangeProof",)),
    ("private_playback",("ChatPrivatePlaybackProof","ChatPrivatePlaybackUiProof","AndroidPrivatePlaybackHostProof","AndroidInlineAudioPauseHostProof")),
    ("cross_activity",("AndroidChatCrossActivityLifecycleProof",)),
    ("legacy_media_ux",("CommsUIProof","ForegroundVoiceProof")),
    ("global_incoming_alert",("GlobalIncomingCallAlertProof",)),
)
LEGACY_CLASS_COHORTS=(
    ("legacy_bulk_archive","AndroidBulkArchiveProof",1),
    ("legacy_text_recovery","AndroidChatTextRecoveryProof",3),
    ("legacy_write_authority","AndroidChatWriteAuthorityProof",8),
    ("legacy_detail_archive","AndroidDetailArchiveProof",6),
    ("legacy_inbox","AndroidInboxProof",3),
    ("legacy_missed_calls","AndroidMissedCallHistoryProof",2),
    ("legacy_new_hype","AndroidNewHypeProof",9),
    ("legacy_timeline","ChatTimelineUiTest",2),
    ("legacy_comms_ui","CommsUIProof",6),
    ("legacy_foreground_voice","ForegroundVoiceProof",9),
)
COMMS_COHORT_COUNTS=(1,3,8,6,3,2,9,2,6,9,16,8,10,9,21,16,10,16,4,2,2)
def comms_cohorts(ids):
    original=load(ROOT/"expected-instrumentation.json")["feature-comms"]
    require(len(original)==49 and set(original)<=set(ids) and len(ids)==163 and len(set(ids))==163)
    legacy=set(original);remaining=[x for x in ids if x not in legacy]
    cohorts={}
    for label,clazz,count in LEGACY_CLASS_COHORTS:
        selected=[x for x in original if x.split("#",1)[0]=="app.hypou.comms."+clazz]
        require(len(selected)==count)
        cohorts[label]=selected
    require([x for values in cohorts.values() for x in values]==original)
    for label,classes in COMMS_COHORT_CLASSES:
        fq={"app.hypou.comms."+k for k in classes}
        selected=[x for x in remaining if x.split("#",1)[0] in fq]
        require(selected and {x.split("#",1)[0] for x in selected}==fq)
        cohorts[label]=selected
    flat=[x for values in cohorts.values() for x in values]
    require(tuple(map(len,cohorts.values()))==COMMS_COHORT_COUNTS and len(flat)==len(ids)==len(set(flat)) and set(flat)==set(ids))
    return cohorts
def cohort_plan_digest(ids):
    return hashlib.sha256(json.dumps(ids,separators=(",",":"),ensure_ascii=True).encode("ascii")).hexdigest()
def command(m,ids,nonce=None,cohort=None):
    require(m in ORDER and ids)
    if m=="feature-comms":
        require(cohort in comms_cohorts(plan()["api"][m]) and ids==comms_cohorts(plan()["api"][m])[cohort])
    else:require(cohort is None and ids==plan()["api"][m])
    diag=[]
    if nonce is not None:
        require(m=="feature-comms" and type(nonce) is str and re.fullmatch("[0-9a-f]{32}",nonce))
        # Do not activate the differential legacy typed branch or a focused
        # selector/listener: the full original and supplemental suite is unchanged.
        diag=["-Pandroid.testInstrumentationRunnerArguments.hypouOwnedCommsDiagnostic="+nonce,
              "-Pandroid.testInstrumentationRunnerArguments.hypouOwnedCommsExitDiagnostic=1"]
    return ["timeout","--kill-after=10s","900s","bash","gradlew","--console=plain",*FLAGS,"-Pandroid.testInstrumentationRunnerArguments.hypouOwnedFocusDiagnostic=1",*diag,"-Pandroid.testInstrumentationRunnerArguments.class="+",".join(ids),":"+m+":connectedDebugAndroidTest"]

# Exact read-only absence probe from the prior independently reviewed owned
# original-case diagnostic. It never guesses a PID or clears a test package.
COMMS_ABSENT_GUEST=r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
raw=$(pidof app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
[ "$raw" = '|1' ] && printf 'ABSENT\n'
"""
def comms_absent(args):
    try:
        adb,serial,_,_,_=owner_args(*args)
        if not owner_checked(args):return False
        return owner_lib()["fixed_command"]([adb,"-s",serial,"shell",COMMS_ABSENT_GUEST],timeout=8,maximum=32)==b"ABSENT\n" and owner_checked(args)
    except (ValueError,OSError,KeyError,TypeError,subprocess.SubprocessError):return False

def end_observer(q):
    # This handle belongs only to the optional observer, never the emulator.
    try:owner_lib()["stop"](q)
    except (ValueError,OSError,KeyError,TypeError,subprocess.SubprocessError):pass

def observed_comms(ids,args,p,cohort):
    # The actual Gradle invocation and test outcome stay authoritative. Fixed
    # monitor receipts cannot make it pass or suppress/replace tests.
    require(p.is_dir() and not p.is_symlink() and p.parent==proof()/"comms-cohorts")
    adb,serial,_,_,_=owner_args(*args)
    names=("comms-observations.json","comms-exit-observations.json","comms-native-observations.json","comms-stock-observations.json")
    clean_paths=all(not (p/n).exists() and not (p/n).is_symlink() for n in names)
    pre=clean_paths and wait_comms_absent(args);require(pre);started=False;procs=[];nonce=None
    try:
        if pre:
            try:
                n=secrets.token_hex(16)
                env={**os.environ,"HYPOU_COMMS_DIAGNOSTIC_NONCE":n}
                for script,name in (("final-comms-phase-monitor.py",names[0]),("final-comms-stock-exit-monitor.py",names[1])):
                    procs.append(subprocess.Popen([sys.executable,"-I","-B",str(ROOT/script),adb,serial,str(p/name)],
                        env=env,stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL))
                started=len(procs)==2 and all(q.poll() is None for q in procs)
                if started:nonce=n
            except (OSError,subprocess.SubprocessError):pass
            if not started:
                for q in procs:end_observer(q)
                procs=[]
        return subprocess.run(command("feature-comms",ids,nonce,cohort),stdin=subprocess.DEVNULL).returncode
    finally:
        # Gradle already waited for the exact module. Allow the exit observer
        # a bounded record-drain interval; terminate only the local handles.
        if started and len(procs)==2 and procs[1].poll() is None:
            try:procs[1].wait(5)
            except (OSError,subprocess.SubprocessError):pass
        for q in procs:end_observer(q)
        post=wait_comms_absent(args)
        details={}
        scopes=dict(zip(names,("optional-full-integration-comms-phase-diagnostic",
            "optional-ordinary-comms-guest-exit-reason","optional-ordinary-comms-guest-native-category",
            "optional-standalone-comms-stock-termination")))
        for n in names:
            f=p/n
            if regular_path(f):
                try:
                    j=load(f);i=identity()
                    if type(j) is dict and type(j.get("schema")) is int and j["schema"]==1 and j.get("scope")==scopes[n] and all(j.get(k)==i[k] for k in ("source","runId","runAttempt")) and j.get("diagnosticOnly") is True and j.get("ordinaryGateValidated") is False:
                        details[n]=sha(f)
                except (ValueError,OSError,KeyError,TypeError):pass
        try:
            write(p/"final-comms-diagnostic-binding.json",{**identity(),"observerStarted":started,
                "preProcessAbsent":pre,"postProcessAbsent":post,
                "ownerBeforeAfterVerified":bool(pre and post),"fixedReceiptSha256":details if started and pre and post else {},
                "diagnosticOnly":True,"affectsGate":False,"cohort":cohort,"selectedCount":len(ids),"cohortPlanSha256":cohort_plan_digest(ids)})
        except (ValueError,OSError,KeyError,TypeError,subprocess.SubprocessError):pass
def wait_comms_absent(args):
    # Read-only retirement polling; never choose an ambiguous PID or stop any
    # guest process. A missing exact absence is a HOLD, not a retry.
    for attempt in range(4):
        if comms_absent(args):return True
        if attempt<3:time.sleep(.5)
    return False
def safe_relative(p,base):
    q=p.relative_to(base)
    require(not q.is_absolute() and len(q.parts)>0 and all(z not in ("",".","..") for z in q.parts) and q.name.startswith("TEST-") and q.suffix==".xml")
    return q
def clean_new_dir(p):
    require(not p.exists() and not p.is_symlink() and p.parent.is_dir() and not any(v.is_symlink() for v in (p.parent,*p.parent.parents)))
    p.mkdir(mode=0o700)
def copy_exact(src,dst,want):
    require(regular_path(src) and sha(src)==want and not dst.exists() and not dst.is_symlink())
    require(not any(z.is_symlink() for z in (dst.parent,*dst.parent.parents)))
    dst.parent.mkdir(parents=True,exist_ok=True,mode=0o700)
    require(not any(z.is_symlink() for z in (dst.parent,*dst.parent.parents)))
    with src.open("rb") as f,dst.open("xb") as g:shutil.copyfileobj(f,g)
    require(sha(dst)==want and sha(src)==want)
def capture_cohort(label,ids,folder):
    # Exact Gradle XML bytes only. All observed files must be copied and
    # digest-verified before removing any original generated result file.
    base=Path("feature-comms/build/outputs/androidTest-results/connected")
    files=xml_paths("feature-comms");collect=runpy.run_path(str(ROOT/"verify-instrumentation.py"),run_name="_cohort_verify")["collect"]
    raw=collect(Path("."),{"feature-comms":ids})["modules"]["feature-comms"]
    strict=independent_strict_xml({"feature-comms":ids})
    saved=folder/"raw";clean_new_dir(saved)
    results={}
    for src in files:
        rel=safe_relative(src,base);digest=sha(src)
        require(str(rel) not in results);copy_exact(src,saved/rel,digest);results[str(rel)]=digest
    require({str(safe_relative(src,base)):sha(src) for src in files}==results)
    for src in files:
        require(sha(src)==results[str(safe_relative(src,base))]);src.unlink()  # own generated XML copied and verified
    require(not xml_paths("feature-comms"))
    return {"rawXmlSha256":results,"expected":len(ids),"passed":raw["passed"],"failed":raw["failed"],"errored":raw["errored"],"skipped":raw["skipped"],"notRun":len(raw["missing"]),
        "results":raw["results"],"exactXml":bool(strict and raw["exact"] and raw["passed"]==len(ids))}
def merge_cohort_xml(root,receipts):
    # Re-materialize the exact unmodified XML in cohort-labelled directories
    # for the original strict verifier. Stash copies are deleted only after
    # every merged digest independently checks; on failure they are retained.
    base=Path("feature-comms/build/outputs/androidTest-results/connected")
    require(not xml_paths("feature-comms") and not any(z.is_symlink() for z in (base,*base.parents)))
    all_hashes={};sources=[]
    for label,r in receipts.items():
        for rel,digest in r.get("rawXmlSha256",{}).items():
            src=root/label/"raw"/rel
            require(safe_relative(src,root/label/"raw")==Path(rel))
            dst=base/("cohort-"+label)/rel
            require(str(dst) not in all_hashes);copy_exact(src,dst,digest);all_hashes[str(dst)]=digest;sources.append((src,digest))
    require({str(p):sha(p) for p in xml_paths("feature-comms")}==all_hashes)
    for src,digest in sources:require(sha(src)==digest);src.unlink()
    return all_hashes
def cohort_module_exit(held,merge_ok,valid):
    require(all(type(v) is bool for v in (held,merge_ok,valid)))
    if held or not merge_ok:return 125
    return 0 if valid else 1

def run_comms_cohorts(ids,args):
    cohorts=comms_cohorts(ids);p=proof();root=p/"comms-cohorts";clean_new_dir(root)
    receipts={label:{"state":"NOT_RUN_AFTER_HOLD","expected":len(cases),"planSha256":cohort_plan_digest(cases),"gradleExit":None,
                      "preAbsent":False,"postAbsent":False,"ownerBeforeAfter":False,"rawXmlSha256":{},"exactXml":False}
              for label,cases in cohorts.items()}
    hold=False
    for label,selected in cohorts.items():
        if hold:continue
        folder=root/label;clean_new_dir(folder);r=receipts[label]
        try:
            require(owner_checked(args));check_apks();require(not xml_paths("feature-comms"))
            r["preAbsent"]=wait_comms_absent(args);require(r["preAbsent"])
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            r["state"]="HELD_PRECHECK";hold=True;write(folder/"cohort-result.json",{**identity(),**r});continue
        try:r["gradleExit"]=observed_comms(selected,args,folder,label)
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):r["state"]="HELD_TRANSPORT";hold=True
        # Capture local raw evidence even on a transport/test failure; no
        # subsequent instrumentation can run unless exact process absence holds.
        try:r.update(capture_cohort(label,selected,folder))
        except (ValueError,OSError,subprocess.SubprocessError,KeyError,ET.ParseError):
            r["state"]="HELD_RAW";hold=True
        try:
            require(owner_checked(args));check_apks();r["postAbsent"]=wait_comms_absent(args);require(r["postAbsent"])
            r["ownerBeforeAfter"]=True
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            r["state"]="HELD_POSTCHECK";hold=True
        rc=r["gradleExit"]
        if not hold:
            if type(rc) is not int or rc<0 or rc>=124:r["state"]="HELD_TIMEOUT_OR_TRANSPORT";hold=True
            else:r["state"]="COMPLETED"
        write(folder/"cohort-result.json",{**identity(),**r})
    merged={};merge_ok=False
    try:
        merged=merge_cohort_xml(root,receipts);merge_ok=True
    except (ValueError,OSError,KeyError,subprocess.SubprocessError):pass
    valid=merge_ok and all(r["state"]=="COMPLETED" and r["gradleExit"]==0 and r["preAbsent"] and r["postAbsent"] and r["ownerBeforeAfter"] and r["exactXml"] for r in receipts.values())
    write(p/"selection-comms-cohorts.json",{**identity(),"inventorySha256":TARGET_SHA,
        "original49OneProcess":False,"original49WholeClassesIsolated":True,"cohortOrder":list(cohorts),"cohorts":receipts,
        "mergedRawXmlSha256":merged,"mergeVerified":merge_ok,"transportHeld":bool(hold or not merge_ok),"valid":bool(valid)})
    return cohort_module_exit(hold,merge_ok,bool(valid))
def verify_comms_cohorts(ids):
    p=proof();f=p/"selection-comms-cohorts.json"
    if not regular_path(f):return False
    j=load(f);cohorts=comms_cohorts(ids)
    require(same(j) and j.get("inventorySha256")==TARGET_SHA and j.get("original49OneProcess") is False and j.get("original49WholeClassesIsolated") is True and j.get("cohortOrder")==list(cohorts) and set(j.get("cohorts",{}))==set(cohorts))
    require(type(j.get("valid")) is bool and type(j.get("mergeVerified")) is bool and type(j.get("transportHeld")) is bool)
    valid=j["mergeVerified"] is True and j["transportHeld"] is False
    if j["mergeVerified"]:require(j["mergedRawXmlSha256"]=={str(z):sha(z) for z in xml_paths("feature-comms")})
    for label,selected in cohorts.items():
        r=j["cohorts"][label];require(r.get("expected")==len(selected) and r.get("planSha256")==cohort_plan_digest(selected))
        if r.get("state")=="NOT_RUN_AFTER_HOLD":valid=False;continue
        individual=load(p/"comms-cohorts"/label/"cohort-result.json");require(same(individual) and individual=={**identity(),**r})
        expected_hashes={str(Path("feature-comms/build/outputs/androidTest-results/connected")/("cohort-"+label)/k):v for k,v in r.get("rawXmlSha256",{}).items()}
        if j["mergeVerified"]:require(expected_hashes=={k:v for k,v in j["mergedRawXmlSha256"].items() if k.startswith("feature-comms/build/outputs/androidTest-results/connected/cohort-"+label+"/")})
        exact=r.get("state")=="COMPLETED" and r.get("gradleExit")==0 and r.get("preAbsent") is True and r.get("postAbsent") is True and r.get("ownerBeforeAfter") is True and r.get("exactXml") is True and set(r.get("results",{}))==set(selected) and all(v=="passed" for v in r.get("results",{}).values())
        if exact and j["mergeVerified"]:
            require(strict_cases([Path(k) for k in expected_hashes],selected))
        valid=valid and exact
    expected_held=not j["mergeVerified"] or any(r.get("state")!="COMPLETED" for r in j["cohorts"].values())
    require(j["transportHeld"]==expected_held and j["valid"]==valid);return valid
def execute(args):
    target=plan()["api"];check_apks();require(host_verified());require(not any(xml_paths(m) for m in FULL_COUNTS))
    states={m:{"state":"NOT_RUN_AFTER_HOLD","gradleExit":None} for m in ORDER};stop=False
    require(len(EXECUTION_ORDER)==len(ORDER) and set(EXECUTION_ORDER)==set(ORDER))
    for m in EXECUTION_ORDER:
        if stop:continue
        try:require(owner_checked(args));check_apks();require(not xml_paths(m))
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            states[m]={"state":"HELD_PRECHECK","gradleExit":None};stop=True;continue
        try:rc=run_comms_cohorts(target[m],args) if m=="feature-comms" else subprocess.run(command(m,target[m]),stdin=subprocess.DEVNULL).returncode
        except OSError:states[m]={"state":"HELD_TRANSPORT","gradleExit":None};stop=True;continue
        try:require(owner_checked(args));check_apks()
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            states[m]={"state":"HELD_POSTCHECK","gradleExit":rc};stop=True;continue
        if type(rc) is not int or rc<0 or rc>=124:
            states[m]={"state":"HELD_TIMEOUT_OR_TRANSPORT","gradleExit":rc};stop=True;continue
        states[m]={"state":"COMPLETED","gradleExit":rc}
    write(proof()/"selection-module-runs.json",{**identity(),"inventorySha256":TARGET_SHA,"states":states})
    return 0 if all(v["state"]=="COMPLETED" and v["gradleExit"]==0 for v in states.values()) else 1
def strict_cases(paths,ids):
    try:
        actual=[]
        for p in paths:
            r=ET.fromstring(p.read_bytes());require(r.tag in ("testsuite","testsuites"))
            require(all(next(r.iter(k),None) is None for k in ("failure","error","skipped","notRun","not-run","ignored","disabled")))
            for s in r.iter():
                if s.tag not in ("testsuite","testsuites"):continue
                require("tests" not in s.attrib or s.get("tests")==str(sum(1 for _ in s.iter("testcase"))))
                require(all(k not in s.attrib or s.get(k)=="0" for k in ("failures","errors","skipped","notRun","notrun","not-run","ignored","disabled")))
            actual.extend(c.attrib["classname"]+"#"+c.attrib["name"] for c in r.iter("testcase"))
        return sorted(actual)==sorted(ids) and len(actual)==len(set(actual))
    except (ValueError,OSError,KeyError,ET.ParseError):return False
def independent_strict_xml(target):
    return all(strict_cases(xml_paths(module),ids) for module,ids in target.items())
def verify():
    p=proof();target=plan()["api"];runs=p/"selection-module-runs.json";clean=p/"selection-cleanup.json"
    states={m:{"state":"NOT_RUN_AFTER_HOLD","gradleExit":None} for m in ORDER}
    if regular_path(runs):
        j=load(runs);require(same(j) and j.get("inventorySha256")==TARGET_SHA and set(j.get("states",{}))==set(ORDER));states=j["states"]
    cleanup=False
    if regular_path(clean):
        j=load(clean);require(same(j) and j.get("cleanupCategory") in CLEANUP_CATEGORIES.values() and type(j.get("cleanupVerified")) is bool and j["cleanupVerified"]==(j["cleanupCategory"]=="VERIFIED"));cleanup=j["cleanupVerified"]
    apks=False
    try:check_apks();apks=True
    except (ValueError,OSError,KeyError):pass
    host_ok=host_verified();require(set(target)==set(FULL_COUNTS))
    hashes={str(p):sha(p) for m in target for p in xml_paths(m)}
    collect=runpy.run_path(str(ROOT/"verify-instrumentation.py"),run_name="_feature_verify")["collect"]
    raw=collect(Path("."),target);require(hashes=={str(p):sha(p) for m in target for p in xml_paths(m)})
    modules={};ok=apks and cleanup and host_ok
    for m,ids in target.items():
        z=raw["modules"][m];s=states[m];state=s.get("state");rc=s.get("gradleExit")
        require(state in ("NOT_RUN_AFTER_HOLD","HELD_PRECHECK","HELD_TRANSPORT","HELD_TIMEOUT_OR_TRANSPORT","HELD_POSTCHECK","COMPLETED") and (rc is None or type(rc) is int))
        exact=z["exact"] is True and z["passed"]==len(ids) and state=="COMPLETED" and rc==0;ok=ok and exact
        require(set(z["results"])<=set(ids))
        modules[m]={"state":state,"gradleExit":rc,"ownerBeforeAfterVerified":state=="COMPLETED","expected":len(ids),"passed":z["passed"],"failed":z["failed"],"errored":z["errored"],"notRun":len(z["missing"]),"results":z["results"],"exactPassed":exact}
    # Use the original mandatory CLI verifier independently, then require
    # identical raw result and unmodified XML digest inventory.
    aggregate_exit=0 if all(s["state"]=="COMPLETED" and s["gradleExit"]==0 for s in states.values()) else 1
    original_receipt=p/"original-strict-instrumentation.json"
    require(not original_receipt.exists())
    cli=subprocess.run([sys.executable,"-I","-B",str(ROOT/"verify-instrumentation.py"),".",str(ROOT/"combined-isolated-1341-api-inventory.json"),str(original_receipt),"--gradle-exit",str(aggregate_exit)],stdin=subprocess.DEVNULL,timeout=60)
    original=load(original_receipt);require(original=={**raw,"inventorySha256":API_SHA,"gradleExitCode":aggregate_exit,"valid":raw["valid"] and aggregate_exit==0})
    require(cli.returncode==(0 if original["valid"] else 1) and hashes=={str(p):sha(p) for m in target for p in xml_paths(m)})
    strict=independent_strict_xml(target);cohorts_ok=verify_comms_cohorts(target["feature-comms"]);ok=ok and strict and original["valid"] and cohorts_ok
    report={**identity(),"inventorySha256":TARGET_SHA,"fullApiInventorySha256":API_SHA,"originalTestInventorySha256":FULL_SHA,"original247ApiRetained":247,"original613HostRetained":613,"originalStrictXmlExact":strict,"commsFreshCohortsVerified":cohorts_ok,"original49OneProcess":False,"original49WholeClassesIsolated":True,"commsCohortCounts":list(COMMS_COHORT_COUNTS),"originalVerifierReceiptSha256":sha(original_receipt),"hostExpected":HOST_TOTAL,"hostAllExact":host_ok,"apiExpected":API_TOTAL,"apiPassed":sum(v["passed"] for v in modules.values()),"combinedExpected":HOST_TOTAL+API_TOTAL,"combinedExactPassed":None,"isolatedCoverageExactPassed":HOST_TOTAL+API_TOTAL if ok else None,"apksBound":apks,"cleanupVerified":cleanup,"modules":modules,"rawXmlSha256":hashes,"valid":bool(ok),"voiceCaptureReal":False,"cameraActivityLaunched":False,"providerReadValidated":False,"actualAccountDeletion":False,"actualHostVideoProviderRead":False}
    write(p/"selection-observation.json",report);print("Isolated test coverage (same-process stress unresolved):", "PASS" if ok else "HELD","API",report["apiPassed"],"/",API_TOTAL,"; provider and production OFF")
    return 0 if ok else 1
def main(argv):
    identity();p=proof()
    if argv==["bind-apks"]:bind_apks();return 0
    if argv==["host-run"]:return host_runs()
    if len(argv)==6 and argv[0] in ("owner","host","cleanup-list","run"):
        if argv[0]=="owner":return 0 if owner_checked(argv[1:]) else 1
        if argv[0]=="host":print(host_state(argv[1:]));return 0
        if argv[0]=="cleanup-list":print(cleanup_list(argv[1:]));return 0
        return execute(argv[1:])
    if len(argv)==2 and argv[0]=="cleanup":
        require(argv[1] in CLEANUP_CATEGORIES.values());write(p/"selection-cleanup.json",{**identity(),"cleanupCategory":argv[1],"cleanupVerified":argv[1]=="VERIFIED"});return 0
    if argv==["verify"]:return verify()
    return 1
if __name__=="__main__":
    try:raise SystemExit(main(sys.argv[1:]))
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("Isolated coverage fixed gate held.");raise SystemExit(1)
