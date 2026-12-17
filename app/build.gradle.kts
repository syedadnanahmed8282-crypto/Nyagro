plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// TDLib is built by CI (ci/build-tdlib.sh) and copied in by ci/install-tdlib.sh.
if (!file("src/td/java/org/drinkless/tdlib/TdApi.java").exists()) {
    throw GradleException("TDLib is not installed. Run ci/build-tdlib.sh and ci/install-tdlib.sh first (CI does this).")
}

// Telegram API credentials come from the environment (GitHub Actions secrets), never from the repo.
val tgApiId: Int = System.getenv("TG_API_ID")?.trim()?.toIntOrNull() ?: 0
val tgApiHash: String = (System.getenv("TG_API_HASH") ?: "").filter { it.isLetterOrDigit() }

android {
    namespace = "app.nyagro"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.nyagro"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.3.0"
        buildConfigField("int", "TG_API_ID", tgApiId.toString())
        buildConfigField("String", "TG_API_HASH", "\"$tgApiHash\"")
    }

    sourceSets {
        getByName("main").java.srcDir("src/td/java")
    }

    // One APK per phone type instead of one big APK with both. (The old abiFilters line cannot be used together with this.)
    // Most phones from 2018 on are arm64-v8a. Older or cheaper ones that run a 32-bit system need armeabi-v7a.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    // One fixed debug key, kept in the repo (it protects nothing), so every CI build is signed the same way
    // and a new APK installs over the old one without uninstalling. Release signing is separate and not set here.
    signingConfigs {
        getByName("debug") {
            storeFile = file("nyagro-debug.p12")
            storeType = "pkcs12"
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/**", "META-INF/DEPENDENCIES")
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Argon2id (lightweight API only; the platform provider is not used)
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")

    // People: finds faces on this phone (detector model is bundled) and compares them with the FaceNet model in assets.
    implementation("com.google.mlkit:face-detection:16.1.6")
    implementation("org.tensorflow:tensorflow-lite:2.14.0")

    testImplementation("junit:junit:4.13.2")
}

// The build log says: "Unable to strip the following libraries, packaging them as they are". Those libraries (TDLib above all)
// then carry their debug symbols and make the app much bigger. This strips them with the NDK's llvm-strip when one is on the machine,
// and prints the sizes before and after. If no llvm-strip is found nothing changes.
tasks.matching { it.name.startsWith("strip") && it.name.endsWith("DebugSymbols") }.configureEach {
    doLast {
        val roots = ArrayList<File>()
        listOf("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT", "ANDROID_NDK_LATEST_HOME", "ANDROID_NDK").forEach { name ->
            System.getenv(name)?.let { roots.add(File(it)) }
        }
        listOf("ANDROID_HOME", "ANDROID_SDK_ROOT").forEach { name ->
            System.getenv(name)?.let { sdk -> File(sdk, "ndk").listFiles()?.forEach { roots.add(it) } }
        }
        val tool = roots.map { File(it, "toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip") }.firstOrNull { it.isFile }
        if (tool == null) {
            println("NATIVE-STRIP no llvm-strip found, libraries stay as they are")
            return@doLast
        }
        outputs.files.files.forEach { out ->
            out.walkTopDown().filter { it.isFile && it.name.endsWith(".so") }.forEach { so ->
                val before = so.length()
                val proc = ProcessBuilder(tool.absolutePath, "--strip-unneeded", so.absolutePath).redirectErrorStream(true).start()
                proc.inputStream.readBytes()
                val code = proc.waitFor()
                println("NATIVE-STRIP " + so.parentFile.name + "/" + so.name + " " + before + " -> " + so.length() + " (exit " + code + ")")
            }
        }
    }
}
