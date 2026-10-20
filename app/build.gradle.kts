plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.hydro"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.hydro"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Địa chỉ API Gateway của BE. Cắm cáp và chạy `adb reverse tcp:8081 tcp:8081` thì dùng localhost.
        // Muốn đổi (ví dụ IP máy BE trong mạng Wi-Fi) thì thêm dòng `apiBaseUrl=http://<IP máy BE>:8081/`
        // vào gradle.properties, rồi thêm IP đó vào app/src/debug/res/xml/network_security_config.xml
        val apiBaseUrl = providers.gradleProperty("apiBaseUrl").getOrElse("http://localhost:8081/")
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    // CameraX: camera trong app để chụp CCCD
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    // SDK đọc chip CCCD (xVerify của VNSafe). File .aar không đưa lên git: tự chép vào app/libs/ trước khi build
    implementation(files("libs/xverifysdk-release.aar"))
    // SDK đã có sẵn thư viện scuba bên trong, bỏ bản jmrtd kéo theo để không bị trùng class
    implementation(libs.jmrtd) { exclude(group = "net.sf.scuba") }
    implementation(libs.guava)
    implementation(libs.jnbis)
    // Gọi API của BE
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.gson)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}