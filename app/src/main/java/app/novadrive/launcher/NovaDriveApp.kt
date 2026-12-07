package app.novadrive.launcher

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import app.novadrive.launcher.apps.AppLauncher
import app.novadrive.launcher.apps.AppsRepository
import app.novadrive.launcher.media.MediaRepository
import app.novadrive.launcher.settings.SettingsRepository
import app.novadrive.launcher.system.AutoSetup
import app.novadrive.launcher.system.CrashGuard
import app.novadrive.launcher.system.HomeKeyReceiver
import app.novadrive.launcher.system.clockFlow
import app.novadrive.launcher.ui.WallpaperLoader
import app.novadrive.launcher.weather.LocationSource
import app.novadrive.launcher.weather.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NovaDriveApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashGuard.install(this)
        container = AppContainer(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) container.trimMemory()
    }
}

/** DI manual: um único lugar cria e liga os repositórios. */
class AppContainer(private val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings = SettingsRepository(app, scope)
    val apps = AppsRepository(app, scope)
    val media = MediaRepository(app, scope)
    val location = LocationSource(app)
    val weather = WeatherRepository(app, settings, location, scope)
    val launcher = AppLauncher(app)
    val wallpaper = WallpaperLoader(app)

    init {
        // NOT_EXPORTED: só o sistema entrega; outro app não consegue simular o HOME.
        ContextCompat.registerReceiver(
            app,
            HomeKeyReceiver(settings),
            IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // Com WRITE_SECURE_SETTINGS (scripts/setup-car.sh), liga sozinho notificações e vigia.
        scope.launch {
            settings.settings.filterNotNull().map { it.replaceOemHome }.distinctUntilChanged().collect {
                AutoSetup.apply(app, watcherWanted = it)
            }
        }
    }

    /** Atualiza a cada minuto (ACTION_TIME_TICK), só enquanto alguém observa. */
    val clock: StateFlow<Long> = clockFlow(app)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    /** HOME visível: liga mídia e clima. Nada disso roda com a tela de outro app aberta. */
    fun onForeground() {
        // De novo aqui: a permissão pode ter sido concedida com o processo já rodando.
        AutoSetup.apply(app, settings.current.replaceOemHome)
        // Dá tempo de o sistema ligar o vigia; se não ligou, força.
        if (settings.current.replaceOemHome) main.postDelayed({ AutoSetup.repairWatcher(app) }, REPAIR_DELAY_MS)
        media.start()
        weather.start()
    }

    private val main = Handler(Looper.getMainLooper())

    fun onBackground() {
        media.stop()
        weather.stop()
    }

    private companion object {
        const val REPAIR_DELAY_MS = 5_000L
    }

    fun trimMemory() {
        apps.trimMemory()
        media.trimMemory()
        wallpaper.clear()
    }
}
