package app.novadrive.launcher.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.novadrive.launcher.media.MediaState
import app.novadrive.launcher.system.HomeWatcher
import app.novadrive.launcher.ui.LauncherActions
import app.novadrive.launcher.ui.LauncherViewModel
import app.novadrive.launcher.ui.PillButton
import app.novadrive.launcher.ui.ScreenHeader

/** Passos que o NovaDrive não consegue fazer sozinho, cada um com o botão que leva à tela certa. */
@Composable
fun SetupScreen(vm: LauncherViewModel, actions: LauncherActions) {
    val media by vm.media.collectAsStateWithLifecycle()
    val watcher by HomeWatcher.connected.collectAsStateWithLifecycle()
    val headunit by vm.headunit.collectAsStateWithLifecycle()
    val zlink by vm.zlink.collectAsStateWithLifecycle()
    val preset by vm.presetFile.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Configuração", vm::back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 4.dp)) {
            Text(
                "Faça os passos de cima para baixo. Os dois primeiros ficam verdes sozinhos quando estiverem certos.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SetupStep(
                n = 1,
                title = "Música na tela inicial",
                done = media != MediaState.NoPermission,
                body = "Toque no botão, ative \"NovaDrive — controles de mídia\" e confirme. Depois aperte Voltar.",
                button = "Abrir acesso às notificações",
                onClick = actions::openNotificationAccess,
            )
            SetupStep(
                n = 2,
                title = "Botão HOME sempre no NovaDrive",
                done = watcher,
                body = "Toque no botão. Na lista, toque em \"NovaDrive — vigia da tela inicial\", ligue a chave e confirme com OK. " +
                    "Depois aperte Voltar.",
                button = "Abrir Acessibilidade",
                onClick = actions::openAccessibilitySettings,
            )
            val hu = headunit
            if (hu == null) {
                SetupStep(
                    n = 3,
                    title = "Instalar o Open Headunit",
                    done = false,
                    body = "É o app que recebe o Android Auto pelo cabo, no lugar do ZLink.",
                    button = "Como instalar",
                    onClick = { vm.openHeadunitHelp(fromSettings = false) },
                )
            } else {
                SetupStep(
                    n = 3,
                    title = "Android Auto abrir sozinho ao ligar o cabo e mostrar a música",
                    done = null,
                    body = "a) Toque em \"Preparar arquivo\". O NovaDrive grava na pasta Download um arquivo que liga, no Open Headunit: " +
                        "a música na sessão de mídia, ouvir dispositivos USB, início automático por USB e conexão USB automática.\n" +
                        "b) Toque em \"Abrir ${hu.label}\" → Configurações → Backup → Importar configurações → Importar de Downloads → " +
                        "toque no arquivo.\n" +
                        "Só muda essas 4 opções; o resto fica como está." +
                        (preset?.let { "\n\nArquivo pronto: $it" } ?: ""),
                    button = if (preset == null) "Preparar arquivo" else "Preparar de novo",
                    onClick = actions::prepareHeadunitPreset,
                    second = "Abrir ${hu.label}",
                    onSecond = { actions.launch(hu) },
                )
            }
            zlink?.let { z ->
                SetupStep(
                    n = 4,
                    title = "Tirar o ZLink do cabo USB",
                    done = null,
                    body = "Toque no botão, depois em \"Abrir por padrão\" → \"Limpar padrões\". Na próxima vez que ligar o cabo, " +
                        "escolha Open Headunit e marque \"Sempre\" / \"Usar por padrão\".",
                    button = "Abrir ${z.label} nas configurações",
                    onClick = { actions.openAppInfo(z) },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SetupStep(
    n: Int,
    title: String,
    done: Boolean?,
    body: String,
    button: String,
    onClick: () -> Unit,
    second: String? = null,
    onSecond: () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(cs.onSurface.copy(alpha = 0.06f))
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$n.", style = MaterialTheme.typography.titleLarge, color = cs.primary, modifier = Modifier.width(36.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            when (done) {
                true -> Badge("FEITO", Color(0xFF1E8E3E))
                false -> Badge("FALTA", cs.primary)
                null -> Unit
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge)
        if (done != true) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(button, onClick, primary = true)
                if (second != null) PillButton(second, onSecond)
            }
        }
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = Color.White,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(color).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
