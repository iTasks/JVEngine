# JVEngine Toy Maker

Toy Maker is a JVEngine project for designing toys from editable templates. Each template describes a toy's parameters, parts, joints, and mechanism. You change the parameters, check the result, and export files for paper-cut, CNC, or 3D-print production.

## What it does

- **Makes toys from templates or instructions.** Start from a built-in template, or define a new one in JSON.
- **Edits designs through parameters.** Change dimensions such as body length or wheel diameter. The parts update to match.
- **Targets your production method.** Choose paper-cut, CNC, or 3D-printed output for each design.
- **Checks behavior and feasibility.** Run first-order mechanism estimates, check wall and fit limits, and estimate cost and time for DIY and batch production.
- **Exports pattern files.** Produces a summary, a bill of materials, assembly steps, and one SVG per flat part.
- **Shares designs as templates.** Templates are plain JSON, so any app or tool can read them.

## Goals

1. Make toys from instructions or templates.
2. Produce designs whose parameters can be edited.
3. Support paper-cut, CNC, and 3D-printed designs.
4. Check designs with simulation, and later with an LLM.
5. Produce a pattern file for each design.
6. Check designs for industrial feasibility.
7. Share designs as templates.

## Current status

| Goal | Status |
|---|---|
| Templates and parameter editing | 13 templates are included. The Android UI has not yet been run on a device. |
| Simulation | First-order estimates only. Constants are not calibrated against real builds. |
| Pattern export | SVG only. STL (3D print) and DXF (CNC) are not implemented. |
| Feasibility | Wall, fit, cost, and time checks. Overhang checks are skipped. |
| LLM checking | Not bundled. The assistant uses keyword matching for now. |
| Template sharing | Templates are JSON files. There is no sharing service yet. |

## Folders

- [`templates/`](templates/README.md): JSON templates for each toy, plus the schema. Start here to add a toy or change a design.
- [`jvengine-toys/`](jvengine-toys/README.md): the Android app (Kotlin) that reads the templates, previews designs, checks feasibility, and exports files. Build and test instructions are in that folder.

## Known limits

- Simulation results are estimates for comparing designs. Validate them against real builds before you trust a design.
- The Android app has not yet been run on a device, and only its domain core has tests.
- The patent draft is a template-based skeleton for review by a patent attorney. It is not legal advice.
- The iOS app is deferred until an iOS device is available.
