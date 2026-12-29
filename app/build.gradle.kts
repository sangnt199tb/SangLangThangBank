plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // Đọc app/google-services.json (project Firebase hust-bank)
    alias(libs.plugins.google.services)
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

        // VNeID giả lập (Keycloak) cho đăng nhập bằng VNeID. Đổi thì thêm dòng `vneidIssuer=...` vào gradle.properties
        val vneidIssuer = providers.gradleProperty("vneidIssuer")
            .getOrElse("https://vneid.sanglangthang.cloud/realms/vneid-realm")
        buildConfigField("String", "VNEID_ISSUER", "\"$vneidIssuer\"")
        // Trang VNeID giả lập để khách đồng ý chia sẻ thông tin (vneid-mock). Đổi: `vneidPortalUrl=...` trong gradle.properties
        val vneidPortalUrl = providers.gradleProperty("vneidPortalUrl")
            .getOrElse("https://vneid-portal.sanglangthang.cloud/portal")
        buildConfigField("String", "VNEID_PORTAL_URL", "\"$vneidPortalUrl\"")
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
    implementation(libs.coil.compose)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.biometric)
    // Quét QR trên CCCD (luồng mở tài khoản qua VNeID), mô hình đóng gói trong app, không cần Google Play
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.zxing.core)
    // Thông báo đẩy kết quả mở tài khoản
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.gson)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}