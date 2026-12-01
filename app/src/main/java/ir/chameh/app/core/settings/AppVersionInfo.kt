package ir.chameh.app.core.settings

import ir.chameh.app.BuildConfig

/**
 * Centralized application version metadata sourced directly from Gradle BuildConfig.
 */
data class AppVersionInfo(
  val versionName: String,
  val versionCode: Int,
  val applicationId: String,
) {
  companion object {
    fun current(): AppVersionInfo =
      AppVersionInfo(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        applicationId = BuildConfig.APPLICATION_ID,
      )
  }
}
