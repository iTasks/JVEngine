package com.jvengine.toys.domain

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * First-order estimates. Constants are rough engineering assumptions, not measured values.
 * Lengths in mm, energies in J, times in s.
 */
object Simulation {
    private const val ROLL_TURNS = 3.0
    private const val EFFICIENCY = 0.85
    private const val LAUNCH_HEIGHT_MM = 1500.0
    private const val GLIDE_AIRSPEED_MM_S = 2000.0
    private const val MAX_GLIDE_RATIO = 10.0
    private const val SPIN_BASE_S = 30.0
    private const val YOYO_BASE_S = 20.0
    private const val YOYO_STRING_REF_MM = 800.0
    private const val MOMENT_REF_G_MM2 = 10000.0
    private const val WOOD_DENSITY_G_MM3 = 0.0007
    private const val PULL_SPEED_MM_S = 1000.0
    private const val BAND_K_J_PER_TURN2 = 0.0005
    private const val SPRING_REF_WIRE_MM = 1.2
    private const val PROP_POWER_W = 0.5
    private const val LAUNCH_EFFICIENCY = 0.5
    private const val CAR_MASS_KG_PER_100MM = 0.05
    private const val FRICTION = 0.3
    private const val JUMP_MASS_KG = 0.02
    private const val GRAVITY = 9.81
    private const val MOTOR_RPM_AT_3V = 10000.0
    private const val MOTOR_REF_VOLTAGE = 3.0
    private const val WHEEL_RADIUS_MM = 20.0
    private const val BATTERY_MAH = 220.0
    private const val MOTOR_CURRENT_MA = 150.0
    private const val LED_BUDGET_S = 600.0

    fun run(t: Template, v: Map<String, Double>): Map<String, Double> = when (t.id) {
        "manual_car" -> mapOf("roll_distance" to ROLL_TURNS * PI * v.getValue("wheel_diameter") * EFFICIENCY)
        "manual_glider" -> {
            val aspect = v.getValue("wing_span") / v.getValue("wing_chord")
            val dihedralFactor = 1 - 0.005 * v.getValue("dihedral_deg")
            val ratio = min(MAX_GLIDE_RATIO, 2 + 0.5 * aspect) * dihedralFactor
            val distance = LAUNCH_HEIGHT_MM * ratio
            mapOf("glide_distance" to distance, "glide_time" to distance / GLIDE_AIRSPEED_MM_S)
        }
        "manual_spinner" -> mapOf(
            "spin_time" to SPIN_BASE_S * (v.getValue("arm_length") / 50) * (v.getValue("thickness") / 5),
        )
        "string_yoyo" -> {
            val r = v.getValue("disc_diameter") / 2
            val mass = WOOD_DENSITY_G_MM3 * PI * r * r * v.getValue("disc_thickness")
            val inertia = 0.5 * mass * r * r
            mapOf(
                "moment_of_inertia" to inertia,
                "spin_time" to YOYO_BASE_S * (inertia / MOMENT_REF_G_MM2) * (v.getValue("string_length") / YOYO_STRING_REF_MM),
            )
        }
        "string_spinner" -> mapOf(
            "spin_time" to SPIN_BASE_S * (v.getValue("top_diameter") / 50),
            "spin_speed" to 60 * PULL_SPEED_MM_S / (PI * v.getValue("pulley_diameter")),
        )
        "spring_jumper" -> {
            val energyNmm = 0.5 * v.getValue("spring_rate") * v.getValue("compression").pow(2)
            mapOf(
                "stored_energy" to energyNmm / 1000,
                "jump_height" to energyNmm * LAUNCH_EFFICIENCY / (JUMP_MASS_KG * GRAVITY),
            )
        }
        "spring_launch_car" -> {
            val energyJ = BAND_K_J_PER_TURN2 * v.getValue("spring_turns").pow(2) *
                (v.getValue("spring_wire_d") / SPRING_REF_WIRE_MM).pow(4)
            val massKg = CAR_MASS_KG_PER_100MM * v.getValue("body_length") / 100
            mapOf(
                "stored_energy" to energyJ,
                "launch_distance" to energyJ * 1000 * LAUNCH_EFFICIENCY / (FRICTION * massKg * GRAVITY),
            )
        }
        "rubber_band_car" -> {
            val turns = v.getValue("band_turns")
            mapOf(
                "stored_energy" to BAND_K_J_PER_TURN2 * turns * turns,
                "run_distance" to turns * 2 * PI * v.getValue("wheel_diameter") * EFFICIENCY,
            )
        }
        "rubber_band_propeller" -> {
            val turns = v.getValue("band_turns")
            val energyJ = BAND_K_J_PER_TURN2 * turns * turns
            val pitchFactor = max(0.1, sin(Math.toRadians(v.getValue("blade_pitch_deg"))) / sin(Math.toRadians(45.0)))
            mapOf(
                "stored_energy" to energyJ,
                "flight_time" to energyJ * EFFICIENCY / (PROP_POWER_W * pitchFactor),
            )
        }
        "electric_motor_toy" -> {
            val motorRpm = MOTOR_RPM_AT_3V * v.getValue("battery_voltage") / MOTOR_REF_VOLTAGE
            val wheelRpm = motorRpm / v.getValue("gear_ratio")
            mapOf(
                "speed" to 2 * PI * WHEEL_RADIUS_MM * wheelRpm / 60,
                "run_time" to BATTERY_MAH / MOTOR_CURRENT_MA * 3600,
            )
        }
        "electric_light_sound_toy" -> mapOf("led_on_time" to LED_BUDGET_S / v.getValue("led_count"))
        "doll_articulated" -> mapOf(
            "reach" to v.getValue("limb_length") * sin(Math.toRadians(v.getValue("joint_range_deg"))),
        )
        "manual_logic_puzzle" -> mapOf("unlock_sequence_length" to Math.round(v.getValue("lid_count")).toDouble())
        else -> emptyMap()
    }
}
