import io.gitlab.arturbosch.detekt.Detekt
import org.jlleitschuh.gradle.ktlint.reporter.ReporterType

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.kover) apply false
}

// When true, detekt, ktlint and Android Lint fail the build. The findings are written to build/reports either way.
val strictQuality = providers.gradleProperty("tenseven.strictQuality").map(String::toBoolean).orElse(false)

// Read here: the version catalog accessor is not available inside the subprojects block.
val ktlintEngineVersion = libs.versions.ktlint.engine.get()

subprojects {
    pluginManager.apply("io.gitlab.arturbosch.detekt")
    pluginManager.apply("org.jlleitschuh.gradle.ktlint")

    extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(
            rootProject.file("config/detekt.yml"),
            rootProject.file("config/detekt-tenseven.yml"),
        )
        // Findings that predate the quality gates (the prototype's large IME service and key handler). New code may not
        // add to it; shrink it as those parts are split up. Regenerate only to remove entries: ./gradlew detektBaseline
        baseline = rootProject.file("config/detekt-baseline.xml")
        ignoreFailures = !strictQuality.get()
        parallel = true
    }

    extensions.configure<org.jlleitschuh.gradle.ktlint.KtlintExtension> {
        version.set(ktlintEngineVersion)
        android.set(true)
        ignoreFailures.set(!strictQuality.get())
        outputToConsole.set(true)
        reporters {
            reporter(ReporterType.CHECKSTYLE)
            reporter(ReporterType.SARIF)
        }
    }

    tasks.withType<Detekt>().configureEach {
        reports {
            xml.required.set(true)
            html.required.set(true)
            sarif.required.set(true)
            txt.required.set(false)
        }
    }
}
