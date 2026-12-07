package app.novadrive.launcher.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Estado do "Vigia da tela inicial", compartilhado entre o serviço de acessibilidade e a UI
 * (rodam no mesmo processo). A regra de decisão é pura para ser testada na JVM.
 */
object HomeWatcher {
    const val DEBOUNCE_MS = 500L

    private val _connected = MutableStateFlow(false)
    /** O sistema ligou o serviço (o usuário ativou em Acessibilidade). */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /** Launcher aberto de propósito pelo NovaDrive (caminho de volta): não é devolvido. */
    @Volatile private var bypass: String? = null

    /** Última vez que o NovaDrive se trouxe para a frente (vigia ou botão HOME), para o debounce. */
    @Volatile var lastJump = 0L
        internal set

    internal fun setConnected(v: Boolean) {
        _connected.value = v
    }

    /** Chamado antes de abrir outro launcher pelo NovaDrive. Vale até outro app vir para a frente. */
    fun allow(packageName: String) {
        bypass = packageName
    }

    /**
     * true = trazer o NovaDrive para a frente agora. Também atualiza o desvio: qualquer janela de
     * outro pacote encerra a liberação dada por [allow].
     */
    fun onWindow(packageName: String, oem: Collection<String>, enabled: Boolean, now: Long, lastJump: Long): Boolean {
        val b = bypass
        if (b != null) {
            if (b == packageName) return false
            bypass = null
        }
        return shouldBounce(packageName, oem, enabled, now, lastJump)
    }

    fun shouldBounce(packageName: String, oem: Collection<String>, enabled: Boolean, now: Long, lastJump: Long): Boolean =
        enabled && packageName in oem && now - lastJump >= DEBOUNCE_MS

    /**
     * Botão HOME apertado. O PhoneWindowManager do AOSP avisa todos os apps com
     * ACTION_CLOSE_SYSTEM_DIALOGS e reason="homekey". Funciona mesmo sem o serviço de acessibilidade.
     * Apertar HOME também encerra a liberação de [allow]: o usuário quer a tela inicial.
     */
    fun onHomeKey(enabled: Boolean, now: Long): Boolean {
        bypass = null
        return enabled && now - lastJump >= DEBOUNCE_MS
    }

    /** Traz o NovaDrive para a frente, salvo em modo de segurança ou se ele já estiver na frente. */
    fun jump(context: Context, now: Long) {
        if (foreground || CrashGuard.isLooping(context)) return
        lastJump = now
        try {
            context.startActivity(homeIntent(context))
        } catch (e: RuntimeException) {
            Log.w(Diagnostics.TAG, "Não abriu o NovaDrive", e)
        }
    }

    /**
     * Mesma intent do botão HOME: a MainActivity volta para a tela inicial (onNewIntent).
     * Só o pacote, sem componente: assim o Android 7 a trata como tela inicial e reaproveita a
     * tarefa da HOME. Com componente explícito ele criaria uma segunda MainActivity (RAM em dobro).
     */
    fun homeIntent(context: Context): Intent =
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setPackage(context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)

    /** MainActivity visível (onResume/onPause): não precisa se trazer para a frente. */
    @Volatile var foreground = false

    /** Lê a lista do sistema; vale mesmo se o serviço ainda não conectou nesta execução. */
    fun isEnabledInSystem(context: Context): Boolean {
        val raw = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(context, HomeWatcherService::class.java)
        return raw.split(':').any { ComponentName.unflattenFromString(it) == me }
    }
}
