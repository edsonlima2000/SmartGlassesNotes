plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.android.library) apply false
  alias(libs.plugins.compose.compiler) apply false
}

// Source stays in OneDrive; all generated output stays on the local disk.
val localBuildRoot = gradle.gradleUserHomeDir.resolve("project-builds/smartglassesnotes")
layout.buildDirectory.set(localBuildRoot.resolve("root"))
subprojects {
  layout.buildDirectory.set(localBuildRoot.resolve(name))
}
