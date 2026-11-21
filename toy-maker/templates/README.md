# Toy templates

Each toy is described by one JSON template file in this folder. A template holds the
parameters, parts, joints, and mechanism of a toy. Apps and tools read a template,
let the user change its parameters, and produce paper-cut, CNC, or 3D-print output.

Platform decision: the first app is Kotlin (Android). A Swift (iOS) app is deferred until an
iOS device is available. Simulator location is still open. This schema is platform-neutral
JSON so any app can read it.

## Units

- All lengths are in millimetres (`mm`).
- Angles are in degrees (`deg`).
- Masses are in grams (`g`).
- Energy is in joules (`J`).
- Times are in seconds (`s`).
- Voltages are in volts (`V`).
- Spring rates are in newtons per millimetre (`N_per_mm`).
- Speeds are in millimetres per second (`mm_per_s`).
- Moments of inertia are in gram-millimetres squared (`g_mm2`).

## Top-level fields

| Field | Type | Required | Meaning |
|---|---|---|---|
| `schemaVersion` | integer | yes | Schema version. Currently `1`. |
| `id` | string | yes | Stable snake_case identifier, equal to the file name. |
| `name` | string | yes | Display name. |
| `category` | string | yes | One of `manual`, `spring`, `rubber_band`, `string`, `electric`, `doll`. |
| `summary` | string | yes | One-sentence description. |
| `materials` | array | yes | Subset of `paper`, `wood`, `pla_3d`. Lists the materials this design suits. |
| `use` | string | yes | `diy`, `mass_production`, or `both`. |
| `parameters` | array | yes | Editable inputs (see below). |
| `parts` | array | yes | Parts to cut or print (see below). |
| `joints` | array | no | Connections between parts. |
| `mechanism` | object | yes | Power source and motion model used by the simulator. |
| `tolerances` | object | yes | Fit and manufacturing limits, in mm. |
| `feasibility` | object | yes | Checks the feasibility step runs, with thresholds. |
| `assembly` | array | yes | Ordered assembly steps as short strings. |

## Parameters

Each entry:

- `key`: snake_case name used in formulas and by the editor.
- `label`: display label.
- `unit`: `mm`, `deg`, `g`, `V`, `N_per_mm`, `turns`, `count`, or `ratio` (see Units for the others).
- `default`: default value.
- `min` and `max`: allowed range.

Parts may reference parameters by key in their `size` and `formula` fields. Keep formulas
to simple arithmetic on parameter keys.

## Parts

Each entry:

- `id`: unique within the template.
- `shape`: `rect`, `circle`, `polygon`, `solid`, or `profile`.
- `size`: map of dimension to value or parameter key.
- `thickness`: thickness in mm for flat parts (paper, wood, or cut sheet).
- `quantity`: how many to make.
- `cut_method`: `paper_cut`, `cnc`, `laser`, `print`, or `hand`.

## Joints

Each entry:

- `type`: `tab_slot`, `press_fit`, `pin`, `hinge`, `axle`, or `glue`.
- `parts`: the two part ids being connected.
- `clearance`: clearance in mm for the fit.

## Mechanism

- `power`: `manual`, `spring`, `rubber_band`, `string`, or `battery`.
- `model`: the simulation model the toy uses, for example
  `rolling_glide`, `spring_energy`, `band_torque`, `yoyo_spin`, `dc_motor`, or `joint_pose`.
- `inputs`: parameter keys the model reads.
- `outputs`: values the simulator reports, with units.

## Tolerances

- `kerf_mm`: material removed by a laser or CNC cut. Used for paper and wood.
- `fit_clearance_mm`: default clearance for press fits.
- `min_wall_mm`: minimum wall or part thickness.
- `print_overhang_deg`: maximum unsupported overhang for 3D printing.
- `min_tab_mm`: minimum tab width for tab-and-slot joints.

## Feasibility

- `checks`: list of check ids the feasibility step runs, for example `min_wall`,
  `overhang`, `kerf_fit`, `tab_width`, `part_fit`, `cost_estimate`, `time_estimate`.
- `cost_basis`: short note on what the cost and time estimates count.

## Rules

- Parameter `default` values must lie within `min` and `max`.
- Each part id in `joints` must exist in `parts`.
- Every material in `materials` must be one of `paper`, `wood`, or `pla_3d`.
- `schemaVersion` must be `1`.

## Files

| File | Category | Power source |
|---|---|---|
| `manual_car.json` | manual | push or roll |
| `manual_glider.json` | manual | hand launch |
| `manual_spinner.json` | manual | hand spin |
| `manual_logic_puzzle.json` | manual | none |
| `spring_launch_car.json` | spring | spring |
| `spring_jumper.json` | spring | spring |
| `rubber_band_car.json` | rubber_band | rubber band |
| `rubber_band_propeller.json` | rubber_band | rubber band |
| `string_yoyo.json` | string | string |
| `string_spinner.json` | string | string |
| `electric_motor_toy.json` | electric | battery |
| `electric_light_sound_toy.json` | electric | battery |
| `doll_articulated.json` | doll | none |
