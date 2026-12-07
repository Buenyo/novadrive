package app.novadrive.launcher.apps

import android.os.Environment
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Arquivo de "backup" do Open Headunit com só as opções que deixam o Android Auto automático.
 * Formato e chaves lidos no código do Open Headunit 3.5 (SettingsBackupManager): a importação
 * grava só as chaves presentes, sem mexer nas outras. No Android < 10 ele procura o arquivo em
 * Download/ com o nome open-headunit-settings-AAAAMMDD-HHMMSS.json.
 */
object HeadunitPreset {
    /** Todas vêm desligadas no Open Headunit, exceto listen-for-usb-devices. */
    val SETTINGS = linkedMapOf(
        "sync-media-session-aa-metadata" to true,
        "listen-for-usb-devices" to true,
        "auto-start-on-usb" to true,
        "auto-connect-single-usb" to true,
    )

    fun json(): String {
        val settings = SETTINGS.entries.joinToString(",\n") { (k, v) -> "    \"$k\": $v" }
        return "{\n  \"format\": \"open-headunit-settings\",\n  \"version\": 1,\n  \"settings\": {\n$settings\n  }\n}\n"
    }

    fun fileName(now: Date = Date()): String =
        "open-headunit-settings-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(now)}.json"

    /** Precisa de WRITE_EXTERNAL_STORAGE (Android 7). Retorna o arquivo criado. */
    @Suppress("DEPRECATION")
    fun write(): File {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        dir.mkdirs()
        return File(dir, fileName()).apply { writeText(json(), Charsets.UTF_8) }
    }
}
