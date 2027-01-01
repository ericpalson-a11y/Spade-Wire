import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.compose.multiplatform)
}

val androidApp = file("../app/src/main")

kotlin {
  @OptIn(ExperimentalWasmDsl::class)
  wasmJs {
    outputModuleName = "spadeandwire"
    browser { commonWebpackConfig { outputFileName = "spadeandwire.js" } }
    binaries.executable()
  }

  compilerOptions { optIn.add("kotlin.js.ExperimentalWasmJsInterop") }

  sourceSets {
    wasmJsMain {
      // The game rules, AI and screens are compiled straight from the Android app's sources.
      kotlin.srcDir(androidApp.resolve("java"))
      // These files talk to Android or Firebase directly. Web versions live in this module.
      kotlin.exclude(
        "com/example/MainActivity.kt",
        "com/example/data/FirestoreErrorHandler.kt",
        "com/example/data/GoogleAuthHelper.kt",
        "com/example/data/SavedGameRepository.kt",
        "com/example/platform/AndroidPlatform.kt",
        "com/example/ui/components/AppUpdateFlow.kt",
        "com/example/ui/components/AuthScreen.kt",
      )
      dependencies {
        implementation(libs.cmp.runtime)
        implementation(libs.cmp.foundation)
        implementation(libs.cmp.ui)
        implementation(libs.cmp.material3)
        implementation(libs.cmp.material.icons.extended)
        implementation(libs.cmp.components.resources)
        implementation(libs.cmp.lifecycle.runtime.compose)
        implementation(libs.cmp.lifecycle.viewmodel.compose)
        implementation(libs.kotlinx.coroutines.core)
        implementation(libs.kotlinx.serialization.json)
        implementation(libs.kotlinx.browser)
      }
    }
  }
}

// Fonts, icons and strings also come from the Android app.
val syncAndroidResources by
  tasks.registering(Sync::class) {
    from(androidApp.resolve("res")) {
      include("drawable/ic_sym_*.xml", "font/*.ttf", "values/strings.xml")
    }
    into(layout.buildDirectory.dir("androidResources"))
  }

compose.resources {
  packageOfResClass = "com.example.web.resources"
  generateResClass = always
  customDirectory(
    sourceSetName = "wasmJsMain",
    directoryProvider = layout.dir(syncAndroidResources.map { it.destinationDir }),
  )
}
