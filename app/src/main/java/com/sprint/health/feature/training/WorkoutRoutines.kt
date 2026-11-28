package com.sprint.health.feature.training

data class RoutineExerciseConfig(
    val exerciseId: String,
    val targetSets: Int,
    val targetRepsOrDuration: String,
    val restSeconds: Int = 60
)

data class WorkoutRoutine(
    val id: String,
    val name: String,
    val focus: String = "",
    val description: String,
    val targetMuscles: List<MuscleGroup>,
    val equipment: String,
    val difficulty: Difficulty,
    val estimatedMinutes: Int,
    val exercises: List<RoutineExerciseConfig>
)

object WorkoutRoutines {
    val allRoutines: List<WorkoutRoutine> = listOf(
        WorkoutRoutine(
            id = "push_day",
            name = "Push",
            focus = "Chest · Shoulders · Triceps",
            description = "Compound pressing and isolation movements targeting chest, anterior shoulders, and triceps.",
            targetMuscles = listOf(MuscleGroup.Chest, MuscleGroup.Shoulders, MuscleGroup.Triceps),
            equipment = "Barbell, dumbbells & bench",
            difficulty = Difficulty.Intermediate,
            estimatedMinutes = 45,
            exercises = listOf(
                RoutineExerciseConfig("barbell_bench_press", 4, "8–10 reps", 90),
                RoutineExerciseConfig("incline_dumbbell_press", 3, "10–12 reps", 75),
                RoutineExerciseConfig("dumbbell_shoulder_press", 3, "10–12 reps", 60),
                RoutineExerciseConfig("dumbbell_lateral_raise", 3, "12–15 reps", 60),
                RoutineExerciseConfig("cable_triceps_pushdown", 3, "12–15 reps", 60)
            )
        ),
        WorkoutRoutine(
            id = "pull_day",
            name = "Pull",
            focus = "Back · Biceps · Rear shoulders",
            description = "Comprehensive vertical and horizontal pulling targeting back width, rhomboids, rear delts, and biceps.",
            targetMuscles = listOf(MuscleGroup.Back, MuscleGroup.Biceps, MuscleGroup.Shoulders),
            equipment = "Cable machine & dumbbells",
            difficulty = Difficulty.Intermediate,
            estimatedMinutes = 45,
            exercises = listOf(
                RoutineExerciseConfig("lat_pulldown", 4, "10–12 reps", 75),
                RoutineExerciseConfig("seated_cable_row", 3, "10–12 reps", 75),
                RoutineExerciseConfig("one_arm_dumbbell_row", 3, "10–12 reps/side", 60),
                RoutineExerciseConfig("reverse_fly", 3, "12–15 reps", 60),
                RoutineExerciseConfig("dumbbell_biceps_curl", 3, "12 reps", 60)
            )
        ),
        WorkoutRoutine(
            id = "leg_day",
            name = "Legs",
            focus = "Quads · Hamstrings · Glutes · Calves",
            description = "High-efficiency lower body session emphasizing knee and hip extension, hamstring loading, and calf strength.",
            targetMuscles = listOf(MuscleGroup.Legs, MuscleGroup.Glutes),
            equipment = "Dumbbells, barbell & machines",
            difficulty = Difficulty.Intermediate,
            estimatedMinutes = 50,
            exercises = listOf(
                RoutineExerciseConfig("goblet_squat", 4, "10–12 reps", 90),
                RoutineExerciseConfig("romanian_deadlift", 3, "10–12 reps", 90),
                RoutineExerciseConfig("leg_press", 3, "10–12 reps", 75),
                RoutineExerciseConfig("hip_thrust", 3, "10–12 reps", 60),
                RoutineExerciseConfig("standing_calf_raise", 3, "15 reps", 45)
            )
        ),
        WorkoutRoutine(
            id = "full_body_beginner",
            name = "Full body",
            focus = "Full body foundational strength",
            description = "Balanced introductory session covering foundational movement patterns: push, pull, squat, hinge, and core.",
            targetMuscles = listOf(MuscleGroup.Chest, MuscleGroup.Back, MuscleGroup.Legs, MuscleGroup.Core),
            equipment = "Dumbbells & mat",
            difficulty = Difficulty.Beginner,
            estimatedMinutes = 40,
            exercises = listOf(
                RoutineExerciseConfig("goblet_squat", 3, "10 reps", 60),
                RoutineExerciseConfig("push_up", 3, "8–12 reps", 60),
                RoutineExerciseConfig("seated_cable_row", 3, "10–12 reps", 60),
                RoutineExerciseConfig("dumbbell_shoulder_press", 3, "10 reps", 60),
                RoutineExerciseConfig("plank", 3, "30–45 sec", 45)
            )
        ),
        WorkoutRoutine(
            id = "home_bodyweight",
            name = "Home bodyweight",
            focus = "Push · Legs · Core calisthenics",
            description = "Calisthenics workout requiring zero gym equipment. Focuses on push mechanics, unilateral leg strength, and trunk stability.",
            targetMuscles = listOf(MuscleGroup.Chest, MuscleGroup.Legs, MuscleGroup.Core, MuscleGroup.Triceps),
            equipment = "Bodyweight & mat",
            difficulty = Difficulty.Beginner,
            estimatedMinutes = 30,
            exercises = listOf(
                RoutineExerciseConfig("push_up", 3, "10–15 reps", 60),
                RoutineExerciseConfig("bulgarian_split_squat", 3, "10 reps/leg", 60),
                RoutineExerciseConfig("glute_bridge", 3, "15 reps", 45),
                RoutineExerciseConfig("close_grip_push_up", 3, "8–10 reps", 60),
                RoutineExerciseConfig("dead_bug", 3, "10 reps/side", 45)
            )
        ),
        WorkoutRoutine(
            id = "core_and_stability",
            name = "Core",
            focus = "Anti-extension & trunk stability",
            description = "Anti-extension, anti-lateral flexion, and anti-rotation stability work protecting the lumbar spine.",
            targetMuscles = listOf(MuscleGroup.Core, MuscleGroup.Glutes),
            equipment = "Mat & floor",
            difficulty = Difficulty.Beginner,
            estimatedMinutes = 25,
            exercises = listOf(
                RoutineExerciseConfig("plank", 3, "45 sec", 45),
                RoutineExerciseConfig("side_plank", 3, "30 sec/side", 45),
                RoutineExerciseConfig("bird_dog", 3, "10 reps/side", 30),
                RoutineExerciseConfig("dead_bug", 3, "10 reps/side", 30)
            )
        ),
        WorkoutRoutine(
            id = "cardio_starter",
            name = "Cardio starter",
            focus = "Aerobic base & daily movement",
            description = "Gentle cardiovascular conditioning session building aerobic base and daily active movement habits.",
            targetMuscles = listOf(MuscleGroup.Cardio, MuscleGroup.Legs),
            equipment = "Walking path or stationary bike",
            difficulty = Difficulty.Beginner,
            estimatedMinutes = 25,
            exercises = listOf(
                RoutineExerciseConfig("walking", 1, "20–25 min", 0),
                RoutineExerciseConfig("stationary_cycling", 1, "15–20 min", 0),
                RoutineExerciseConfig("hip_flexor_stretch", 1, "45 sec/side", 15),
                RoutineExerciseConfig("ankle_mobility", 1, "10 reps/side", 15)
            )
        ),
        WorkoutRoutine(
            id = "mobility_session",
            name = "Mobility",
            focus = "Spine, hips & joint recovery",
            description = "Joint-by-joint mobility and flexibility sequence relieving postural tension in shoulders, thoracic spine, and hips.",
            targetMuscles = listOf(MuscleGroup.Mobility),
            equipment = "Mat & floor",
            difficulty = Difficulty.Beginner,
            estimatedMinutes = 20,
            exercises = listOf(
                RoutineExerciseConfig("cat_cow", 2, "10 reps", 30),
                RoutineExerciseConfig("thoracic_rotation", 2, "8–10 reps/side", 30),
                RoutineExerciseConfig("hip_flexor_stretch", 2, "45 sec/side", 30),
                RoutineExerciseConfig("ankle_mobility", 2, "10 reps/side", 30)
            )
        )
    )

    fun getById(id: String): WorkoutRoutine? = allRoutines.find { it.id == id }
}

