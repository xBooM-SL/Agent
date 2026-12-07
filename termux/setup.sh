#!/data/data/com.termux/files/usr/bin/bash
# One-time setup of Agent Pepa on the phone itself (Termux). Run:  bash ~/pepa/termux/setup.sh
# Pepa lives in ~/pepa (Termux home). Ubuntu (proot-distro) is only used to run Python + Claude Code.
set -e
cd "$(dirname "$0")/.."
[ "$(pwd)" = "$HOME/pepa" ] || { echo "Put this folder at ~/pepa first (now: $(pwd))"; exit 1; }

pkg update -y
pkg install -y proot-distro curl git
mkdir -p ~/.termux
grep -qs '^allow-external-apps' ~/.termux/termux.properties || echo 'allow-external-apps=true' >> ~/.termux/termux.properties
termux-reload-settings || true

proot-distro list 2>/dev/null | grep -q 'ubuntu.*installed' || proot-distro install ubuntu
proot-distro login ubuntu --termux-home -- bash -lc '
  set -e
  export DEBIAN_FRONTEND=noninteractive
  apt-get update && apt-get install -y python3 curl git ffmpeg ca-certificates gnupg
  command -v node >/dev/null && node -v | grep -q "^v\(2[0-9]\|[3-9][0-9]\)" || { curl -fsSL https://deb.nodesource.com/setup_22.x | bash - && apt-get install -y nodejs; }
  command -v claude >/dev/null || npm install -g @anthropic-ai/claude-code
'
[ -d workspace ] || cp -r workspace-template workspace
mkdir -p state secrets storage
chmod +x termux/*.sh bin/* 2>/dev/null || true
echo
echo "Done. Next: log in to Claude once:"
echo "  proot-distro login ubuntu --termux-home -- claude"
echo "Then open the Agent Pepa app (it starts Pepa for you) or run: bash ~/pepa/termux/start.sh"
