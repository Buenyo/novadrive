package app.novadrive.launcher.ui

import app.novadrive.launcher.apps.AppEntry

/** Ações que precisam da Activity (abrir apps/telas do sistema, pedir permissão). */
interface LauncherActions {
    fun launch(app: AppEntry)
    fun launchPackage(packageName: String)
    fun openAppInfo(app: AppEntry)
    fun openNotificationAccess()
    fun openHomeSettings()
    fun openSystemSettings()
    fun openAccessibilitySettings()
    fun openUnknownSources()
    fun openUrl(url: String)
    fun openOtherHome(app: AppEntry)
    fun requestLocationPermission()
    fun openPlayer()
    /** Grava em Download/ o arquivo que o Open Headunit importa (pede permissão de armazenamento). */
    fun prepareHeadunitPreset()
}
