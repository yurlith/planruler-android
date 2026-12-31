plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}
dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

// The reviewed source snapshots double as the offline lookup data in the Android APK.
tasks.processResources {
    from(rootProject.file("docs/catalog")) {
        include("geberit-fittings.json", "nussbaum-fittings.json")
        into("planruler/catalog")
    }
}
