#!/usr/bin/env bash
# Startet Paper 26.3 mit dem LobbySystem (SQLite) und prüft das Log auf Fehler.
set -u
VERSION="${PAPER_VERSION:-26.3}"
mkdir -p server/plugins && cd server
URL=$(curl -fsSL "https://fill.papermc.io/v3/projects/paper/versions/$VERSION/builds/latest" | jq -r '.downloads["server:default"].url')
if [ -z "$URL" ] || [ "$URL" = "null" ]; then echo "Paper-Download nicht gefunden"; exit 1; fi
curl -fsSL -o paper.jar "$URL"
echo "eula=true" > eula.txt
printf 'online-mode=false\nview-distance=4\nsimulation-distance=4\n' > server.properties
JAR=$(ls ../target/*.jar | grep -v original | head -1)
cp "$JAR" plugins/

start() {
  rm -f in.fifo; mkfifo in.fifo
  ( timeout 300 java -Xmx2G -jar paper.jar --nogui < in.fifo > log.txt 2>&1 ) &
  PID=$!
  exec 3> in.fifo
  for i in $(seq 1 240); do grep -q "Done (" log.txt 2>/dev/null && break; sleep 1; done
  sleep 15
  echo "stop" >&3
  exec 3>&-
  wait $PID 2>/dev/null || true
}

start   # 1. Start: Config wird erzeugt
if [ -n "${LOBBY_LICENSE:-}" ] && [ -f plugins/LobbySystem/config.json ]; then
  python3 - <<'PY'
import json, os
p = "plugins/LobbySystem/config.json"
c = json.load(open(p, encoding="utf-8"))
c["license"] = os.environ["LOBBY_LICENSE"]
json.dump(c, open(p, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
PY
  echo "Lizenz eingetragen – zweiter Start mit vollem Plugin"
  start
fi
echo "================ LOG ================"
cat log.txt
echo "================ CHECK ================"
FAIL=0
grep -q "Done (" log.txt || { echo "::error::Server nicht gestartet"; FAIL=1; }
grep -nE "Could not load 'plugins/|Error occurred while enabling LobbySystem" log.txt && { echo "::error::LobbySystem konnte nicht laden"; FAIL=1; }
if grep -q "at de.crafterteam" log.txt; then grep -n -B3 "at de.crafterteam" log.txt | head -40; echo "::error::Stacktrace aus dem LobbySystem"; FAIL=1; fi
if [ -n "${LOBBY_LICENSE:-}" ]; then
  grep -q "Datenbank verbunden" log.txt || { echo "::error::Datenbank nicht verbunden"; FAIL=1; }
else
  grep -q "Keine gültige Lizenz" log.txt && echo "::notice::Ohne Secret LOBBY_LICENSE nur Lade- & Lizenzprüfung getestet"
fi
exit $FAIL
