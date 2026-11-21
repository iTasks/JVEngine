# JVEngine-Toys (Android)

Kotlin Android app for designing toys from a template or from your own definition. It shows a preview and simulation, checks feasibility, estimates cost and time for DIY and batch production, and exports patterns. It runs on the device with an embedded database. iOS is deferred until an iOS device is available.

## Layout

- `app/src/main/java/com/jvengine/toys/domain/`: pure Kotlin core, with no Android dependencies.
  - `Model.kt`, `Codec.kt`: template model, decoding, and validation against `../../templates/README.md`.
  - `Geometry.kt`: part outlines, areas, and volumes in mm.
  - `Simulation.kt`: first-order mechanism estimates per template.
  - `Design.kt`: evaluation, feasibility checks, and cost/time estimates.
  - `Exporter.kt`: writes `summary.txt`, `bill_of_materials.csv`, `assembly.txt`, and one SVG per flat part.
  - `Assistant.kt`: keyword matching of a request to a template, and a draft template for review. `LanguageModel` is a placeholder interface because no model is bundled.
- `app/src/main/java/com/jvengine/toys/data/Database.kt`: Room entities for imported templates and saved designs, and the repository. Built-in templates are read from the bundled assets, which the Gradle build copies from `../../templates`.
- `app/src/main/java/com/jvengine/toys/MainActivity.kt`: Compose UI with library search, template import, parameter sliders, material chips, a part preview, checks, estimates, save, and export.
- `app/src/test/java/com/jvengine/toys/DomainTest.kt`: JUnit tests for the domain core.

## Build and test

From this directory:

```
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

## Simulation assumptions

The simulation uses simple first-order formulas with fixed constants, for example the spring and rubber-band energy models, glide range, spin time, and battery run time. These are estimates for comparing designs, not calibrated physics. Constants should be validated against real builds before a design is trusted.

## Known limits

- The UI and Room code have not been compiled or run on a device yet.
- Only the domain core is covered by tests so far.
- Pattern export produces SVG only. STL for 3D print and DXF for CNC are not implemented.
- Overhang checks are skipped.
- The on-device LLM is not bundled. The assistant uses keyword matching for now.
- iOS (Swift) is deferred.
