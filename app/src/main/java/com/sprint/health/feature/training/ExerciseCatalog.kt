package com.sprint.health.feature.training

object ExerciseCatalog {
    val allExercises: List<Exercise> = listOf(
        // ==========================================
        // CHEST (4)
        // ==========================================
        Exercise(
            id = "barbell_bench_press",
            name = "Barbell bench press",
            alternateNames = listOf("Bench press", "Flat barbell press"),
            primaryMuscle = MuscleGroup.Chest,
            secondaryMuscles = listOf(MuscleGroup.Triceps, MuscleGroup.Shoulders),
            category = ExerciseCategory.Strength,
            equipment = "Barbell & flat bench",
            difficulty = Difficulty.Intermediate,
            description = "The cornerstone compound horizontal push movement for pectoral strength and anterior chain development.",
            setup = "Lie flat on the bench with eyes directly under the bar. Plant feet flat on the floor, retract shoulder blades, and grip the bar slightly wider than shoulder width.",
            executionSteps = listOf(
                "Unrack the barbell with straight arms directly above the chest.",
                "Inhale and lower the bar under control toward the lower sternum, tucking elbows at roughly 45–75 degrees.",
                "Lightly touch the chest without bouncing.",
                "Drive through the palms and press the bar upward and slightly backward back to the starting lockout position."
            ),
            techniqueCues = listOf("Keep shoulder blades retracted and depressed throughout the rep.", "Drive feet firmly into the floor to maintain whole-body tension."),
            commonMistakes = listOf("Flaring elbows out at 90 degrees, stressing anterior shoulders.", "Bouncing the bar off the ribcage."),
            precautions = listOf("Always use safety pins or a spotter when lifting near failure.")
        ),
        Exercise(
            id = "incline_dumbbell_press",
            name = "Incline dumbbell press",
            alternateNames = listOf("Incline DB press"),
            primaryMuscle = MuscleGroup.Chest,
            secondaryMuscles = listOf(MuscleGroup.Shoulders, MuscleGroup.Triceps),
            category = ExerciseCategory.Strength,
            equipment = "Incline bench & dumbbells",
            difficulty = Difficulty.Intermediate,
            description = "An effective pressing movement with an emphasis on the clavicular head of the pectoralis major.",
            setup = "Set an adjustable bench to an incline of 30 to 45 degrees. Sit back with a dumbbell in each hand resting on your thighs.",
            executionSteps = listOf(
                "Kick the dumbbells up one at a time to shoulder level as you lean back onto the bench.",
                "Position the dumbbells outside the chest with wrists neutral and elbows tucked roughly 45 degrees.",
                "Press the dumbbells upward in a slight arc until arms are extended above upper chest.",
                "Lower the weights slowly with control until dumbbells reach mid-chest level."
            ),
            techniqueCues = listOf("Avoid clanking the dumbbells together at the top.", "Maintain a slight natural arch in the lower back without excessive hyper-extension."),
            commonMistakes = listOf("Setting the bench angle too steep (>45 degrees), turning the exercise into a shoulder press.", "Excessive elbow flaring."),
            precautions = listOf("Avoid dropping heavy dumbbells abruptly from the top position.")
        ),
        Exercise(
            id = "push_up",
            name = "Push-up",
            alternateNames = listOf("Standard push-up", "Floor press"),
            primaryMuscle = MuscleGroup.Chest,
            secondaryMuscles = listOf(MuscleGroup.Core, MuscleGroup.Triceps, MuscleGroup.Shoulders),
            category = ExerciseCategory.Bodyweight,
            equipment = "Bodyweight",
            difficulty = Difficulty.Beginner,
            description = "A foundational closed-kinetic-chain upper-body movement emphasizing pectoral strength and core stiffness.",
            setup = "Begin in a high plank position with hands positioned slightly wider than shoulder width, fingers spread, and feet hip-width apart.",
            executionSteps = listOf(
                "Engage glutes and brace your core so your body forms a straight line from head to heels.",
                "Lower your chest toward the floor by bending elbows back at roughly 45 degrees.",
                "Descend until your chest hovers 1–2 inches above the ground.",
                "Press through the entire palm to return to the starting plank position."
            ),
            techniqueCues = listOf("Keep your neck neutral by gazing a few inches ahead of your hands.", "Do not allow hips to sag or pike upward."),
            commonMistakes = listOf("Elbows flared out like a letter T.", "Sagging lower back indicating loss of core brace."),
            precautions = listOf("Regress to incline push-ups (hands on bench) if wrist or shoulder discomfort occurs.")
        ),
        Exercise(
            id = "cable_fly",
            name = "Cable fly",
            alternateNames = listOf("Standing cable crossover", "Chest fly"),
            primaryMuscle = MuscleGroup.Chest,
            secondaryMuscles = listOf(MuscleGroup.Shoulders),
            category = ExerciseCategory.Strength,
            equipment = "Dual cable column",
            difficulty = Difficulty.Intermediate,
            description = "An isolated horizontal adduction exercise providing continuous resistance throughout the full pectoral range of motion.",
            setup = "Set pulleys at chest height. Take a handle in each hand, take a staggered step forward into a lunge stance, and maintain a slight forward torso lean.",
            executionSteps = listOf(
                "Maintain a slight, fixed bend in your elbows throughout the movement.",
                "Exhale and bring both handles together in a hugging motion across the front of your chest.",
                "Squeeze pectorals hard at peak contraction for 1 second.",
                "Inhale and return slowly along the same wide arc until a comfortable chest stretch is felt."
            ),
            techniqueCues = listOf("Think about bringing your inner biceps together rather than just touching your hands.", "Maintain a stable core without swaying."),
            commonMistakes = listOf("Turning the fly into a press by excessively bending and extending elbows.", "Letting arms hyperextend behind the torso."),
            precautions = listOf("Do not over-stretch at the bottom under heavy load.")
        ),

        // ==========================================
        // BACK (4)
        // ==========================================
        Exercise(
            id = "lat_pulldown",
            name = "Lat pulldown",
            alternateNames = listOf("Cable pulldown", "Wide grip pulldown"),
            primaryMuscle = MuscleGroup.Back,
            secondaryMuscles = listOf(MuscleGroup.Biceps),
            category = ExerciseCategory.Strength,
            equipment = "Lat pulldown machine",
            difficulty = Difficulty.Beginner,
            description = "A primary vertical pulling exercise targeting the latissimus dorsi, teres major, and biceps.",
            setup = "Adjust thigh pads securely. Grip the wide bar with an overhand grip slightly wider than shoulder width. Sit tall with chest lifted.",
            executionSteps = listOf(
                "Depress your scapulae by pulling your shoulder blades downward.",
                "Drive elbows down and back toward your ribs, drawing the bar down to touch upper chest.",
                "Pause for 1 second in the fully contracted position.",
                "Slowly extend arms upward to the top stretch while keeping tension on lats."
            ),
            techniqueCues = listOf("Lead with the elbows, not the hands.", "Avoid excessive backward leaning."),
            commonMistakes = listOf("Swinging your torso aggressively to gain momentum.", "Pulling the bar behind the neck."),
            precautions = listOf("Do not perform behind-the-neck pulldowns due to cervical spine risk.")
        ),
        Exercise(
            id = "seated_cable_row",
            name = "Seated cable row",
            alternateNames = listOf("Cable row", "Low row"),
            primaryMuscle = MuscleGroup.Back,
            secondaryMuscles = listOf(MuscleGroup.Biceps, MuscleGroup.Shoulders),
            category = ExerciseCategory.Strength,
            equipment = "Cable row machine & V-bar handle",
            difficulty = Difficulty.Beginner,
            description = "A horizontal pulling movement focusing on mid-back thickness, rhomboids, middle trapezius, and posterior deltoids.",
            setup = "Sit on the bench with feet firmly placed on footrests and knees slightly bent. Grasp the close-grip V-handle with arms extended and torso upright.",
            executionSteps = listOf(
                "Sit with a tall neutral spine and shoulders pulled down away from ears.",
                "Exhale and pull the handle toward your lower abdomen, driving elbows straight back.",
                "Squeeze shoulder blades tightly together at full contraction.",
                "Inhale and extend arms forward with control, allowing shoulder blades to protract slightly."
            ),
            techniqueCues = listOf("Keep torso stationary with minimal forward/backward rocking.", "Keep chest proud and shoulders depressed."),
            commonMistakes = listOf("Hyperextending the lower back at the finish.", "Shrugging shoulders toward ears."),
            precautions = listOf("Keep knees slightly bent to protect lower back.")
        ),
        Exercise(
            id = "one_arm_dumbbell_row",
            name = "One-arm dumbbell row",
            alternateNames = listOf("Single arm DB row"),
            primaryMuscle = MuscleGroup.Back,
            secondaryMuscles = listOf(MuscleGroup.Biceps, MuscleGroup.Core),
            category = ExerciseCategory.Strength,
            equipment = "Flat bench & dumbbell",
            difficulty = Difficulty.Intermediate,
            description = "A unilateral rowing movement that builds back symmetry and challenges anti-rotational core stability.",
            setup = "Place one knee and same-side hand flat on a bench. Keep the other foot planted on the floor and hold a dumbbell with a neutral grip.",
            executionSteps = listOf(
                "Maintain a flat back parallel to the floor with head in neutral alignment.",
                "Drive your elbow up and back along your ribcage toward your hip.",
                "Lift the dumbbell until upper arm aligns with torso.",
                "Lower the dumbbell under control to a full stretch without twisting hips."
            ),
            techniqueCues = listOf("Row the dumbbell in a slight arc toward the hip rather than straight up to chest.", "Keep torso square to the bench."),
            commonMistakes = listOf("Rotating the torso excessively to heave the weight up.", "Rounding the lumbar spine."),
            precautions = listOf("Do not jerk the weight off the floor.")
        ),
        Exercise(
            id = "assisted_pull_up",
            name = "Assisted pull-up",
            alternateNames = listOf("Pull-up", "Machine assisted pull-up"),
            primaryMuscle = MuscleGroup.Back,
            secondaryMuscles = listOf(MuscleGroup.Biceps, MuscleGroup.Core),
            category = ExerciseCategory.Strength,
            equipment = "Assisted pull-up machine or pull-up bar",
            difficulty = Difficulty.Intermediate,
            description = "The gold standard vertical pulling movement building relative upper-body strength, lat width, and grip resilience.",
            setup = "Grasp the overhead handles with an overhand grip wider than shoulders. Rest knees on the counterbalance pad (or hang freely).",
            executionSteps = listOf(
                "Engage core and pull shoulder blades down and back.",
                "Drive elbows downward toward your ribs and pull your chest up toward the bar.",
                "Clear the bar with your chin or touch upper chest to handles.",
                "Lower yourself smoothly back to a full dead hang with straight arms."
            ),
            techniqueCues = listOf("Think about pulling the bar down to your chest rather than pulling yourself up.", "Keep core braced to avoid kipping."),
            commonMistakes = listOf("Kicking legs or kipping to generate momentum.", "Performing half reps without full lockout at the bottom."),
            precautions = listOf("Step off the machine slowly to avoid counterbalance snap.")
        ),

        // ==========================================
        // SHOULDERS (3)
        // ==========================================
        Exercise(
            id = "dumbbell_shoulder_press",
            name = "Dumbbell shoulder press",
            alternateNames = listOf("Seated DB overhead press", "Military press"),
            primaryMuscle = MuscleGroup.Shoulders,
            secondaryMuscles = listOf(MuscleGroup.Triceps),
            category = ExerciseCategory.Strength,
            equipment = "Adjustable bench & dumbbells",
            difficulty = Difficulty.Intermediate,
            description = "The primary vertical pressing exercise targeting the anterior and lateral deltoid heads and triceps.",
            setup = "Sit upright on a bench with back support angled at 75–85 degrees. Hold dumbbells at shoulder height with wrists stacked over elbows.",
            executionSteps = listOf(
                "Brace core and press dumbbells upward in a slight converging arc over head.",
                "Lock out overhead without clanking the weights together.",
                "Lower the dumbbells under control back to ear level (roughly 90 degrees elbow bend)."
            ),
            techniqueCues = listOf("Keep elbows angled forward about 30 degrees in the scapular plane, not flared wide.", "Keep ribcage pinned down."),
            commonMistakes = listOf("Flaring elbows straight out to the sides.", "Arching the lower back excessively."),
            precautions = listOf("Avoid pressing behind the neck.")
        ),
        Exercise(
            id = "dumbbell_lateral_raise",
            name = "Dumbbell lateral raise",
            alternateNames = listOf("Side lateral raise", "Side raise"),
            primaryMuscle = MuscleGroup.Shoulders,
            secondaryMuscles = listOf(MuscleGroup.Shoulders),
            category = ExerciseCategory.Strength,
            equipment = "Dumbbells",
            difficulty = Difficulty.Beginner,
            description = "An isolation exercise that specifically recruits the lateral deltoid head to create shoulder width and definition.",
            setup = "Stand with feet shoulder-width apart, holding light dumbbells at your sides with a slight forward torso lean (5–10 degrees).",
            executionSteps = listOf(
                "With elbows slightly bent, raise arms out to the sides in the scapular plane.",
                "Lift until arms are parallel to the floor (shoulder height).",
                "Pour water slightly at the top with pinkies slightly higher than thumbs.",
                "Lower weights slowly over 2 seconds back to sides."
            ),
            techniqueCues = listOf("Lead the movement with elbows, not wrists.", "Keep traps quiet and avoid shrugging."),
            commonMistakes = listOf("Swinging torso back and forth to heave heavy dumbbells.", "Raising arms too high above shoulder plane."),
            precautions = listOf("Use light, controlled weights; lateral deltoids respond best to strict form.")
        ),
        Exercise(
            id = "reverse_fly",
            name = "Reverse fly",
            alternateNames = listOf("Bent-over dumbbell reverse fly", "Rear delt fly"),
            primaryMuscle = MuscleGroup.Shoulders,
            secondaryMuscles = listOf(MuscleGroup.Back),
            category = ExerciseCategory.Strength,
            equipment = "Dumbbells or incline bench",
            difficulty = Difficulty.Beginner,
            description = "Isolates the posterior deltoid head and upper-back stabilizers for postural balance and shoulder joint health.",
            setup = "Hinge at the hips until torso is roughly 45 degrees forward (or lie chest-down on an incline bench). Hold light dumbbells hanging down.",
            executionSteps = listOf(
                "Maintain a soft bend in elbows.",
                "Squeeze rear deltoids and raise dumbbells out to the sides until upper arms align with torso.",
                "Hold peak contraction for 1 second.",
                "Lower dumbbells under strict control back to hanging position."
            ),
            techniqueCues = listOf("Focus on driving elbows upward and outward.", "Do not swing or jerk the torso."),
            commonMistakes = listOf("Using heavy weights that force momentum from the lower back.", "Turning the fly into a row."),
            precautions = listOf("Keep neck neutral; do not look up toward ceiling.")
        ),

        // ==========================================
        // BICEPS (3)
        // ==========================================
        Exercise(
            id = "dumbbell_biceps_curl",
            name = "Dumbbell biceps curl",
            alternateNames = listOf("Standing DB curl", "Biceps curl"),
            primaryMuscle = MuscleGroup.Biceps,
            secondaryMuscles = listOf(MuscleGroup.Biceps),
            category = ExerciseCategory.Strength,
            equipment = "Dumbbells",
            difficulty = Difficulty.Beginner,
            description = "The classic arm exercise focusing on elbow flexion and forearm supination to maximize biceps brachii recruitment.",
            setup = "Stand tall with feet hip-width apart, holding dumbbells at sides with palms facing thighs (neutral grip).",
            executionSteps = listOf(
                "Keeping elbows pinned close to your ribs, curl dumbbells upward.",
                "As you lift past hip level, supinate wrists so palms face upward.",
                "Squeeze biceps hard at the top near shoulder level without swinging elbows forward.",
                "Lower slowly over 2 seconds, reversing wrist rotation back to neutral."
            ),
            techniqueCues = listOf("Keep upper arms perpendicular to the floor throughout the entire rep.", "Control the lowering phase completely."),
            commonMistakes = listOf("Swinging the lower back to heave the weights up.", "Drifting elbows forward."),
            precautions = listOf("Do not hyperextend wrists backward under load.")
        ),
        Exercise(
            id = "hammer_curl",
            name = "Hammer curl",
            alternateNames = listOf("Neutral grip curl"),
            primaryMuscle = MuscleGroup.Biceps,
            secondaryMuscles = listOf(MuscleGroup.Biceps),
            category = ExerciseCategory.Strength,
            equipment = "Dumbbells",
            difficulty = Difficulty.Beginner,
            description = "Targets the brachialis and brachioradialis muscles, building upper forearm density and pushing up the biceps peak.",
            setup = "Stand tall holding dumbbells with palms facing each other (neutral grip) throughout the movement.",
            executionSteps = listOf(
                "Keep elbows stationary at your sides and upper arms vertical.",
                "Curl dumbbells upward while maintaining neutral palms-in grip.",
                "Squeeze brachialis at peak contraction at chest height.",
                "Lower under control over 2 seconds to full elbow extension."
            ),
            techniqueCues = listOf("Imagine holding a glass of water without spilling it.", "Maintain proud chest posture."),
            commonMistakes = listOf("Flaring elbows outward.", "Using body sway to initiate the lift."),
            precautions = listOf("Avoid bouncing at the bottom of the movement.")
        ),
        Exercise(
            id = "preacher_curl",
            name = "Preacher curl",
            alternateNames = listOf("EZ bar preacher curl", "Machine preacher curl"),
            primaryMuscle = MuscleGroup.Biceps,
            secondaryMuscles = listOf(MuscleGroup.Biceps),
            category = ExerciseCategory.Strength,
            equipment = "Preacher bench & EZ bar or dumbbells",
            difficulty = Difficulty.Intermediate,
            description = "Strictly isolates the short head of the biceps brachii by eliminating torso momentum and shoulder movement.",
            setup = "Sit at a preacher bench with chest firmly pressed against the pad and armpits resting snug at the top edge. Grip the bar with an underhand grip.",
            executionSteps = listOf(
                "With triceps firmly pressed into the pad, curl the bar smoothly toward your face.",
                "Contract biceps hard at the top without allowing elbows to lift off the pad.",
                "Lower slowly under control until elbows are almost fully extended, stopping just short of hyperextension."
            ),
            techniqueCues = listOf("Keep wrists firm and neutral.", "Never allow elbows to slam into hyperextension at the bottom."),
            commonMistakes = listOf("Lifting hips off the seat to yank the weight.", "Dropping the bar quickly into hyper-extended lockout."),
            precautions = listOf("Do not use excessive weight that compromises the distal biceps tendon at the bottom stretch.")
        ),

        // ==========================================
        // TRICEPS (3)
        // ==========================================
        Exercise(
            id = "cable_triceps_pushdown",
            name = "Cable triceps pushdown",
            alternateNames = listOf("Rope pushdown", "Triceps pressdown"),
            primaryMuscle = MuscleGroup.Triceps,
            secondaryMuscles = listOf(MuscleGroup.Triceps),
            category = ExerciseCategory.Strength,
            equipment = "Cable column & rope or straight bar",
            difficulty = Difficulty.Beginner,
            description = "A primary triceps isolation exercise targeting the lateral and medial heads with continuous cable tension.",
            setup = "Attach a rope to a high pulley. Stand with a slight forward torso lean, elbows tucked close to your ribs and bent at 90 degrees.",
            executionSteps = listOf(
                "Lock elbows in place against your sides.",
                "Extend elbows by pushing the rope down toward the floor.",
                "At full extension, spread the rope ends apart slightly and squeeze triceps hard for 1 second.",
                "Return slowly until forearms reach parallel to the floor."
            ),
            techniqueCues = listOf("Keep upper arms motionless; only forearms move.", "Avoid hunching shoulders forward."),
            commonMistakes = listOf("Letting elbows flare out or drift forward during the negative.", "Using body weight to press the rope down."),
            precautions = listOf("Keep wrists straight and neutral.")
        ),
        Exercise(
            id = "overhead_dumbbell_triceps_extension",
            name = "Overhead dumbbell triceps extension",
            alternateNames = listOf("Overhead triceps extension", "French press"),
            primaryMuscle = MuscleGroup.Triceps,
            secondaryMuscles = listOf(MuscleGroup.Triceps),
            category = ExerciseCategory.Strength,
            equipment = "Dumbbell & flat bench",
            difficulty = Difficulty.Intermediate,
            description = "Places the long head of the triceps in a full overhead stretch, promoting complete triceps development.",
            setup = "Sit upright on a flat bench. Hold a dumbbell with both hands cupping the underside of the top weight plate directly overhead.",
            executionSteps = listOf(
                "Keep upper arms close to ears and elbows pointed forward.",
                "Lower the dumbbell behind your head by bending elbows until forearms touch biceps.",
                "Pause for 1 second in the deep stretch.",
                "Drive through triceps and extend arms back to the overhead position."
            ),
            techniqueCues = listOf("Keep elbows tucked in; avoid letting them flare excessively outward.", "Brace core to prevent hyperextending lumbar spine."),
            commonMistakes = listOf("Arching lower back aggressively.", "Flaring elbows wide out to the sides."),
            precautions = listOf("Regress to cable overhead extensions if shoulder mobility is restricted.")
        ),
        Exercise(
            id = "close_grip_push_up",
            name = "Close-grip push-up",
            alternateNames = listOf("Diamond push-up", "Narrow stance push-up"),
            primaryMuscle = MuscleGroup.Triceps,
            secondaryMuscles = listOf(MuscleGroup.Chest, MuscleGroup.Shoulders),
            category = ExerciseCategory.Bodyweight,
            equipment = "Bodyweight",
            difficulty = Difficulty.Intermediate,
            description = "A bodyweight pressing variation with a narrow hand placement that shifts mechanical load heavily onto the triceps.",
            setup = "Begin in a plank position with hands positioned close together under the chest (thumbs and index fingers near each other).",
            executionSteps = listOf(
                "Brace core and glutes to maintain a rigid plank line.",
                "Lower chest toward hands while keeping elbows tucked tightly along ribs.",
                "Lower until chest hovers just above hands.",
                "Drive palms into the floor, fully extending elbows to return to start."
            ),
            techniqueCues = listOf("Keep elbows grazing your ribcage on the descent.", "Do not allow hips to sag."),
            commonMistakes = listOf("Flaring elbows outward.", "Placing hands too far ahead of shoulders."),
            precautions = listOf("If wrist discomfort occurs, rotate hands slightly outward or perform on push-up handles.")
        ),

        // ==========================================
        // LEGS (4)
        // ==========================================
        Exercise(
            id = "goblet_squat",
            name = "Goblet squat",
            alternateNames = listOf("Dumbbell goblet squat", "Kettlebell squat"),
            primaryMuscle = MuscleGroup.Legs,
            secondaryMuscles = listOf(MuscleGroup.Glutes, MuscleGroup.Core),
            category = ExerciseCategory.Strength,
            equipment = "Dumbbell or kettlebell",
            difficulty = Difficulty.Beginner,
            description = "A foundational squat pattern that reinforces upright torso mechanics, deep knee flexion, and hip mobility.",
            setup = "Stand with feet slightly wider than shoulder width and toes turned out 15–30 degrees. Hold a dumbbell vertically against your sternum with both hands.",
            executionSteps = listOf(
                "Inhale and brace your core.",
                "Hinge hips back slightly and bend knees, sitting down between your heels.",
                "Descend until hips are below parallel, keeping chest upright and elbows tracking inside knees.",
                "Drive through the midfoot and heels to stand back up, exhaling at the top."
            ),
            techniqueCues = listOf("Keep the weight glued to your chest throughout the rep.", "Push knees out in the direction of your toes."),
            commonMistakes = listOf("Collapsing knees inward (valgus collapse).", "Tipping forward onto toes."),
            precautions = listOf("Maintain neutral spine without excessive butt wink at the bottom.")
        ),
        Exercise(
            id = "romanian_deadlift",
            name = "Romanian deadlift",
            alternateNames = listOf("RDL", "Dumbbell RDL"),
            primaryMuscle = MuscleGroup.Legs,
            secondaryMuscles = listOf(MuscleGroup.Glutes, MuscleGroup.Back),
            category = ExerciseCategory.Strength,
            equipment = "Barbell or dumbbells",
            difficulty = Difficulty.Intermediate,
            description = "A premier posterior chain hip-hinge pattern that loads the hamstrings and glutes under stretch.",
            setup = "Stand tall with feet hip-width apart holding dumbbells in front of thighs with shoulders retracted.",
            executionSteps = listOf(
                "Maintain a soft, unlocked bend in your knees.",
                "Push your hips straight back toward the wall behind you while keeping weights close to your shins.",
                "Lower weights until a strong stretch is felt in hamstrings (typically mid-shin level).",
                "Drive hips forward and squeeze glutes to return to the starting standing position."
            ),
            techniqueCues = listOf("Think about moving your hips backward, not bending forward at the waist.", "Keep weights scraping your legs."),
            commonMistakes = listOf("Rounding the lower back.", "Squatting the weight down by excessively bending knees."),
            precautions = listOf("Stop descent immediately if lower back begins to round.")
        ),
        Exercise(
            id = "leg_press",
            name = "Leg press",
            alternateNames = listOf("45-degree leg press", "Machine leg press"),
            primaryMuscle = MuscleGroup.Legs,
            secondaryMuscles = listOf(MuscleGroup.Glutes),
            category = ExerciseCategory.Strength,
            equipment = "Leg press machine",
            difficulty = Difficulty.Beginner,
            description = "A closed-kinetic-chain machine press that heavily loads quadriceps and glutes without loading the axial spine.",
            setup = "Sit securely in the sled with lower back and hips firmly pressed against the backrest. Place feet shoulder-width apart on the footplate.",
            executionSteps = listOf(
                "Disengage safety levers and extend legs without hyperextending knees.",
                "Inhale and lower the footplate slowly until knees are bent to approximately 90 degrees.",
                "Ensure lower back does not peel off the pad at the bottom.",
                "Press through midfoot and heels to drive the sled back up."
            ),
            techniqueCues = listOf("Never lock out knees abruptly at the top.", "Keep hips anchored firmly to the seat."),
            commonMistakes = listOf("Allowing lower back to curl off the seat at the bottom (pelvic tilt).", "Letting knees collapse inward."),
            precautions = listOf("Always set safety stoppers at an appropriate depth before loading heavy weights.")
        ),
        Exercise(
            id = "standing_calf_raise",
            name = "Standing calf raise",
            alternateNames = listOf("Calf raise"),
            primaryMuscle = MuscleGroup.Legs,
            secondaryMuscles = listOf(MuscleGroup.Legs),
            category = ExerciseCategory.Strength,
            equipment = "Calf machine or elevated ledge",
            difficulty = Difficulty.Beginner,
            description = "Isolates the gastrocnemius muscle through full ankle plantarflexion against resistance.",
            setup = "Position the balls of your feet on an elevated ledge with heels hanging off. Hold onto a stable support or machine pads.",
            executionSteps = listOf(
                "Lower heels slowly over 2 seconds into a deep, comfortable calf stretch.",
                "Pause for 1 second in the stretched position to eliminate elastic recoil.",
                "Drive through the balls of your feet and raise heels as high as possible.",
                "Hold peak contraction for 1 second at the top."
            ),
            techniqueCues = listOf("Press straight up through the big toe.", "Keep knees straight but unlocked."),
            commonMistakes = listOf("Bouncing rapidly at the bottom.", "Performing partial reps without full range of motion."),
            precautions = listOf("Avoid jerky bounces that can strain the Achilles tendon.")
        ),

        // ==========================================
        // GLUTES (3)
        // ==========================================
        Exercise(
            id = "hip_thrust",
            name = "Hip thrust",
            alternateNames = listOf("Barbell hip thrust"),
            primaryMuscle = MuscleGroup.Glutes,
            secondaryMuscles = listOf(MuscleGroup.Legs),
            category = ExerciseCategory.Strength,
            equipment = "Bench & barbell or dumbbell",
            difficulty = Difficulty.Intermediate,
            description = "The premier glute hypertrophy movement delivering maximum horizontal mechanical tension at peak hip extension.",
            setup = "Sit on the floor with upper back against a bench just below shoulder blades. Place a padded barbell or dumbbell across your hip crease. Plant feet flat on the floor hip-width apart.",
            executionSteps = listOf(
                "Drive through your heels and extend hips upward toward ceiling.",
                "Lift until thighs and torso form a straight horizontal line, with shins vertical at 90 degrees.",
                "Squeeze glutes hard at the top while keeping chin tucked toward chest.",
                "Lower hips back down under control to hover just above floor."
            ),
            techniqueCues = listOf("Keep gaze forward toward knees, not up at ceiling.", "Finish with full posterior pelvic tilt and hard glute squeeze."),
            commonMistakes = listOf("Hyperextending the lumbar spine at the top.", "Placing feet too far forward or too close to hips."),
            precautions = listOf("Always use a barbell pad to prevent bruising over pelvic bones.")
        ),
        Exercise(
            id = "glute_bridge",
            name = "Glute bridge",
            alternateNames = listOf("Floor bridge", "Bodyweight bridge"),
            primaryMuscle = MuscleGroup.Glutes,
            secondaryMuscles = listOf(MuscleGroup.Core, MuscleGroup.Legs),
            category = ExerciseCategory.Bodyweight,
            equipment = "Bodyweight & mat",
            difficulty = Difficulty.Beginner,
            description = "A foundational floor hip extension movement targeting gluteus maximus activation and pelvis stability.",
            setup = "Lie flat on your back on a mat with knees bent and feet flat on the floor hip-width apart, arms resting by sides.",
            executionSteps = listOf(
                "Engage core and press heels firmly into the ground.",
                "Drive hips upward until thighs, hips, and torso form a straight line.",
                "Squeeze glutes firmly at the top for 2 seconds.",
                "Lower hips slowly back to the mat with control."
            ),
            techniqueCues = listOf("Avoid arching your lower back at the top; drive purely with glutes.", "Press down through the whole foot."),
            commonMistakes = listOf("Over-arching lumbar spine.", "Pushing primarily with hamstrings rather than glutes."),
            precautions = listOf("Keep head flat on the floor to avoid neck strain.")
        ),
        Exercise(
            id = "bulgarian_split_squat",
            name = "Bulgarian split squat",
            alternateNames = listOf("Rear foot elevated split squat", "RFESS"),
            primaryMuscle = MuscleGroup.Glutes,
            secondaryMuscles = listOf(MuscleGroup.Legs, MuscleGroup.Core),
            category = ExerciseCategory.Strength,
            equipment = "Bench & dumbbells or bodyweight",
            difficulty = Difficulty.Intermediate,
            description = "A demanding unilateral lower body movement emphasizing gluteus maximus, quadriceps, and pelvic stability.",
            setup = "Stand roughly two feet in front of a bench. Place the top of your rear foot on the bench behind you. Hold dumbbells at sides or use bodyweight.",
            executionSteps = listOf(
                "With torso inclined slightly forward (roughly 15–20 degrees), bend front knee and lower hips.",
                "Descend until front thigh is parallel to the ground and rear knee hovers 1–2 inches above floor.",
                "Drive through front heel and midfoot to return to the starting position."
            ),
            techniqueCues = listOf("A slight forward torso lean shifts mechanical loading heavily onto glutes.", "Keep front knee tracking in line with toes."),
            commonMistakes = listOf("Standing too close to the bench, jamming front knee.", "Collapsing front knee inward."),
            precautions = listOf("Start with bodyweight to master balance before adding heavy dumbbells.")
        ),

        // ==========================================
        // CORE (4)
        // ==========================================
        Exercise(
            id = "plank",
            name = "Plank",
            alternateNames = listOf("Forearm plank", "Prone bridge"),
            primaryMuscle = MuscleGroup.Core,
            secondaryMuscles = listOf(MuscleGroup.Shoulders, MuscleGroup.Glutes),
            category = ExerciseCategory.Bodyweight,
            equipment = "Bodyweight & mat",
            difficulty = Difficulty.Beginner,
            mode = ExerciseMode.Hold,
            defaultRepsOrDuration = "45–60 sec",
            description = "An isometric anti-extension exercise that builds deep abdominal wall stiffness and endurance across the anterior core.",
            setup = "Rest on forearms with elbows placed directly below shoulders. Extend legs backward with toes tucked on floor.",
            executionSteps = listOf(
                "Engage glutes and pull belly button in toward spine.",
                "Form a rigid straight line from head to heels.",
                "Actively push the floor away through forearms to fill out upper back.",
                "Breathe smoothly while maintaining maximum full-body tension for duration."
            ),
            techniqueCues = listOf("Keep neck neutral by looking down at the floor.", "Imagine pulling elbows toward toes to intensify tension."),
            commonMistakes = listOf("Sagging hips that stress the lumbar spine.", "Piking hips upward into a tent shape."),
            precautions = listOf("End the set immediately if lower back sags or aches.")
        ),
        Exercise(
            id = "side_plank",
            name = "Side plank",
            alternateNames = listOf("Lateral bridge"),
            primaryMuscle = MuscleGroup.Core,
            secondaryMuscles = listOf(MuscleGroup.Glutes),
            category = ExerciseCategory.Bodyweight,
            equipment = "Bodyweight & mat",
            difficulty = Difficulty.Beginner,
            mode = ExerciseMode.Hold,
            defaultRepsOrDuration = "30–45 sec/side",
            description = "An isometric anti-lateral flexion exercise targeting the internal and external obliques and quadratus lumborum.",
            setup = "Lie on your side with legs straight and feet stacked. Prop upper body on your bottom elbow positioned directly below shoulder.",
            executionSteps = listOf(
                "Brace core and raise hips off the floor until body forms a straight diagonal line.",
                "Rest top hand on hip or extend it toward ceiling.",
                "Hold position with steady breathing without letting hips drop toward floor.",
                "Lower hips slowly and repeat on opposite side."
            ),
            techniqueCues = listOf("Keep chest open and hips square; do not roll forward.", "Drive bottom elbow firmly into mat."),
            commonMistakes = listOf("Allowing hips to drop toward floor.", "Rotating torso forward toward ground."),
            precautions = listOf("Regress with knees bent on floor if shoulder fatigue limits hold.")
        ),
        Exercise(
            id = "dead_bug",
            name = "Dead bug",
            alternateNames = listOf("Supine cross-crawl"),
            primaryMuscle = MuscleGroup.Core,
            secondaryMuscles = listOf(MuscleGroup.Core),
            category = ExerciseCategory.Bodyweight,
            equipment = "Bodyweight & mat",
            difficulty = Difficulty.Beginner,
            defaultRepsOrDuration = "10 reps/side",
            description = "A premier anti-extension and cross-body stabilization exercise that teaches pelvis control and lumbar anchoring.",
            setup = "Lie on your back on a mat. Raise arms straight toward ceiling. Lift knees to a 90-degree tabletop position directly over hips.",
            executionSteps = listOf(
                "Press lower back firmly into the floor so there is zero gap beneath lumbar spine.",
                "Simultaneously extend right arm overhead and left leg straight toward floor.",
                "Lower limbs until hovering 1–2 inches above ground without lower back arching.",
                "Return to tabletop and alternate with left arm and right leg."
            ),
            techniqueCues = listOf("Keep lower back glued to the floor throughout the entire movement.", "Move slowly and deliberately with breath."),
            commonMistakes = listOf("Allowing lower back to peel off floor as limbs extend.", "Moving too fast without core engagement."),
            precautions = listOf("Do not lower legs lower than your ability to maintain flat lower back contact.")
        ),
        Exercise(
            id = "bird_dog",
            name = "Bird dog",
            alternateNames = listOf("Quadruped opposite arm/leg raise"),
            primaryMuscle = MuscleGroup.Core,
            secondaryMuscles = listOf(MuscleGroup.Glutes, MuscleGroup.Back),
            category = ExerciseCategory.Bodyweight,
            equipment = "Bodyweight & mat",
            difficulty = Difficulty.Beginner,
            defaultRepsOrDuration = "10 reps/side",
            description = "A quadruped cross-body exercise that trains anti-rotation and posterior chain coordination with low spinal load.",
            setup = "Begin on hands and knees with wrists directly below shoulders and knees directly below hips. Spine is neutral.",
            executionSteps = listOf(
                "Brace core and simultaneously reach right arm forward and kick left leg straight back.",
                "Reach until arm and leg are parallel to the floor.",
                "Hold peak position for 2 seconds while maintaining a level pelvis.",
                "Return to starting quadruped position with control and alternate sides."
            ),
            techniqueCues = listOf("Think about reaching long toward opposite walls rather than kicking high.", "Keep hips parallel to floor like a tabletop."),
            commonMistakes = listOf("Rotating hips upward on the kicking side.", "Hyperextending lumbar spine at top."),
            precautions = listOf("Keep neck neutral by looking down at mat.")
        ),

        // ==========================================
        // CARDIO (4)
        // ==========================================
        Exercise(
            id = "walking",
            name = "Walking",
            alternateNames = listOf("Brisk walking", "Outdoor walk"),
            primaryMuscle = MuscleGroup.Cardio,
            secondaryMuscles = listOf(MuscleGroup.Legs),
            category = ExerciseCategory.Cardio,
            equipment = "Walking shoes or treadmill",
            difficulty = Difficulty.Beginner,
            mode = ExerciseMode.Duration,
            defaultRepsOrDuration = "20–30 min",
            description = "The foundational human aerobic activity promoting daily metabolic burn, cardiovascular health, and active recovery.",
            setup = "Wear supportive athletic footwear. Stand tall with shoulders relaxed, gaze forward, and arms free to swing.",
            executionSteps = listOf(
                "Step forward with a natural heel-to-toe foot strike.",
                "Maintain a brisk, purposeful pace (approximately 100–120 steps per minute).",
                "Swing arms naturally in opposition to leg stride.",
                "Breathe rhythmically and maintain a tall, upright posture."
            ),
            techniqueCues = listOf("Push off through the big toe of the trailing foot.", "Keep eyes on the horizon."),
            commonMistakes = listOf("Over-striding (landing with heel far ahead of center of mass).", "Slouching forward."),
            precautions = listOf("Stay hydrated during warm weather sessions.")
        ),
        Exercise(
            id = "running",
            name = "Running",
            alternateNames = listOf("Jogging", "Outdoor run"),
            primaryMuscle = MuscleGroup.Cardio,
            secondaryMuscles = listOf(MuscleGroup.Legs),
            category = ExerciseCategory.Cardio,
            equipment = "Running shoes or treadmill",
            difficulty = Difficulty.Intermediate,
            mode = ExerciseMode.Duration,
            defaultRepsOrDuration = "20–30 min",
            description = "A high-intensity aerobic exercise that builds VO2 max, cardiovascular endurance, and lower-body bone density.",
            setup = "Perform dynamic leg and ankle mobility before running. Lace running shoes securely with adequate heel lockdown.",
            executionSteps = listOf(
                "Run with a slight forward lean originating from the ankles, not waist.",
                "Land with feet directly beneath your hips with a light midfoot strike.",
                "Maintain a brisk cadence of 165–180 steps per minute to minimize joint impact.",
                "Keep shoulders relaxed and arms swinging in a compact 90-degree arc."
            ),
            techniqueCues = listOf("Run quietly; imagine running over delicate glass.", "Keep hands loose and relaxed."),
            commonMistakes = listOf("Heavy over-striding heel strikes that act as a brake.", "Tense, shrugged shoulders."),
            precautions = listOf("Gradually progress weekly mileage by no more than 10% to prevent overuse injuries.")
        ),
        Exercise(
            id = "stationary_cycling",
            name = "Stationary cycling",
            alternateNames = listOf("Spin bike", "Indoor cycling"),
            primaryMuscle = MuscleGroup.Cardio,
            secondaryMuscles = listOf(MuscleGroup.Legs),
            category = ExerciseCategory.Cardio,
            equipment = "Stationary or spin bike",
            difficulty = Difficulty.Beginner,
            mode = ExerciseMode.Duration,
            defaultRepsOrDuration = "20–30 min",
            description = "A low-impact cardiovascular conditioning exercise that provides smooth knee and hip loading with zero ground impact.",
            setup = "Adjust saddle height so knee has a slight 25–30 degree bend at the bottom of the pedal stroke. Handlebars should allow a comfortable reach.",
            executionSteps = listOf(
                "Place balls of feet on pedals with feet strapped securely.",
                "Pedal in smooth 360-degree circles, applying downward pressure and pulling through the bottom stroke.",
                "Maintain cadence between 80–100 RPM at moderate resistance.",
                "Keep upper body relaxed without death-gripping handlebars."
            ),
            techniqueCues = listOf("Push and pull through the pedal stroke smoothly.", "Keep spine neutral without rounded hunching."),
            commonMistakes = listOf("Saddle too low, causing excessive patellofemoral knee pressure.", "Pedaling with excessive resistance at very low cadence."),
            precautions = listOf("Ensure seat height is correctly calibrated to prevent knee discomfort.")
        ),
        Exercise(
            id = "jump_rope",
            name = "Jump rope",
            alternateNames = listOf("Skipping", "Rope jumping"),
            primaryMuscle = MuscleGroup.Cardio,
            secondaryMuscles = listOf(MuscleGroup.Legs),
            category = ExerciseCategory.Cardio,
            equipment = "Jump rope",
            difficulty = Difficulty.Intermediate,
            mode = ExerciseMode.Duration,
            defaultRepsOrDuration = "5–10 min",
            description = "A high-cadence conditioning exercise developing foot speed, ankle elasticity, aerobic capacity, and coordination.",
            setup = "Stand with feet together holding jump rope handles at hip height with elbows tucked close to torso.",
            executionSteps = listOf(
                "Turn the rope using small wrist rotations rather than large arm circles.",
                "Jump on the balls of your feet just high enough for the rope to clear (1–2 inches off ground).",
                "Land softly with knees slightly bent to absorb impact.",
                "Establish a steady, rhythmic bounce rhythm."
            ),
            techniqueCues = listOf("Keep jumps low and compact; quiet landings are efficient.", "Turn the rope with wrists only."),
            commonMistakes = listOf("Jumping excessively high or tucking knees up.", "Using big whole-arm swings to rotate rope."),
            precautions = listOf("Jump on a resilient surface (wood floor or mat); avoid concrete.")
        ),

        // ==========================================
        // MOBILITY (4)
        // ==========================================
        Exercise(
            id = "cat_cow",
            name = "Cat-cow",
            alternateNames = listOf("Spinal wave", "Cat-camel"),
            primaryMuscle = MuscleGroup.Mobility,
            secondaryMuscles = listOf(MuscleGroup.Core, MuscleGroup.Back),
            category = ExerciseCategory.Mobility,
            equipment = "Exercise mat",
            difficulty = Difficulty.Beginner,
            defaultRepsOrDuration = "8–10 cycles",
            description = "A gentle segmental spinal flexion and extension flow that relieves back tension and improves axial mobility.",
            setup = "Begin on hands and knees with wrists directly below shoulders and knees below hips. Start with a neutral spine.",
            executionSteps = listOf(
                "Inhale into Cow pose: drop your belly toward the floor, tilt pelvis anteriorly, and lift chest and gaze gently.",
                "Exhale into Cat pose: tuck tailbone under, round your spine toward ceiling, and let head relax down.",
                "Flow smoothly between poses, articulating one vertebra at a time.",
                "Match movement rhythm to deep diaphragmatic breathing."
            ),
            techniqueCues = listOf("Move through pain-free range of motion only.", "Think of movement like a smooth wave traveling through spine."),
            commonMistakes = listOf("Forcing neck into extreme hyperextension.", "Moving too fast without breath synchronization."),
            precautions = listOf("Avoid aggressive lumbar hyperextension if experiencing lower back pain.")
        ),
        Exercise(
            id = "hip_flexor_stretch",
            name = "Hip-flexor stretch",
            alternateNames = listOf("Half-kneeling psoas stretch"),
            primaryMuscle = MuscleGroup.Mobility,
            secondaryMuscles = listOf(MuscleGroup.Glutes),
            category = ExerciseCategory.Mobility,
            equipment = "Exercise mat",
            difficulty = Difficulty.Beginner,
            mode = ExerciseMode.Hold,
            defaultRepsOrDuration = "45 sec/side",
            description = "Relieves chronic psoas and iliacus stiffness caused by prolonged sitting, restoring healthy hip extension.",
            setup = "Kneel on a padded mat in a 90/90 half-kneeling lunge position with one knee down and other foot planted in front.",
            executionSteps = listOf(
                "Tuck pelvis into a posterior pelvic tilt (tuck tailbone under like a scared dog).",
                "Squeeze the glute of the kneeling leg firmly.",
                "Gently shift weight forward 1–2 inches until a deep stretch is felt in the front of kneeling hip.",
                "Optionally raise the same-side arm overhead for increased stretch."
            ),
            techniqueCues = listOf("Maintain upright torso; do not arch lower back to fake hip extension.", "Keep glute engaged."),
            commonMistakes = listOf("Hyperextending lumbar spine to lean forward.", "Failing to tuck pelvis before shifting forward."),
            precautions = listOf("Place a towel or pillow under the kneeling knee for comfort.")
        ),
        Exercise(
            id = "thoracic_rotation",
            name = "Thoracic rotation",
            alternateNames = listOf("Side-lying open book", "Thread the needle"),
            primaryMuscle = MuscleGroup.Mobility,
            secondaryMuscles = listOf(MuscleGroup.Back),
            category = ExerciseCategory.Mobility,
            equipment = "Exercise mat",
            difficulty = Difficulty.Beginner,
            defaultRepsOrDuration = "8–10 reps/side",
            description = "Restores rotational mobility to the mid-back and ribcage, reducing compensatory stress on the neck and lower spine.",
            setup = "Lie on your side with knees bent at 90 degrees and arms extended together in front of your chest on the floor.",
            executionSteps = listOf(
                "Keep knees pinned together on the floor.",
                "Inhale and reach top hand up and over across your body toward the opposite floor.",
                "Follow hand with your gaze and let upper torso rotate open.",
                "Exhale, pause for 2 seconds in the open stretch, then return slowly to start."
            ),
            techniqueCues = listOf("Keep knees glued together or on a foam roller to lock pelvis.", "Rotate through mid-back, not lower back."),
            commonMistakes = listOf("Allowing top knee to peel away from bottom knee.", "Forcing shoulder down at the expense of spinal rotation."),
            precautions = listOf("Move gently into rotation without bouncing.")
        ),
        Exercise(
            id = "ankle_mobility",
            name = "Ankle mobility",
            alternateNames = listOf("Knee-to-wall dorsiflexion", "Ankle mobilization"),
            primaryMuscle = MuscleGroup.Mobility,
            secondaryMuscles = listOf(MuscleGroup.Legs),
            category = ExerciseCategory.Mobility,
            equipment = "Wall or flat surface",
            difficulty = Difficulty.Beginner,
            defaultRepsOrDuration = "10–12 reps/side",
            description = "Improves closed-chain ankle dorsiflexion, allowing deeper, more upright squats and reduced knee shear stress.",
            setup = "Face a wall in a half-kneeling or standing split stance with front toes 2–4 inches away from the wall.",
            executionSteps = listOf(
                "Keep front heel firmly glued to the floor.",
                "Drive front knee straight forward over middle toes until knee taps the wall.",
                "Hold for 1 second in the end-range stretch.",
                "Return to start and repeat for dynamic reps."
            ),
            techniqueCues = listOf("Heel must never lift off the ground.", "Knee should track over the second/third toe, not collapse inward."),
            commonMistakes = listOf("Allowing heel to peel off floor.", "Collapsing arch and ankle inward into pronation."),
            precautions = listOf("If front ankle pinches painfully, back up slightly to a comfortable distance.")
        )
    )

    fun getById(id: String): Exercise? = allExercises.find { it.id == id }

    fun filter(muscleGroup: MuscleGroup, query: String = ""): List<Exercise> {
        val trimmed = query.trim().lowercase()
        return allExercises.filter { exercise ->
            val matchesMuscle = when (muscleGroup) {
                MuscleGroup.All -> true
                else -> exercise.primaryMuscle == muscleGroup
            }
            val matchesQuery = if (trimmed.isEmpty()) true else {
                exercise.name.lowercase().contains(trimmed) ||
                exercise.alternateNames.any { it.lowercase().contains(trimmed) } ||
                exercise.primaryMuscle.displayName.lowercase().contains(trimmed) ||
                exercise.secondaryMuscles.any { it.displayName.lowercase().contains(trimmed) } ||
                exercise.equipment.lowercase().contains(trimmed)
            }
            matchesMuscle && matchesQuery
        }
    }
}
