# Native smoke gates · no accounts or production data

**Android**, using a debug build with staging disabled. Compile test APKs without a device:
```sh
./gradlew -Phypou.enableStaging=false :androidApp:assembleDebug :androidApp:assembleDebugAndroidTest
```
Connect an authorized emulator or test Android device, then run `./gradlew -Phypou.enableStaging=false :androidApp:connectedDebugAndroidTest`. The test rejects staging before launching any activity, explicitly opens the demo, checks each selected native tab, recreates the activity and verifies subsequent navigation. Test libraries are isolated to tests/debug. The three feature modules also accept AndroidJUnitRunner/Compose instrumentation sources (`:feature-explore:compileDebugAndroidTestKotlinAndroid`, analogous for Account/Comms); a NO-SOURCE result is not an executed test.

**Apple**, on a Mac with matching Xcode, JDK and a bootable simulator:
```sh
xcodebuild -showdestinations -project iosApp/HypouKMP.xcodeproj -scheme HypouKMP
xcodebuild -project iosApp/HypouKMP.xcodeproj -scheme HypouKMP -configuration Debug -destination "platform=iOS Simulator,id=$SIMULATOR_UDID" -resultBundlePath /tmp/HypouHostSmoke.xcresult CODE_SIGNING_ALLOWED=NO test
```
Select a real listed UDID, and use a new result bundle path per run. A dedicated UI-test target launches Debug with `--qa-offline-fixtures`, which prevents the network stack from initializing even if the operator has staging configured. This launch argument has no effect in Release. This smoke confirms navigation only; Apple authorization, camera/photo-library interaction, push registration, background network transitions and physical-device behavior need their own test gates.
