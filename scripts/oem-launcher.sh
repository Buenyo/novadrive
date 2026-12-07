#!/usr/bin/env bash
# Launcher do fabricante: o botão HOME desta central o abre mesmo com o NovaDrive como padrão.
# Desativá-lo faz o HOME ir direto ao NovaDrive, sem a espera de ~5 s do vigia. Tudo REVERSÍVEL.
#   scripts/oem-launcher.sh status    -> mostra as telas iniciais instaladas e o estado de cada uma
#   scripts/oem-launcher.sh disable   -> desativa o launcher do fabricante (não apaga nada)
#   scripts/oem-launcher.sh enable    -> reativa (desfaz o disable)
# O pacote NÃO é presumido: é toda tela inicial (MAIN+HOME) que não seja o NovaDrive nem o
# FallbackHome do sistema. Para forçar um pacote: OEM_PKG=nome.do.pacote scripts/oem-launcher.sh disable
set -euo pipefail
source "$(dirname "$0")/_common.sh"
need_adb
CMD="${1:-status}"
STATE="$ROOT/docs/.oem-launcher-disabled"   # lembra o que foi desativado, para o enable

home_packages() {
  # Telas iniciais com prioridade >= 0 (a negativa é o FallbackHome do sistema, não é launcher).
  # 'cmd package query-activities' existe a partir do Android 7.
  ash cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME | awk '
    /^ *priority=/ {split($1, a, "="); pr = a[2] + 0; want = 1; next}
    want && /^ *packageName=/ {split($1, a, "="); if (pr >= 0) print a[2]; want = 0}' | sort -u
}

find_oem() {
  if [ -n "${OEM_PKG:-}" ]; then echo "$OEM_PKG"; return; fi
  home_packages | grep -vxE "$PKG_RELEASE|$PKG_DEBUG" || true
}

case "$CMD" in
  status)
    echo "== Telas iniciais instaladas =="
    home_packages
    echo
    echo "== Launcher do fabricante (o que seria desativado) =="
    O=$(find_oem); echo "${O:-(nenhum)}"
    for p in $O; do
      ash dumpsys package "$p" | grep -m 3 -E "versionName=|pkgFlags=|codePath="
    done
    echo
    echo "== Desativados por este script =="
    cat "$STATE" 2>/dev/null || echo "(nenhum)"
    ;;
  disable)
    [ -n "$(installed_pkg)" ] || { echo "Instale o NovaDrive antes (scripts/install.sh)."; exit 1; }
    O=$(find_oem)
    [ -n "$O" ] || { echo "Nenhum launcher do fabricante encontrado."; exit 0; }
    [ "$(echo "$O" | wc -l)" -eq 1 ] || { echo "Vários launchers encontrados; use OEM_PKG=..."; echo "$O"; exit 1; }
    echo "Vai DESATIVAR o launcher do fabricante: $O"
    echo "Desfazer: scripts/oem-launcher.sh enable   (ou: adb shell pm enable $O)"
    echo "[SUPOSIÇÃO] Se o firmware abrir esse pacote à força, o HOME pode não fazer nada por ~5 s até o"
    echo "NovaDrive voltar sozinho. Se algo da central parar (ex.: rádio, câmera de ré), rode o enable."
    confirm "Continuar?" || exit 0
    if ash pm disable-user --user 0 "$O" | grep -qi "new state: disabled"; then
      echo "$O" >> "$STATE"
      ash cmd package set-home-activity "$(installed_pkg)/$ACTIVITY" >/dev/null 2>&1 || true
      echo "Pronto. Aperte HOME na central para testar."
    else
      echo "O firmware não deixou desativar $O. O vigia do NovaDrive continua cuidando do HOME."
    fi
    ;;
  enable)
    O="${OEM_PKG:-$(cat "$STATE" 2>/dev/null || true)}"
    [ -n "$O" ] || O=$(ash pm list packages -d | sed 's/^package://' | grep -iE "launcher|home" || true)
    [ -n "$O" ] || { echo "Nada para reativar."; exit 0; }
    for p in $O; do ash pm enable "$p" && echo "Reativado: $p"; done
    rm -f "$STATE"
    ;;
  *) echo "Uso: $0 [status|disable|enable]"; exit 1 ;;
esac
