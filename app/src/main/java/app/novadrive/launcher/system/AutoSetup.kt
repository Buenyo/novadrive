package app.novadrive.launcher.system

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import app.novadrive.launcher.media.MediaListenerService

/**
 * Liga sozinho o acesso às notificações e o vigia da tela inicial, sem o usuário passar pelas
 * telas do Android. Só funciona se WRITE_SECURE_SETTINGS tiver sido concedida uma vez por ADB
 * (scripts/setup-car.sh); sem ela, não faz nada e a UI mostra o passo a passo.
 */
object AutoSetup {
    fun canWriteSecure(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Idempotente: preserva os outros apps já liberados. */
    fun apply(context: Context, watcherWanted: Boolean) {
        if (!canWriteSecure(context)) return
        try {
            val listener = ComponentName(context, MediaListenerService::class.java).flattenToString()
            setMember(context, Settings.Secure.getString(context.contentResolver, NOTIFICATION_LISTENERS), NOTIFICATION_LISTENERS, listener, true)
            val watcher = ComponentName(context, HomeWatcherService::class.java).flattenToString()
            val changed = setMember(
                context,
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                watcher,
                watcherWanted,
            )
            if (changed && watcherWanted) Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        } catch (e: SecurityException) {
            Log.w(Diagnostics.TAG, "AutoSetup: sem permissão", e)
        }
    }

    /**
     * O Android 7 não religa um serviço de acessibilidade cujo processo morreu (falta de RAM, por
     * exemplo): ele continua "ligado" na lista, mas parado. Tirar e pôr de volta força o religamento.
     */
    fun repairWatcher(context: Context) {
        if (!canWriteSecure(context) || HomeWatcher.connected.value) return
        val key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        val watcher = ComponentName(context, HomeWatcherService::class.java).flattenToString()
        try {
            val raw = Settings.Secure.getString(context.contentResolver, key)
            val without = members(raw, watcher, present = false) ?: return // não está na lista: nada a reparar
            Log.i(Diagnostics.TAG, "AutoSetup: vigia parado, religando")
            Settings.Secure.putString(context.contentResolver, key, without)
            Settings.Secure.putString(context.contentResolver, key, members(without, watcher, present = true))
            Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        } catch (e: SecurityException) {
            Log.w(Diagnostics.TAG, "AutoSetup: sem permissão", e)
        }
    }

    /** Adiciona/remove [item] da lista "a:b:c". Retorna true se mudou. */
    private fun setMember(context: Context, raw: String?, key: String, item: String, present: Boolean): Boolean {
        val next = members(raw, item, present) ?: return false
        Settings.Secure.putString(context.contentResolver, key, next)
        return true
    }

    /** null = nada a mudar. Pura, para teste. */
    fun members(raw: String?, item: String, present: Boolean): String? {
        val list = raw.orEmpty().split(':').filter { it.isNotBlank() }
        val has = list.any { ComponentName.unflattenFromString(it)?.flattenToString() == item || it == item }
        return when {
            present && !has -> (list + item).joinToString(":")
            !present && has -> list.filterNot { ComponentName.unflattenFromString(it)?.flattenToString() == item || it == item }.joinToString(":")
            else -> null
        }
    }

    /** Settings.Secure.ENABLED_NOTIFICATION_LISTENERS é @hide; o nome da chave é o mesmo desde o Android 4.3. */
    private const val NOTIFICATION_LISTENERS = "enabled_notification_listeners"
}
