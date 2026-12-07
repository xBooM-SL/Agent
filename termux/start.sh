#!/data/data/com.termux/files/usr/bin/bash
# Starts Pepa's web server on 127.0.0.1:8790 (this phone only; no token needed). Safe to run twice.
termux-wake-lock 2>/dev/null
cd "$HOME/pepa" || exit 1
mkdir -p state
if curl -fs -m 2 http://127.0.0.1:8790/api/status >/dev/null 2>&1; then exit 0; fi
TG=1; [ -f secrets/telegram-bot-token ] || TG=0
nohup proot-distro login ubuntu --termux-home -- bash -lc \
  "cd /root/pepa && IS_SANDBOX=1 PEPA_TELEGRAM=$TG PEPA_CLAUDE=\$(command -v claude) exec python3 bot/pepa.py" \
  > state/server.log 2>&1 &
