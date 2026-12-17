plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "com.labib.apexamp.nativebridge"
  compileSdk {
    version = release(37) {
      minorApiLevel = 1
    }
  }
  ndkVersion = "29.0.14206865"

  defaultConfig {
    minSdk = 26
    consumerProguardFiles("consumer-rules.pro")

    ndk {
      abiFilters += listOf("arm64-v8a", "x86_64")
    }
    externalNativeBuild {
      cmake {
        arguments += "-DANDROID_STL=c++_shared"
      }
    }
  }

  externalNativeBuild {
    cmake {
      path = file("src/main/cpp/CMakeLists.txt")
      version = "3.31.6"
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    prefab = true
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  implementation(libs.oboe)
  testImplementation(libs.junit)
}
