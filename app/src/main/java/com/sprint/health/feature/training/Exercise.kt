package com.sprint.health.feature.training

enum class MuscleGroup(val displayName: String) {
    All("All"),
    Chest("Chest"),
    Back("Back"),
    Shoulders("Shoulders"),
    Biceps("Biceps"),
    Triceps("Triceps"),
    Legs("Legs"),
    Glutes("Glutes"),
    Core("Core"),
    Cardio("Cardio"),
    Mobility("Mobility")
}

enum class Difficulty(val displayName: String) {
    Beginner("Beginner"),
    Intermediate("Intermediate"),
    Advanced("Advanced")
}

enum class ExerciseMode {
    Reps,
    Hold,
    Duration,
    Distance
}

enum class ExerciseCategory(val displayName: String) {
    Strength("Strength"),
    Cardio("Cardio"),
    Mobility("Mobility"),
    Bodyweight("Bodyweight")
}

data class Exercise(
    val id: String,
    val name: String,
    val alternateNames: List<String> = emptyList(),
    val primaryMuscle: MuscleGroup,
    val secondaryMuscles: List<MuscleGroup> = emptyList(),
    val category: ExerciseCategory,
    val equipment: String,
    val difficulty: Difficulty,
    val mode: ExerciseMode = ExerciseMode.Reps,
    val description: String,
    val setup: String,
    val executionSteps: List<String>,
    val techniqueCues: List<String>,
    val commonMistakes: List<String>,
    val precautions: List<String>,
    val defaultSets: Int = 3,
    val defaultRepsOrDuration: String = "10–12 reps",
    val defaultRestSeconds: Int = 60,
    val sourceUrl: String = "https://www.acefitness.org/resources/everyone/exercise-library/",
    val license: String = "Curated editorial instruction · ACE reference standard"
)

