// A/B switch for external UART-bridge bulk I/O:
//   native (default) = libusb fd handoff used by the beta.3.1.x hotfix
//   java             = usb-serial-for-android UsbDeviceConnection bulk path
// Override for a test build with: -Pnrsuite.uartBulkBackend=java
val uartBulkBackend = providers.gradleProperty("nrsuite.uartBulkBackend")
    .orElse("native")
    .get()
    .lowercase()
require(uartBulkBackend == "native" || uartBulkBackend == "java") {
    "nrsuite.uartBulkBackend must be 'native' or 'java', was '$uartBulkBackend'"
}
val usbVerboseIo = providers.gradleProperty("nrsuite.usbVerboseIo")
    .orElse("false")
    .get()
    .toBooleanStrictOrNull() ?: false

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.swp81x.nrsuite.core.device"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        minSdk = 24
        buildConfigField("String", "UART_BULK_BACKEND", "\"$uartBulkBackend\"")
        buildConfigField("boolean", "USB_VERBOSE_IO", usbVerboseIo.toString())
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        buildConfig = true
        aidl = true
    }
}

dependencies {
    implementation(project(":core:protocol"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.usb.serial) {
        // The JitPack POM asks for Kotlin stdlib 2.2.x. This project uses Kotlin 2.0.21;
        // the serial library itself is Java, so exclude the transitive stdlib.
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib")
    }

    testImplementation(libs.junit)
    testImplementation(libs.json)
}
