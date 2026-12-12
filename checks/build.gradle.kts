plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    // lint versions track AGP as (agp major + 23).x.y — AGP 9.5.3 -> lint 32.5.3
    compileOnly("com.android.tools.lint:lint-api:32.5.3")
    compileOnly("com.android.tools.lint:lint-checks:32.5.3")
    testImplementation(libs.junit)
}

tasks.jar {
    manifest {
        attributes(
            "Lint-Registry-v2" to "com.amuka.alarm.checks.AmukaIssueRegistry",
        )
    }
}
