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

## Feasibility review and phased AI plan

The proposal for an on-device Kotlin assistant with a cloud backend was
reviewed against this app's current constraints. Verdict: the direction is
feasible as a staged roadmap, but several parts conflict with the current
privacy model and must be changed before implementation.

### Feasibility verdict

| Proposal item | Verdict | Notes |
| :--- | :--- | :--- |
| Jetpack Compose UI, Room DB, Kotlin, API 26+ | Already in place | `app/build.gradle.kts` uses Compose, Room 2.6.1, and `minSdk = 26`. |
| On-device LLM via MediaPipe LLM Inference API | Feasible, verify first | Requires a multi-GB model file that cannot ship in the APK. Confirm the API's current status and supported model list before committing, since Google has been moving on-device LLM support to newer runtimes. Phi-3 support must be confirmed; Gemma 2B is the safer first choice. |
| MLC LLM or llama.cpp as alternatives | Keep as fallbacks | Higher integration cost; no change to the recommendation. |
| Background sync with WorkManager and Retrofit | Conflicts with current design | The app declares no Internet permission and disables backup. Adding sync requires a deliberate privacy decision, a new permission, and a user-visible opt-in. Automatic upload also conflicts with the proposal's own rule that data leaves the device only when the user certifies. |
| FCM to deliver the certified PDF | Not recommended | Push payloads are not suited to PDFs and add a Google Play services dependency. Prefer an authenticated download or an explicit user-initiated pull. |
| Two backends (Spring Boot and FastAPI) | Pick one | Running both increases operational cost. Choose a single backend for the MVP. |
| Regulatory checks (REACH, IFRA) | Partly feasible | Regulatory text is available, but IFRA standards and some ECHA/vendor datasets have licence terms. Confirm licensing before loading them into Room. PubChem is usable with attribution and rate limits. |
| LLM as the calculator (dilution, methanol and catalyst amounts, sugar correction) | Not feasible as stated | Calculations must be deterministic, unit-tested Kotlin code with source-cited formulas and named inputs. The LLM may only format, explain, or ask for missing inputs. A language model should not compute quantities for safety-relevant processes. |
| Color from a photo with a local vision model | Not feasible on the text model | A 2B text model does not analyse images. Use CameraX for capture and a deterministic colour measurement, or defer until a vision-capable runtime is validated. |
| Offline voice dictation with SpeechRecognizer | Conditionally feasible | Offline recognition needs a downloaded language pack and depends on the device's recogniser; test on target devices and confirm no network use. |
| Six subtypes (perfume, cleaning, colour, biofuel, drinks, bio-degradable plastic) | Scope change | The app currently targets perfume, biofuel, plant enricher, and colour/dye. Cleaning, drinks, and plastic need explicit scope approval and their own reference data. |
| Monetisation and consulting claims | Out of scope for the codebase | Business positioning is not validated by this repository. Do not state compliance or "IP-safe" guarantees in product copy without legal review. |

### Scope decisions

- Subtype: perfume only.
- Mode: on-device only, offline for the time being.
- Backend: none. No sync, no certification upload, and no INTERNET permission.
  Report output stays on the device and is exported only through the existing
  user-selected destination.

### Phased plan

1. **Model spike (no product change).** Only if an on-device model is still
   wanted: confirm the runtime, a model that fits target devices' RAM, and its
   licence. Measure load time, memory use, and output quality on two physical
   devices. Decide go or no-go on those numbers.
2. **Deterministic perfume core.** `PerfumeBatch` in `Domain.kt` computes
   fragrance concentrate and solvent masses from a batch total, and note masses
   from note percentages. It rejects non-positive values, concentrations above
   100%, duplicate notes, and note percentages that do not total 100%. Results
   are mass-only (grams); no mass-to-volume conversion is made. Values are
   rounded to four decimal places. Covered by `PerfumeBatchTest`.
3. **Perfume reference data.** Add a versioned, licensed reference table in Room
   with a source, date, and licence recorded per row, for example IFRA limits
   and allergen flags. Do not ship data whose terms have not been checked.
   Confirm the IFRA licence before loading it.
4. **Read-only assistant on the existing action model.** Extend the current
   approve-then-run assistant so that any local model may only propose
   formatting or explanations over stored perfume records. Every model output is
   a draft the user approves. Add tests that reject answers not grounded in the
   Room context.
5. **UI for the calculator.** Add a Compose screen to enter a batch total,
   concentrate percentage, and note percentages, and show the computed masses
   next to the saved revision.
6. **Release gates.** Each step keeps the existing emulator check, unit tests,
   lint, and the Google Play handoff above. Evidence checks remain labelled as
   non-certifying, as stated at the top of this README.
