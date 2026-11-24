package com.martin.workout

data class Slot(
    val id: String,
    val exercise: String,
    val sets: Int,
    val repMin: Int,
    val repMax: Int,
    val supersetWithNext: Boolean = false,
    val tips: List<String> = emptyList(),
)

data class Workout(val key: String, val slots: List<Slot>)

private const val WARMUP_HEAVY =
    "Warm-up: 1 light set × 8-10, then heavier × 3-5, then heavy × 1-2."
private const val WARMUP_SHORT = "Warm-up: 1-2 quick sets, upper body is already warm."
private const val PARTIALS =
    "Last set: after failure, add 3-5+ half reps in the stretched (bottom) position."

// Jeremy Ethier, "The #1 Full Body Routine to Build Muscle & Lose Fat" (youtube.com/watch?v=B12MXF0bSFo).
val PROGRAM: List<Workout> = listOf(
    Workout(
        "A", listOf(
            Slot(
                "A1", "Incline Dumbbell Press", 3, 8, 12, tips = listOf(
                    WARMUP_HEAVY,
                    "Bench angle: phone-on-sternum test. Phone tilts down = steep sternum, use a steeper incline. Phone flat = 1-2 notches up is enough; higher just hits shoulders.",
                    "Tuck elbows into an arrow shape on the way down; press up and back toward the collarbone.",
                )
            ),
            Slot(
                "A2", "Barbell Squat", 3, 6, 8, tips = listOf(
                    WARMUP_HEAVY,
                    "Long femurs / stiff ankles: hips back and more forward lean is fine. Can't squat deep? Elevate heels on plates to stay upright and hit quads more.",
                )
            ),
            Slot(
                "A3", "Dumbbell Chest-Supported Row", 3, 8, 12, tips = listOf(
                    WARMUP_SHORT,
                    "Bench at 45°, chest down, legs slightly bent, feet planted.",
                    "Elbows out in an arrow shape. Squeeze shoulder blades hard at the top, let them fully open at the bottom.",
                    "Keep forearms vertical; if they bend up, biceps are taking over - lighten the weight.",
                    PARTIALS,
                )
            ),
            Slot(
                "A4", "Leg Curl", 3, 10, 15, tips = listOf(
                    "Seated leg curl grows hamstrings more than lying (bigger stretch) - prefer it if available.",
                    "Don't fully straighten the legs at the start of each rep - the first ~15° is mostly calves.",
                )
            ),
            Slot(
                "A5", "Incline Dumbbell Curl", 3, 8, 12, supersetWithNext = true, tips = listOf(
                    "Superset: go straight into overhead extensions, 3 rounds.",
                    "Lying on an incline bench gives the biceps a deep stretch.",
                    "Cable option: behind-the-body cable curl.",
                )
            ),
            Slot(
                "A6", "Dumbbell Overhead Triceps Extension", 3, 8, 12, tips = listOf(
                    "Arm overhead trains the triceps long head, which pressing barely grows.",
                    "Cable option: overhead rope extension.",
                )
            ),
        )
    ),
    Workout(
        "B", listOf(
            Slot(
                "B1", "Barbell Bench Press", 3, 4, 6, tips = listOf(
                    WARMUP_HEAVY,
                    "Heavy, low reps for strength too - use a spotter.",
                    "Shoulders complain? Go lighter with more reps, or swap to flat dumbbell press.",
                )
            ),
            Slot(
                "B2", "Romanian Deadlift", 3, 6, 8, tips = listOf(
                    "Shoulder-width stance, grip just outside the knees, brace the core.",
                    "Imagine a band pulling your hips back; knees fairly straight, bar slides along thighs.",
                    "Stop when hips can't go further back - going lower only rounds the lower back. Depth depends on arm length.",
                    "Drive hips forward on the way up.",
                )
            ),
            Slot(
                "B3", "Lat Pulldown", 3, 8, 12, tips = listOf(
                    "Fairly wide grip, lean back slightly, pull to the upper chest. Mostly upper/outer back - fine if you don't feel lats much.",
                    PARTIALS,
                )
            ),
            Slot(
                "B4", "Walking Lunge (reps per leg)", 3, 6, 10, tips = listOf(
                    "Glute focus: wide step, knee over foot, lean torso slightly forward with a straight back.",
                    "Control the descent; back knee hovers just above the floor.",
                )
            ),
            Slot(
                "B5", "Cable Lateral Raise", 3, 10, 15, supersetWithNext = true, tips = listOf(
                    "Superset: go straight into reverse crunches, 3 rounds.",
                    "Behind-the-body, cable 3-4 notches up from the bottom for a deep stretch.",
                )
            ),
            Slot(
                "B6", "Reverse Crunch", 3, 10, 15, tips = listOf(
                    "On a bench or mat, legs bent 90°. Bring knees to chest by curling the pelvis - even just lifting the tailbone counts.",
                    "Go as high as you can, lower slowly.",
                )
            ),
        )
    ),
    Workout(
        "C", listOf(
            Slot(
                "C1", "Seated Dumbbell Shoulder Press", 3, 8, 12, tips = listOf(
                    WARMUP_HEAVY,
                    "Bench 1-2 notches down from upright - easier on shoulder mobility.",
                    "Elbows flare out as you press; tuck them slightly in front of the body as you lower.",
                )
            ),
            Slot(
                "C2", "Dumbbell Row", 3, 8, 12, tips = listOf(
                    "Same-side hand and knee on the bench, other leg planted wide.",
                    "Lats: elbow tight to the side, drive it back toward the hip in a sweeping arc.",
                    "Forearm vertical (don't curl it), no torso rotation, back flat; pull until the elbow reaches the torso.",
                    PARTIALS,
                )
            ),
            Slot(
                "C3", "Barbell Hip Thrust", 3, 10, 15, tips = listOf(
                    "Don't arch the back: brace the core like you're about to be punched, squeeze glutes hard.",
                    "At the top the back is flat and the glutes burn.",
                    "Swap: dumbbell step-ups on a bench, lean forward slightly, alternate legs.",
                )
            ),
            Slot(
                "C4", "Leg Extension", 3, 10, 15, tips = listOf(
                    "Grows the rectus femoris that squats miss.",
                    "If the machine allows, lean back - the extra stretch boosts growth.",
                )
            ),
            Slot(
                "C5", "Seated Cable Chest Fly", 3, 10, 15, tips = listOf(
                    "Pad or foam roller between back and bench for a deeper stretch.",
                    "Pec deck is an option but is hardest at the squeeze.",
                    PARTIALS,
                )
            ),
            Slot(
                "C6", "Standing Calf Raise", 3, 10, 15, supersetWithNext = true, tips = listOf(
                    "Superset: go straight into reverse cable flyes, 3 rounds.",
                    "Standing beats seated. Leg press, Smith machine or single-leg with a dumbbell - legs straight.",
                    "Pause at the bottom of every rep for a deep stretch.",
                )
            ),
            Slot(
                "C7", "Reverse Cable Fly", 3, 10, 15, tips = listOf(
                    "Cables slightly above shoulder height. Right hand grabs the left cable and vice versa.",
                    "Let arms cross at the start for a deeper rear-delt stretch, then sweep outward.",
                )
            ),
        )
    ),
)

fun workout(key: String): Workout =
    PROGRAM.firstOrNull { it.key == key } ?: error("Unknown workout '$key', expected one of ${PROGRAM.map { it.key }}")

/** The program slots for [key] with the user's edits from [overrides] applied; tips stay with the slot. */
fun effectiveSlots(key: String, overrides: List<SlotOverride>): List<Slot> {
    val byId = overrides.associateBy { it.slot }
    return workout(key).slots.map { slot ->
        byId[slot.id]?.let { slot.copy(exercise = it.exercise, sets = it.sets, repMin = it.repMin, repMax = it.repMax) } ?: slot
    }
}
