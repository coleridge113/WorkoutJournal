package com.luna.workoutjournal.domain

data class StarterPlaylist(val name: String, val exerciseIds: List<String>)

/** Exercises are held by their id in `assets/exercises.json`. */
object StarterPlaylists {
    /** In rotation order. */
    val playlists: List<StarterPlaylist> = listOf(
        StarterPlaylist(
            "Push day",
            listOf(
                // Barbell Bench Press - Medium Grip
                "5281cda8-9e15-59c3-b898-33507097e3db",
                // Barbell Incline Bench Press - Medium Grip
                "afd0d1c7-849d-5faa-85e7-765757ad8759",
                // Dumbbell Shoulder Press
                "4d261748-ded9-5bb1-b2ef-0ee8c1f6b6c9",
                // Side Lateral Raise
                "18506dde-bb5a-5a3d-869e-64052b31aa57",
                // Triceps Pushdown
                "fab97bee-59c5-5466-9042-a521f43f3845"
            )
        ),
        StarterPlaylist(
            "Pull day",
            listOf(
                // Pull-up
                "b5304c5c-58d6-58e2-ac68-ebaa2ff56f1b",
                // Bent Over Barbell Row
                "b53ba78b-25ed-5922-b4de-23c04a026665",
                // Wide-Grip Lat Pulldown
                "9737759b-d324-5076-9931-a7dba7779f2f",
                // Face Pull
                "3880eac8-8b0a-5cbd-9605-1b8fdd4062fc",
                // Barbell Curl
                "e54658d0-7a9d-5ac3-9f61-4bd22c4dedb8"
            )
        ),
        StarterPlaylist(
            "Leg day",
            listOf(
                // Barbell Squat
                "3ab07888-6134-5fc8-878b-8cbbbd54291e",
                // Romanian Deadlift
                "09f2ea35-5009-5858-bfbd-20d1a7598753",
                // Leg Press
                "69e24aea-c818-5ce4-ba9f-9c4adb7d2798",
                // Lying Leg Curls
                "5e911f6c-3710-5b1a-843d-86373e826908",
                // Standing Calf Raises
                "5d7df1f0-31a1-55bf-85fe-fd59c2060c3c"
            )
        )
    )

    /** The ids the picker lists ahead of the rest: every starter and 25 more. */
    val common: Set<String> = playlists.flatMap { it.exerciseIds }.toSet() + setOf(
        // Dumbbell Bench Press
        "df15f938-2c8b-505f-9bd4-e45783def49b",
        // Incline Dumbbell Press
        "e8bc138e-2642-570b-aee7-07ec627b5e97",
        // Machine Bench Press
        "7f227bd0-6c64-57a2-b253-82862ebcd303",
        // Dumbbell Flyes
        "e99de1f3-c80d-5d18-86df-f1fd3959c2d2",
        // Cable Crossover
        "0dee0627-e8c5-5372-b47f-89adcf61dfa8",
        // Push-up
        "ae5c7154-d37a-515d-89a0-4559daa94acc",
        // Dips - Chest Version
        "b1918380-05ba-5b28-b917-eba3ba751a0e",
        // Dips - Triceps Version
        "a8d345bd-29c4-5f39-a443-cfc03e438453",
        // Standing Military Press
        "d487b3c8-3654-5d88-b259-e62c510f5c56",
        // Lying Triceps Press
        "5b358099-70ab-570b-b460-e78091a5f098",
        // Chin-Up
        "4925d85c-1a3f-5c48-a177-3dff5b1de9a9",
        // One-Arm Dumbbell Row
        "09b8d89d-34d3-5a3d-8e6b-b04cb3807bb7",
        // Seated Cable Rows
        "cf73d3b0-1291-565b-bcb3-37b52071d5da",
        // Barbell Shrug
        "5c71cd1c-0595-516e-b7bc-79c91466ef38",
        // Barbell Deadlift
        "60a5a10a-940e-57a3-b83b-9d8d51dc4bf3",
        // Dumbbell Bicep Curl
        "fbe93689-9259-5de7-b33a-1ae875c57605",
        // Hammer Curls
        "35854e4e-dd4b-5e9c-bf6b-ab3481638d44",
        // Leg Extensions
        "2f498ecf-4776-5b8f-99e2-438726bda696",
        // Seated Leg Curl
        "5f33d757-dd11-5715-9929-c8d8391a86ba",
        // Barbell Hip Thrust
        "fbf2f80a-ad4d-554e-80f4-75fa60e708ff",
        // Dumbbell Lunges
        "19b0b1dd-64b6-5d0e-958d-2dee667a7894",
        // Split Squat with Dumbbells
        "25c70770-0592-5a41-b61c-f1eabd03aeef",
        // Seated Calf Raise
        "4c0bcab5-3c05-5181-b003-cdff750e36f1",
        // Crunches
        "23d301f9-ce2a-5940-bc80-ec076b9816a4",
        // Hanging Leg Raise
        "cdada155-858a-5678-bf19-ead8fb8849e3"
    )
}
