plugins {
    id("com.android.application")
}

android {
    namespace = "app.pluto.liveprobe"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "app.pluto.liveprobe"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core"))
}

// Put the diagnostic APK in the existing CI debug upload folder so the normal
// CI run publishes it beside Pluto's debug APK without any workflow change.
val copyLiveProbeApk = tasks.register<Copy>("copyLiveProbeApk") {
    dependsOn("assembleDebug")
    from(layout.buildDirectory.file("outputs/apk/debug/liveprobe-debug.apk"))
    into(rootProject.layout.projectDirectory.dir("app/build/outputs/apk/debug"))
    rename { "Pluto-live-probe-debug.apk" }
}

gradle.projectsEvaluated {
    rootProject.project(":app").tasks.matching { it.name == "assembleDebug" }.configureEach {
        dependsOn(copyLiveProbeApk)
    }
}
