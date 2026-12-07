package app.novadrive.launcher.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.novadrive.launcher.settings.SettingsRepository

/**
 * Segunda via do vigia, sem acessibilidade: ao apertar HOME, espera o launcher do fabricante
 * abrir e traz o NovaDrive de volta. Registrado em tempo de execução (não funciona pelo manifest),
 * então depende do processo do NovaDrive estar vivo; o NotificationListener o mantém.
 */
class HomeKeyReceiver(private val settings: SettingsRepository) : BroadcastReceiver() {
    private val main = Handler(Looper.getMainLooper())

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_CLOSE_SYSTEM_DIALOGS) return
        if (intent.getStringExtra(EXTRA_REASON) != REASON_HOME_KEY) return
        val app = context.applicationContext
        if (!HomeWatcher.onHomeKey(settings.current.replaceOemHome, SystemClock.elapsedRealtime())) return
        main.postDelayed({ HomeWatcher.jump(app, SystemClock.elapsedRealtime()) }, AFTER_HOME_MS)
    }

    private companion object {
        /** Constantes do PhoneWindowManager (AOSP), iguais do Android 4 ao 15. */
        const val EXTRA_REASON = "reason"
        const val REASON_HOME_KEY = "homekey"
        /** Deixa o launcher do fabricante terminar de abrir; senão ele abre por cima do NovaDrive. */
        const val AFTER_HOME_MS = 350L
    }
}
