# LobbySystem – Paper 1.21.10 bis 26.3

Modernes LobbySystem mit Navigator, Cosmetics, Daily-Reward-Hexe, Einstellungs-Dorfbewohner,
Lotterie, Scoreboard, Tablist, Bossbar, Actionbar und Lizenzsystem.

**Download:** [Releases → latest](https://github.com/conlog06/lobbysystem-claude/releases/tag/latest) (wird bei jedem Push automatisch gebaut)

## Was ist neu gegenüber der 1.16.5 – 1.18.1 Version?

| Bereich | Alt | Neu (1.21.10 – 26.3) |
|---|---|---|
| Schrift / Farben | `§`-Codes | **MiniMessage**: Gradients, Hex-Farben, Hover/Klick, `ꜱᴍᴀʟʟ ᴄᴀᴘꜱ`-Schrift (alte `§`/`&`-Codes funktionieren weiterhin) |
| Prefix | `§7» §2…` | `<gradient:#00d2ff:#3a7bd5><b>ʟᴏʙʙʏ</b></gradient> »` – komplett in der config.json |
| Scoreboard | rote Zahlen rechts | **ohne Zahlen** (NumberFormat.blank) |
| Hologramme | Armorstands | **TextDisplay** mit Hintergrund & Billboard |
| Ballone | Armorstand + Leine | **BlockDisplay** mit flüssiger Interpolation |
| Item-Glanz | Fake-Verzauberung | Enchantment-Glint-Override |
| Gadgets | – | u. a. **Windstoß** (Wind Charge, 1.21) |
| Doppelsprung | Wolke | Breeze-Sound + Gust-Partikel |
| Speicher | nur MySQL | MySQL **oder** lokal SQLite; Coins werden als Differenz gespeichert (mehrere Lobbys gleichzeitig sicher) |

## Neu in 2.38 – Bugfixes und Performance
- **Kein Datenverlust mehr beim Serverwechsel:** Der neue Server las die Daten, bevor der alte gespeichert hatte, und überschrieb danach Cookies, Erfolge,
  Käufe, Streak und Einstellungen. Jetzt wird vor jedem Speichern gelesen und zusammengeführt; geschrieben werden nur geänderte Spalten.
- **Datenbank-Aussetzer:** Beim Login leere Daten überschreiben nichts mehr, fehlgeschlagenes Speichern wird nachgeholt, Doppel-Logins sind abgesichert.
- **Weniger Abfragen:** kein Ping mehr vor jeder Abfrage, Erfolge und Quests lesen die Statistiken einmal statt pro Eintrag, Freunde und Clans gebündelt.
- **Ausfall:** Verbindungs-Limits (4 s / 30 s, eigene Werte in `mysql.properties` gehen vor), neuer Versuch alle 5 s, eine Meldung pro Minute statt Stacktraces.
- Dauer-Tag sendet nur noch Zeit-Pakete, wenn die Zeit abweicht. Turnier-Anbindung übersteht kurze Datenbank-Aussetzer.
- `PlayerDataSyncTest` spielt Wechsel, Ausfall und Doppel-Login bei jedem Build mit zwei Servern auf einer Datenbank durch.

## Neu in 2.37 – Turnier in der Lobby, Schnell spielen, ein Pack für alle
- **Pack automatisch:** `resourcepack.enabled: true` in der Lobby genügt. Ohne `url` kommt das zur Version passende Pack direkt aus dem GitHub-Release
  (kein offener Port, keine SHA-1). Die Lobby hinterlegt URL + SHA-1 in `ls_network`; LobbySystem im Modus `game` gibt beides beim Start an Cookies,
  HideAndSeek, Zombies, MarioParty und Monopoly weiter (`resourcepack.syncModes`, nur im Speicher) und verschickt es auf Servern ohne eigenes Pack selbst.
  Eigene Pack-URLs bleiben unangetastet. Adressen von offiziellen LobbyPacks werden automatisch auf die aktuelle Version gestellt.
- **Teams in der Lobby:** `/turnier team [create|join|leave]` und Team-Menü (braucht Turnier ab 1.5).
- **Tippspiel:** `/turnier tipp` – kostenlos auf den Sieger tippen, bis das erste Ergebnis da ist (`turnier.tips`, `turnier.tipReward`).
- **Siegerpodest:** `/setgamenpc podest1` (2, 3) – die Top 3 des letzten Turniers mit ihrem Skin.
- **Webseite:** Seite „Turniere“ mit Rangliste und Spielplan, Bestenliste „Turniersiege“.
- **Schnell spielen:** `/schnell` und Navigator – dorthin, wo am meisten los ist (`quickPlay.servers`).
- **Erfolge:** 9 neue über alle Modi, dazu **Titel** für den Chat (im Erfolge-Menü anklicken; Position mit `{title}` in `chat.format`).
- **Freunde werben:** `/werben <Name>` für neue Spieler, Belohnung für beide nach 5 Stunden Spielzeit (`referral`).
- **Versions-Übersicht:** `/lobbysystem versionen` (Recht `lobbysystem.update`) – alle Server mit Plugin-Versionen, Neustart nötig, veraltet.
- **Behoben:** Auf Spielservern mit LobbySystem hat niemand das Netzwerk-Pack verschickt. Auto-Updates aus privaten Repos (`updater.githubToken`) schlugen beim Download fehl.

## Neu in 2.36 – ein Pack für alle Spielmodi
- **WorldEvolution 2.18 (2.36.1):** neue englische Texte im Netzwerk-Pack – bei externer Pack-URL neu hochladen und SHA-1 anpassen.
Das Netzwerk-Pack enthält jetzt auch **Cookies**, **HideAndSeek** und **Zombies** (dazu die aktuellen Dateien von Minecraft Party).
Quellen: `tools/<modus>-pack/`, zusammengeführt mit `python3 tools/generate_pack.py`. BlockParty, MissileWars und Turnier haben kein eigenes Pack.
Neue Icons: `mode_bedwars`, `mode_skywars`, `mode_buildbattle`, `mode_meetup`, `mode_blockparty`, `tn_open`, `tn_podium`, `tn_bracket`, `tn_gold/silver/bronze`
(Turnier-Menü der Lobby und Turnier-Plugin ab 1.4). BlockParty steht jetzt im Navigator.
- Auf jedem Server dieselbe URL + SHA-1 eintragen, dann wird überall dasselbe Pack benutzt:
  - URL: `https://github.com/conlog06/lobbysystem-claude/releases/download/latest/LobbyPack-2.36.0.zip`
  - SHA-1: `fe9d89db3139853cb4b510edba2335df5eba4835`
  - LobbySystem: `resourcepack.enabled`, `url`, `sha1` · Cookies, HideAndSeek, Minecraft Party, Monopoly: `resource-pack.url` / `sha1` · Zombies: `resourcepack.url` / `sha1`
- **Achtung:** Cookies ersetzt die Vanilla-Texturen von brauner glasierter Keramik (Keksblock) und Keks – das gilt jetzt im ganzen Netzwerk.

## Neu in 2.35 – Turnier-System
Anbindung an das [Turnier-System](https://github.com/conlog06/turnier-ct) über die gemeinsame MySQL-Datenbank (`turnier` in der config.json).
Das Turnier-Plugin muss **nicht** auf der Lobby liegen; liegt es dort (`role: game`), behält es seinen Befehl `/turnier`.
- **`/turnier`**, Navigator-Eintrag und NPC (`/setgamenpc turnier`): offene, laufende und beendete Turniere, eigene Bilanz, ewige Bestenliste.
- **An- und Abmelden direkt in der Lobby** (`/turnier join|leave`, Klick im Menü oder Chat), `/turnier server` verbindet. Teams weiter auf dem Turnier-Server.
- **Ansagen:** Anmeldung offen (Erinnerung alle `reminderMinutes`), Start in 5/1 Min., Turnierstart, Sieger. Teilnehmer werden beim Start automatisch
  verbunden (`autoConnect`), außer sie sind gerade in einem Duell oder Minispiel.
- **Hologramme:** `/setleaderboard turnier_wins` und `turnier_points`.
- Das kleine Lobby-Turnier heißt jetzt überall **Duell-Turnier** (`/duel turnier`); der Zeitplan lässt es aus, wenn ein großes Turnier läuft oder
  in der nächsten Stunde startet (`pauseDuelTournament`).
- **Gemeinsamer Turnier-Server:** Jedes Spielmodus-Plugin behält seine eigene Spiel-ID für Statistiken; nach außen meldet sich der Server als `turnier`.
- Auto-Update kennt jetzt auch das Turnier-Plugin. Neues Pack-Icon `mode_turnier` (bei externer Pack-URL Pack neu hochladen, SHA-1 anpassen).

## Neu in 2.34
- **WorldEvolution 2.17 (2.34.2):** neue englische Texte im Netzwerk-Pack – bei externer Pack-URL neu hochladen und SHA-1 anpassen.
- **Netzwerk-Pack mit Minecraft Party:** Das Ressourcenpaket enthält jetzt auch alles aus [MarioParty](https://github.com/conlog06/marioparty-ct)
  (GUI-Hintergründe, Icons, 3D-Hüte, Sounds). Ein Pack für Lobby, WorldEvolution und MarioParty – auf dem Party-Server
  dieselbe URL + SHA-1 eintragen (`resource-pack.url`/`sha1` in der MarioParty-Config), dann wird nichts doppelt geladen.
  Quelle: `tools/marioparty-pack/` (Kopie von `marioparty-pack.zip`), zusammengeführt in `tools/generate_pack.py`
  (gleiche Item-Definitionen werden automatisch verschachtelt, z. B. `tripwire_hook`).
- **Monopoly-Würfel im Pack (2.34.1):** 3D-Würfel mit Augen in allen Shop-Farben (`tools/monopoly-pack/`, Quelle: `tools/build_pack.py` im
  [Monopoly-Repo](https://github.com/conlog06/monopoly-ct)). Auf dem Monopoly-Server dieselbe URL + SHA-1 unter `resource-pack` eintragen.

## Neu in 2.33
- **Lobby-Events** mit Zeitplan (`events.schedule` in der config.json, Uhrzeiten Europe/Berlin), `/event` zeigt die nächsten Termine. Team (Permission `lobbysystem.event`): `/event start presents|boss|tournament[:kit]|minigame[:spiel]|silvester`, `/event stop`, `/event setboss`. Zeilen-Format: `DAILY 18:30 minigame`, `SA 20:00 tournament`, `12-24 *:00 presents`. Discord-Ankündigung über `events.discordWebhook`.
- **Geschenke-Regen**, **Schneemann-Boss** und **Silvester-Countdown** mit Feuerwerk und Neujahrs-Belohnung (1. Januar, einmal pro Spieler).
- **Tages-Quests** (`/quests`, Profil): täglich 3 aus `daily.pool`, Bonus für alle drei.
- **Ranked-Saison**: monatlich, Belohnungen für die Top 10, danach teilweiser Elo-Reset (`duels.ranked.season`).
- **Parkour-Geist**: Kopf läuft die eigene Bestzeit (oder den Rekord) mit, abschaltbar im Lauf (`parkour.ghosts`).
- **Statistik-Webseite** (`web.enabled`, Port `web.port`): Bestenlisten, Profile, Clans – nur lesend.
- `/mg`, `/spleef`, `/tntrun`, `/sumo` funktionieren auch, wenn ein anderes Plugin den Kurzbefehl belegt.

## Neu in 2.28 – Sprachen
- **Italienisch & Chinesisch** neben Deutsch und Englisch (`messages_it.json`, `messages_zh.json`), Englisch um Duelle, Turniere, Minispiele u. a. ergänzt
- Sprache kommt jetzt vom **BungeeSystem** (`/language`, gilt netzwerkweit) – sonst Client-Sprache. Neuer Knopf **„Sprache / Language“** in den Einstellungen
- Ansagen (Level-Up, Kisten, Booster, Erfolge, Votes, Kek …) bekommt jeder Spieler in seiner Sprache

## Neu in 2.27
- **Erfolge** (Profil → Erfolge): 18 netzwerkweite Erfolge aus allen Spielmodi, Spielzeit, Login-Serie, Votes, Freunden, Parkour & Coins – mit Fortschrittsbalken, Belohnungen (Coins, Kisten-Schlüssel …) und Chat-Ansage für seltene Erfolge. Eigene in `achievements.list`
- **Vote-Serie:** an aufeinanderfolgenden Tagen voten → alle 7 Tage Bonus (`votes.streakDays`, `votes.streakBonus`)
- **Englisch:** Spieler mit nicht-deutscher Client-Sprache bekommen Chat-Nachrichten auf Englisch (`messages_en.json`, eigene Anpassungen im Plugin-Ordner, `englishForOtherLocales`)
- **Bedrock (Geyser):** kein Java-Ressourcenpaket für Bedrock-Spieler, normale Items statt Pack-Icons

## Neu in 2.27
- **Duell-Zentrale** (`/duel`, Minispiele-Menü): Ranked 1v1 mit Elo-Matchmaking (`/duel ranked`), 2v2-Warteschlange (`/duel 2v2`), Party gegen Party (`/duel party <Spieler>`), **Turniere** im K.-o.-System (`/duel turnier start [Kit]`, Permission `lobbysystem.duel.tournament`; Spieler: `/duel turnier join`), **Zuschauen** (`/duel zuschauen [Spieler]`), Elo-Bestenliste (`/duel top`).
- **Kit-Codes**: in „Meine Kits“ Taste F = Kit als Code teilen, „Kit-Code einlösen“ bzw. `/duel kit code <CODE>`.
- **Lobby-Minispiele** (`/mg`, `/spleef`, `/tntrun`, `/sumo`): Spleef, TNT-Run, Sumo, Schneeballschlacht (Teams, 3 Leben). Arenen werden automatisch in der Duell-Welt gebaut und jede Runde erneuert. Einstellungen unter `minigames`.
- **Melden aus dem Profil**: Rechtsklick auf Spieler → Profil → „Spieler melden“ → Grund wählen. `/profil <Name>` funktioniert auch für Offline-Spieler (inkl. Melden). Gründe: `reportReasons`.
- **Discord**: Button im eigenen Profil (Code für `/verify`), Anzeige „Discord verknüpft“ in Profilen, einmalig 500 Coins nach dem Verknüpfen (`discord.rewardCoins`).
- BungeeSystem 1.7.2+: `/report` geht auch für Offline-Spieler (`report.allow-offline`).

## Neu in 2.26
- **Hotbar aufgeräumt**: 0 Navigator · 1 Minispiele · 4 Gadget (nur wenn gewählt) · 6 Freunde · 7 Extras · 8 Profil. Sichtbarkeit jetzt im Profil, PvP an/aus im Minispiele-Menü (das Schwert erscheint nur, solange PvP an ist).
- **Tutorial** (`/tutorial`, auch im Profil): Kamerafahrt durch die Lobby mit Erklärungen, startet beim ersten Join automatisch, Sneak = weiter, einmalig 250 Coins.
- **Kit-Schmiede**: Item-Truhe & Verzauberungs-Endertruhe, Taste **F** öffnet die Items, Hinweise in der Actionbar. Sneak + Rechtsklick funktioniert jetzt zuverlässig (auch mit leerer Hand).
- **Mehr Items**: Streitkolben, Speere, Kupfer-Ausrüstung, Pfeile mit Effekt, Verweiltränke, Schildkrötenmeister, Totem, Verzauberter Goldapfel u. v. m.
- **Mehr Verzauberungen**: Dichte, Bresche, Windstoß, Entladung, Huschen, Ausfall – Verzauberungs-GUI mit Seiten, deutschen Namen, „Alles auf Maximum“ und „Alle entfernen“.
- Kits kopieren (Taste Q in „Meine Kits“), Inventar-Sortieren-Button.
- **Auto-Update benennt die JARs um** – im Plugin-Ordner steht immer die aktuelle Version (`updater.renameJars`).

## Neu in 2.25
- **Kit-Schmiede wird automatisch gebaut**: eigene Plattform in der Duell-Welt (Amboss, Zaubertisch mit Bücherregalen, Esse, Laternen, Barriere-Rand). Passiert beim Start, wenn noch keine Kit-Schmiede gesetzt ist, und bei `/lobbysystem mapsetup`. Eigener Ort weiterhin mit `/setduel kitzone`.
- **Automatische Updates** (`updater` in der config.json): prüft alle 30 Minuten GitHub für LobbySystem, BungeeSystemAddon, WorldEvolution, Cookies, MissileWars und Zombies – nur Plugins, die auf dem Server installiert sind. Neue Versionen landen in `plugins/update/` und werden beim nächsten Start installiert. Mit `restartWhenEmpty: true` startet der Server von selbst neu, sobald er leer ist (start.sh mit Neustart-Schleife nötig). `/lobbysystem update` prüft sofort (Permission `lobbysystem.update`).

## Neu in 2.24
- **Emotes** (`/emote`, auch im Minispiele-Menü): Winken, Herz, GG, Lachen, Klatschen, Wütend, Weinen, Jubeln, Müde – Premium: Tanzen, Flexen, Regenbogen, Donner, Verliebt, König. Sprechblase folgt dem Spieler, Cooldown in `emotes.cooldownSeconds`.
- **Spieler-Profil**: Rechtsklick auf einen Spieler oder `/profil <Name>` – Rang, Clan, Level, Spielzeit, Kekse, Spielmodus-Stats + Buttons für Freund, Party, Duell, TicTacToe, 4 Gewinnt.
- **Mehrere eigene Kits**: Standard 2, Premium 3, Premium+ 4, Elite 5, Legende 6 (`duels.editor.slots`). Kits benennen, aktiv setzen, löschen, Vorlage laden (`/duel kit`).
- **Kit-Schmiede**: Item-GUI mit Kategorien (Waffen, Rüstung, Fernkampf, Essen, Tränke, Sonstiges), sortiert, viele neue Items (Netherite, Dreizack, Enderperlen, Wurfladung, Tränke `SPLASH_POTION#HEALING`). Verzaubern per GUI (`/duel kit enchant`), Konflikte (Schärfe/Bann) werden automatisch gelöst.
- Online-Status heilt sich selbst (Freunde wurden nach schnellem Reconnect als offline angezeigt).

## Neu in 2.23

- **Duell-Kits:** `/duel <Spieler>` öffnet die Kit-Auswahl (Klassisch, Diamant, Bogenschütze, UHC, Axt & Schild – in `duels.kits` frei definierbar) oder **Eigenes Kit**.
- **Kit-Schmiede:** `/duel kit` teleportiert in eine Zone auf der Lobby-Map (setzen mit `/setduel kitzone` – Amboss & Zaubertisch werden davor gestellt). Dort Items aus der erlaubten Liste holen (`/duel kit items` oder Sneak + Rechtsklick), am Zaubertisch & Amboss verbessern – nur erlaubte Verzauberungen bis zur Maximalstufe (`duels.editor.maxEnchant`), XP & Lapis gibt’s gratis. Gespeichert wird immer bereinigt (keine verbotenen Items/Stufen).
- **Duell-Teleport repariert:** Sitzen/Reiten wird vorher beendet, Teleport wird geprüft (sonst Abbruch statt Kampf in der Lobby), leere Auto-Arenen werden automatisch neu gebaut.
- **Kisten-Vorschau:** Shift-Klick auf eine Kiste zeigt alle möglichen Gewinne mit Seltenheit, Chance und ob man sie schon hat.
- **Parkour:** Respawn immer exakt auf der Checkpoint-Platte, Schwung wird beim Zurücksetzen gestoppt.
- **Sitzen:** Sitzhöhe korrigiert (man sinkt nicht mehr in die Treppe) und wird nach dem Hinsetzen automatisch nachjustiert.
- **Logo:** CrafterTeam-Logo & CT-Tag jetzt Orange → Gelb.

## Neu in 2.22

- **Rang Mallaga** direkt unter Owner: Badge mit Verlauf Türkis → Blau, Permission `lobbysystem.rank.mallaga`, LuckPerms-Gruppe `mallaga` (Gewicht 950, erbt Leitung). Bestehende `ranks.json` wird automatisch ergänzt.
- **Clan-Farbe** `/clan color <Farbe|#hex>` (Leader) oder per Klick im Clan-Menü – im Tab, Scoreboard und Chat. Hex mit `lobbysystem.clan.hexcolor`.
- **Mehr Freund-Einstellungen** (Freunde-Menü → Einstellungen): Nachrichten von allen, Nachspringen erlauben, Server anzeigen, Clan-Einladungen.
- **Parkour Anti-Abkürzung:** Wer abseits der Strecke auf festem Boden steht, muss zurück zum Checkpoint (generierte Strecken: nur gebaute Blöcke zählen, sonst Korridor um die Linie Start → Checkpoints → Ziel, `/parkour setcorridor <id> <Blöcke>`). Fliegen, Elytra, Reiten und Sprung-/Speed-Effekte beenden bzw. entfernen.
- **Duelle repariert:** PvP wird in Duell-Welt & Lobby automatisch erlaubt (Lobby-Welten haben PvP oft aus → vorher kein Schaden), keine natürliche Regeneration im Duell (friedliche Welt), Teleport aus dem Duell = verloren, keine Mobs in der Duell-Welt.
- **Kisten mit Spielmodus-Belohnungen:** 35 % Chance auf Gewinne für WorldEvolution (Geld, Kristalle, Epic-/Mythic-Keys) oder MissileWars (Coins). Wird beim nächsten Betreten des Spielmodus automatisch gutgeschrieben (Tabelle `ls_game_commands`, LobbySystem im Modus `game` dort nötig). Einstellbar unter `crates.gameRewards`.

## Neu in 2.21 – Cookies-Spielmodus

- **Navigator:** Cookies-Eintrag (Slot 31, eigenes Keks-Icon im Pack) → bester wartender Cookies-Server (`Cookies*`).
- **NPC `cookies`:** `/lobbysystem mapsetup` stellt ihn mittig vor das Tor am Ende der Marktstraße.
- **Profil-Stats, Bestenlisten** (`/setleaderboard cookies_wins`, `cookies_kills` …) und **Wochen-Challenge** „Cookies: 3 Siege“.
- Gegenstück: **Cookies 1.2.0** meldet Status, Stats, Level, Lobby-XP und Coins (LobbySystem im Modus `game` auf dem Cookies-Server).

## Neu in 2.18
- **Netzwerk-Pack mit WorldEvolution-Items:** Hammer, Erntehelfer, Blitzstab, Heilstab, Magnet, Crate-Keys (Common/Epic/Mythic),
  LuckyBlock (Schwamm → goldener ?-Block) und Glyphen für WE-Coins & Kristalle (`\uE300`, `\uE301`). Die Items nutzen
  `custom_model_data` auf Vanilla-Items – ohne Pack sieht man einfach das normale Item. Quelle: `resourcepack/` im
  [WorldEvolution-Repo](https://github.com/conlog06/worldevolution).
- WorldEvolution zeigt im Tab dieselben Rang-Badges wie die Lobby (Ränge über `lobbysystem.rank.*`).

## Neu in 2.17
- **World Evolution: Skyblock oder Citybuild** – der Navigator-Eintrag und der Spielmodus-NPC öffnen jetzt eine Auswahl
  (☁ Skyblock · Weiterspielen · 🏙 Citybuild) mit dem Stand des aktiven Profils (Start, freigeschaltete Welten, Level).
  Das Ziel wird in `ls_game_joins` gespeichert, das [WorldEvolution-Plugin](https://github.com/conlog06/worldevolution) setzt den Spieler
  beim Join direkt in die richtige Welt. Navigator-Ziel: `worldevolution:WorldEvolution` (bestehende Configs werden automatisch umgestellt).
  Voraussetzung: WorldEvolution nutzt dieselbe MySQL-Datenbank.

## Neu in 2.16

- **Map-Setup überarbeitet:** Spielmodus-NPCs stehen jetzt vor den Marktständen in der Straße nördlich vom Spawn (Richtung Tor), Höhe wird automatisch an Stufen/Slabs angepasst.
- **Himmels-Parkour:** schwebt über der Marktstraße (Start y 72, 40 Sprünge). Der Generator setzt den Start jetzt automatisch über den Boden (vorher scheiterte er im Schnee-Hang).
- **Parkour-NPC** vor dem Spawn → teleportiert zum Start. `/parkour` öffnet das Parkour-Menü, `/parkour tp [id]` teleportiert.
- **Geschenkesuche** `/geschenke`: 20 versteckte Geschenke in der Lobby, glitzern in der Nähe, Belohnung pro Geschenk + Bonus für alle. Admin: `/geschenke add|remove|clear|list`, neue Runde: `presents.round` erhöhen.
- **Minispiele-Menü:** Parkour, Geschenkesuche und Adventskalender ergänzt.

## Neu in 2.15

- **Map-Setup für die Winter-Lobby:** `/lobbysystem mapsetup` (in der Lobby-Welt) setzt Spawn, 4 Spielmodus-NPCs, Riesen-Keks, Kisten-Station, Belohnungs-Hexe, Einstellungs-NPC, 3 Bestenlisten und baut den Winter-Parkour – alles passend zur Map berechnet.
- **Parkour-Generator:** `/parkour generate <id> [Sprünge] [leicht|mittel|schwer]` baut ab deiner Position in Blickrichtung eine Strecke aus Eis/Schnee/Fichte (nur in Luft, mit Kopffreiheit-Check), Checkpoints mit Laternen, Ziel aus Gold/Smaragd. `/parkour undo <id>` stellt alles wieder her.
- **`/givecookies <Spieler> <Anzahl>`** (Admin, `lobbysystem.cookies.give`) – auch offline, Kürzel wie `100k`, `1m`, negative Werte ziehen ab.
- **`/cookies info [Spieler]`** – Kekse, pro Klick/Sekunde, insgesamt gebacken, Upgrades, Kek-Rang, Ranglistenplatz.
- **Adventskalender** `/advent` (1.–24.12., Belohnungen in `config.json → advent.rewards`) mit Join-Erinnerung.
- **Schneefall-Atmosphäre** um jeden Spieler (`ambience.snow`, `ambience.snowDensity`).

## Neu in 2.14

**Duell-Arenen automatisch** – beim ersten Start baut das Plugin 3 Arenen in einer eigenen, leeren Welt `ls_duels`
(33×33, Muster-Boden, Glaswände mit Laternen-Säulen, Deckung, roter & blauer Spawn, Barrieren gegen Rausspringen).
Weitere Arenen: `/setduel generate [Anzahl]`. Einstellbar unter `duels.autoGenerate`, `duels.autoArenas`, `duels.world`.

**Cookie Clicker fair gemacht**
- XP **nur noch für selbst geklickte Kekse** (1 XP pro 10 Klicks, `cookieClicker.clicksPerXp`) und goldene Kekse –
  passive Produktion (Oma, Farm …) und Belohnungs-Kekse geben **keine** XP mehr.
- **Anti-Autoklicker:** zu gleichmäßige Klicks (Makros) → 60 s gesperrt (`cookieClicker.antiAutoclicker`).
- **Anti-AFK:** Wer 5 Minuten nicht umschaut, klickt oder schreibt, ist AFK → keine passive Keks-Produktion und
  keine Spielzeit-XP (AFK-Pools/Wasserströme zählen nicht als aktiv). Einstellbar unter `afk`.

**Performance**
- Riesen-Keks & Kisten-Station senden ihre Drehung nur noch alle 10 Ticks (Client interpoliert) und gar nicht,
  wenn niemand in der Nähe ist – vorher alle 2 Ticks an jeden Spieler.
- Alle Tick-Aufgaben laufen in **einem** Task; ein Fehler in einem Teil stoppt nicht mehr den Rest.
- Booster-/Event-Berechnung wird 1 s gecacht (wurde bei jeder Coin-Änderung & jedem Scoreboard-Update neu berechnet).
- **Datenbank-Indizes** auf Name, Coins, XP & Online-Server; Namenssuche ohne `lower()` → nutzt den Index statt jede Zeile zu lesen.

## Neu in 2.13 – Minispiele, Saison-Pass, Kisten, Booster

**Spielmodus-NPCs** – `/setgamenpc <missilewars|zombies|hideandseek|worldevolution>`: echte Spieler-Figur (Mannequin, Paper 1.21.9+)
mit Skin, Hologramm mit **Live-Spielerzahl & Status**, schaut Spieler an, Klick bringt direkt zum Spielmodus.
Eigene NPCs in `gameNpcs.list` (Skin = Spielername oder `texture:…`, Ziel wie im Navigator).

**PvP-Schwert** (Hotbar-Slot 4) – Rechtsklick schaltet PvP an/aus; nur PvP-Spieler treffen sich, Rüstung wird angelegt,
kein Itemverlust, Kills geben Coins & XP (mit Anti-Farming), Ausschalten mit 3 s Verzögerung.

**1v1-Duelle** – `/duel <Spieler>` (Annehmen per Klick), Arenen mit `/setduel <Arena> <1|2>`, eigenes Kit, Countdown,
Sieger bekommt Coins & XP, Stats für `/setleaderboard duels_wins`.

**TicTacToe & 4 Gewinnt** – `/tictactoe <Spieler>`, `/viergewinnt <Spieler>`: beide spielen im selben Menü,
Schließen = Aufgeben, Sieger bekommt Coins & XP. Bestenlisten `tictactoe_wins`, `connect4_wins`.

**Saison-Pass** (`/season`) – 30 Stufen mit **kostenloser & Premium-Spur**. Saison-Punkte aus jeder Lobby-XP,
Wochen-Challenges (+500) und Votes (+250). Premium für 25.000 Coins oder automatisch mit Premium+, Elite, Legende & Kek.
Neue Saison: einfach `season.id` & `season.end` ändern.

**Kisten mit Animation** (`/crates`, Station mit `/setcrate`) – Normal / Episch / Legendär, Cosmetics nach Seltenheit
(Gewöhnlich → Legendär, automatisch nach Preis), Walzen-Animation, Duplikate werden zu Coins, legendäre Drops werden angesagt.
Schlüssel aus Saison-Pass, Votes oder für Coins kaufbar.

**Booster & Events** – globale Coin-/XP-Booster für alle Server (`/booster start coins 2 60`), Booster-Token aus Saison/Kisten
im Minispiele-Menü aktivierbar, zeitgesteuerte Events (Standard: **Doppel-Coins-Wochenende**, XP-Freitag). Platzhalter `{booster}`.

**Votes** – mit NuVotifier: Belohnung (500 Coins, 100 XP, Kisten-Schlüssel), auch offline (beim nächsten Join), `/vote` mit Links.

Alles gebündelt im neuen Hotbar-Item **„Minispiele & Events“** (Slot 3) bzw. `/minigames`.

## Neu in 2.12
- **Zombies-Map-Auswahl**: Der Navigator-Eintrag „Zombies“ öffnet jetzt wie bei MissileWars eine Auswahl – je Map ein
  Eintrag mit Thema, Runde, Spielern und Status. Volle/laufende Partien: Warnung + Zuschauen. Bestehende Navigatoren
  werden automatisch umgestellt (`connect-best:Zombies` → `lobbies:zombies:Zombies`).

## Neu in 2.11.1
- **Chatfarben:** Spieler mit `lobbysystem.chat.color` (oder `bungeesystem.chat.color`) können im Chat Farb- und Formatcodes nutzen: `&c&l`, `&#ff8800` … Abschaltbar mit `chat.colors: false`.

## Neu in 2.11

**Riesen-Keks in der Lobby** – `/setcookie` setzt einen drehenden Cookie-Kopf (Standard: Kopf von *QuadratCookie*,
änderbar über `cookieClicker.head`, auch `texture:<Base64>`). **Links- oder Rechtsklick backt Kekse** direkt in der Welt
(mit „+123“-Anzeige, Krümel-Partikeln, kritischen Klicks), **Sneak + Klick** öffnet Upgrades & Kek-Rang.
Goldene Kekse erscheinen rund um den Riesen-Keks – wer zuerst klickt, bekommt den Bonus. `/setcookie remove` entfernt ihn.

**Alle Ränge** – `ranks.json` und `/lobbysystem setupranks` enthalten jetzt das komplette Team:
Owner · Leitung · Admin · Developer · Sr-Moderator · Moderator · Supporter · Builder · Content · YouTuber
(+ Kek, Legende, Elite, Premium+, Premium, VIP) – inkl. LuckPerms-Gewichtung, Prefix, Vererbung und Lobby-Rechten.
Bestehende `ranks.json` & Setup-Befehle werden automatisch ergänzt.

**Der Kek-Rang** 🍪 – im Cookie Clicker für 25 Mio. Kekse freischaltbar (`cookieClicker.kekRankCookies`):
eigenes Badge mit Keks, **+25 % Kekse**, Keks-Krümel-Spur, Join-Ansage, Ansage beim Freischalten.
Mit LuckPerms wird automatisch die Gruppe `kek` vergeben (`lp user … parent add kek`).

## Neu in 2.11
- **Einstellung „Direkt auf WorldEvolution“** (Einstellungen, nur mit BungeeSystem 1.4+): beim Betreten des Netzwerks direkt auf WorldEvolution statt in die Lobby – ist der Server offline, landet man in der Lobby. Gruppe/Name in `bungeeSystem.autoJoinGroup` / `autoJoinName`

## Neu in 2.10 – Parkour, Haustiere, Wochen-Challenges, Elo
- **Parkour:** beliebig viele Kurse mit Start, Checkpoints & Ziel (am besten Druckplatten), Zeit in der Actionbar, Hotbar mit Checkpoint/Neustart/Verlassen,
  Bestzeiten & Bestenliste (`/parkour top`), Coins für den ersten Abschluss und neue Bestzeiten, Rekord-Ansage, Hologramme. Einrichten:
  `/parkour create <id> [Name]` → auf jeder Checkpoint-Platte `/parkour addcp <id>` → am Ziel `/parkour setfinish <id>` (Permission `lobbysystem.parkour.admin`)
- **Haustiere:** neue Cosmetic-Kategorie (Welpe, Kätzchen, Fuchs, Axolotl, Allay, Sniffer-Baby …) – folgen dem Spieler, unverwundbar, respektieren die Sichtbarkeit; eigene in `cosmetics.pets` (`id;ICON;Name;Preis;ENTITY[:baby]`)
- **Wochen-Challenges** (Profil → Wochen-Challenges): Ziele aus allen Spielmodi (`ls_game_stats`), Spielzeit & Parkour, Coins-Belohnung, Reset montags. In `weekly.challenges` frei einstellbar
- **Elo:** MissileWars-Elo im Profil + **Elo-Bestenliste** mit Rängen (Bronze → Champion) und eigenem Platz

## Neu in 2.1

- **Freunde** (`/friend`, `/f`): Anfragen mit Klick-Buttons, Online-Status über alle Lobbys, Nachspringen, Nachrichten, Join/Quit-Benachrichtigung, Limit (Premium mehr)
- **Party** (`/party`, `/p`): Einladen, Leader, Kick, Party-Chat – Mitglieder **folgen dem Leader** automatisch auf andere Server
- **Clans** (`/clan`): Gründen gegen Coins, Tag `[#TAG]` in Tab, über dem Kopf & im Scoreboard, Rollen (Leader/Moderator/Mitglied), Clan-Chat
- **Social-Menü** (Hotbar-Kopf): Freunde, Anfragen, Party, Clan & Einstellungen per Klick
- **CoinAPI** für eigene Plugins (siehe unten) + `CoinsChangeEvent`
- **Ressourcenpaket** mit eigenen Icons (Coin, Uhr, Clan, Freunde …) – wird vom Plugin **selbst gehostet**, kein externer Webspace nötig
- **Lobby-Switcher** (`/lobbyswitcher`) mit Live-Spielerzahlen aller Lobbys
- **Jump-Pads**, **Login-Streak** bei der täglichen Belohnung, **Auto-Broadcast**, Speed in der Lobby
- **PlaceholderAPI**: `%lobbysystem_coins%`, `_clan_tag`, `_friends_online`, `_rank`, `_streak` …

> Freunde/Party/Clan laufen über MySQL – alle Lobbys müssen dieselbe Datenbank nutzen und in `proxyServerName`
> ihren Namen aus der BungeeCord/Velocity-Config eintragen (z. B. `Lobby-1`). Nachrichten an Spieler auf anderen
> Servern gehen über den Proxy (BungeeCord-Channel, funktioniert auch mit Velocity).

## Neu in 2.6 – BungeeSystem-Integration

Mit dem [BungeeSystem](https://github.com/conlog06/bungeesystem-crafterteam) auf dem Proxy (gleiche MySQL-Datenbank) wird es automatisch erkannt
(`"bungeeSystem": { "mode": "auto" }` – `on`/`off` erzwingt es):

- **Freunde, Party & Clans laufen auf dem Proxy** – `/friend`, `/party`, `/clan` funktionieren auf jedem Server; das Social-Menü
  in der Lobby bleibt und schickt die Klicks an den Proxy (gleiche Tabellen, keine Daten gehen verloren)
- **Party folgt dem Leader** auf jeden Server (nicht nur über den Navigator), Online-Meldungen der Freunde netzwerkweit
- **Clan gründen** bucht die Coins hier ab – das Guthaben im Scoreboard stimmt sofort
- **Chat**: Anti-Spam & Wortfilter macht der Proxy (keine doppelten Meldungen mehr)
- **Netzwerk-Onlinezeit** im Scoreboard: `{onlinetime}` · PlaceholderAPI `%lobbysystem_onlinetime%`
  (ohne BungeeSystem = Lobby-Spielzeit)
- **Report, Ban, Mute** kommen komplett vom Proxy; GUIs zeigt das BungeeSystem-Addon
- `/coins`, `/advert`, Bug-Belohnungen vom Proxy buchen über den Coin-Cache der Lobby; `/hub` bzw. `/l` in der Lobby = Spawn

## Neu in 2.5

**Aufgeräumt:** Die `config.json` ist jetzt in 10 Bereiche sortiert (Allgemein · Datenbank & Rechte · Anzeigen ·
Hotbar & Navigator · Lobby · Belohnungen & Progression · Cosmetics · Freunde/Party/Clan · Integrationen · Nachrichten).
Bestehende Configs werden beim Start automatisch umsortiert – deine Werte bleiben erhalten.

**Lobby-Level:** XP aus Spielzeit (2/min), täglicher Belohnung, Cookie Clicker und Spielmodi (API).
Level-Up gibt Coins (Level × 50), Titel & Effekte, Ansage alle 10 Level. Level + Fortschritt in der XP-Leiste.
`/level [Spieler]`, Platzhalter `{level}`, `{xp}`, `{xp_needed}`, `{xp_bar}`, Bestenliste `/setleaderboard level`.

**Cookie Clicker** (`/cookie`, oder im Profil): großer Keks mit kritischen Klicks, 8 Upgrades (Cursor, Oma, Farm, Mine,
Fabrik, Bank, Tempel, Goldene Backform), passive Produktion jede Sekunde, **goldene Kekse**, Kekse → XP,
Tausch in Coins mit Tageslimit, Bestenliste `/setleaderboard cookies`. Anti-Autoklicker (max. 20 Klicks/s).

**Integrationen**
| | |
|---|---|
| **Vault** | Lobby-Coins als Economy → Shop-, Jobs-, Crate-Plugins nutzen sie direkt (`integrations.vault`) |
| **LuckPerms** | Ränge direkt aus LuckPerms: Gruppe, Prefix, Gewichtung, Badge automatisch (`integrations.luckPermsRanks`) |
| **Game-Modus** | `"mode": "game"` auf Spielservern (BedWars, SkyWars …): nur Brücke – Coins/Vault, `/friend` `/party` `/clan`, Online-Status, Stats-API. Keine Hotbar, kein Schutz, kein Scoreboard. |
| **GameAPI** | `LobbySystemAPI.game()` – Status (Wartet/Läuft) für den Navigator, Stats, Level, Lobby-XP |
| **Bestenlisten** | jeder Spielmodus: `/setleaderboard <spiel>_<wins\|kills\|deaths\|games\|level>` |
| **PlaceholderAPI** | neu: `%lobbysystem_level%`, `_xp`, `_cookies` |

```java
GameAPI game = LobbySystemAPI.game();
game.setGame("bedwars");
game.setState(GameAPI.INGAME);
game.addStats(uuid, name, 1, 5, 2, 1);   // +Sieg, +Kills, +Tode, +Runde
game.addXp(uuid, 25);                    // Lobby-XP
LobbySystemAPI.coins().addCoins(uuid, 50, "bedwars_win");
```

## Neu in 2.4 – MissileWars-Integration

Zusammen mit [MissileWars 2.9+](https://github.com/conlog06/missile-wars) (gleiche MySQL-Datenbank, dort `lobbysystem.enabled: true`):

- **Gemeinsame Coins** – in MissileWars verdient/ausgegeben = Lobby-Guthaben (Cosmetics, Clans, /pay …)
- **Navigator mit Live-Daten** – `connect-best:MissileWars` schickt in die beste Runde (wartende zuerst),
  Platzhalter `{players:MissileWars*}`, `{max:…}`, `{state:…}` (aktualisiert sich alle 2 s, solange offen)
- **Freunde** sehen „MissileWars-1" als Standort und können per `/friend jump` nachkommen; Party folgt dem Leader
- **Bestenlisten:** `/setleaderboard missilewars_wins|missilewars_kills|missilewars_level`
- **Profil** zeigt MissileWars-Stats (Level, Siege, Winrate, K/D)
- PlaceholderAPI: `%lobbysystem_players_MissileWars*%`, `%lobbysystem_state_MissileWars*%`

Navigator-Eintrag für bestehende Configs (in `navigatorItems` einfügen):
```
"29;TNT;connect-best:MissileWars;<red>ᴍɪꜱꜱɪʟᴇ ᴡᴀʀꜱ;<gray>Spieler: <white>{players:MissileWars*}\n{state:MissileWars*}"
```

## Neu in 2.2

- **Performance:** Scoreboard/Tab senden nur noch Änderungen, Platzhalter 1×/Sekunde pro Spieler (statt 3×),
  gebündelte Team-Updates, Text-Parse-Cache, Bewegungs-Events nur bei Blockwechsel, Partikel-Zuschauer gecacht
- **Bestenlisten-Hologramme:** `/setleaderboard <coins|playtime|streak|friends>` – Top 10, aktualisiert alle 60 s
- **/pay <Spieler> <Coins>** – Coins überweisen (auch offline / anderer Server)
- **Hinsetzen** auf Treppen & Stufen per Rechtsklick
- **Chat:** Anti-Spam (Cooldown, Wiederholung), Wortfilter, **@Erwähnungen** mit Ping-Sound
- **Fliegen** als Einstellung für Spieler mit `lobbysystem.fly`
- **Erstjoin-Bonus** (500 Coins) + Willkommensnachricht mit Spielernummer
- **Animierter Scoreboard-Titel** (`scoreboard.titleFrames`), neuer Platzhalter `{ping}`

## Commands

| Befehl | Beschreibung |
|---|---|
| `/build [Spieler]` | De-/aktiviert den Baumodus |
| `/lobbycoins add\|remove\|set\|get <Spieler> [Coins]` | Coins vergeben, entfernen, setzen oder anzeigen (auch offline) |
| `/setreward [remove]` | Setzt die Daily-Reward Hexe oder entfernt sie |
| `/setsettings [remove]` | Setzt den Einstellungs-Dorfbewohner oder entfernt ihn |
| `/setspawn` | Setzt den Spawn-Punkt |
| `/setwarp <Name>` · `/setwarp remove <Name>` · `/setwarp list` | Warp-Punkte für den Navigator |
| `/warp <Name>` · `/spawn` | Teleport zu Warp / Spawn |
| `/tpcoord <x> <y> <z> [Welt] [Yaw] [Pitch]` | Teleport zu Koordinaten (`~` relativ möglich) |
| `/friend add\|remove\|accept\|deny\|list\|requests\|jump\|msg\|toggle` | Freundesystem (ohne Argument: Menü) |
| `/party invite\|accept\|deny\|leave\|kick\|promote\|disband\|list\|warp\|chat` | Party-System |
| `/clan create <Name> <Tag>\|invite\|accept\|deny\|leave\|kick\|promote\|demote\|disband\|info\|chat` | Clan-System |
| `/lobbyswitcher` | Lobby wechseln |
| `/pay <Spieler> <Coins>` | Coins überweisen |
| `/setleaderboard [remove] <coins\|playtime\|streak\|friends>` | Bestenliste setzen/entfernen |
| `/lobbysystem reload\|info` | Konfiguration neu laden / Infos |
| `/license create\|list\|verify` | **Nur SujucDerBreite** – Lizenzen verwalten |

## Permissions

Die Permissions sind frei in der `config.json` einstellbar. Die gesamte Permission setzt sich aus
`prefix` + `.` + jeweiligem Suffix zusammen:

```json
"permissions": {
  "prefix": "lobbysystem",
  "suffix_build": "build",
  "suffix_coins": "coins",
  "suffix_bypass": "bypass"
}
```

→ Baumodus = `lobbysystem.build`. Ein **leerer** Suffix bedeutet: jeder darf es (Standard beim Doppelsprung).
Ränge werden in der `ranks.json` über die dort eingetragene Permission vergeben (z. B. `lobbysystem.rank.admin`).

## Installation (Paper / Spigot-Fork)

1. JAR aus den Releases herunterladen.
2. In den `plugins`-Ordner der Lobby-Server legen.
3. Server starten → `plugins/LobbySystem/config.json` wird erstellt.
   - `license` eintragen (Lizenz gibt es nur von **SujucDerBreite**).
   - MySQL-Daten unter `mysql` eintragen und `enabled: true` setzen (gleiche DB wie die anderen Server). Ohne MySQL wird lokal SQLite genutzt.
4. Server neu starten.
5. Optional: Ränge in `ranks.json` anpassen, Nachrichten in der `config.json` ändern.

### CloudNet (v3/v4)

1. JAR nach `local/templates/Lobby/default/plugins/` (v4) bzw. `local/templates/Lobby/plugins/` (v3).
2. Gruppe starten → Config in `temp/Lobby-X/plugins/LobbySystem/` bearbeiten (Lizenz + MySQL).
3. Geänderte Config in den Template-Ordner kopieren und Gruppe neu starten.

## Navigator konfigurieren

In der `config.json` unter `navigatorItems`, eine Zeile pro Item:

```
Slot;MATERIAL;Ziel;Name;Lore
```

- **Ziel:** `warp:<Name>` · `connect:<Server>` (BungeeCord/Velocity) · `spawn` · `command:<Befehl>`
- Mehrere Lore-Zeilen mit `\n` trennen.

Beispiel: `"12;IRON_AXE;connect:CityBuild-1;<dark_gray>»</dark_gray> <dark_green>ᴄɪᴛʏʙᴜɪʟᴅ;<gray>Klicke zum Joinen"`
(alte Schreibweise `§7» §2CityBuild` funktioniert auch).

## Ressourcenpaket

```json
"resourcepack": {
  "enabled": true,
  "required": false,
  "url": "",
  "selfHost": { "port": 8165, "publicHost": "play.deinserver.de" },
  "icons": true
}
```

- `url` leer → das Plugin hostet `plugins/LobbySystem/resourcepack/LobbyPack.zip` selbst (Port muss offen sein).
- Eigenes Pack? ZIP ersetzen + `/lobbysystem reload` – SHA-1 wird automatisch berechnet.
- Icons in allen Texten: `{i_coin} {i_clock} {i_rank} {i_clan} {i_friends} {i_party} {i_heart} {i_ticket} {i_online} {i_offline} {i_gem}`
  (ohne Pack automatisch Unicode-Ersatz). Quellen & Generator: `resourcepack/`, `tools/generate_pack.py`.

### Rang-Badges

Mit aktivem Ressourcenpaket (`resourcepack.enabled` + `icons`) werden die Text-Prefixe in **Tab, über dem Kopf
und im Chat** automatisch durch Grafik-Badges ersetzt:

`owner, leitung, admin, dev, mod, sup, builder, content, youtuber, premiumplus, premium, vip, spieler, team`

Die Zuordnung passiert automatisch über den Rangnamen in der `ranks.json` (z. B. „Moderator“ → `mod`).
Manuell: `"badge": "admin"` beim Rang eintragen, `"badge": "none"` = kein Badge. Ohne Pack wird der normale
`prefix` genutzt. Platzhalter im Scoreboard: `{rank_badge}`.
Eigene Badges: In `tools/generate_pack.py` bei `BADGES` eintragen und Pack neu bauen.

## CoinAPI (für Entwickler)

```java
CoinAPI coins = LobbySystemAPI.coins();                 // oder Bukkit.getServicesManager().load(CoinAPI.class)
coins.addCoins(player.getUniqueId(), 100, "bedwars_win");
coins.removeCoins(uuid, 500, "shop").thenAccept(ok -> { /* true = genug Coins */ });
coins.getCoins(uuid).thenAccept(amount -> ...);         // funktioniert auch offline
coins.transfer(from, to, 50, "pay");

@EventHandler
public void onCoins(CoinsChangeEvent e) { e.getUniqueId(); e.getDifference(); e.getReason(); }

LobbySystemAPI.social().clanTag(uuid);                  // Optional<String>
```

In `plugin.yml` deines Plugins: `depend: [LobbySystem]`, JAR als `provided`-Dependency einbinden.

## Lizenzsystem

- Lizenzschlüssel sind mit **Ed25519** signiert. Im Plugin steckt nur der öffentliche Schlüssel –
  **nur wer die `license-private.key` besitzt (SujucDerBreite), kann Lizenzen erstellen.**
- Owner-Server: `license-private.key` nach `plugins/LobbySystem/` legen → Plugin läuft ohne Lizenz
  und `/license create <Inhaber> [Tage]` ist für den Spieler `SujucDerBreite` freigeschaltet.
- Offline ohne Server: `java -jar LobbySystem-2.0.0.jar create "<Inhaber>" [Tage] license-private.key`
- Die `license-private.key` **niemals** hochladen oder weitergeben (ist per `.gitignore` ausgeschlossen).

## Build

```
mvn package
```

Java 21, kompiliert gegen `paper-api 1.21.10` – läuft auf allen Paper-Versionen bis 26.3.
