plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

// رقم النسخة: APP_VERSION + عدد الـ commits (VERSION_CODE من GitHub Actions)، فيزيد دائمًا ويتثبت فوق القديم
val appVersion = "0.19"
val code = (System.getenv("VERSION_CODE") ?: "1").toInt()

android {
    namespace = "io.github.emadqi.familytracker"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        // لا يتغيّر أبدًا: لو تغيّر، التحديث ما يتثبت فوق القديم وتضيع بيانات المستخدم
        applicationId = "io.github.emadqi.familytracker"
        minSdk = 26
        targetSdk = 37
        versionCode = code
        versionName = "$appVersion.$code"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // مفتاح التوقيع من أسرار المستودع (نفس مفتاح نسخة Capacitor). بدونه ما فيه نسخة release.
        val ks = System.getenv("KEYSTORE_FILE")
        if (ks != null) create("release") {
            storeFile = file(ks)
            storeType = "PKCS12"
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "family-tracker"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        // نفس نسخة release (R8 يصغّر الكود) لكن بتوقيع debug: للتأكد في المحاكي إن التصغير ما كسر شي. ما تنشر أبدًا.
        create("smoke") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    sourceSets["androidTest"].assets.directories.add("src/test/resources")
}

room { schemaDirectory("$projectDir/schemas") }

dependencies {
    val bom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    testImplementation("junit:junit:4.13.2")

    androidTestImplementation(bom)
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.espresso:espresso-intents:3.7.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
