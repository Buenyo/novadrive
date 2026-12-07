#!/usr/bin/env bash
# Configuração completa da central em um comando (computador ligado na central por ADB).
#   scripts/setup-car.sh
# O que faz, nesta ordem (cada passo diz o que aconteceu):
#   1. Salva as informações da central em docs/device-info.txt (só leitura).
#   2. Instala o NovaDrive (release).
#   3. Dá ao NovaDrive a permissão WRITE_SECURE_SETTINGS: com ela ele mesmo liga o acesso às
#      notificações (música na HOME) e o vigia da tela inicial, e religa o vigia se o sistema o parar.
#   4. Define o NovaDrive como tela inicial padrão.
#   5. Grava em Download/ o arquivo de configuração do Open Headunit (música na sessão de mídia,
#      início e conexão automáticos por USB). Falta só importar no Open Headunit (o script explica).
#   6. Pergunta se quer desativar o launcher do fabricante e o ZLink (reversível).
# Desfazer tudo: veja "Caminho de volta" no README.
set -euo pipefail
source "$(dirname "$0")/_common.sh"
need_adb
S="$(dirname "$0")"

echo "== 1/6 Informações da central =="
"$S/discover.sh" >/dev/null && echo "OK: docs/device-info.txt" || echo "Aviso: discover.sh falhou (seguindo)."

echo "== 2/6 Instalando o NovaDrive =="
"$S/install.sh" release >/dev/null
PKG="$(installed_pkg)"
echo "OK: $PKG"

echo "== 3/6 Permissão de configuração automática =="
if ash pm grant "$PKG" android.permission.WRITE_SECURE_SETTINGS; then
  echo "OK. Abrindo o NovaDrive para ele se configurar..."
  ash am start -n "$PKG/$ACTIVITY" >/dev/null
  sleep 8
  case ":$(ash settings get secure enabled_notification_listeners):" in
    *":$PKG/"*) echo "   Música na HOME: LIGADA" ;; *) echo "   Música na HOME: ainda não (use scripts/grant-notifications.sh)" ;;
  esac
  case ":$(ash settings get secure enabled_accessibility_services):" in
    *":$PKG/"*) echo "   Vigia da tela inicial: LIGADO" ;; *) echo "   Vigia: ainda não (use scripts/home-watcher.sh on)" ;;
  esac
else
  echo "O firmware recusou. Use scripts/grant-notifications.sh e scripts/home-watcher.sh on."
fi

echo "== 4/6 NovaDrive como tela inicial padrão =="
# No Android 7 o 'cmd' pode fechar com SIGSEGV depois de aplicar; por isso o '|| true'.
ash cmd package set-home-activity "$PKG/$ACTIVITY" >/dev/null 2>&1 || true
echo "OK (confira apertando HOME)."

echo "== 5/6 Arquivo de configuração do Open Headunit =="
if ash pm list packages | grep -q "headunit"; then
  F="open-headunit-settings-$(date +%Y%m%d-%H%M%S).json"
  TMP="$(mktemp)"
  # Mesmo conteúdo de HeadunitPreset.kt (formato do SettingsBackupManager do Open Headunit 3.5).
  cat > "$TMP" <<'JSON'
{
  "format": "open-headunit-settings",
  "version": 1,
  "settings": {
    "sync-media-session-aa-metadata": true,
    "listen-for-usb-devices": true,
    "auto-start-on-usb": true,
    "auto-connect-single-usb": true
  }
}
JSON
  adb push "$TMP" "/sdcard/Download/$F" >/dev/null && echo "OK: Download/$F"
  rm -f "$TMP"
  echo "   Na central: Open Headunit > Configurações > Backup > Importar configurações >"
  echo "   Importar de Downloads > toque no arquivo. Só essas 4 opções mudam."
else
  echo "Open Headunit não instalado. Instale (docs/open-headunit.md) e rode este script de novo."
fi

echo "== 6/6 Opcional =="
echo "Desativar o launcher do fabricante faz o HOME abrir o NovaDrive na hora (sem esperar ~5 s)."
"$S/oem-launcher.sh" disable || true
echo
echo "Desativar o ZLink impede que ele pegue o cabo USB antes do Open Headunit."
"$S/zlink.sh" disable || true

echo
echo "Concluído. No NovaDrive: Configurações > Configuração passo a passo mostra o que falta."
