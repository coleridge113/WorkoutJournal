// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room3) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.spotless)
}

// Format and lint: `./gradlew spotlessApply` fixes, `./gradlew spotlessCheck` verifies.
val ktlintRules =
    mapOf(
        "ktlint_code_style" to "android_studio",
        // Compose functions are PascalCase.
        "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
        // Constants mix Compose PascalCase (`StrokeWidth = 24.dp`) and SCREAMING_CASE on purpose.
        "ktlint_standard_property-naming" to "disabled",
        // Long backticked test names are fine.
        "ktlint_ignore_back_ticked_identifier" to "true",
        // `_name` fields without a public twin are intended.
        "ktlint_standard_backing-property-naming" to "disabled",
        // Spotless runs ktlint without it by default under android_studio; keep imports clean.
        "ktlint_standard_no-unused-imports" to "enabled"
    )

spotless {
    kotlin {
        target("app/src/**/*.kt")
        ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintRules)
    }
    kotlinGradle {
        target("*.gradle.kts", "app/*.gradle.kts")
        ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintRules)
    }
}
