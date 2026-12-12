plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("maven-publish")
}

group = "au.users"
version = providers.gradleProperty("sdkVersion").getOrElse("0.1.0")

android {
    namespace = "au.users.auth"
    compileSdk = 35

    defaultConfig {
        minSdk = 23
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8)
    }
}

dependencies {
    implementation("net.openid:appauth:0.11.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
}

publishing {
    repositories {
        maven {
            name = "Release"
            url = layout.buildDirectory.dir("release-maven").get().asFile.toURI()
        }
    }

    publications {
        register<MavenPublication>("release") {
            artifactId = "auth-android"
            afterEvaluate { from(components["release"]) }
            pom {
                name.set("Users.au Android Client")
                description.set("Native OAuth 2.0 sign-in for Users.au")
                url.set("https://github.com/Users-au/android-client")
                licenses {
                    license {
                        name.set("MIT License")
                        url.set("https://opensource.org/license/mit")
                    }
                }
            }
        }
    }
}
