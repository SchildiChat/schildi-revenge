plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        }
    }
    android {
        namespace = "chat.schildi.revenge.shim"
        compileSdk {
            version = release(37) {
                minorApiLevel = 2
            }
        }
        minSdk = 26
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        }
    }

    sourceSets {
        jvmMain {
            kotlin.srcDir("src/main/java")
            dependencies {
                implementation(libs.coil3.compose)
                implementation(libs.kermit)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
        androidMain {
            kotlin.srcDir("src/main/java")
            kotlin.include("io/element/**")
            kotlin.include("timber/log/**")
            dependencies {
                implementation(libs.coil3.compose)
                implementation(libs.kermit)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
    }
}
