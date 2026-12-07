# Agent Pepa on your phone

Two ways. **A (phone only, no PC, no token)** is the main one. B is for a Pepa that runs on a PC/VPS.

## A. Everything on the phone: Termux + the Agent Pepa app

Pepa (Python + Claude Code) runs inside Termux on the phone. The Android app is just a window onto it
(`127.0.0.1:8790`, same phone, so no token is needed).

1. Install **Termux** and (optional) **Termux:Boot** from F-Droid (not the Play Store build).
2. Put this folder at `~/pepa` in Termux, e.g. `git clone <your repo url> ~/pepa`.
3. In Termux: `bash ~/pepa/termux/setup.sh`. It installs Ubuntu (proot-distro), Python, Node, Claude Code,
   and turns on `allow-external-apps` so the app may start Pepa. Takes a while the first time.
4. Log in to Claude once: `proot-distro login ubuntu --termux-home -- claude`
5. Build the app on GitHub: push this repo, open **Actions > Build Android app > Run workflow**, download the
   `AgentPepa-apk` artifact, unzip, install `app-debug.apk`.
6. Open **Agent Pepa**. If Pepa is not running it shows *Start Pepa in Termux* (first time Android asks for the
   "run commands in Termux" permission). When she answers, the Control Room opens.

Telegram is optional: without `secrets/telegram-bot-token` it stays off. Stop Pepa with `bash ~/pepa/termux/stop.sh`.
Battery: turn off battery optimisation for Termux, or Android may kill Pepa in the background.
Limits: the WhatsApp bridge, the Linux desktop tab and backups are PC features and are not set up on the phone.

## B. Pepa on a PC/VPS, phone as remote screen

The UI has a phone layout (liquid-glass look, bottom tab bar, Console split into CHAT / INFO / QUEUE) for screens up to 820 px wide.
On a desktop nothing changes. It also installs to the home screen as a PWA.

Pepa itself (Claude Code + `bot/pepa.py`) still runs on your PC / WSL / VPS. The phone is a remote screen for it.

## Connect the phone

1. Make a secret and save it on the machine that runs Pepa:
   `openssl rand -hex 24 > ~/pepa/secrets/web-token && chmod 600 ~/pepa/secrets/web-token`
2. Put the machine and the phone on one private network. Easiest: [Tailscale](https://tailscale.com) on both.
   Note the machine's Tailscale IP (`tailscale ip -4`) or name.
3. Start Pepa listening on that interface and allow that name. In `systemd/pepa.service` add:
   ```
   Environment=PEPA_WEB_HOST=100.x.y.z            # the Tailscale IP (avoid 0.0.0.0 on a public network)
   Environment=PEPA_ALLOWED_HOSTS=100.x.y.z       # names you type in the phone browser, comma separated
   ```
   then `systemctl --user daemon-reload && systemctl --user restart pepa`.
4. On the phone open `http://100.x.y.z:8790/?token=YOUR_SECRET` once. A cookie keeps you signed in.

Rules: from this machine nothing changes. From any other device a request is refused unless `secrets/web-token`
(or `PEPA_WEB_TOKEN`) is set and the cookie/token matches. Pepa runs with `--dangerously-skip-permissions`:
never expose the port to the open internet.

The live Linux desktop tab (noVNC on port 6085) still only works on the machine itself.
