# JVEngine Chem Lab

Chem Lab is an offline-first Android MVP for recording work on perfume, biofuel,
plant enricher, and color/dye projects. Open this directory as a Gradle project
in Android Studio. The app uses Kotlin, Jetpack Compose, and Room/SQLite and
supports Android 8.0 (API 26) and later.

- Catalog materials and record formulation revisions. Mass and volume totals
  remain separate; the app does not infer a conversion between them.
- Save experiments and batch notes against the revision used. Record safety
  evidence, marketing names, product reviews, packaging notes, and patent
  drafts. Import attachments into app-private storage and export individual
  files only to a destination you select. A destination may be cloud-backed.
- Propose and approve read-only assistant actions to search project notes,
  compare revisions, or identify missing evidence. These actions run locally
  and do not require a model or API credentials.

The app has no Internet permission and automatic backup is disabled. Save
needed copies before uninstalling. A local LLM, external provider credentials
and search, encrypted full backup/restore, reusable template exchange, and
industrial quality/release workflows are not implemented. Evidence checks
do not establish human or environmental safety, regulatory compliance, or
production readiness. Patent notes are not legal advice.

## Original goals
1. Make a chemical composition for color, scent, non-volatile substances, or biofuel
2. Save compositions for future use
3. Save the patent file
4. Save a proper marketing name
5. Can be distributed as a template
6. Can save review of the finished product
7. Can produce proper packaging
8. Can be used for industrial-level production
9. Can be checked for harmful substances and ensure it is not hazardous to humans or ecology

## Pre-release emulator check

Run the local Python CLI on Linux or macOS with Python 3.10+, JDK 17, and the
Android SDK (Android 35 and current Platform-Tools). Set `ANDROID_HOME` to the
SDK directory. To start an emulator from the CLI, also install Android Emulator
and create an AVD with a compatible system image in Android Studio's Device
Manager. PyScript runs in the browser and cannot invoke the local Android SDK
or Gradle; this script runs in your terminal, with no Python packages to install.

From `chem-lab/`:

```sh
# Use the only emulator shown by adb:
python3 emulator_check.py

# If more than one emulator is listed, choose one explicitly:
python3 emulator_check.py --serial emulator-5554

# Start a new instance of an installed AVD:
python3 emulator_check.py --avd Pixel_API_35

# Optional headless start and longer boot wait:
python3 emulator_check.py --avd Pixel_API_35 --headless --boot-timeout 300
```

Use `"$ANDROID_HOME/platform-tools/adb" devices -l` to find emulator serials
or `"$ANDROID_HOME/emulator/emulator" -list-avds` to find installed AVD names.
The CLI ignores physical devices and runs these checks in order:

1. Use the Gradle wrapper to run JVM debug unit tests (`:app:testDebugUnitTest`),
   debug lint (`:app:lintDebug`), and build the app (`:app:assembleDebug`) and
   instrumentation APK (`:app:assembleDebugAndroidTest`).
2. Wait for the selected emulator to boot and install both APKs with
   `adb install -r` (`-t` for the instrumentation APK), without uninstalling
   the app or clearing its data.
3. Run the required on-device suite using
   `com.jvengine.chemlab.test/androidx.test.runner.AndroidJUnitRunner`.
   The runner must report at least one test and a successful completion.
4. Launch `com.jvengine.chemlab/.MainActivity` as a smoke check, then leave
   the emulator running for manual testing.

The CLI exits nonzero on any failure. The boot wait defaults to 180 seconds.
On failure, the CLI stops only an AVD that it started.

Run the Python CLI's unit tests with:

```sh
python3 -B -m unittest discover -s tests -v
```

## Google Play handoff

The CLI never signs a release, uploads artifacts, or publishes to Google Play.
After the debug checks and manual emulator testing pass, verify that the
release's version code and target API meet Play requirements. Build a signed
**release Android App Bundle (`.aab`)** with Android Studio or a separately
configured `./gradlew :app:bundleRelease`, using your upload key. Keep the
keystore and signing credentials out of Git. Upload the signed bundle to a
Play Console internal testing track, complete the required store and policy
declarations, and review the test results before promoting the release. Do not
upload the CLI's debug APK.
