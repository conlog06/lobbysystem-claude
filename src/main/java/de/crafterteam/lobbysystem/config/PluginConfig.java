package de.crafterteam.lobbysystem.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Struktur der config.json. Alle Felder haben Standardwerte – fehlende Einträge
 * werden beim Laden automatisch ergänzt, eigene Werte bleiben erhalten.
 */
public class PluginConfig {

    // ════════════════════════ 1. ALLGEMEIN ════════════════════════
    public String license = "HIER-DEINE-LIZENZ-EINTRAGEN";

    /** lobby = komplettes LobbySystem · game = nur Brücke auf Spielservern (Coins, Freunde/Party/Clan, Stats-API, Online-Status) */
    public String mode = "lobby";

    public String prefix = "<gradient:#00d2ff:#3a7bd5><b>ʟᴏʙʙʏ</b></gradient> <dark_gray>»</dark_gray> <gray>";
    public String serverName = "ᴄʀᴀꜰᴛᴇʀᴛᴇᴀᴍ.ᴅᴇ";

    /** Name DIESES Servers im BungeeCord/Velocity (für Freunde-Status, Lobby-Switcher, Party-Nachziehen). */
    public String proxyServerName = "Lobby-1";
    /** Server, die im Lobby-Switcher erscheinen, beginnen mit diesem Namen. */
    public String lobbyPrefix = "Lobby";

    // ════════════════════════ 2. DATENBANK & RECHTE ════════════════════════
    public MySql mysql = new MySql();

    /** Gesamt-Permission = prefix + "." + suffix_xyz (leerer Suffix = jeder darf). */
    public Map<String, String> permissions = defaultPermissions();

    // ════════════════════════ 3. ANZEIGEN ════════════════════════
    public Scoreboard scoreboard = new Scoreboard();
    public Tablist tablist = new Tablist();
    public BossBarSettings bossbar = new BossBarSettings();
    public ActionBar actionbar = new ActionBar();
    public Broadcast broadcast = new Broadcast();
    public Chat chat = new Chat();
    public ResourcePack resourcepack = new ResourcePack();

    // ════════════════════════ 4. HOTBAR & NAVIGATOR ════════════════════════
    public Map<String, HotbarItem> hotbar = defaultHotbar();
    /** Gadget-Slot leer lassen, wenn kein Gadget gewählt ist (statt Barriere) */
    public boolean hotbarHideEmptyGadget = true;
    /** PvP-Schwert nur zeigen, während PvP an ist (Einschalten im Minispiele-Menü) */
    public boolean hotbarPvpOnlyActive = true;
    public String navigatorTitle = "<dark_gray>↪</dark_gray> <gradient:#00d2ff:#3a7bd5>ɴᴀᴠɪɢᴀᴛᴏʀ</gradient>";
    public int navigatorRows = 6;
    /** Slot;MATERIAL;Ziel;Name;Lore  — Ziel: warp:Name | connect:Server | connect-best:MissileWars | spawn | command:befehl */
    public List<String> navigatorItems = defaultNavigator();

    // ════════════════════════ 5. LOBBY ════════════════════════
    public Join join = new Join();
    public Protection protection = new Protection();
    public DoubleJump doubleJump = new DoubleJump();
    public JumpPads jumpPads = new JumpPads();
    public Speed speed = new Speed();
    public Sit sit = new Sit();
    public Afk afk = new Afk();

    // ════════════════════════ 6. BELOHNUNGEN & PROGRESSION ════════════════════════
    public DailyReward dailyReward = new DailyReward();
    public Lottery lottery = new Lottery();
    public Levels levels = new Levels();
    public CookieClicker cookieClicker = new CookieClicker();
    public Leaderboards leaderboards = new Leaderboards();

    // ════════════════════════ 6b. MINISPIELE · SAISON · KISTEN · BOOSTER ════════════════════════
    public GameNpcs gameNpcs = new GameNpcs();
    public Pvp pvp = new Pvp();
    public Duels duels = new Duels();
    public Emotes emotes = new Emotes();
    public Updater updater = new Updater();
    public TutorialCfg tutorial = new TutorialCfg();
    public Minigames minigames = new Minigames();
    public DiscordCfg discord = new DiscordCfg();
    /** Gründe im Melden-Menü (Profil) – sollten zu report.reasons im BungeeSystem passen */
    public List<String> reportReasons = new ArrayList<>(List.of("Hacking", "Beleidigung", "Spam", "Werbung", "Teaming", "Bugusing", "Skin", "Name", "Sonstiges"));
    public BoardGames boardGames = new BoardGames();
    public Season season = new Season();
    public Crates crates = new Crates();
    public Boosters boosters = new Boosters();
    public Votes votes = new Votes();
    public Advent advent = new Advent();
    public Presents presents = new Presents();
    public Ambience ambience = new Ambience();

    // ════════════════════════ 7. COSMETICS ════════════════════════
    public Cosmetics cosmetics = new Cosmetics();

    // ════════════════════════ 8. FREUNDE · PARTY · CLAN ════════════════════════
    public Social social = new Social();

    // ════════════════════════ 9. INTEGRATIONEN ════════════════════════
    public Integrations integrations = new Integrations();
    /** Ränge für Coins kaufen */
    public RankShop rankShop = new RankShop();
    public Parkour parkour = new Parkour();
    public Weekly weekly = new Weekly();
    public Daily daily = new Daily();
    /** Lobby-Events mit Zeitplan (/event) */
    public Events events = new Events();
    public Turnier turnier = new Turnier();
    public QuickPlay quickPlay = new QuickPlay();
    public Referral referral = new Referral();
    /** Statistik-Webseite (Bestenlisten, Profile, Clans) */
    public Web web = new Web();
    public Achievements achievements = new Achievements();
    /** Übersetzte Chat-Nachrichten (Englisch, Italienisch, Chinesisch – messages_<code>.json). Sprache kommt vom BungeeSystem (/language), sonst Client-Sprache */
    public boolean englishForOtherLocales = true;
    /** Anbindung an das BungeeSystem (Proxy-Plugin) */
    public BungeeSystem bungeeSystem = new BungeeSystem();

    // ════════════════════════ 10. NACHRICHTEN ════════════════════════
    public Map<String, String> messages = defaultMessages();

    /** Intern: bereits durchgeführte Config-Updates (nicht ändern) */
    public List<String> migrations = new ArrayList<>();

    // ------------------------------------------------------------------ Sektionen

    public static class MySql {
        /** false = lokale SQLite-Datei (plugins/LobbySystem/data.db) */
        public boolean enabled = false;
        public String host = "localhost";
        public int port = 3306;
        public String database = "lobby";
        public String user = "root";
        public String password = "";
        public String properties = "useSSL=false&autoReconnect=true&characterEncoding=utf8&serverTimezone=Europe/Berlin";
    }

    public static class HotbarItem {
        public boolean enabled = true;
        public int slot;
        public String material;
        public String name;
        public List<String> lore = new ArrayList<>();
        /** Icon aus dem Ressourcenpaket (lobbysystem:&lt;icon&gt;), leer = normales Material */
        public String icon = "";

        public HotbarItem() {
        }

        public HotbarItem(int slot, String material, String name, String... lore) {
            this.slot = slot;
            this.material = material;
            this.name = name;
            this.lore = new ArrayList<>(List.of(lore));
        }
    }

    public static class Scoreboard {
        public boolean enabled = true;
        public String title = "<gradient:#ffb347:#ffcc33><b>ᴄʀᴀꜰᴛᴇʀᴛᴇᴀᴍ.ᴅᴇ</b></gradient>";
        /** Animierter Titel: Frames wechseln jede Sekunde (leer = statischer Titel) */
        public List<String> titleFrames = new ArrayList<>(List.of(
                "<gradient:#ffb347:#ffcc33><b>ᴄʀᴀꜰᴛᴇʀᴛᴇᴀᴍ.ᴅᴇ</b></gradient>",
                "<gradient:#ffcc33:#ffb347><b>ᴄʀᴀꜰᴛᴇʀᴛᴇᴀᴍ.ᴅᴇ</b></gradient>",
                "<gradient:#ffffff:#ffcc33><b>ᴄʀᴀꜰᴛᴇʀᴛᴇᴀᴍ.ᴅᴇ</b></gradient>",
                "<gradient:#ffcc33:#ffffff><b>ᴄʀᴀꜰᴛᴇʀᴛᴇᴀᴍ.ᴅᴇ</b></gradient>"));
        public List<String> lines = new ArrayList<>(List.of(
                "<dark_gray>●</dark_gray> {i_coin} <gray>ᴄᴏɪɴꜱ",
                "<dark_gray>↪</dark_gray> <green>{coins}",
                "",
                "<dark_gray>●</dark_gray> {i_clock} <gray>ꜱᴘɪᴇʟᴢᴇɪᴛ",
                "<dark_gray>↪</dark_gray> <yellow>{playtime}",
                "",
                "<dark_gray>●</dark_gray> {i_rank} <gray>ʀᴀɴɢ",
                "<dark_gray>↪</dark_gray> {rank}",
                "",
                "<dark_gray>●</dark_gray> {i_clan} <gray>ᴄʟᴀɴ {clan_tag}",
                "<dark_gray>↪</dark_gray> {clan_members}",
                "",
                "<dark_gray>●</dark_gray> {i_friends} <gray>ꜰʀᴇᴜɴᴅᴇ",
                "<dark_gray>↪</dark_gray> <green>{friends_online}</green> <gray>online",
                "<dark_gray><st>                    </st>"
        ));
    }

    public static class Tablist {
        public boolean enabled = true;
        public String header = "\n{i_crafterteam}\n<gray>Willkommen, <white>{name}</white>!\n";
        public String footer = "\n<gray>Online: <green>{online}</green><dark_gray>/</dark_gray><green>{max}</green> <dark_gray>|</dark_gray> <gray>Server: <aqua>{server}</aqua>\n<dark_gray>» <gray>{date} <dark_gray>▌</dark_gray> <gray>{time} <dark_gray>«\n";
    }

    public static class BossBarSettings {
        public boolean enabled = true;
        public int intervalSeconds = 10;
        /** PINK, BLUE, RED, GREEN, YELLOW, PURPLE, WHITE */
        public String color = "GREEN";
        /** PROGRESS, NOTCHED_6, NOTCHED_10, NOTCHED_12, NOTCHED_20 */
        public String overlay = "PROGRESS";
        public List<String> messages = new ArrayList<>(List.of(
                "<aqua><b>ɴᴇᴜ</b></aqua><dark_gray>:</dark_gray> <green>LobbySystem</green> <gradient:#ff5f6d:#ffc371>1.21.10 – 26.3</gradient>",
                "<gray>Besuche unseren Shop <dark_gray>»</dark_gray> <gold>shop.crafterteam.de",
                "<gray>Sammle jeden Tag deine <light_purple>Tägliche Belohnung</light_purple> <gray>bei der Hexe!",
                "<gray>Hol dir <yellow>Cosmetics</yellow> <gray>über die <light_purple>Extras</light_purple> <gray>in deiner Hotbar"
        ));
    }

    public static class ActionBar {
        public boolean enabled = true;
        public String format = "<dark_gray>»</dark_gray> <aqua>{date}</aqua> <dark_gray>▌</dark_gray> <yellow>{time}</yellow> <dark_gray>«</dark_gray>";
        public String dateFormat = "dd.MM.yyyy";
        public String timeFormat = "HH:mm:ss";
        public String timezone = "Europe/Berlin";
    }

    public static class Chat {
        public boolean enabled = true;
        public String format = "{prefix}<white>{name}</white> <dark_gray>»</dark_gray> <gray>{message}";
        /** Sekunden zwischen zwei Nachrichten (Bypass-Permission: chat_bypass) */
        public double cooldownSeconds = 2.0;
        /** Gleiche Nachricht zweimal hintereinander blockieren */
        public boolean blockRepeat = true;
        /** @Name / Name im Chat hervorheben + Ping-Sound */
        public boolean mentions = true;
        public String mentionFormat = "<yellow>@{name}</yellow>";
        /** Wörter, die durch *** ersetzt werden (Groß-/Kleinschreibung egal) */
        public List<String> filter = new ArrayList<>();
        /** Farbcodes im Chat (&c&l, &#ff8800) für Spieler mit lobbysystem.chat.color oder bungeesystem.chat.color */
        public boolean colors = true;
    }

    public static class Join {
        public boolean teleportToSpawn = true;
        public String joinMessage = "";
        public String quitMessage = "";
        public String title = "<gradient:#00d2ff:#3a7bd5><b>ᴡɪʟʟᴋᴏᴍᴍᴇɴ</b></gradient>";
        public String subtitle = "<gray>auf <white>{server}";
        public boolean firework = false;
        /** Startguthaben + Willkommensnachricht für neue Spieler */
        public long firstJoinCoins = 500;
        public String firstJoinBroadcast = "<gray>Willkommen <white>{name}</white> <gray>auf dem Server! <dark_gray>(</dark_gray><gold>#{number}</gold><dark_gray>)";
    }

    public static class DailyReward {
        public int cooldownHours = 24;
        public int normalCoins = 200;
        public int normalLose = 1;
        public int premiumCoins = 400;
        public int premiumLose = 2;
        /** Bonus-Coins pro Tag in Folge (Streak), maximal streakMax Tage */
        public int streakBonus = 25;
        public int streakMax = 7;
        public String hologram = "<gradient:#b06ab3:#4568dc><b>ᴛäɢʟɪᴄʜᴇ ʙᴇʟᴏʜɴᴜɴɢ</b></gradient>\n<gray>Rechtsklick zum Öffnen";
    }

    public static class Lottery {
        /** Gewinne eines Loses: Coins + Gewichtung (höher = häufiger) */
        public List<LotteryReward> rewards = new ArrayList<>(List.of(
                new LotteryReward(25, 35), new LotteryReward(50, 30), new LotteryReward(100, 18),
                new LotteryReward(250, 10), new LotteryReward(500, 5), new LotteryReward(2500, 2)));
    }

    public static class RankOffer {
        /** Rang-Key: Permission lobbysystem.rank.&lt;key&gt; = "hat den Rang" */
        public String key;
        /** LuckPerms-Gruppe */
        public String group;
        public String display;
        public long price;
        /** 0 = permanent */
        public int days;
        public String material;
        public List<String> features = new ArrayList<>();

        public RankOffer() {
        }

        RankOffer(String key, String display, long price, int days, String material, String... features) {
            this.key = key;
            this.group = key;
            this.display = display;
            this.price = price;
            this.days = days;
            this.material = material;
            this.features = new ArrayList<>(List.of(features));
        }
    }

    public static class Parkour {
        public boolean enabled = true;
        /** Hologramme über Start, Checkpoints & Ziel */
        public boolean holograms = true;
        /** so viele Blöcke unter dem tiefsten Punkt des Kurses = zurück zum Checkpoint */
        public double fallDistance = 4;
        public int maxMinutes = 30;
        /** Generierte Strecken einmalig automatisch um Level 2–4 (Mittel/Schwer/Extrem) erweitern */
        public boolean autoLevels = true;
        /** Geist der eigenen Bestzeit (oder des Rekords) läuft mit */
        public boolean ghosts = true;
    }

    public static Challenge cookiesChallenge() {
        return new Challenge("ck_wins", "<gold>Cookies: 3 Siege", "COOKIE", "cookies", "wins", 3, 600);
    }

    /** Wöchentliche Challenges (Reset Montag 00:00). game = Spiel-ID aus ls_game_stats, "any" = alle Spiele, "lobby" = Lobby-Werte */
    public static class Weekly {
        public boolean enabled = true;
        public List<Challenge> challenges = new ArrayList<>(List.of(
                new Challenge("mw_wins", "<red>MissileWars: 5 Siege", "TNT", "missilewars", "wins", 5, 750),
                new Challenge("mw_kills", "<red>MissileWars: 25 Kills", "IRON_SWORD", "missilewars", "kills", 25, 500),
                cookiesChallenge(),
                new Challenge("any_games", "<aqua>15 Runden in beliebigen Modi", "COMPASS", "any", "games", 15, 600),
                new Challenge("playtime", "<green>3 Stunden online", "CLOCK", "lobby", "playtime", 180, 400),
                new Challenge("parkour", "<yellow>3 Parkour-Läufe", "LIGHT_WEIGHTED_PRESSURE_PLATE", "lobby", "parkour", 3, 250)
        ));
    }

    /**
     * Netzwerkweite Erfolge. type: game (game = Spiel-ID oder any, stat = wins|kills|deaths|games|level|elo) · modes (gespielte Modi) ·
     * playtime (Stunden) · coins · lobbylevel · streak (Login-Serie) · votes · votestreak · friends · parkour (Läufe)
     */
    public static class Achievements {
        public boolean enabled = true;
        public boolean broadcastRare = true;
        public List<Achievement> list = new ArrayList<>(List.of(
                new Achievement("first_win", "<green>Erster Sieg", "Gewinne eine Runde in einem Spielmodus", "GOLDEN_SWORD", "game", "any", "wins", 1, "coins:250", false),
                new Achievement("wins_50", "<gold>Siegertyp", "Gewinne 50 Runden", "GOLD_BLOCK", "game", "any", "wins", 50, "coins:2500,keys:normal:2", false),
                new Achievement("wins_500", "<light_purple>Legende", "Gewinne 500 Runden", "NETHER_STAR", "game", "any", "wins", 500, "coins:25000,keys:legendary:1", true),
                new Achievement("kills_100", "<red>Kämpfer", "100 Kills in allen Modi", "IRON_SWORD", "game", "any", "kills", 100, "coins:1000", false),
                new Achievement("kills_1000", "<dark_red>Unaufhaltsam", "1.000 Kills in allen Modi", "NETHERITE_SWORD", "game", "any", "kills", 1000, "coins:10000,keys:epic:1", true),
                new Achievement("allrounder", "<aqua>Allrounder", "Spiele 4 verschiedene Modi", "COMPASS", "modes", "", "", 4, "coins:1500", false),
                new Achievement("mw_wins_25", "<red>Raketen-Profi", "25 Siege in MissileWars", "TNT", "game", "missilewars", "wins", 25, "coins:2000", false),
                new Achievement("mw_gold", "<#FFC145>Gold-Liga", "Erreiche 1100 Elo in MissileWars", "GOLD_INGOT", "game", "missilewars", "elo", 1100, "coins:3000", false),
                new Achievement("mw_master", "<#C471ED>Meister", "Erreiche 1700 Elo in MissileWars", "DIAMOND", "game", "missilewars", "elo", 1700, "coins:15000,keys:legendary:1", true),
                new Achievement("playtime_10", "<green>Stammgast", "10 Stunden online", "CLOCK", "playtime", "", "", 10, "coins:1000", false),
                new Achievement("playtime_100", "<gold>Veteran", "100 Stunden online", "RECOVERY_COMPASS", "playtime", "", "", 100, "coins:10000,keys:epic:1", true),
                new Achievement("streak_7", "<yellow>Treue Seele", "7 Tage Login-Serie", "SUNFLOWER", "streak", "", "", 7, "coins:1500", false),
                new Achievement("streak_30", "<gold>Unzertrennlich", "30 Tage Login-Serie", "BEACON", "streak", "", "", 30, "coins:7500,keys:epic:1", true),
                new Achievement("votes_10", "<aqua>Unterstützer", "Vote 10-mal", "PAPER", "votes", "", "", 10, "coins:1000", false),
                new Achievement("votes_100", "<light_purple>Vote-Held", "Vote 100-mal", "EMERALD", "votes", "", "", 100, "coins:10000,keys:legendary:1", true),
                new Achievement("friends_5", "<green>Gesellig", "Habe 5 Freunde", "PLAYER_HEAD", "friends", "", "", 5, "coins:500", false),
                new Achievement("parkour_10", "<aqua>Kletteraffe", "Schaffe 10 Parkour-Läufe", "LEATHER_BOOTS", "parkour", "", "", 10, "coins:1000", false),
                new Achievement("rich", "<gold>Reich", "Besitze 1.000.000 Coins", "GOLD_NUGGET", "coins", "", "", 1_000_000, "keys:legendary:1", true)
        ));
    }

    /** Neu in 2.37 (werden bestehenden Configs hinzugefügt) */
    public static List<Achievement> achievements237() {
        return List.of(
                new Achievement("modes_won_5", "<gold>Meister aller Klassen", "Gewinne in 5 verschiedenen Modi", "DIAMOND_BLOCK", "modes_won", "", "", 5, "coins:7500,keys:epic:1", true).title("<gold>Alleskönner"),
                new Achievement("explorer", "<aqua>Entdecker", "Spiele 8 verschiedene Modi", "SPYGLASS", "modes", "", "", 8, "coins:4000", false).title("<aqua>Entdecker"),
                new Achievement("turnier_first", "<green>Turnierluft", "Spiele 3 Turniere", "GOLDEN_HELMET", "turnier_games", "", "", 3, "coins:2000", false),
                new Achievement("turnier_podium", "<yellow>Aufs Podest", "Lande 3-mal unter den Top 3 eines Turniers", "GOLD_INGOT", "turnier_podiums", "", "", 3, "coins:4000,keys:normal:2", false),
                new Achievement("turnier_win", "<gold>Turniersieger", "Gewinne ein Turnier", "GOLD_BLOCK", "turnier_wins", "", "", 1, "coins:5000,keys:epic:1", true).title("<gold>Champion"),
                new Achievement("turnier_win_5", "<light_purple>Seriensieger", "Gewinne 5 Turniere", "NETHER_STAR", "turnier_wins", "", "", 5, "coins:25000,keys:legendary:1", true).title("<gradient:#f7971e:#ffd200>Seriensieger</gradient>"),
                new Achievement("tips_3", "<light_purple>Orakel", "Tippe 3-mal den richtigen Turniersieger", "ENDER_EYE", "tips", "", "", 3, "coins:1500", false).title("<light_purple>Orakel"),
                new Achievement("recruit_1", "<green>Mitgebracht", "Wirb einen Freund", "POPPY", "referrals", "", "", 1, "coins:1000", false),
                new Achievement("recruit_5", "<gold>Botschafter", "Wirb 5 Freunde", "BELL", "referrals", "", "", 5, "coins:10000,keys:legendary:1", true).title("<green>Botschafter"));
    }

    /** Titel für schon vorhandene Erfolge */
    public static final Map<String, String> ACHIEVEMENT_TITLES = Map.of("wins_500", "<light_purple>Legende", "kills_1000", "<dark_red>Unaufhaltsam",
            "playtime_100", "<gold>Veteran", "mw_master", "<#C471ED>Meister", "parkour_10", "<aqua>Kletteraffe");

    /** Schnell spielen (/schnell, Navigator) */
    public static class QuickPlay {
        public boolean enabled = true;
        /** Server-Namen(spräfixe), aus denen gewählt wird */
        public List<String> servers = new ArrayList<>(List.of("MissileWars", "Cookies", "HideAndSeek", "Zombies", "BlockParty", "MarioParty", "Monopoly"));
    }

    public static String quickNavEntry(int slot) {
        return slot + ";FIREWORK_ROCKET;quick:;<dark_gray>»</dark_gray> <gradient:#43e97b:#38f9d7><b>ꜱᴄʜɴᴇʟʟ ꜱᴘɪᴇʟᴇɴ</b></gradient>;"
                + "<dark_gray>»</dark_gray> <gray>Bringt dich dorthin, wo gerade am meisten los ist\n\n<dark_gray>»</dark_gray> <yellow>Klicke zum Losspielen";
    }

    /** Freunde werben (/werben) */
    public static class Referral {
        public boolean enabled = true;
        /** Nur wer weniger Stunden gespielt hat, kann noch einen Werber angeben */
        public int newPlayerHours = 3;
        /** Spielzeit in Stunden, ab der beide ihre Belohnung bekommen */
        public int hours = 5;
        public int maxPerPlayer = 25;
        public String rewardNew = "coins:1500,keys:normal:1";
        public String rewardReferrer = "coins:2500,keys:normal:2";
    }

    public static class Achievement {
        /** Titel, den man nach dem Freischalten im Chat tragen kann (leer = keiner) */
        public String title;

        public Achievement title(String t) {
            title = t;
            return this;
        }

        public String id, name, description, icon, type, game, stat, rewards;
        public long goal;
        /** seltene Erfolge werden im Chat angesagt */
        public boolean rare;

        public Achievement() {
        }

        public Achievement(String id, String name, String description, String icon, String type, String game, String stat, long goal, String rewards, boolean rare) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.icon = icon;
            this.type = type;
            this.game = game;
            this.stat = stat;
            this.goal = goal;
            this.rewards = rewards;
            this.rare = rare;
        }
    }

    /** Tages-Quests: jeden Tag eine Auswahl aus dem Pool, für alle Spieler gleich */
    public static class Daily {
        public boolean enabled = true;
        public int perDay = 3;
        /** Bonus, wenn alle Quests des Tages abgeholt sind */
        public String bonus = "keys:normal:1,xp:150";
        public long seasonPoints = 150;
        /** game "lobby": playtime (Minuten) | parkour | minigames | pvp | votes – sonst wie bei den Wochen-Challenges */
        public List<Challenge> pool = new ArrayList<>(List.of(
                new Challenge("d_playtime", "<green>30 Minuten online", "CLOCK", "lobby", "playtime", 30, 100),
                new Challenge("d_parkour", "<yellow>1 Parkour-Lauf", "LIGHT_WEIGHTED_PRESSURE_PLATE", "lobby", "parkour", 1, 120),
                new Challenge("d_minigames", "<aqua>3 Lobby-Minispiele spielen", "SNOWBALL", "lobby", "minigames", 3, 150),
                new Challenge("d_pvp", "<red>3 PvP-Kills in der Lobby", "IRON_SWORD", "lobby", "pvp", 3, 120),
                new Challenge("d_vote", "<green>Einmal voten", "PAPER", "lobby", "votes", 1, 150),
                new Challenge("d_duel_play", "<gold>2 Duelle spielen", "DIAMOND_SWORD", "duels", "games", 2, 120),
                new Challenge("d_duel_win", "<gold>1 Duell gewinnen", "GOLDEN_SWORD", "duels", "wins", 1, 150),
                new Challenge("d_games", "<aqua>5 Runden in beliebigen Modi", "COMPASS", "any", "games", 5, 200),
                new Challenge("d_wins", "<light_purple>2 Siege in beliebigen Modi", "NETHER_STAR", "any", "wins", 2, 200),
                new Challenge("d_mw", "<red>1 Runde MissileWars", "TNT", "missilewars", "games", 1, 150)));
    }

    public static class Events {
        public boolean enabled = true;
        /** "Wann Uhrzeit Event": Wann = DAILY | MO,DI,MI,DO,FR,SA,SO | MM-dd · Uhrzeit = HH:mm oder *:mm (stündlich)
         *  Event = presents | boss | tournament[:kit] | minigame[:spleef|tntrun|sumo|snowball] */
        public List<String> schedule = new ArrayList<>(List.of(
                "12-24 *:00 presents", "12-25 *:00 presents",
                "12-23 20:00 boss", "12-24 16:30 boss", "12-24 20:30 boss", "12-25 19:30 boss", "12-26 19:30 boss",
                "SA 20:00 tournament", "DAILY 18:30 minigame"));
        /** so viele Minuten vorher ankündigen (nicht bei stündlichen Events) */
        public int leadMinutes = 10;
        /** Webhook-URL eines Discord-Kanals (leer = aus) */
        public String discordWebhook = "";
        public int minigameCoinFactor = 2;
        public int minigameBonusMinutes = 15;
        public PresentRainCfg presentRain = new PresentRainCfg();
        public SnowBossCfg snowBoss = new SnowBossCfg();
        public NewYearCfg newYear = new NewYearCfg();
    }

    public static class PresentRainCfg {
        public int seconds = 90;
        public int maxPerPlayer = 25;
        /** Belohnung → Gewicht */
        public Map<String, Integer> rewards = defaultRain();
    }

    private static Map<String, Integer> defaultRain() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("coins:25", 40);
        m.put("coins:75", 20);
        m.put("cookies:5000", 20);
        m.put("xp:25", 15);
        m.put("lose:1", 4);
        m.put("keys:normal:1", 2);
        m.put("keys:epic:1", 1);
        return m;
    }

    public static class SnowBossCfg {
        public double size = 4;
        /** Leben in Treffern: Grundwert + je Spieler online */
        public int baseHits = 120;
        public int hitsPerPlayer = 60;
        public int maxSeconds = 300;
        /** Mindest-Treffer für die Belohnung */
        public int minHits = 10;
        public String reward = "coins:400,xp:150,keys:normal:1";
        public String topReward = "coins:600,keys:epic:1";
    }

    public static class NewYearCfg {
        public boolean enabled = true;
        public int countdownMinutes = 10;
        public int fireworkSeconds = 120;
        /** am 1. Januar einmal pro Spieler */
        public String reward = "coins:2027,keys:epic:1,booster:coins:1";
    }

    public static class Web {
        public boolean enabled = false;
        public int port = 8085;
        /** 127.0.0.1 = nur über einen Reverse-Proxy (nginx) erreichbar */
        public String bind = "0.0.0.0";
        public String title = "CrafterTeam";
        public int cacheSeconds = 30;
    }

    /** Ranked-Saison: ein Kalendermonat, danach Belohnungen und teilweiser Elo-Reset */
    public static class RankedSeasonCfg {
        public boolean enabled = true;
        /** so viel Prozent des Abstands zur Start-Elo bleibt erhalten (0 = kompletter Reset) */
        public int keepPercent = 50;
        public String first = "coins:10000,keys:legendary:1,booster:coins:1";
        public String second = "coins:6000,keys:epic:2";
        public String third = "coins:4000,keys:epic:1";
        public String top10 = "coins:1500,keys:normal:2";
    }

    public static class Challenge {
        public String id, name, icon, game, stat;
        /** stat: wins | kills | deaths | games (Spiele) · playtime (Minuten) | parkour (Läufe) (lobby) */
        public long goal, reward;

        public Challenge() {
        }

        public Challenge(String id, String name, String icon, String game, String stat, long goal, long reward) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.game = game;
            this.stat = stat;
            this.goal = goal;
            this.reward = reward;
        }
    }

    public static class RankShop {
        public boolean enabled = true;
        /** Kauf nur, wenn LuckPerms auf diesem Server läuft (Standard-Befehle sind LuckPerms-Befehle) */
        public boolean requireLuckPerms = true;
        public boolean broadcast = true;
        public String commandPermanent = "lp user {player} parent add {group}";
        /** Rang-Info: was jeder Spieler auch ohne Rang hat */
        public List<String> freeFeatures = new ArrayList<>(List.of(
                "Ranked-Duelle, 2v2, Party-Duelle & Turniere", "Lobby-Minispiele: Spleef, TNT-Run, Sumo, Schneeballschlacht",
                "2 eigene Duell-Kits in der Kit-Schmiede", "Emotes: Winken, GG, Lachen, Jubeln …",
                "Discord verknüpfen – einmalig 500 Coins", "Parkour, Cookie Clicker, Kisten, Saison-Pass"));
        public String commandTemporary = "lp user {player} parent addtemp {group} {days}d accumulate";
        public List<RankOffer> ranks = new ArrayList<>(List.of(
                new RankOffer("vip", "<green><b>VIP</b>", 500_000, 30, "EMERALD",
                        "VIP-Badge in Chat & Tab", "Sichtbarkeit „Nur VIPs“", "1,5× Coins & doppelte Tagesbelohnung in MissileWars", "100 Freunde",
                        "VIP-Rolle auf Discord (nach /link)"),
                new RankOffer("premium", "<gold><b>Premium</b>", 1_500_000, 30, "GOLD_INGOT",
                        "Alles von VIP", "Premium-Tagesbelohnung in der Lobby", "Fliegen in der Lobby", "Farbiger Chat", "Party bis 16 Spieler", "200 Freunde",
                        "Premium-Emotes (Tanzen, Flexen, Regenbogen …)", "3 eigene Duell-Kits"),
                new RankOffer("premiumplus", "<gold><b>Premium+</b>", 5_000_000, 30, "GOLD_BLOCK",
                        "Alles von Premium", "Alle Cosmetics", "Silent-Lobby", "MissileWars-Runden starten", "/joinme",
                        "Premium-Saison-Pass gratis", "Clan-Farbe frei wählbar (Hex)", "4 eigene Duell-Kits"),
                new RankOffer("elite", "<light_purple><b>Elite</b>", 25_000_000, 0, "AMETHYST_CLUSTER",
                        "Alles von Premium+ – für immer", "Elite-Badge", "Clan gründen kostenlos", "Kein Chat-Cooldown",
                        "Emotes ohne Abklingzeit", "5 eigene Duell-Kits"),
                new RankOffer("legende", "<gradient:#f9d423:#ff4e50><b>Legende</b></gradient>", 100_000_000, 0, "NETHER_STAR",
                        "Alles von Elite – für immer", "Legenden-Badge mit Farbverlauf", "JoinMe ohne Abklingzeit", "6 eigene Duell-Kits",
                        "Ewiger Ruhm im ganzen Netzwerk")));
        /**
         * /lobbysystem setupranks führt diese Befehle als Konsole aus (LuckPerms-Gruppen, Vererbung, Features).
         * Bei geteilter LuckPerms-Datenbank gilt das sofort im ganzen Netzwerk.
         */
        public List<String> setupCommands = allSetupCommands(
                "lp creategroup vip", "lp group vip setweight 10", "lp group vip setdisplayname VIP",
                "lp group vip meta setprefix 10 \"&a&lVIP &8• &a\"",
                "lp group vip permission set lobbysystem.rank.vip true", "lp group vip permission set lobbysystem.vip true",
                "lp group vip permission set lobbysystem.friends.premium true", "lp group vip permission set missilewars.vip true",
                "lp group vip permission set bungeesystem.friends.premium true",
                "lp creategroup premium", "lp group premium setweight 20", "lp group premium parent add vip",
                "lp group premium meta setprefix 20 \"&6&lPREMIUM &8• &6\"",
                "lp group premium permission set lobbysystem.rank.premium true", "lp group premium permission set lobbysystem.reward.premium true",
                "lp group premium permission set lobbysystem.fly true", "lp group premium permission set bungeesystem.party.premium true",
                "lp group premium permission set bungeesystem.chat.color true", "lp group premium permission set lobbysystem.chat.color true",
                "lp creategroup premiumplus", "lp group premiumplus setweight 30", "lp group premiumplus parent add premium",
                "lp group premiumplus meta setprefix 30 \"&6&lPREMIUM+ &8• &e\"",
                "lp group premiumplus permission set lobbysystem.rank.premiumplus true", "lp group premiumplus permission set lobbysystem.cosmetics.all true",
                "lp group premiumplus permission set lobbysystem.silentlobby true", "lp group premiumplus permission set missilewars.start true",
                "lp group premiumplus permission set bungeesystem.joinme true",
                "lp creategroup elite", "lp group elite setweight 40", "lp group elite parent add premiumplus",
                "lp group elite meta setprefix 40 \"&d&lELITE &8• &d\"",
                "lp group elite permission set lobbysystem.rank.elite true", "lp group elite permission set bungeesystem.clan.free true",
                "lp group elite permission set lobbysystem.chat.bypass true", "lp group elite permission set bungeesystem.chat.bypass true",
                "lp creategroup legende", "lp group legende setweight 50", "lp group legende parent add elite",
                "lp group legende meta setprefix 50 \"&#f9d423&lLEGENDE &8• &6\"",
                "lp group legende permission set lobbysystem.rank.legende true", "lp group legende permission set bungeesystem.joinme.bypass true");
    }

    /** Team-Ränge + Shop-Ränge + Kek in der richtigen Reihenfolge */
    static List<String> allSetupCommands(String... shop) {
        List<String> l = new ArrayList<>(staffSetupCommands());
        l.addAll(List.of(shop));
        l.addAll(kekSetupCommands());
        return l;
    }

    /** LuckPerms-Gruppen fürs Team: Gewichtung, Prefix, Vererbung, Lobby-Rechte */
    public static List<String> staffSetupCommands() {
        List<String> l = new ArrayList<>();
        // name, weight, parent, prefix, displayname, extra permissions
        String[][] staff = {
                {"supporter", "500", "premiumplus", "&a&lSUP &8• &a", "Supporter", "lobbysystem.chat.bypass,lobbysystem.rank.sup"},
                {"moderator", "600", "supporter", "&2&lMOD &8• &2", "Moderator", "lobbysystem.rank.mod,lobbysystem.build"},
                {"srmoderator", "650", "moderator", "&2&lSR-MOD &8• &2", "Sr. Moderator", "lobbysystem.rank.srmod,lobbysystem.coins.get"},
                {"builder", "400", "premiumplus", "&e&lBUILDER &8• &e", "Builder", "lobbysystem.rank.builder,lobbysystem.build,lobbysystem.tpcoord"},
                {"developer", "700", "supporter", "&b&lDEV &8• &b", "Developer", "lobbysystem.rank.dev,lobbysystem.build,lobbysystem.tpcoord,lobbysystem.reload"},
                {"content", "300", "premium", "&5&lCONTENT &8• &5", "Content", "lobbysystem.rank.content"},
                {"youtuber", "250", "premium", "&c&lYOUTUBER &8• &c", "YouTuber", "lobbysystem.rank.youtuber"},
                {"admin", "800", "srmoderator", "&c&lADMIN &8• &c", "Admin", "lobbysystem.rank.admin,lobbysystem.*"},
                {"leitung", "900", "admin", "&4&lLEITUNG &8• &4", "Leitung", "lobbysystem.rank.leitung,lobbysystem.*,bungeesystem.*"},
                {"owner", "1000", "leitung", "&#ff416c&lOWNER &8• &4", "Owner", "lobbysystem.rank.owner,lobbysystem.*,bungeesystem.*,missilewars.*"}};
        // Shop-Ränge zuerst anlegen, damit die Vererbung (parent premiumplus) greift
        l.add("lp creategroup vip");
        l.add("lp creategroup premium");
        l.add("lp creategroup premiumplus");
        for (String[] r : staff) {
            l.add("lp creategroup " + r[0]);
            l.add("lp group " + r[0] + " setweight " + r[1]);
            l.add("lp group " + r[0] + " setdisplayname " + r[4].replace(" ", "_"));
            l.add("lp group " + r[0] + " parent add " + r[2]);
            l.add("lp group " + r[0] + " meta setprefix " + r[1] + " \"" + r[3] + "\"");
            for (String perm : r[5].split(",")) l.add("lp group " + r[0] + " permission set " + perm + " true");
        }
        l.addAll(mallagaSetupCommands());
        return l;
    }

    /** Mallaga: direkt unter Owner (Gewicht 950), erbt Leitung */
    public static List<String> mallagaSetupCommands() {
        return List.of("lp creategroup mallaga", "lp group mallaga setweight 950", "lp group mallaga setdisplayname Mallaga",
                "lp group mallaga parent add leitung", "lp group mallaga meta setprefix 950 \"&#00c6ff&lMALLAGA &8• &b\"",
                "lp group mallaga permission set lobbysystem.rank.mallaga true");
    }

    /** Der Kek-Rang (Cookie Clicker): Gewichtung über Legende, unter dem Team */
    public static List<String> kekSetupCommands() {
        return new ArrayList<>(List.of(
                "lp creategroup kek", "lp group kek setweight 55", "lp group kek setdisplayname Kek",
                "lp group kek parent add premiumplus",
                "lp group kek meta setprefix 55 \"&#c79081&lKEK &8• &6\"",
                "lp group kek permission set lobbysystem.rank.kek true",
                "lp group kek permission set lobbysystem.fly true",
                "lp group kek permission set lobbysystem.chat.bypass true"));
    }

    public static class BungeeSystem {
        /**
         * auto = aktiv, sobald der Proxy das BungeeSystem meldet · on = immer · off = nie.
         * Aktiv: Freunde/Party/Clan, Chat-Filter, Party-Nachziehen & Online-Meldungen übernimmt der Proxy.
         */
        public String mode = "auto";
        /** Einstellung "Beim Betreten direkt auf …" (Proxy-Routing). Leer = Option ausblenden. Muss zu routing.auto-join im BungeeSystem passen. */
        public String autoJoinGroup = "worldevolution";
        public String autoJoinName = "<green>WorldEvolution";
    }

    public static class Social {
        public boolean friends = true;
        public boolean party = true;
        public boolean clans = true;
        public int friendsMax = 50;
        public int friendsMaxPremium = 150;
        public int partyMax = 8;
        public int clanMax = 30;
        public long clanCreateCost = 5000;
        public int clanTagMin = 2;
        public int clanTagMax = 5;
        public int clanNameMax = 16;
        public int inviteSeconds = 300;
        /** Party-Mitglieder automatisch mitnehmen, wenn der Leader über den Navigator den Server wechselt */
        public boolean partyFollow = true;
        public String friendChatFormat = "<dark_aqua>ꜰʀᴇᴜɴᴅᴇ</dark_aqua> <dark_gray>»</dark_gray> <white>{name}</white><dark_gray>:</dark_gray> <gray>{message}";
        public String partyChatFormat = "<light_purple>ᴘᴀʀᴛʏ</light_purple> <dark_gray>»</dark_gray> <white>{name}</white><dark_gray>:</dark_gray> <gray>{message}";
        public String clanChatFormat = "<gold>ᴄʟᴀɴ</gold> <dark_gray>[</dark_gray><yellow>{tag}</yellow><dark_gray>]</dark_gray> <white>{name}</white><dark_gray>:</dark_gray> <gray>{message}";
        /** Clan-Tag hinter dem Namen in Tab & über dem Kopf */
        /** {tag} = "#TAG" in Clan-Farbe */
        public String clanSuffix = " <dark_gray>[</dark_gray>{tag}<dark_gray>]</dark_gray>";
    }

    public static class ResourcePack {
        public boolean enabled = false;
        /** Spieler müssen das Pack annehmen, sonst werden sie gekickt */
        public boolean required = false;
        public String prompt = "<gradient:#00d2ff:#3a7bd5>Lobby-Ressourcenpaket</gradient>\n<gray>Für Icons & Sounds – bitte annehmen!";
        public String kickMessage = "<red>Bitte nimm das Ressourcenpaket an, um die Lobby zu betreten.";
        /** Eigenes Pack: externe URL. Leer = Standard-Pack automatisch von GitHub (mit selfHost.publicHost: vom Plugin selbst gehostet) */
        public String url = "";
        /** Spielserver: Pack der Lobby automatisch an Cookies, HideAndSeek, Zombies, MarioParty und Monopoly weitergeben */
        public boolean syncModes = true;
        /** SHA-1 der externen URL (leer = wird automatisch berechnet) */
        public String sha1 = "";
        public SelfHost selfHost = new SelfHost();
        /** Eigene Icons (Coin, Uhr, Clan …) im Scoreboard/Tab nutzen – nur sinnvoll mit Pack */
        public boolean icons = true;
        /** Menüs mit Hintergrundbild – mit dem mitgelieferten Pack (url leer oder externe URL mit gleicher SHA-1) */
        public boolean themedMenus = true;
    }

    public static class SelfHost {
        public int port = 8165;
        /** Öffentliche IP/Domain, über die Spieler den Server erreichen (z. B. play.crafterteam.de) */
        public String publicHost = "";
    }

    public static class JumpPads {
        public boolean enabled = true;
        /** Druckplatte, die als Jump-Pad dient */
        public String plate = "HEAVY_WEIGHTED_PRESSURE_PLATE";
        /** Optional: Block darunter (leer = egal) */
        public String blockBelow = "REDSTONE_BLOCK";
        public double forward = 2.6;
        public double upward = 1.1;
    }

    public static class Broadcast {
        public boolean enabled = true;
        public int intervalSeconds = 240;
        public List<String> messages = new ArrayList<>(List.of(
                "<gray>Füge Freunde mit <aqua>/friend add <Name></aqua> <gray>hinzu!",
                "<gray>Gründe deinen eigenen Clan mit <gold>/clan create <Name> <Tag></gold><gray>!",
                "<gray>Spiele mit Freunden zusammen: <light_purple>/party invite <Name>",
                "<gray>Hol dir jeden Tag deine Belohnung – mit <yellow>Streak-Bonus</yellow><gray>!"
        ));
    }

    public static class Leaderboards {
        public int updateSeconds = 60;
        public int size = 10;
        public String header = "<gradient:#f7971e:#ffd200><b>ᴛᴏᴘ {size}</b></gradient> <dark_gray>»</dark_gray> {title}";
        public String line = "<gray>#{place}</gray> <white>{name}</white> <dark_gray>»</dark_gray> <yellow>{value}";
        /** Farben für Platz 1–3 */
        public List<String> podium = new ArrayList<>(List.of("<gold>", "<white>", "<#cd7f32>"));
        public String empty = "<gray>Noch keine Einträge";
    }

    public static class Afk {
        public boolean enabled = true;
        /** Nach so vielen Minuten ohne Umschauen/Klicken/Chatten gilt ein Spieler als AFK */
        public int minutes = 5;
        /** AFK = keine passive Keks-Produktion */
        public boolean pauseCookies = true;
        /** AFK = keine Spielzeit-XP */
        public boolean pausePlaytimeXp = true;
    }

    public static class Sit {
        /** Rechtsklick auf Treppen/Stufen zum Hinsetzen */
        public boolean enabled = true;
        /** Sitzhöhe über der Blockunterkante (Treppe/Stufe = 0.5). Wird nach dem Hinsetzen automatisch nachjustiert. */
        public double yOffset = 0.55;
    }

    public static class Levels {
        public boolean enabled = true;
        /** XP für Level n → n+1 = base + (n-1) * step */
        public int base = 100;
        public int step = 50;
        public int xpPerMinute = 2;
        public int xpDailyReward = 50;
        /** Coins pro Level-Up = Level × coinsPerLevel */
        public int coinsPerLevel = 50;
        /** Level in der XP-Leiste anzeigen */
        public boolean expBar = true;
        /** Ab diesem Level wird ein Level-Up im ganzen Chat angesagt (alle X Level) */
        public int announceEvery = 10;
    }

    public static class CookieClicker {
        public boolean enabled = true;
        /** Veraltet (2.14): XP gibt es nur noch für eigene Klicks, siehe clicksPerXp */
        public int cookiesPerXp = 100;
        /** XP NUR für selbst geklickte Kekse: 1 XP pro so vielen Klicks (passive Produktion gibt keine XP) */
        public int clicksPerXp = 10;
        /** XP für einen angeklickten goldenen Keks */
        public int goldenXp = 25;
        /** Erkennt Autoklicker/Makros (zu gleichmäßige Klicks) und sperrt 60 Sekunden */
        public boolean antiAutoclicker = true;
        /** Kritischer Klick: Chance in % und Multiplikator */
        public double critChance = 4.0;
        public int critMultiplier = 10;
        /** Goldener Keks erscheint am Riesen-Keks mit dieser Chance pro Sekunde (%) */
        public double goldenChance = 1.5;
        /** Kopf des Riesen-Kekses in der Lobby (/setcookie): Spielername oder texture:<Base64> */
        public String head = "QuadratCookie";
        /** Größe des Riesen-Kekses */
        public double headScale = 2.4;
        /** Kek-Rang: Preis in Keksen und Boost (Kekse pro Klick/Sekunde) */
        public long kekRankCookies = 25_000_000;
        public double kekBoost = 0.25;
        /** Befehl beim Freischalten (mit LuckPerms), leer = nur intern */
        public String kekRankCommand = "lp user {player} parent add kek";
        /** Kekse in Coins tauschen: so viele Kekse = 1 Coin (0 = aus) */
        public long cookiesPerCoin = 1000;
        public long maxCoinsPerDay = 500;
    }

    public static class Integrations {
        /** Coins als Vault-Economy für andere Plugins (Shops, Jobs …) – benötigt Vault */
        public boolean vault = true;
        /** Datenbank, in der WorldEvolution seine Tabellen (ct_islands …) hat – leer = dieselbe wie LobbySystem */
        public String worldEvolutionDatabase = "";
        /** Ränge aus LuckPerms (Gruppe, Prefix, Gewichtung) statt ranks.json – benötigt LuckPerms */
        public boolean luckPermsRanks = false;
        /** Stats anderer Spielmodi im Profil: game-id → Anzeigename */
        public Map<String, String> games = defaultGames();

        private static Map<String, String> defaultGames() {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("missilewars", "<red>Missile Wars");
            m.put("hideandseek", "<aqua>Hide and Seek");
            m.put("zombies", "<dark_green>Zombies");
            m.put("cookies", "<gold>Cookies");
            m.put("worldevolution", "<green>World Evolution");
            m.put("blockparty", "<light_purple>BlockParty");
            m.put("bedwars", "<red>BedWars");
            m.put("skywars", "<aqua>SkyWars");
            return m;
        }
    }

    // ---------------------------------------------------------------- Spielmodus-NPCs
    public static class GameNpcs {
        public boolean enabled = true;
        /** Köpfe drehen sich zum nächsten Spieler (Radius in Blöcken, 0 = aus) */
        public double lookRadius = 8;
        public List<GameNpc> list = new ArrayList<>(List.of(
                new GameNpc("missilewars", "<red><b>ᴍɪꜱꜱɪʟᴇ ᴡᴀʀꜱ</b>", "MHF_TNT", "lobbies:missilewars:MissileWars", "MissileWars*"),
                new GameNpc("zombies", "<dark_green><b>ᴢᴏᴍʙɪᴇꜱ</b>", "MHF_Zombie", ZOMBIES_TARGET, "Zombies*"),
                new GameNpc("hideandseek", "<aqua><b>ʜɪᴅᴇ ᴀɴᴅ ꜱᴇᴇᴋ</b>", "MHF_Question", "connect-best:HideAndSeek", "HideAndSeek*"),
                new GameNpc("worldevolution", "<green><b>ᴡᴏʀʟᴅ ᴇᴠᴏʟᴜᴛɪᴏɴ</b>", "MHF_Steve", WORLDEVOLUTION_TARGET, "WorldEvolution*"),
                cookiesNpc(),
                turnierNpc(),
                parkourNpc()));
    }

    public static GameNpc cookiesNpc() {
        return new GameNpc("cookies", "<gradient:#f6d365:#fda085><b>ᴄᴏᴏᴋɪᴇꜱ</b></gradient>", "MHF_Cake", COOKIES_TARGET, "Cookies*");
    }

    /** Cookies: eine Runde pro Server → bester Server (wartend & am vollsten). */
    public static final String COOKIES_TARGET = "connect-best:Cookies";

    public static String cookiesNavEntry(int slot) {
        return modeEntry(slot, "COOKIE", "mode_cookies", "Cookies", "<gradient:#f6d365:#fda085><b>ᴄᴏᴏᴋɪᴇꜱ</b></gradient>",
                "Kekse sammeln, Cube füllen – Team gegen Team");
    }

    public static GameNpc parkourNpc() {
        GameNpc n = new GameNpc("parkour", "<gradient:#a1c4fd:#c2e9fb><b>ᴡɪɴᴛᴇʀ-ᴘᴀʀᴋᴏᴜʀ</b></gradient>", "MHF_Present1", "command:parkour tp winter", "");
        n.subtitle = "<gray>Hoch hinaus über die Lobby!\n<gray>Belohnung: {i_coin} <yellow>Coins";
        return n;
    }

    public static class GameNpc {
        /** Zweite Zeile statt der Spielerzahl (für NPCs ohne Server, z. B. Parkour) */
        public String subtitle;
        public String id;
        public String name;
        /** Skin: Spielername oder texture:<Base64> */
        public String skin;
        /** Ziel wie im Navigator: connect-best:Server, lobbies:…, warp:Name, command:… */
        public String target;
        /** Server für die Live-Spielerzahl, z. B. "MissileWars*" */
        public String servers;

        public GameNpc() {
        }

        public GameNpc(String id, String name, String skin, String target, String servers) {
            this.id = id;
            this.name = name;
            this.skin = skin;
            this.target = target;
            this.servers = servers;
        }
    }

    // ---------------------------------------------------------------- PvP & Duelle & Brettspiele
    public static class Pvp {
        public boolean enabled = true;
        /** Sekunden bis PvP nach dem Ausschalten wirklich aus ist (gegen Kampf-Flucht) */
        public int leaveDelay = 3;
        public long killCoins = 5;
        public long killXp = 10;
        /** Gleicher Gegner bringt erst nach X Sekunden wieder Belohnung (Anti-Farming) */
        public int sameVictimCooldown = 120;
        public List<String> armor = new ArrayList<>(List.of("IRON_CHESTPLATE", "IRON_LEGGINGS", "IRON_BOOTS"));
    }

    public static class Duels {
        public boolean enabled = true;
        /** Arenen automatisch bauen, wenn noch keine gesetzt sind (eigene leere Welt) */
        public boolean autoGenerate = true;
        public int autoArenas = 3;
        public String world = "ls_duels";
        public int requestSeconds = 60;
        public int countdown = 3;
        public long winCoins = 25;
        public long winXp = 50;
        /** Kit: MATERIAL[:Anzahl] – Rüstung wird automatisch angezogen */
        public List<String> kit = new ArrayList<>(List.of("IRON_SWORD", "BOW", "ARROW:16", "GOLDEN_APPLE:2", "COOKED_BEEF:8",
                "IRON_HELMET", "IRON_CHESTPLATE", "IRON_LEGGINGS", "IRON_BOOTS", "SHIELD"));
        /** Wählbare Kits – Items: MATERIAL[:Anzahl][:verzauberung=Stufe,…] */
        public List<DuelKit> kits = defaultKits();
        /** Kit-Schmiede für eigene Kits (/setduel kitzone) */
        public KitEditor editor = new KitEditor();
        public Ranked ranked = new Ranked();
        public Tournament tournament = new Tournament();
    }

    /** Ranked 1v1 (Elo) & 2v2-Warteschlange */
    public static class Ranked {
        public boolean enabled = true;
        public int startElo = 1000;
        public RankedSeasonCfg season = new RankedSeasonCfg();
        /** Elo-Änderung pro Spiel (höher = schneller auf/ab) */
        public int kFactor = 32;
        /** anfänglicher Elo-Abstand beim Matchmaking, wächst alle 10 s um 50 */
        public int startRange = 100;
        public String kit = "klassik";
        public String twosKit = "klassik";
    }

    /** Duell-Turnier (K.-o.) – /duel turnier start [Kit] */
    public static class Tournament {
        public int signupSeconds = 60;
        public int minPlayers = 4;
        public long prizeCoins = 500;
        public String kit = "klassik";
    }

    public static class DuelKit {
        public String id, name, icon;
        public List<String> items = new ArrayList<>();

        public DuelKit() {
        }

        public DuelKit(String id, String name, String icon, String... items) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.items = new ArrayList<>(List.of(items));
        }
    }

    public static List<DuelKit> defaultKits() {
        return new ArrayList<>(List.of(
                new DuelKit("klassik", "<white>Klassisch", "IRON_SWORD", "IRON_SWORD", "BOW", "ARROW:16", "GOLDEN_APPLE:2", "COOKED_BEEF:8",
                        "IRON_HELMET", "IRON_CHESTPLATE", "IRON_LEGGINGS", "IRON_BOOTS", "SHIELD"),
                new DuelKit("diamant", "<aqua>Diamant", "DIAMOND_SWORD", "DIAMOND_SWORD:1:sharpness=1", "BOW:1:power=1", "ARROW:24", "GOLDEN_APPLE:3",
                        "COOKED_BEEF:16", "DIAMOND_HELMET", "DIAMOND_CHESTPLATE", "DIAMOND_LEGGINGS", "DIAMOND_BOOTS", "SHIELD"),
                new DuelKit("bogen", "<green>Bogenschütze", "BOW", "STONE_SWORD", "BOW:1:power=2,punch=1", "ARROW:64", "GOLDEN_APPLE:2",
                        "COOKED_BEEF:8", "CHAINMAIL_HELMET", "LEATHER_CHESTPLATE:1:projectile_protection=2", "CHAINMAIL_LEGGINGS", "LEATHER_BOOTS"),
                new DuelKit("uhc", "<gold>UHC", "GOLDEN_APPLE", "DIAMOND_SWORD", "BOW", "ARROW:32", "FISHING_ROD", "GOLDEN_APPLE:6", "COOKED_BEEF:16",
                        "IRON_HELMET:1:protection=1", "DIAMOND_CHESTPLATE", "IRON_LEGGINGS:1:protection=1", "DIAMOND_BOOTS"),
                new DuelKit("axt", "<red>Axt & Schild", "IRON_AXE", "IRON_AXE:1:sharpness=1", "SHIELD", "GOLDEN_APPLE:2", "COOKED_BEEF:8",
                        "IRON_HELMET", "IRON_CHESTPLATE", "IRON_LEGGINGS", "IRON_BOOTS")));
    }

    public static class KitEditor {
        public boolean enabled = true;
        /** Bewegungsradius um die Kit-Schmiede */
        public int radius = 8;
        /** XP-Level zum Verzaubern (wird immer wieder aufgefüllt) */
        public int xpLevels = 30;
        /** Anzahl eigener Kits: Permission → Plätze (leer = alle Spieler, höchster Wert zählt) */
        public Map<String, Integer> slots = defaultKitSlots();
        /** MATERIAL[#TRANK][:Max-Anzahl im Kit] */
        public List<String> allowedItems = defaultAllowedItems();
        /** Erlaubte Verzauberungen → Maximalstufe */
        public Map<String, Integer> maxEnchant = defaultMaxEnchant();
    }

    /** Lobby-Minispiele (Spleef, TNT-Run, Sumo, Schneeballschlacht) – Arenen werden in der Duell-Welt gebaut */
    public static class Minigames {
        public boolean enabled = true;
        public int minPlayers = 2;
        public int maxPlayers = 12;
        public int countdown = 20;
        public int timeLimitSeconds = 300;
        public int snowballLives = 3;
        /** Allen in der Lobby Bescheid geben, wenn ein Minispiel startet (klickbar) */
        public boolean announce = true;
        public long winCoins = 30;
        public long winXp = 40;
    }

    /** Discord-Verknüpfung (/link im BungeeSystem) – Belohnung & Profil-Anzeige */
    public static class DiscordCfg {
        public boolean enabled = true;
        public long rewardCoins = 500;
        public String invite = "discord.gg/crafterteam";
    }

    public static class TutorialCfg {
        public boolean enabled = true;
        public boolean autoStartFirstJoin = true;
        public int secondsPerStep = 7;
        public int rewardCoins = 250;
    }

    /** Automatische Plugin-Updates von GitHub (plugins/update → beim nächsten Start installiert) */
    public static class Updater {
        public boolean enabled = true;
        public int checkMinutes = 30;
        /** Server startet von selbst neu, sobald ein Update wartet und niemand online ist (start.sh mit Schleife nötig) */
        public boolean restartWhenEmpty = true;
        /** JARs nach dem Update auf den neuen Versionsnamen umbenennen (LobbySystem-2.26.0.jar) */
        public boolean renameJars = true;
        /** nur für private Repos nötig */
        public String githubToken = "";
        public List<UpdateSource> plugins = new ArrayList<>(List.of(
                new UpdateSource("LobbySystem", "conlog06/lobbysystem-claude", "LobbySystem-"),
                new UpdateSource("BungeeSystemAddon", "conlog06/bungeesystem-crafterteam", "BungeeSystemAddon-"),
                new UpdateSource("WorldEvolution", "conlog06/worldevolution", "WorldEvolution-"),
                new UpdateSource("Cookies", "conlog06/cookies-ct", "Cookies-"),
                new UpdateSource("MissileWars", "conlog06/missile-wars", "MissileWars-"),
                new UpdateSource("Zombies", "conlog06/zombies-ct", "Zombies-"),
                turnierUpdate()));
    }

    public static class UpdateSource {
        public String plugin, repo, assetPrefix;

        public UpdateSource() {
        }

        UpdateSource(String plugin, String repo, String assetPrefix) {
            this.plugin = plugin;
            this.repo = repo;
            this.assetPrefix = assetPrefix;
        }
    }

    public static class Emotes {
        public boolean enabled = true;
        public int cooldownSeconds = 5;
        /** Permission für Premium-Emotes (Tanzen, Flexen, Regenbogen, Donner, Verliebt, König) */
        public String premiumPermission = "lobbysystem.emote.premium";
        /** Rechtsklick auf einen Spieler öffnet sein Profil */
        public boolean profileOnRightClick = true;
    }

    private static Map<String, Integer> defaultKitSlots() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("", 2);
        m.put("lobbysystem.rank.premium", 3);
        m.put("lobbysystem.rank.premiumplus", 4);
        m.put("lobbysystem.rank.elite", 5);
        m.put("lobbysystem.rank.legende", 6);
        m.put("lobbysystem.rank.youtuber", 5);
        m.put("lobbysystem.rank.sup", 6);
        m.put("lobbysystem.duel.kits.max", 9);
        return m;
    }

    public static List<String> defaultAllowedItems() {
        return new ArrayList<>(List.of(
                // Waffen
                "WOODEN_SWORD", "STONE_SWORD", "IRON_SWORD", "GOLDEN_SWORD", "DIAMOND_SWORD", "NETHERITE_SWORD",
                "STONE_AXE", "IRON_AXE", "GOLDEN_AXE", "DIAMOND_AXE", "NETHERITE_AXE", "TRIDENT", "MACE",
                "COPPER_SWORD", "COPPER_AXE", "WOODEN_SPEAR", "STONE_SPEAR", "COPPER_SPEAR", "IRON_SPEAR", "GOLDEN_SPEAR", "DIAMOND_SPEAR", "NETHERITE_SPEAR",
                // Rüstung
                "LEATHER_HELMET", "LEATHER_CHESTPLATE", "LEATHER_LEGGINGS", "LEATHER_BOOTS",
                "CHAINMAIL_HELMET", "CHAINMAIL_CHESTPLATE", "CHAINMAIL_LEGGINGS", "CHAINMAIL_BOOTS",
                "GOLDEN_HELMET", "GOLDEN_CHESTPLATE", "GOLDEN_LEGGINGS", "GOLDEN_BOOTS",
                "IRON_HELMET", "IRON_CHESTPLATE", "IRON_LEGGINGS", "IRON_BOOTS",
                "DIAMOND_HELMET", "DIAMOND_CHESTPLATE", "DIAMOND_LEGGINGS", "DIAMOND_BOOTS",
                "NETHERITE_HELMET", "NETHERITE_CHESTPLATE", "NETHERITE_LEGGINGS", "NETHERITE_BOOTS",
                "COPPER_HELMET", "COPPER_CHESTPLATE", "COPPER_LEGGINGS", "COPPER_BOOTS",
                "TURTLE_HELMET", "SHIELD",
                // Fernkampf
                "BOW", "CROSSBOW", "ARROW:64", "SPECTRAL_ARROW:32", "SNOWBALL:16", "EGG:16", "FISHING_ROD", "WIND_CHARGE:8",
                "TIPPED_ARROW#POISON:16", "TIPPED_ARROW#SLOWNESS:16", "TIPPED_ARROW#WEAKNESS:16", "TIPPED_ARROW#HARMING:8",
                // Essen & Heilung
                "GOLDEN_APPLE:6", "COOKED_BEEF:64", "COOKED_PORKCHOP:64", "GOLDEN_CARROT:64", "BREAD:64", "BAKED_POTATO:64",
                "COOKIE:64", "PUMPKIN_PIE:32", "MUSHROOM_STEW:4", "ENCHANTED_GOLDEN_APPLE:1", "CHORUS_FRUIT:16",
                "HONEY_BOTTLE:4", "COOKED_MUTTON:64", "COOKED_SALMON:64", "SWEET_BERRIES:64", "MILK_BUCKET:1",
                // Tränke
                "SPLASH_POTION#HEALING:4", "SPLASH_POTION#STRONG_HEALING:2", "SPLASH_POTION#REGENERATION:2",
                "SPLASH_POTION#POISON:2", "SPLASH_POTION#SLOWNESS:2", "SPLASH_POTION#WEAKNESS:2",
                "SPLASH_POTION#HARMING:2", "SPLASH_POTION#SWIFTNESS:2", "SPLASH_POTION#STRENGTH:1",
                "LINGERING_POTION#HEALING:2", "LINGERING_POTION#POISON:1", "LINGERING_POTION#SLOWNESS:1",
                "POTION#STRENGTH:1", "POTION#SWIFTNESS:2", "POTION#FIRE_RESISTANCE:1", "POTION#LEAPING:1", "POTION#REGENERATION:2",
                "POTION#TURTLE_MASTER:1", "POTION#SLOW_FALLING:1", "POTION#INVISIBILITY:1", "POTION#STRONG_STRENGTH:1",
                // Sonstiges
                "ENDER_PEARL:4", "TOTEM_OF_UNDYING:1"));
    }

    private static Map<String, Integer> defaultMaxEnchant() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("sharpness", 3);
        m.put("smite", 3);
        m.put("knockback", 1);
        m.put("fire_aspect", 1);
        m.put("sweeping_edge", 2);
        m.put("protection", 3);
        m.put("projectile_protection", 3);
        m.put("fire_protection", 3);
        m.put("blast_protection", 3);
        m.put("feather_falling", 3);
        m.put("thorns", 1);
        m.put("unbreaking", 3);
        m.put("power", 3);
        m.put("punch", 1);
        m.put("flame", 1);
        m.put("infinity", 1);
        m.put("quick_charge", 2);
        m.put("piercing", 2);
        m.put("multishot", 1);
        m.put("impaling", 2);
        m.put("loyalty", 2);
        m.put("density", 3);
        m.put("breach", 2);
        m.put("wind_burst", 1);
        m.put("channeling", 1);
        m.put("swift_sneak", 2);
        m.put("lunge", 2);
        return m;
    }

    public static class BoardGames {
        public boolean enabled = true;
        public long winCoins = 10;
        public long winXp = 20;
        public int requestSeconds = 60;
    }

    // ---------------------------------------------------------------- Saison-Pass
    public static class Season {
        public boolean enabled = true;
        /** Neue Saison = neue id → Fortschritt startet bei 0 */
        public String id = "s1";
        public String name = "<gradient:#f7971e:#ffd200><b>ꜱᴀɪꜱᴏɴ 1</b></gradient>";
        /** Ende (yyyy-MM-dd) */
        public String end = "2027-03-01";
        public int tiers = 30;
        public long pointsPerTier = 1000;
        /** Saison-Punkte: jede Lobby-XP zählt × Faktor, Wochen-Challenge & Vote extra */
        public double pointsPerXp = 1.0;
        public long pointsPerChallenge = 500;
        public long pointsPerVote = 250;
        /** Premium-Spur: kaufen für Coins (0 = nicht kaufbar) oder Permission season_premium */
        public long premiumCost = 25000;
        /** Belohnungen: Stufe → "coins:500,keys:normal:1,xp:100,booster:coins:1,cookies:10000,cosmetic:balloon.slime,lose:2" */
        public Map<String, String> free = defaultSeasonFree();
        public Map<String, String> premium = defaultSeasonPremium();
    }

    private static Map<String, String> defaultSeasonFree() {
        Map<String, String> m = new LinkedHashMap<>();
        for (int t = 1; t <= 30; t++) {
            String r;
            if (t == 30) r = "coins:5000,keys:legendary:1";
            else if (t % 10 == 0) r = "keys:epic:1,booster:coins:1";
            else if (t % 5 == 0) r = "keys:normal:2,xp:250";
            else if (t % 2 == 0) r = "keys:normal:1";
            else r = "coins:" + (200 + t * 20);
            m.put(Integer.toString(t), r);
        }
        return m;
    }

    private static Map<String, String> defaultSeasonPremium() {
        Map<String, String> m = new LinkedHashMap<>();
        for (int t = 1; t <= 30; t++) {
            String r;
            if (t == 30) r = "keys:legendary:3,coins:20000,booster:xp:2";
            else if (t == 15) r = "booster:coins:2,keys:epic:2";
            else if (t % 5 == 0) r = "keys:epic:1,cookies:" + (t * 50000);
            else if (t % 3 == 0) r = "keys:normal:2,lose:2";
            else r = "coins:" + (500 + t * 40);
            m.put(Integer.toString(t), r);
        }
        return m;
    }

    // ---------------------------------------------------------------- Kisten
    public static class Crates {
        public boolean enabled = true;
        /** Seltenheit nach Cosmetic-Preis: ab rare/epic/legendary Coins */
        public long rareFrom = 500;
        public long epicFrom = 1000;
        public long legendaryFrom = 2000;
        /** Doppelte Cosmetics → Coins je Seltenheit */
        public long refundCommon = 100;
        public long refundRare = 250;
        public long refundEpic = 750;
        public long refundLegendary = 2500;
        /** Chance (%), dass statt eines Cosmetics eine Spielmodus-Belohnung kommt */
        public int gameRewardChance = 35;
        /**
         * Spielmodus-Belohnungen: Befehl wird auf dem Spielserver ausgeführt, sobald der Spieler ihn betritt
         * ({player} = Name, {uuid}). game = Spiel-ID (Servername ohne Nummer, z. B. worldevolution, missilewars).
         */
        public List<GameReward> gameRewards = defaultGameRewards();
        public List<CrateType> types = new ArrayList<>(List.of(
                new CrateType("normal", "<green><b>ɴᴏʀᴍᴀʟᴇ ᴋɪꜱᴛᴇ</b>", "CHEST", 1000, 70, 22, 7, 1),
                new CrateType("epic", "<dark_purple><b>ᴇᴘɪꜱᴄʜᴇ ᴋɪꜱᴛᴇ</b>", "ENDER_CHEST", 5000, 30, 45, 20, 5),
                new CrateType("legendary", "<gold><b>ʟᴇɢᴇɴᴅäʀᴇ ᴋɪꜱᴛᴇ</b>", "SHULKER_BOX", 15000, 0, 30, 50, 20)));
    }

    public static class GameReward {
        public String id, game, name, icon, rarity, command;

        public GameReward() {
        }

        public GameReward(String id, String game, String name, String icon, String rarity, String command) {
            this.id = id;
            this.game = game;
            this.name = name;
            this.icon = icon;
            this.rarity = rarity;
            this.command = command;
        }
    }

    public static List<GameReward> defaultGameRewards() {
        return new ArrayList<>(List.of(
                new GameReward("we_money_s", "worldevolution", "<green>WorldEvolution: <white>5.000 Geld", "GOLD_NUGGET", "common", "eco give {player} 5000"),
                new GameReward("we_money_l", "worldevolution", "<green>WorldEvolution: <white>25.000 Geld", "GOLD_INGOT", "rare", "eco give {player} 25000"),
                new GameReward("we_crystals", "worldevolution", "<green>WorldEvolution: <light_purple>25 Kristalle", "AMETHYST_SHARD", "rare", "crystals give {player} 25"),
                new GameReward("we_key_epic", "worldevolution", "<green>WorldEvolution: <dark_purple>Epic-Key", "TRIPWIRE_HOOK", "epic", "crate give {player} epic 1"),
                new GameReward("we_key_mythic", "worldevolution", "<green>WorldEvolution: <gold>Mythic-Key", "TRIPWIRE_HOOK", "legendary", "crate give {player} mythic 1"),
                new GameReward("we_money_xl", "worldevolution", "<green>WorldEvolution: <gold>100.000 Geld", "GOLD_BLOCK", "legendary", "eco give {player} 100000"),
                new GameReward("mw_coins_s", "missilewars", "<red>MissileWars: <yellow>250 Coins", "TNT", "common", "mw givecoins {player} 250"),
                new GameReward("mw_coins_m", "missilewars", "<red>MissileWars: <yellow>1.000 Coins", "TNT", "rare", "mw givecoins {player} 1000"),
                new GameReward("mw_coins_l", "missilewars", "<red>MissileWars: <yellow>5.000 Coins", "TNT_MINECART", "epic", "mw givecoins {player} 5000")));
    }

    public static class CrateType {
        public String id;
        public String name;
        public String material;
        /** Schlüssel-Preis in Coins (0 = nicht kaufbar) */
        public long keyPrice;
        public int common, rare, epic, legendary;

        public CrateType() {
        }

        public CrateType(String id, String name, String material, long keyPrice, int common, int rare, int epic, int legendary) {
            this.id = id;
            this.name = name;
            this.material = material;
            this.keyPrice = keyPrice;
            this.common = common;
            this.rare = rare;
            this.epic = epic;
            this.legendary = legendary;
        }
    }

    // ---------------------------------------------------------------- Booster, Events, Votes
    public static class Boosters {
        public boolean enabled = true;
        /** Booster-Token (aus Saison/Kisten): Multiplikator & Dauer */
        public double tokenMultiplier = 2.0;
        public int tokenMinutes = 30;
        /** Coin-Gründe, die geboostet werden */
        public List<String> coinReasons = new ArrayList<>(List.of("daily_reward", "lottery", "weekly", "level_up", "parkour",
                "duel", "pvp", "minigame", "vote", "cookie_sell"));
        /** Zeitgesteuerte Events (Wochentage MONDAY…SUNDAY, Uhrzeit HH:mm) */
        public List<TimedEvent> events = new ArrayList<>(List.of(
                new TimedEvent("<gold>Doppel-Coins-Wochenende", "coins", 2.0, List.of("SATURDAY", "SUNDAY"), "00:00", "23:59"),
                new TimedEvent("<aqua>XP-Freitag", "xp", 1.5, List.of("FRIDAY"), "16:00", "23:59")));
    }

    public static class TimedEvent {
        public String name;
        /** coins oder xp */
        public String type;
        public double multiplier;
        public List<String> days;
        public String from;
        public String to;

        public TimedEvent() {
        }

        public TimedEvent(String name, String type, double multiplier, List<String> days, String from, String to) {
            this.name = name;
            this.type = type;
            this.multiplier = multiplier;
            this.days = new ArrayList<>(days);
            this.from = from;
            this.to = to;
        }
    }

    public static class Votes {
        /** Benötigt NuVotifier auf diesem Server (oder dem Proxy mit Weiterleitung) */
        public boolean enabled = true;
        public List<String> links = new ArrayList<>(List.of("https://minecraft-server.eu/vote/index/DEIN-SERVER",
                "https://www.minecraft-serverlist.net/vote/DEIN-SERVER"));
        public String rewards = "coins:500,xp:100,keys:normal:1";
        public boolean broadcast = true;
        /** Vote-Serie: alle X Tage am Stück gibt es zusätzlich streakBonus (0 = aus) */
        public int streakDays = 7;
        public String streakBonus = "coins:2500,keys:epic:1";
    }

    /** Adventskalender: 1.–24. Dezember jeden Tag ein Türchen */
    public static class Advent {
        public boolean enabled = true;
        public Map<String, String> rewards = defaultAdvent();
    }

    private static Map<String, String> defaultAdvent() {
        Map<String, String> m = new LinkedHashMap<>();
        for (int d = 1; d <= 24; d++) {
            String r;
            if (d == 24) r = "coins:5000,keys:legendary:1,booster:coins:1,cookies:1000000";
            else if (d == 6) r = "coins:1000,keys:epic:1,cookies:100000";        // Nikolaus
            else if (d % 7 == 0) r = "keys:epic:1,xp:300";
            else if (d % 3 == 0) r = "keys:normal:1,cookies:" + (d * 5000);
            else if (d % 2 == 0) r = "coins:" + (200 + d * 25) + ",lose:1";
            else r = "coins:" + (150 + d * 20) + ",xp:" + (50 + d * 5);
            m.put(Integer.toString(d), r);
        }
        return m;
    }

    /** Geschenkesuche */
    public static class Presents {
        public boolean enabled = true;
        /** Runde: hochzählen = alle Spieler können wieder neu suchen */
        public int round = 1;
        public boolean sparkle = true;
        public boolean broadcastAll = true;
        public String rewardEach = "coins:50,cookies:2500";
        public String rewardAll = "coins:2500,keys:epic:1,xp:500";
    }

    /** Atmosphäre passend zur Winter-Map */
    public static class Ambience {
        /** Leichter Schneefall um jeden Spieler (nur für ihn sichtbar) */
        public boolean snow = true;
        public int snowDensity = 5;
    }

    public static class Speed {
        /** Leichter Speed-Effekt in der Lobby (0 = aus) */
        public int level = 1;
    }

    public static class LotteryReward {
        public int coins;
        public int weight;

        public LotteryReward() {
        }

        public LotteryReward(int coins, int weight) {
            this.coins = coins;
            this.weight = weight;
        }
    }

    public static class DoubleJump {
        public double forward = 1.15;
        public double upward = 0.95;
        public int cooldownTicks = 20;
    }

    public static class Protection {
        public boolean noDamage = true;
        public boolean noHunger = true;
        public boolean noBlockBreak = true;
        public boolean noBlockPlace = true;
        public boolean noItemDrop = true;
        public boolean noItemPickup = true;
        public boolean noWeather = true;
        public boolean noMobSpawning = true;
        public boolean lockInventory = true;
        public boolean alwaysDay = false;
        /** Unterhalb dieser Höhe wird man zum Spawn teleportiert. */
        public int voidY = -10;
        public String gameMode = "ADVENTURE";
    }

    public static class Cosmetics {
        public String title = "<dark_gray>»</dark_gray> <yellow>ᴄᴏꜱᴍᴇᴛɪᴄꜱ</yellow> <dark_gray>|</dark_gray> {category}";
        /** id;MATERIAL;Name;Preis;Daten  (Daten: MHF-Name, texture:Base64 oder leer = Material) */
        public List<String> heads = new ArrayList<>(List.of(
                "villager;PLAYER_HEAD;<gold>Dorfbewohner;250;MHF_Villager",
                "cake;PLAYER_HEAD;<gold>Kuchen;500;MHF_Cake",
                "chest;PLAYER_HEAD;<gold>Truhe;300;MHF_Chest",
                "slime;PLAYER_HEAD;<green>Schleim;400;MHF_Slime",
                "melon;PLAYER_HEAD;<green>Melone;350;MHF_Melon",
                "pumpkin;PLAYER_HEAD;<gold>Kürbis;350;MHF_Pumpkin",
                "tnt;PLAYER_HEAD;<red>TNT;600;MHF_TNT",
                "present;PLAYER_HEAD;<red>Geschenk;750;MHF_Present1",
                "creeper;CREEPER_HEAD;<green>Creeper;800;",
                "zombie;ZOMBIE_HEAD;<dark_green>Zombie;800;",
                "skeleton;SKELETON_SKULL;<white>Skelett;800;",
                "piglin;PIGLIN_HEAD;<gold>Piglin;1200;",
                "witherskull;WITHER_SKELETON_SKULL;<dark_gray>Wither-Skelett;1500;",
                "dragon;DRAGON_HEAD;<light_purple>Enderdrache;5000;"
        ));
        /** id ist fest (enderpearl, grappling, firework, windcharge, thor, eye, pumpkinbomb) */
        public List<String> gadgets = new ArrayList<>(List.of(
                "enderpearl;ENDER_PEARL;<dark_aqua>Enderperlen-Ritt;500;5",
                "grappling;FISHING_ROD;<aqua>Enterhaken;750;2",
                "firework;FIREWORK_ROCKET;<red>Feuerwerk;300;3",
                "windcharge;WIND_CHARGE;<white>Windstoß;1000;2",
                "thor;IRON_AXE;<yellow>Thors Axt;1500;6",
                "eye;ENDER_EYE;<green>Magisches Auge;800;15",
                "pumpkinbomb;JACK_O_LANTERN;<gold>Kürbis-Bombe;600;5"
        ));
        /** id;MATERIAL;Name;Preis;Block (Material des Ballons) */
        public List<String> balloons = new ArrayList<>(List.of(
                "green;GREEN_TERRACOTTA;<dark_green>Grüner Ballon;400;GREEN_TERRACOTTA",
                "pink;PINK_TERRACOTTA;<light_purple>Rosa Ballon;400;PINK_TERRACOTTA",
                "brown;BROWN_TERRACOTTA;<gold>Brauner Ballon;400;BROWN_TERRACOTTA",
                "red;RED_TERRACOTTA;<red>Roter Ballon;400;RED_TERRACOTTA",
                "purple;PURPLE_TERRACOTTA;<dark_purple>Lila Ballon;400;PURPLE_TERRACOTTA",
                "yellow;YELLOW_TERRACOTTA;<yellow>Gelber Ballon;400;YELLOW_TERRACOTTA",
                "orange;ORANGE_TERRACOTTA;<gold>Oranger Ballon;400;ORANGE_TERRACOTTA",
                "magenta;MAGENTA_TERRACOTTA;<light_purple>Magenta Ballon;400;MAGENTA_TERRACOTTA",
                "cherry;CHERRY_LEAVES;<light_purple>Kirschblüten-Ballon;1200;CHERRY_LEAVES",
                "slime;SLIME_BLOCK;<green>Schleim-Ballon;1500;SLIME_BLOCK"
        ));
        /** id;MATERIAL;Name;Preis;ENTITY_TYPE[:baby] – Haustiere folgen dem Spieler */
        public List<String> pets = new ArrayList<>(List.of(
                "wolf;BONE;<white>Wolfswelpe;1500;WOLF:baby",
                "cat;COD;<gold>Kätzchen;1500;CAT:baby",
                "fox;SWEET_BERRIES;<gold>Fuchs;2000;FOX:baby",
                "pig;CARROT_ON_A_STICK;<light_purple>Ferkel;800;PIG:baby",
                "chicken;EGG;<yellow>Küken;600;CHICKEN:baby",
                "rabbit;RABBIT_FOOT;<white>Häschen;1000;RABBIT:baby",
                "axolotl;AXOLOTL_BUCKET;<light_purple>Axolotl;2500;AXOLOTL",
                "frog;SLIME_BALL;<green>Frosch;2000;FROG",
                "bee;HONEYCOMB;<yellow>Biene;3000;BEE:baby",
                "allay;AMETHYST_SHARD;<aqua>Allay;5000;ALLAY",
                "panda;BAMBOO;<white>Pandababy;4000;PANDA:baby",
                "sniffer;TORCHFLOWER_SEEDS;<dark_green>Sniffer-Baby;7500;SNIFFER:baby"
        ));
        /** Name über dem Haustier ({name} = Besitzer, {pet} = Cosmetic-Name) */
        public String petName = "<gray>{name}s</gray> {pet}";
        public boolean petNameVisible = true;
        /** id;MATERIAL;Name;Preis;PARTIKEL (DUST:#rrggbb für farbigen Staub) */
        public List<String> particles = new ArrayList<>(List.of(
                "snow;SNOWBALL;<white>Schneeflocken;400;SNOWFLAKE",
                "notes;MUSIC_DISC_CAT;<green>Noten;400;NOTE",
                "portal;ENDER_EYE;<dark_purple>Portal;500;PORTAL",
                "clouds;COBWEB;<white>Wolken;350;CLOUD",
                "water;WATER_BUCKET;<blue>Regen;350;DRIPPING_WATER",
                "flame;BLAZE_POWDER;<gold>Flammen;600;FLAME",
                "hearts;REDSTONE;<red>Herzen;750;HEART",
                "red;RED_DYE;<red>Roter Staub;300;DUST:#ff3b3b",
                "enchant;ENCHANTING_TABLE;<aqua>Magie;800;ENCHANT",
                "smoke;COAL;<dark_gray>Rauch;300;LARGE_SMOKE",
                "cherry;CHERRY_SAPLING;<light_purple>Kirschblüten;1000;CHERRY_LEAVES",
                "soul;SOUL_LANTERN;<aqua>Seelenfeuer;900;SOUL_FIRE_FLAME",
                "totem;TOTEM_OF_UNDYING;<yellow>Totem;2000;TOTEM_OF_UNDYING",
                "endrod;END_ROD;<white>Endstab;700;END_ROD"
        ));
    }

    // ------------------------------------------------------------------ Defaults

    private static Map<String, String> defaultPermissions() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("prefix", "lobbysystem");
        m.put("suffix_build", "build");
        m.put("suffix_build_others", "build.others");
        m.put("suffix_coins", "coins");
        m.put("suffix_coins_get_others", "coins.get");
        m.put("suffix_setreward", "setreward");
        m.put("suffix_setsettings", "setsettings");
        m.put("suffix_setspawn", "setspawn");
        m.put("suffix_setwarp", "setwarp");
        m.put("suffix_warp", "warp");
        m.put("suffix_tpcoord", "tpcoord");
        m.put("suffix_reload", "reload");
        m.put("suffix_premium_reward", "reward.premium");
        m.put("suffix_visibility_vip", "vip");
        m.put("suffix_silentlobby", "silentlobby");
        m.put("suffix_doublejump", "");
        m.put("suffix_cosmetics_all", "cosmetics.all");
        m.put("suffix_cosmetic", "cosmetics.");
        m.put("suffix_bypass", "bypass");
        m.put("suffix_friends_premium", "friends.premium");
        m.put("suffix_clan_create", "");
        m.put("suffix_party", "");
        m.put("suffix_jumppad", "");
        m.put("suffix_broadcast_bypass", "broadcast.bypass");
        m.put("suffix_setleaderboard", "setleaderboard");
        m.put("suffix_pay", "");
        m.put("suffix_fly", "fly");
        m.put("suffix_chat_bypass", "chat.bypass");
        m.put("suffix_sit", "");
        m.put("suffix_cookie", "");
        m.put("suffix_setcookie", "setcookie");
        m.put("suffix_setgamenpc", "setgamenpc");
        m.put("suffix_mapsetup", "mapsetup");
        m.put("suffix_update", "update");
        m.put("suffix_friend_jump_bypass", "friend.jump.bypass");
        m.put("suffix_clan_hexcolor", "clan.hexcolor");
        m.put("suffix_presents_admin", "presents.admin");
        m.put("suffix_cookies_give", "cookies.give");
        m.put("suffix_setduel", "setduel");
        m.put("suffix_setcrate", "setcrate");
        m.put("suffix_booster_admin", "booster.admin");
        m.put("suffix_season_premium", "season.premium");
        m.put("suffix_pvp", "");
        m.put("suffix_duel", "");
        m.put("suffix_parkour_admin", "parkour.admin");
        return m;
    }

    /** Spielmodus-Eintrag: Live-Spielerzahl & Status über {players:Name*} / {state:Name*}, Icon aus dem Ressourcenpaket. */
    public static String modeEntry(int slot, String material, String icon, String server, String title, String description) {
        return slot + ";" + material + "@" + icon + ";connect-best:" + server + ";<dark_gray>»</dark_gray> " + title + ";"
                + "<dark_gray>»</dark_gray> <gray>" + description + "\n\n"
                + "<dark_gray>»</dark_gray> <gray>Spieler: <white>{players:" + server + "*}\n"
                + "<dark_gray>»</dark_gray> {state:" + server + "*}\n\n"
                + "<dark_gray>»</dark_gray> <yellow>Klicke zum Spielen";
    }

    /** Zombies: eine Partie pro Map auf einem Server → Map-Auswahl wie bei MissileWars. */
    /** WorldEvolution: Auswahl Skyblock / Citybuild mit Profil-Stand. */
    public static final String WORLDEVOLUTION_TARGET = "worldevolution:WorldEvolution";

    public static final String ZOMBIES_TARGET = "lobbies:zombies:Zombies:<gradient:#56ab2f:#a8e063>Zombies – Map wählen</gradient>";

    public static List<String> defaultNavigator() {
        return new ArrayList<>(List.of(
                modeEntry(19, "SPYGLASS", "mode_hideandseek", "HideAndSeek", "<aqua><b>ʜɪᴅᴇ ᴀɴᴅ ꜱᴇᴇᴋ</b>", "Verstecke dich als Block – oder suche!"),
                modeEntry(21, "TNT", "mode_missilewars", "MissileWars", "<red><b>ᴍɪꜱꜱɪʟᴇ ᴡᴀʀꜱ</b>", "Raketen, Schilde & Portale")
                        .replace(";connect-best:MissileWars;", ";lobbies:missilewars:MissileWars;")
                        .replace("Klicke zum Spielen", "Klicke für die Lobby-Auswahl"),
                modeEntry(23, "ZOMBIE_HEAD", "mode_zombies", "Zombies", "<dark_green><b>ᴢᴏᴍʙɪᴇꜱ</b>", "Überlebe Welle um Welle im Team")
                        .replace(";connect-best:Zombies;", ";" + ZOMBIES_TARGET + ";")
                        .replace("Klicke zum Spielen", "Klicke für die Map-Auswahl"),
                modeEntry(25, "GRASS_BLOCK", "mode_worldevolution", "WorldEvolution", "<green><b>ᴡᴏʀʟᴅ ᴇᴠᴏʟᴜᴛɪᴏɴ</b>", "Skyblock oder Citybuild – du entscheidest")
                        .replace(";connect-best:WorldEvolution;", ";" + WORLDEVOLUTION_TARGET + ";")
                        .replace("Klicke zum Spielen", "Klicke für Skyblock/Citybuild"),
                cookiesNavEntry(28),
                monopolyNavEntry(30),
                partyNavEntry(32),
                blockPartyNavEntry(34),
                turnierNavEntry(13),
                quickNavEntry(4),
                DUELS_NAV,
                "40;CHEST@mode_lobby;spawn;<dark_gray>»</dark_gray> <yellow><b>ꜱᴘᴀᴡɴ</b>;<dark_gray>»</dark_gray> <gray>Zurück zum Spawn",
                MINIGAMES_NAV
        ));
    }

    /** Monopoly: mehrere Bretter → Brett-Auswahl wie bei MissileWars */
    public static String monopolyNavEntry(int slot) {
        return modeEntry(slot, "GOLD_INGOT", "mode_monopoly", "Monopoly", "<gold><b>ᴍᴏɴᴏᴘᴏʟʏ</b>", "Kaufen, bauen, abkassieren – 2 bis 6 Spieler")
                .replace(";connect-best:Monopoly;", ";lobbies:monopoly:Monopoly:<gold>Monopoly – Brett wählen;")
                .replace("Klicke zum Spielen", "Klicke für die Brett-Auswahl");
    }

    public static String blockPartyNavEntry(int slot) {
        return modeEntry(slot, "JUKEBOX", "mode_blockparty", "BlockParty", "<gradient:#ff6ec4:#7873f5><b>ʙʟᴏᴄᴋ ᴘᴀʀᴛʏ</b></gradient>",
                "Musik stoppt – ab auf die richtige Farbe!");
    }

    /** Turnier-System (conlog06/turnier-ct): Übersicht mit Anmeldung, Status live */
    public static String turnierNavEntry(int slot) {
        return slot + ";GOLDEN_HELMET@mode_turnier;turnier:;<dark_gray>»</dark_gray> <gradient:#f7971e:#ffd200><b>ᴛᴜʀɴɪᴇʀᴇ</b></gradient>;"
                + "<dark_gray>»</dark_gray> <gray>Punkte sammeln über alle Spielmodi\n\n<dark_gray>»</dark_gray> {turnier:status}\n\n"
                + "<dark_gray>»</dark_gray> <yellow>Klicke für Anmeldung & Rangliste";
    }

    public static GameNpc turnierNpc() {
        return new GameNpc("turnier", "<gradient:#f7971e:#ffd200><b>ᴛᴜʀɴɪᴇʀᴇ</b></gradient>", "MHF_Exclamation", "turnier:", "Turnier*");
    }

    public static UpdateSource turnierUpdate() {
        return new UpdateSource("Turnier", "conlog06/turnier-ct", "Turnier-");
    }

    /** Anbindung an das Turnier-System */
    public static class Turnier {
        public boolean enabled = true;
        /** Datenbank mit den Tabellen turnier_… – leer = dieselbe wie LobbySystem */
        public String database = "";
        /** Name(nspräfix) des Turnier-Servers, falls er sich nicht selbst meldet */
        public String server = "Turnier";
        public int pollSeconds = 5;
        /** Anmeldung, Start und Sieger in der Lobby ansagen */
        public boolean announce = true;
        /** Erinnerung an offene Anmeldungen (0 = aus) */
        public int reminderMinutes = 10;
        /** Teilnehmer beim Start automatisch auf den Turnier-Server schicken */
        public boolean autoConnect = true;
        public int autoConnectSeconds = 8;
        /** Geplantes Duell-Turnier der Lobby fällt aus, wenn ein großes Turnier läuft oder in der nächsten Stunde startet */
        public boolean pauseDuelTournament = true;
        /** Tippspiel: Zuschauer tippen kostenlos auf den Sieger */
        public boolean tips = true;
        public String tipReward = "xp:300,keys:normal:1";
    }

    public static String partyNavEntry(int slot) {
        return modeEntry(slot, "CAKE", "mode_marioparty", "MarioParty", "<gradient:#ff6a88:#ffd86f><b>ᴍɪɴᴇᴄʀᴀꜰᴛ ᴘᴀʀᴛʏ</b></gradient>",
                "Brettspiel mit Minigames – sammle die meisten Sterne!");
    }

    public static final String DUELS_NAV = "38;DIAMOND_SWORD;command:duel;<dark_gray>»</dark_gray> <red><b>ᴅᴜᴇʟʟᴇ</b>;"
            + "<dark_gray>»</dark_gray> <gray>Ranked, 2v2, Party-Duelle & Turniere\n<dark_gray>»</dark_gray> <gray>Direkt hier in der Lobby\n\n<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen";
    public static final String MINIGAMES_NAV = "42;SNOWBALL;command:minigame;<dark_gray>»</dark_gray> <gradient:#43cea2:#185a9d><b>ʟᴏʙʙʏ-ᴍɪɴɪꜱᴘɪᴇʟᴇ</b></gradient>;"
            + "<dark_gray>»</dark_gray> <gray>Spleef, TNT-Run, Sumo, Schneeballschlacht\n<dark_gray>»</dark_gray> <gray>Direkt hier in der Lobby\n\n<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen";

    /** Aufgeräumte Hotbar (2.7): Silent-Lobby → Sichtbarkeits-Menü, Lobby-Switcher & Lotterie → Profil. */
    private static HotbarItem icon(String icon, HotbarItem h) {
        h.icon = icon;
        return h;
    }

    private static HotbarItem disabled(HotbarItem h) {
        h.enabled = false;
        return h;
    }

    private static Map<String, HotbarItem> defaultHotbar() {
        Map<String, HotbarItem> m = new LinkedHashMap<>();
        m.put("navigator", icon("navigator", new HotbarItem(0, "COMPASS", "<dark_gray>-●</dark_gray> <gold><b>ᴛᴇʟᴇᴘᴏʀᴛᴇʀ</b>",
                "<dark_gray>»</dark_gray> <gray>Teleportiere dich zu den Spielmodi")));
        m.put("visibility", icon("visibility", new HotbarItem(2, "BLAZE_ROD", "<dark_gray>-●</dark_gray> <aqua><b>ꜱᴘɪᴇʟᴇʀꜱɪᴄʜᴛʙᴀʀᴋᴇɪᴛ</b>",
                "<dark_gray>»</dark_gray> <gray>Aktuell: {visibility}")));
        m.put("silentlobby", disabled(new HotbarItem(2, "TNT", "<dark_gray>-●</dark_gray> <red><b>ꜱɪʟᴇɴᴛ ʟᴏʙʙʏ</b>",
                "<dark_gray>»</dark_gray> <gray>Status: {silent}")));
        m.put("gadget", new HotbarItem(4, "BARRIER", "<dark_gray>-●</dark_gray> <red>Kein Gadget ausgewählt",
                "<dark_gray>»</dark_gray> <gray>Wähle eines über die <light_purple>Extras</light_purple>"));
        m.put("lobbyswitcher", icon("switcher", disabled(new HotbarItem(5, "END_CRYSTAL", "<dark_gray>-●</dark_gray> <aqua><b>ʟᴏʙʙʏ-ꜱᴡɪᴛᴄʜᴇʀ</b>",
                "<dark_gray>»</dark_gray> <gray>Wechsle die Lobby"))));
        m.put("friends", icon("friends", new HotbarItem(6, "TOTEM_OF_UNDYING", "<dark_gray>-●</dark_gray> <dark_aqua><b>ꜰʀᴇᴜɴᴅᴇ</b>",
                "<dark_gray>»</dark_gray> <gray>Freunde, Party & Clan")));
        m.put("lottery", icon("lottery", disabled(new HotbarItem(6, "NAME_TAG", "<dark_gray>-●</dark_gray> <yellow><b>ʟᴏᴛᴛᴇʀɪᴇ</b>",
                "<dark_gray>»</dark_gray> <gray>Du hast <yellow>{lose}</yellow> <gray>Lose"))));
        m.put("extras", icon("cosmetics", new HotbarItem(7, "NETHER_STAR", "<dark_gray>-●</dark_gray> <light_purple><b>ᴇxᴛʀᴀꜱ</b>",
                "<dark_gray>»</dark_gray> <gray>Wähle ein Extra aus.")));
        m.put("profile", new HotbarItem(8, "PLAYER_HEAD", "<dark_gray>-●</dark_gray> <green><b>ᴘʀᴏꜰɪʟ</b>",
                "<dark_gray>»</dark_gray> <gray>Deine Statistiken & Einstellungen"));
        m.put("minigames", new HotbarItem(1, "FIREWORK_STAR", "<dark_gray>-●</dark_gray> <gold><b>ᴍɪɴɪꜱᴘɪᴇʟᴇ & ᴇᴠᴇɴᴛꜱ</b>",
                "<dark_gray>»</dark_gray> <gray>Duelle, Saison-Pass, Kisten, Booster"));
        m.put("pvp", new HotbarItem(4, "IRON_SWORD", "<dark_gray>-●</dark_gray> <red><b>ᴘᴠᴘ</b> <gray>{pvp_state}",
                "<dark_gray>»</dark_gray> <gray>Rechtsklick: PvP an/aus", "<dark_gray>»</dark_gray> <gray>Kein Itemverlust"));
        return m;
    }

    private static Map<String, String> defaultMessages() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("no_permission", "<red>Dazu hast du keine Rechte.");
        m.put("only_players", "<red>Dieser Befehl ist nur für Spieler.");
        m.put("player_not_found", "<red>Der Spieler <white>{name}</white> wurde nicht gefunden.");
        m.put("invalid_number", "<red>Bitte gib eine gültige Zahl an.");
        m.put("usage", "<gray>Benutze: <yellow>{usage}");
        m.put("reloaded", "<green>Die Konfiguration wurde neu geladen.");
        m.put("build_on", "<green>Baumodus aktiviert.");
        m.put("build_off", "<red>Baumodus deaktiviert.");
        m.put("build_other", "<gray>Baumodus von <white>{name}</white> wurde {state}<gray>.");
        m.put("coins_add", "<gray>Du hast <white>{name}</white> <yellow>{amount} Coins</yellow> <gray>gegeben.");
        m.put("coins_remove", "<gray>Du hast <white>{name}</white> <yellow>{amount} Coins</yellow> <gray>entfernt.");
        m.put("coins_set", "<gray>Die Coins von <white>{name}</white> <gray>wurden auf <yellow>{amount}</yellow> <gray>gesetzt.");
        m.put("coins_get", "<white>{name}</white> <gray>hat <yellow>{amount} Coins</yellow><gray>.");
        m.put("coins_get_self", "<gray>Du hast <yellow>{amount} Coins</yellow><gray>.");
        m.put("reward_set", "<green>Die Daily-Reward Hexe wurde gesetzt.");
        m.put("reward_removed", "<red>Die Daily-Reward Hexe wurde entfernt.");
        m.put("settings_set", "<green>Der Einstellungs-Dorfbewohner wurde gesetzt.");
        m.put("settings_removed", "<red>Der Einstellungs-Dorfbewohner wurde entfernt.");
        m.put("spawn_set", "<green>Der Spawn-Punkt wurde gesetzt.");
        m.put("spawn_not_set", "<red>Es wurde noch kein Spawn gesetzt. <gray>(/setspawn)");
        m.put("warp_set", "<green>Der Warp <white>{warp}</white> wurde gesetzt.");
        m.put("warp_removed", "<red>Der Warp <white>{warp}</white> wurde entfernt.");
        m.put("warp_not_found", "<red>Der Warp <white>{warp}</white> existiert nicht.");
        m.put("warp_list", "<gray>Warps: <white>{warps}");
        m.put("warp_teleported", "<gray>Du wurdest zu <aqua>{warp}</aqua> <gray>teleportiert.");
        m.put("tpcoord_done", "<gray>Teleportiert zu <aqua>{x} {y} {z}</aqua> <gray>in <white>{world}</white>.");
        m.put("world_not_found", "<red>Die Welt <white>{world}</white> existiert nicht.");
        m.put("connecting", "<gray>Du wirst mit <aqua>{server}</aqua> <gray>verbunden...");
        m.put("reward_claimed", "<green>Du hast deine Belohnung erhalten: <gold>+{coins} Coins</gold> <dark_gray>|</dark_gray> <yellow>+{lose} Lose");
        m.put("reward_cooldown", "<red>Du kannst diese Belohnung erst in <white>{time}</white> wieder abholen.");
        m.put("reward_no_premium", "<red>Diese Belohnung ist nur für <gold>Premium</gold>-Spieler.");
        m.put("lottery_no_tickets", "<red>Du hast keine Lose mehr. <gray>Hol dir neue bei der täglichen Belohnung!");
        m.put("lottery_win", "<gray>Du hast <gold>{coins} Coins</gold> <gray>gewonnen!");
        m.put("cosmetic_bought", "<green>Du hast <white>{cosmetic}</white> <green>für <yellow>{price} Coins</yellow> <green>gekauft.");
        m.put("cosmetic_no_coins", "<red>Dir fehlen <yellow>{missing} Coins</yellow> <red>für dieses Cosmetic.");
        m.put("cosmetic_selected", "<gray>Du hast <white>{cosmetic}</white> <gray>ausgewählt.");
        m.put("cosmetic_removed", "<gray>Deine Cosmetics wurden entfernt.");
        m.put("parkour_start", "<gray>Parkour {course} <gray>gestartet – <yellow>los!");
        m.put("parkour_restart", "<gray>Parkour {course} <gray>neu gestartet.");
        m.put("parkour_level", "<gold><b>Level {level}</b></gold> <dark_gray>·</dark_gray> {name} <dark_gray>·</dark_gray> <white>{time}");
        m.put("parkour_level_bonus", "<gray>Erstes Mal Level {level}: <yellow>+{coins} Coins");
        m.put("parkour_extended", "<green>Parkour <white>{course}</white> <green>hat jetzt <white>{levels} Level</white> <gray>(+{jumps} Sprünge). Bestenliste neu gestartet.");
        m.put("parkour_checkpoint", "<yellow>Checkpoint {number}/{total} <dark_gray>·</dark_gray> <white>{time}");
        m.put("parkour_skipped", "<red>Du hast Checkpoint <white>#{number}</white> <red>ausgelassen!");
        m.put("parkour_finish", "<green><b>Geschafft!</b> <gray>{course} <gray>in <aqua>{time}</aqua> <dark_gray>(Platz #{rank})");
        m.put("parkour_first", "<gray>Erster Abschluss: <yellow>+{coins} Coins");
        m.put("parkour_best", "<gold>Neue Bestzeit! <gray>(vorher {old}) <yellow>+{coins} Coins");
        m.put("parkour_no_best", "<gray>Deine Bestzeit bleibt <aqua>{best}</aqua><gray>.");
        m.put("parkour_record", "<gold>🏆 <white>{name}</white> <gray>hat den Rekord im Parkour {course} <gray>geknackt: <aqua>{time}");
        m.put("parkour_left", "<gray>Parkour verlassen.");
        m.put("parkour_timeout", "<red>Zeit abgelaufen – Parkour beendet.");
        m.put("parkour_no_fly", "<red>Im Fliegen kannst du keinen Parkour starten.");
        m.put("parkour_none", "<gray>Es gibt noch keinen Parkour.");
        m.put("parkour_list", "<gray>Parkours: {courses}");
        m.put("parkour_unknown", "<red>Parkour <white>{course}</white> <red>gibt es nicht.");
        m.put("parkour_exists", "<red>Parkour <white>{course}</white> <red>existiert bereits.");
        m.put("parkour_saved", "<green>Parkour <white>{course}</white> <green>gespeichert ({action}) <dark_gray>· <gray>Checkpoints: {checkpoints}");
        m.put("parkour_top_header", "<gray>Bestenliste {course}<gray>:");
        m.put("parkour_top_empty", "<gray>Noch keine Zeiten.");
        m.put("parkour_help", "<gray>/parkour list <dark_gray>|</dark_gray> top [Kurs] <dark_gray>|</dark_gray> leave");
        m.put("parkour_admin_help", "<gray>/parkour generate <id> [Sprünge] [leicht|mittel|schwer|extrem] <dark_gray>(baut automatisch ab deiner Position in Blickrichtung)</dark_gray> · levels <id> [Sprünge je Level] <dark_gray>(Strecke ab dem Ziel um Level 2–4 erweitern)</dark_gray> · undo <id> · create <id> [Name] · setstart|addcp|removecp|setfinish|delete <id> · setreward <id> <Coins> [Bestzeit-Coins] · setname <id> <Name> · setcorridor <id> <Blöcke> <dark_gray>(Anti-Abkürzung, 0 = aus)</dark_gray>");
        m.put("parkour_offtrack", "<red>Abkürzung! <gray>Bleib auf der Strecke – zurück zum Checkpoint.");
        m.put("parkour_generated", "<green>Parkour <white>{course}</white> <green>gebaut: <white>{jumps}</white> <green>Sprünge, <white>{checkpoints}</white> <green>Checkpoints. <gray>Rückgängig: /parkour undo {course}");
        m.put("parkour_no_space", "<red>Hier ist nicht genug Platz für einen Parkour. <gray>Stell dich an eine freiere Stelle und schau in die gewünschte Richtung.");
        m.put("parkour_undone", "<gray>Parkour <white>{course}</white> <gray>entfernt (<white>{blocks}</white> <gray>Blöcke zurückgesetzt).");
        m.put("weekly_claimed", "<green>Challenge geschafft: {challenge} <yellow>+{coins} Coins");
        m.put("gadget_cooldown", "<red>Bitte warte noch <white>{seconds}s</white><red>.");
        m.put("visibility_changed", "<gray>Spielersichtbarkeit: {state}");
        m.put("silent_on", "<gray>Du bist nun in der <red>Silent Lobby</red><gray>. Niemand sieht oder hört dich.");
        m.put("silent_off", "<gray>Du hast die <red>Silent Lobby</red> <gray>verlassen.");
        m.put("setting_changed", "<gray>{setting} <dark_gray>»</dark_gray> {state}");
        m.put("license_owner_only", "<red>Lizenzen kann nur der Owner <white>SujucDerBreite</white> <red>verwalten.");
        m.put("license_created", "<green>Lizenz für <white>{holder}</white> <green>erstellt <gray>(Ablauf: {expires})<green>. <yellow><click:copy_to_clipboard:'{raw_key}'><hover:show_text:'Klicke zum Kopieren'>[Klicke zum Kopieren]</hover></click>");
        // ---- Freunde
        m.put("friend_prefix", "<dark_aqua><b>ꜰʀᴇᴜɴᴅᴇ</b></dark_aqua> <dark_gray>»</dark_gray> <gray>");
        m.put("friend_help", "<gray>/friend <aqua>add|remove|accept|deny|list|requests|jump|msg|toggle</aqua> <dark_gray>(/f)");
        m.put("friend_request_sent", "<gray>Freundschaftsanfrage an <white>{name}</white> <gray>gesendet.");
        m.put("friend_request_received", "<white>{name}</white> <gray>möchte dein Freund sein. <green><click:run_command:'/friend accept {name}'><hover:show_text:'Annehmen'>[Annehmen]</hover></click></green> <red><click:run_command:'/friend deny {name}'><hover:show_text:'Ablehnen'>[Ablehnen]</hover></click></red>");
        m.put("friend_added", "<green>Du bist jetzt mit <white>{name}</white> <green>befreundet.");
        m.put("friend_removed", "<gray>Du bist nicht mehr mit <white>{name}</white> <gray>befreundet.");
        m.put("friend_denied", "<gray>Anfrage von <white>{name}</white> <gray>abgelehnt.");
        m.put("friend_already", "<red>Ihr seid bereits befreundet.");
        m.put("friend_not_friends", "<red>Du bist nicht mit <white>{name}</white> <red>befreundet.");
        m.put("friend_no_request", "<red>Keine Anfrage von <white>{name}</white><red>.");
        m.put("friend_request_pending", "<red>Du hast <white>{name}</white> <red>bereits eine Anfrage geschickt.");
        m.put("friend_self", "<red>Du kannst dich nicht selbst hinzufügen.");
        m.put("friend_limit", "<red>Du hast die maximale Anzahl an Freunden erreicht ({max}).");
        m.put("friend_requests_disabled", "<red><white>{name}</white> <red>nimmt keine Anfragen an.");
        m.put("friend_online", "<white>{name}</white> <gray>ist jetzt <green>online</green><gray>.");
        m.put("friend_offline", "<white>{name}</white> <gray>ist jetzt <red>offline</red><gray>.");
        m.put("friend_list_header", "<gray>Deine Freunde <dark_gray>(<white>{count}</white>)</dark_gray>:");
        m.put("friend_list_entry", "<dark_gray> » </dark_gray>{status} <white>{name}</white> <dark_gray>|</dark_gray> <gray>{where}");
        m.put("friend_requests_header", "<gray>Offene Anfragen <dark_gray>(<white>{count}</white>)</dark_gray>:");
        m.put("friend_not_online", "<red><white>{name}</white> <red>ist nicht online.");
        m.put("friend_jump", "<gray>Du springst zu <white>{name}</white><gray>...");
        m.put("friend_toggle", "<gray>Freundschaftsanfragen: {state}");
        // ---- Party
        m.put("party_prefix", "<light_purple><b>ᴘᴀʀᴛʏ</b></light_purple> <dark_gray>»</dark_gray> <gray>");
        m.put("party_help", "<gray>/party <light_purple>invite|accept|deny|leave|kick|promote|disband|list|chat|warp</light_purple> <dark_gray>(/p)");
        m.put("party_invite_sent", "<gray>Du hast <white>{name}</white> <gray>in die Party eingeladen.");
        m.put("party_invite_received", "<white>{name}</white> <gray>lädt dich in die Party ein. <green><click:run_command:'/party accept {name}'><hover:show_text:'Beitreten'>[Beitreten]</hover></click></green> <red><click:run_command:'/party deny {name}'><hover:show_text:'Ablehnen'>[Ablehnen]</hover></click></red>");
        m.put("party_joined", "<white>{name}</white> <green>ist der Party beigetreten.");
        m.put("party_left", "<white>{name}</white> <gray>hat die Party verlassen.");
        m.put("party_kicked", "<white>{name}</white> <red>wurde aus der Party geworfen.");
        m.put("party_promoted", "<white>{name}</white> <gray>ist jetzt <gold>Party-Leader</gold><gray>.");
        m.put("party_disbanded", "<red>Die Party wurde aufgelöst.");
        m.put("party_not_in", "<red>Du bist in keiner Party.");
        m.put("party_already_in", "<red>Du bist bereits in einer Party.");
        m.put("party_target_in_party", "<red><white>{name}</white> <red>ist bereits in einer Party.");
        m.put("party_not_leader", "<red>Nur der Party-Leader kann das.");
        m.put("party_full", "<red>Die Party ist voll ({max}).");
        m.put("party_no_invite", "<red>Du hast keine Einladung von <white>{name}</white><red>.");
        m.put("party_not_member", "<red><white>{name}</white> <red>ist nicht in deiner Party.");
        m.put("party_invites_disabled", "<red><white>{name}</white> <red>nimmt keine Party-Einladungen an.");
        m.put("party_list_header", "<gray>Party <dark_gray>(<white>{count}</white><dark_gray>/</dark_gray><white>{max}</white>)</dark_gray>:");
        m.put("party_warp", "<gray>Die Party folgt dir nach <aqua>{server}</aqua><gray>.");
        // ---- Clan
        m.put("clan_prefix", "<gold><b>ᴄʟᴀɴ</b></gold> <dark_gray>»</dark_gray> <gray>");
        m.put("clan_help", "<gray>/clan <gold>create|invite|accept|deny|leave|kick|promote|demote|disband|info|list|chat</gold>");
        m.put("clan_created", "<green>Der Clan <white>{name}</white> <dark_gray>[</dark_gray><yellow>{tag}</yellow><dark_gray>]</dark_gray> <green>wurde gegründet.");
        m.put("clan_cost", "<red>Einen Clan zu gründen kostet <yellow>{cost} Coins</yellow><red>.");
        m.put("clan_exists", "<red>Ein Clan mit diesem Namen oder Tag existiert bereits.");
        m.put("clan_invalid_tag", "<red>Der Tag muss {min}–{max} Zeichen lang sein (A–Z, 0–9).");
        m.put("clan_invalid_name", "<red>Der Name darf max. {max} Zeichen haben (Buchstaben, Zahlen, _).");
        m.put("clan_already_in", "<red>Du bist bereits in einem Clan.");
        m.put("clan_not_in", "<red>Du bist in keinem Clan.");
        m.put("clan_no_rights", "<red>Dazu hast du in deinem Clan keine Rechte.");
        m.put("clan_invite_sent", "<gray>Du hast <white>{name}</white> <gray>in den Clan eingeladen.");
        m.put("clan_invite_received", "<gray>Du wurdest in den Clan <white>{clan}</white> <dark_gray>[</dark_gray><yellow>{tag}</yellow><dark_gray>]</dark_gray> <gray>eingeladen. <green><click:run_command:'/clan accept {tag}'><hover:show_text:'Beitreten'>[Beitreten]</hover></click></green> <red><click:run_command:'/clan deny {tag}'><hover:show_text:'Ablehnen'>[Ablehnen]</hover></click></red>");
        m.put("clan_joined", "<white>{name}</white> <green>ist dem Clan beigetreten.");
        m.put("clan_left", "<white>{name}</white> <gray>hat den Clan verlassen.");
        m.put("clan_kicked", "<white>{name}</white> <red>wurde aus dem Clan geworfen.");
        m.put("clan_role", "<white>{name}</white> <gray>ist jetzt <gold>{role}</gold><gray>.");
        m.put("clan_disbanded", "<red>Der Clan wurde aufgelöst.");
        m.put("clan_full", "<red>Der Clan ist voll ({max}).");
        m.put("clan_no_invite", "<red>Du hast keine Einladung von diesem Clan.");
        m.put("clan_not_found", "<red>Dieser Clan existiert nicht.");
        m.put("clan_target_in_clan", "<red><white>{name}</white> <red>ist bereits in einem Clan.");
        m.put("clan_not_member", "<red><white>{name}</white> <red>ist nicht in deinem Clan.");
        m.put("clan_owner_leave", "<red>Als Leader musst du den Clan erst übergeben (/clan promote) oder auflösen (/clan disband).");
        m.put("clan_info", "<white>{clan}</white> <dark_gray>[</dark_gray><yellow>{tag}</yellow><dark_gray>]</dark_gray> <dark_gray>|</dark_gray> <gray>Mitglieder: <white>{count}</white><dark_gray>/</dark_gray><white>{max}</white>");
        m.put("clan_member_entry", "<dark_gray> » </dark_gray>{status} <white>{name}</white> <dark_gray>|</dark_gray> <gold>{role}");
        // ---- Sonstiges
        m.put("pay_sent", "<gray>Du hast <white>{name}</white> {i_coin} <yellow>{amount} Coins</yellow> <gray>überwiesen.");
        m.put("pay_received", "<white>{name}</white> <gray>hat dir {i_coin} <yellow>{amount} Coins</yellow> <gray>überwiesen.");
        m.put("pay_self", "<red>Du kannst dir nicht selbst Coins senden.");
        m.put("pay_not_enough", "<red>Du hast nicht genug Coins.");
        m.put("leaderboard_set", "<green>Bestenliste <white>{type}</white> <green>wurde gesetzt.");
        m.put("leaderboard_removed", "<red>Bestenliste <white>{type}</white> <red>wurde entfernt.");
        m.put("leaderboard_types", "<gray>Typen: <white>coins, playtime, streak, level, cookies, friends, <spiel>_wins/kills/deaths/games/level (z. B. missilewars_wins)");
        m.put("chat_cooldown", "<red>Bitte warte kurz, bevor du wieder schreibst.");
        m.put("chat_repeat", "<red>Bitte wiederhole dich nicht.");
        m.put("mentioned", "<yellow>{name}</yellow> <gray>hat dich im Chat erwähnt!");
        m.put("fly_on", "<gray>Fliegen {state}");
        // ---- Level & Cookie Clicker
        m.put("level_up", "<gradient:#f7971e:#ffd200><b>ʟᴇᴠᴇʟ ᴜᴘ!</b></gradient> <gray>Du bist jetzt <gold>Level {level}</gold> <dark_gray>(</dark_gray><yellow>+{coins} Coins</yellow><dark_gray>)");
        m.put("level_broadcast", "<white>{name}</white> <gray>hat <gold>Level {level}</gold> <gray>erreicht!");
        m.put("level_info", "<white>{name}</white> <dark_gray>»</dark_gray> <gold>Level {level}</gold> <dark_gray>(</dark_gray><yellow>{xp}</yellow><dark_gray>/</dark_gray><yellow>{needed} XP</yellow><dark_gray>)</dark_gray><newline>{bar}");
        // ---- Spielmodus-NPCs
        m.put("gamenpc_set", "<green>NPC <white>{id}</white> <green>gesetzt.");
        m.put("gamenpc_removed", "<red>NPC <white>{id}</white> <red>entfernt.");
        m.put("gamenpc_unknown", "<red>Unbekannter NPC. <gray>Verfügbar: <white>{ids}");
        // ---- PvP & Duelle
        m.put("pvp_on", "<red><b>ᴘᴠᴘ</b> <gray>ist jetzt <green>aktiviert</green><gray>. Kämpfe gegen andere PvP-Spieler!");
        m.put("pvp_leaving", "<gray>PvP wird in <white>{seconds}s</white> <gray>deaktiviert…");
        m.put("pvp_off", "<gray>PvP ist jetzt <red>deaktiviert</red><gray>.");
        m.put("pvp_kill", "<gray>Du hast <white>{name}</white> <gray>besiegt! <yellow>+{coins} Coins");
        m.put("pvp_death", "<gray>Du wurdest von <white>{name}</white> <gray>besiegt.");
        m.put("duel_request_sent", "<gray>Duell-Anfrage an <white>{name}</white> <gray>gesendet.");
        m.put("duel_kit_no_custom", "<gray>Kein eigenes Kit gespeichert – du kämpfst mit dem Standard-Kit. <dark_gray>(/duel kit)");
        m.put("duel_kitzone_missing", "<red>Die Kit-Schmiede ist noch nicht gesetzt. <gray>(Admin: /setduel kitzone)");
        m.put("duel_kit_editor", "<gold><b>ᴋɪᴛ-ꜱᴄʜᴍɪᴇᴅᴇ</b></gold> <dark_gray>»</dark_gray> <gray>Sortiere dein Inventar, verzaubere am <light_purple>Zaubertisch</light_purple><gray>, kombiniere am <white>Amboss</white><gray>."
                + "<newline><dark_gray>» </dark_gray><yellow><click:run_command:'/duel kit items'><hover:show_text:'Erlaubte Items holen (oder Sneak + Rechtsklick)'>[Items]</hover></click> "
                + "<green><click:run_command:'/duel kit save'><hover:show_text:'Kit speichern'>[Speichern]</hover></click> "
                + "<gold><click:run_command:'/duel kit reset'><hover:show_text:'Standard-Kit laden'>[Zurücksetzen]</hover></click> "
                + "<red><click:run_command:'/duel kit leave'><hover:show_text:'Ohne Speichern verlassen'>[Verlassen]</hover></click>");
        m.put("update_downloaded", "<green>Update geladen: <white>{plugin}</white> <gray>{old} → <yellow>{version}</yellow><gray>. Wird beim nächsten Neustart installiert.");
        m.put("tutorial_done", "<green>Tutorial geschafft! <gold>+{coins} Coins</gold> <gray>– viel Spaß!");
        m.put("tutorial_unavailable", "<red>Das Tutorial ist hier noch nicht eingerichtet.");
        m.put("report_unavailable", "<red>Melden geht gerade nicht – nutze <white>/report <Name> <Grund></white><red>.");
        m.put("discord_reward", "<#5865F2><b>Discord verknüpft!</b></#5865F2> <gray>Danke – <yellow>+{coins} Coins</yellow><gray>.");
        m.put("discord_unavailable", "<red>Discord-Verknüpfung ist gerade nicht verfügbar.");
        m.put("mg_join", "<green>Du bist in der Warteschlange für {game}<green>. <gray>({count}/{min}) <dark_gray>· <gray>/mg leave");
        m.put("mg_join_next", "<gray>{game} <gray>läuft gerade – du bist für die <white>nächste Runde</white> <gray>dabei.");
        m.put("mg_left", "<gray>Du hast {game} <gray>verlassen.");
        m.put("mg_not_in", "<red>Du bist in keinem Minispiel.");
        m.put("mg_busy", "<red>Beende erst, was du gerade machst (Duell, PvP, Kit-Schmiede …).");
        m.put("mg_full", "<red>Die Warteschlange ist voll.");
        m.put("mg_out", "<white>{name}</white> <gray>ist raus! <dark_gray>({left} übrig)");
        m.put("mg_win", "<gold><b>ɢᴇᴡᴏɴɴᴇɴ!</b></gold> <gray>{game} <dark_gray>·</dark_gray> <yellow>+{coins} Coins");
        m.put("mg_starting", "<green>{game} <green>startet in <white>{seconds}s</white><green>! Mach dich bereit.");
        m.put("mg_announce", "<gold>»</gold> {game} <gray>startet in <white>{seconds}s</white> <dark_gray>({count} Spieler)</dark_gray> <green><click:run_command:'/minigame join {id}'><hover:show_text:'Mitspielen'>[Mitspielen]</hover></click>");
        m.put("mg_announce_soon", "<gold>»</gold> {game} <gray>startet in <white>10s</white> – noch schnell <green><click:run_command:'/minigame join {id}'><hover:show_text:'Mitspielen'>[Mitspielen]</hover></click>");
        m.put("mg_team", "<gray>Dein Team: {team}");
        m.put("event_soon", "<gold>»</gold> {event} <gray>startet in <white>{minutes} Minuten</white><gray>!");
        m.put("event_rain_start", "<red><b>Geschenke-Regen!</b></red> <gray>Sammle die Geschenke ein, bevor sie weg sind.");
        m.put("event_rain_end", "<gray>Du hast <white>{count}</white> <gray>Geschenke gefangen.");
        m.put("event_boss_start", "<aqua>Frostbart</aqua> <gray>ist in der Lobby aufgetaucht – besiegt ihn gemeinsam!");
        m.put("event_boss_escaped", "<aqua>Frostbart</aqua> <gray>ist entkommen. Beim nächsten Mal klappt es!");
        m.put("event_boss_win", "<aqua>Frostbart</aqua> <green>ist besiegt!");
        m.put("event_boss_top", "<dark_gray>»</dark_gray> <gold>Platz {place}:</gold> <white>{name}</white> <gray>({hits} Treffer)");
        m.put("event_boss_few", "<gray>Für die Belohnung brauchst du mindestens <white>{min}</white> <gray>Treffer.");
        m.put("event_boss_set", "<green>Platz für den Schneemann-Boss gesetzt.");
        m.put("event_reward", "<gray>Deine Belohnung: {reward}");
        m.put("event_minigame", "<gold>»</gold> {game} <gray>– <white>{factor}× Coins</white> für jeden Sieg in den nächsten {minutes} Minuten! <green><click:run_command:'/minigame join {id}'><hover:show_text:'Mitspielen'>[Mitspielen]</hover></click>");
        m.put("event_newyear", "<gradient:#ffd200:#f7971e><b>Frohes neues Jahr {year}!</b></gradient>");
        m.put("event_newyear_reward", "<gold>Dein Neujahrsgeschenk:</gold> {reward}");
        m.put("event_list", "<gold>Nächste Events:");
        m.put("event_started", "<green>Event gestartet.");
        m.put("event_failed", "<red>Das Event konnte nicht starten (läuft schon oder ist nicht verfügbar).");
        m.put("event_stopped", "<gray>Laufende Events beendet.");
        m.put("event_usage", "<gray>/event start <white>presents</white> | <white>boss</white> | <white>tournament[:kit]</white> | <white>minigame[:spiel]</white> | <white>silvester</white> (Probelauf) · /event stop · /event setboss");
        m.put("daily_all", "<green>Alle Tages-Quests geschafft!</green> <gray>Bonus: {reward}");
        m.put("quests_ready", "<green>{count} Quest(s) geschafft!</green> <yellow><click:run_command:'/quests'><hover:show_text:'Öffnen'>[Belohnung abholen]</hover></click>");
        m.put("ranked_season_new", "<gradient:#c471ed:#f64f59><b>Neue Ranked-Saison!</b></gradient> <gray>Die Elo wurde teilweise zurückgesetzt. <white>/duel ranked");
        m.put("ranked_season_result", "<gradient:#c471ed:#f64f59>Ranked-Saison {season}</gradient><gray>: <white>Platz {place}</white> <gray>mit {elo} Elo.");
        m.put("parkour_ghost_on", "<aqua>Geist an.");
        m.put("parkour_ghost_off", "<gray>Geist aus.");
        m.put("emote_premium", "<red>Dieses Emote gibt es ab <gold>Premium</gold><red>. <gray>(/rankshop)");
        m.put("emote_cooldown", "<red>Warte noch <white>{seconds}s</white><red>, bevor du wieder ein Emote machst.");
        m.put("emote_unknown", "<red>Unbekanntes Emote. <gray>/emote für die Liste");
        m.put("duel_kit_deleted", "<gray>Kit <white>{name}</white> <gray>gelöscht.");
        m.put("duel_kit_rename", "<gold>Schreib den neuen Kit-Namen in den Chat <gray>(max. 24 Zeichen):");
        m.put("duel_kit_renamed", "<green>Kit umbenannt in <white>{name}</white><green>.");
        m.put("duel_kit_active", "<green>Aktives Kit: <white>{name}</white> <gray>– damit kämpfst du bei „Eigenes Kit“.");
        m.put("duel_kit_saved", "<green>Kit gespeichert! <gray>Wähle beim Herausfordern <gold>Eigenes Kit</gold><gray>. <red><click:run_command:'/duel kit leave'>[Verlassen]</click>");
        m.put("duel_kit_reset", "<gray>Standard-Kit geladen.");
        m.put("duel_kit_zone_border", "<red>Bleib in der Kit-Schmiede. <gray>(/duel kit leave zum Verlassen)");
        m.put("duel_kitzone_set", "<green>Kit-Schmiede gesetzt <gray>(Amboss links, Zaubertisch rechts vor dir).");
        m.put("duel_no_teleport", "<red>Im Duell nicht möglich. <gray>Aufgeben: <white>/duel leave");
        m.put("duel_teleport_failed", "<red>Teleport in die Arena fehlgeschlagen – Duell abgebrochen.");
        m.put("duel_request", "<white>{name}</white> <gray>fordert dich zum <red>Duell</red> <gray>heraus! <dark_gray>(</dark_gray><gray>Kit: {kit}<dark_gray>)</dark_gray> <green><click:run_command:'/duel accept {name}'><hover:show_text:'Annehmen'>[Annehmen]</hover></click></green> <red><click:run_command:'/duel deny {name}'><hover:show_text:'Ablehnen'>[Ablehnen]</hover></click></red>");
        m.put("duel_no_request", "<red>Keine Duell-Anfrage von <white>{name}</white><red>.");
        m.put("duel_busy", "<red><white>{name}</white> <red>ist gerade beschäftigt.");
        m.put("duel_no_arena", "<red>Keine freie Duell-Arena. <gray>(/setduel <Arena> <1|2>)");
        m.put("duel_start", "<gray>Duell gegen <white>{name}</white> <gray>beginnt!");
        m.put("duel_start_ranked", "<gradient:#c471ed:#f64f59><b>Ranked</b></gradient> <gray>gegen <white>{name}</white> <dark_gray>(</dark_gray><gray>{elo} Elo<dark_gray>)</dark_gray> <gray>beginnt!");
        m.put("duel_elo", "<gray>Elo: <white>{elo}</white> <dark_gray>(</dark_gray>{delta}<dark_gray>)</dark_gray> <dark_gray>·</dark_gray> {tier}");
        m.put("duel_eliminated", "<white>{name}</white> <gray>ist raus!");
        m.put("duel_spectate_dead", "<gray>Du bist raus – du schaust deinem Team zu. <dark_gray>(/duel leave)");
        m.put("duel_spectate_start", "<aqua>Du schaust zu: <white>{name}</white> <dark_gray>· <gray>/duel leave zum Verlassen");
        m.put("duel_spectate_end", "<gray>Das Duell ist vorbei – Sieger: <green>{name}");
        m.put("duel_spectate_none", "<white>{name}</white> <red>kämpft gerade nicht.");
        m.put("duel_queue_join", "<green>Du bist in der Warteschlange für {mode}<green>. <gray>Elo: <white>{elo}</white> <dark_gray>· <gray>/duel leave");
        m.put("duel_queue_leave", "<gray>Warteschlange {mode} <gray>verlassen.");
        m.put("duel_party_need_leader", "<red>Du musst Leader einer Party sein. <gray>(/party)");
        m.put("duel_party_target_none", "<white>{name}</white> <red>ist in keiner anderen Party.");
        m.put("duel_party_sent", "<gray>Party-Duell an <white>{name}</white><gray>s Party gesendet.");
        m.put("duel_party_request", "<white>{name}</white><gray>s Party ({size} Spieler) fordert eure Party zum <red>Duell</red> <gray>heraus! <dark_gray>(</dark_gray><gray>Kit: {kit}<dark_gray>)</dark_gray> <green><click:run_command:'/duel party accept {name}'><hover:show_text:'Annehmen'>[Annehmen]</hover></click>");
        m.put("duel_kit_code", "<gray>Kit-Code für <white>{name}</white><gray>: <gold><click:copy_to_clipboard:'{code}'><hover:show_text:'Kopieren'>{code}</hover></click></gold> <dark_gray>(klicken zum Kopieren)</dark_gray> <gray>– einlösen mit <white>/duel kit code {code}");
        m.put("duel_kit_code_prompt", "<aqua>Schreib den Kit-Code in den Chat:");
        m.put("duel_kit_code_invalid", "<red>Diesen Kit-Code gibt es nicht.");
        m.put("duel_kit_code_full", "<red>Alle deine Kit-Plätze sind voll – lösche erst eins.");
        m.put("duel_kit_code_redeemed", "<green>Kit <white>{name}</white> <green>auf Platz {slot} übernommen!");
        m.put("turnier_open", "<gold><b>TURNIER</b></gold> <white>{name}</white> <gray>– Anmeldung offen!{time} <dark_gray>·</dark_gray> <gray>{modes} <click:run_command:'/turnier join {name}'><hover:show_text:'Anmelden'><green><b>[Anmelden]</b></green></hover></click>");
        m.put("turnier_time", " Start: <yellow>{clock} Uhr</yellow>");
        m.put("turnier_soon", "<gold>{name}</gold> <gray>startet in <yellow>{minutes} Min.</yellow> <click:run_command:'/turnier server'><hover:show_text:'Verbinden'><green><b>[Zum Turnier-Server]</b></green></hover></click>");
        m.put("turnier_start", "<gold>{name}</gold> <gray>startet mit <white>{count}</white> Spielern! <click:run_command:'/turnier server'><hover:show_text:'Verbinden'><green><b>[Zuschauen]</b></green></hover></click>");
        m.put("turnier_start_auto", "<gold>{name}</gold> <gray>beginnt – du wirst in <yellow>{seconds}s</yellow> zum Turnier-Server gebracht.");
        m.put("turnier_start_member", "<gold>{name}</gold> <gray>läuft und du bist dabei! <click:run_command:'/turnier server'><hover:show_text:'Verbinden'><green><b>[Zum Turnier-Server]</b></green></hover></click>");
        m.put("turnier_start_subtitle", "<gray>Das Turnier beginnt!");
        m.put("turnier_finished", "<gold><b>TURNIERSIEG:</b></gold> <white>{input}</white> <gray>gewinnt <gold>{name}</gold>!");
        m.put("turnier_sending", "<gray>Deine Anmeldung für <white>{name}</white> wird übermittelt …");
        m.put("turnier_leaving", "<gray>Du wirst von <white>{name}</white> abgemeldet …");
        m.put("turnier_joined", "<green>Du bist für <white>{name}</white> angemeldet!");
        m.put("turnier_joined_team", "<green>Du bist für <white>{name}</white> angemeldet! <gray>Team gründen oder beitreten: <click:run_command:'/turnier server'><hover:show_text:'Verbinden'><green><b>[Zum Turnier-Server]</b></green></hover></click> <dark_gray>(sonst wirst du zugeteilt)");
        m.put("turnier_left", "<gray>Du bist von <white>{name}</white> abgemeldet.");
        m.put("turnier_unconfirmed", "<yellow>Der Turnier-Server antwortet gerade nicht. <gray>Dein Wunsch ist gespeichert und wird übernommen, sobald er wieder da ist.");
        m.put("turnier_failed", "<red>Das hat nicht geklappt – das Turnier ist voll oder die Anmeldung geschlossen.");
        m.put("turnier_closed", "<red>Gerade ist keine passende Anmeldung offen.");
        m.put("turnier_already", "<gray>Du bist für <white>{name}</white> schon angemeldet.");
        m.put("turnier_full", "<red>Das Turnier ist voll.");
        m.put("turnier_not_member", "<red>Du bist bei keinem Turnier angemeldet.");
        m.put("turnier_no_leave", "<red>Das Turnier läuft schon. Wende dich an die Turnierleitung.");
        m.put("turnier_wait", "<gray>Einen Moment – deine letzte Anfrage läuft noch.");
        m.put("turnier_joined_pickteam", "<green>Du bist für <white>{name}</white> angemeldet! <gray>Such dir ein Team, sonst wirst du zugeteilt. <click:run_command:'/turnier team'><green><b>[Teams]</b></green></click>");
        m.put("turnier_no_teams", "<red>Dieses Turnier wird einzeln gespielt.");
        m.put("turnier_team_none", "<red>Du bist in keinem Team.");
        m.put("turnier_team_already", "<red>Du bist schon in einem Team. <gray>Verlasse es zuerst mit <white>/turnier team leave</white>.");
        m.put("turnier_team_name", "<red>Der Teamname braucht 2–24 Zeichen (Buchstaben, Zahlen, Leerzeichen).");
        m.put("turnier_team_taken", "<red>Das Team <white>{name}</white> gibt es schon.");
        m.put("turnier_team_max", "<red>Es gibt schon die maximale Anzahl an Teams.");
        m.put("turnier_team_unknown", "<red>Dieses Team gibt es nicht.");
        m.put("turnier_team_full", "<red>Das Team <white>{name}</white> ist voll.");
        m.put("turnier_team_howto", "<gray>Schreib <white>/turnier team create</white> und deinen Teamnamen. <click:suggest_command:'/turnier team create '><green><b>[Eingeben]</b></green></click>");
        m.put("turnier_team_sending", "<gray>Einen Moment, das Team wird aktualisiert …");
        m.put("turnier_team_created", "<green>Team <white>{name}</white> gegründet! <gray>Freunde treten mit <white>/turnier team join {name}</white> bei.");
        m.put("turnier_team_joined", "<green>Du bist jetzt im Team <white>{name}</white>!");
        m.put("turnier_team_left", "<gray>Du hast dein Team verlassen und bleibst angemeldet.");
        m.put("turnier_team_failed", "<red>Das hat nicht geklappt. <gray>Das Team ist voll, der Name vergeben oder der Turnier-Server antwortet nicht.");
        m.put("turnier_tip_open", "<gold>Tippspiel:</gold> <gray>Wer gewinnt <white>{name}</white>? <click:run_command:'/turnier tipp'><green><b>[Tippen]</b></green></click>");
        m.put("turnier_tip_closed", "<red>Gerade kannst du auf kein Turnier tippen.");
        m.put("turnier_tip_saved", "<green>Dein Tipp: <white>{name}</white>. <gray>Liegst du richtig, bekommst du {reward}<gray>.");
        m.put("turnier_tip_right", "<gold><b>RICHTIG GETIPPT!</b></gold> <gray>Du kanntest den Sieger von <white>{name}</white>: {reward}");
        m.put("turnier_tip_wrong", "<gray>Dein Tipp für <white>{name}</white> war leider falsch.");
        m.put("quickplay_connect", "<green>Los geht’s: {game} <dark_gray>·</dark_gray> <gray>{count} Spieler online");
        m.put("quickplay_none", "<red>Gerade ist kein Spielmodus erreichbar.");
        m.put("title_set", "<green>Du trägst jetzt den Titel {name}<green>.");
        m.put("title_removed", "<gray>Du trägst den Titel {name} <gray>nicht mehr.");
        m.put("referral_info", "<gold><b>FREUNDE WERBEN</b></gold><newline><gray>Neue Spieler geben <white>/werben {player}</white> ein. Nach {hours} Stunden Spielzeit bekommst du {reward}<gray>.<newline><gray>Geworben: <white>{count}</white> <dark_gray>·</dark_gray> <gray>belohnt: <green>{done}");
        m.put("referral_set", "<green>Danke! <white>{name}</white> hat dich geworben. <gray>Nach {hours} Stunden Spielzeit bekommt ihr beide eine Belohnung.");
        m.put("referral_notice", "<green><white>{name}</white> hat dich als Werber angegeben! <gray>Nach {hours} Stunden Spielzeit bekommt ihr beide eine Belohnung.");
        m.put("referral_reward_new", "<gold>Willkommens-Belohnung</gold> <gray>(geworben von <white>{name}</white>): {reward}");
        m.put("referral_reward_referrer", "<gold>Werbe-Belohnung</gold> <gray>für <white>{name}</white>: {reward}");
        m.put("referral_too_old", "<red>Nur neue Spieler (unter {hours} Stunden Spielzeit) können einen Werber angeben.");
        m.put("referral_self", "<red>Du kannst dich nicht selbst werben.");
        m.put("referral_unknown", "<red>Der Spieler <white>{name}</white> war noch nie hier.");
        m.put("referral_same_address", "<red>Ihr spielt über denselben Anschluss – das zählt nicht als Werbung.");
        m.put("referral_already", "<red>Du hast schon einen Werber angegeben.");
        m.put("referral_circle", "<red>Du hast <white>{name}</white> selbst geworben.");
        m.put("referral_limit", "<red><white>{name}</white> hat schon die maximale Anzahl an Freunden geworben.");
        m.put("turnier_none", "<gray>Das Turnier-System ist gerade nicht erreichbar.");
        m.put("turnier_only_server", "<white>/turnier {input}</white> <gray>geht nur auf dem Turnier-Server. <click:run_command:'/turnier server'><hover:show_text:'Verbinden'><green><b>[Verbinden]</b></green></hover></click>");
        m.put("tournament_open", "<gold><b>DUELL-TURNIER!</b></gold> <gray>Kit: {kit} <dark_gray>·</dark_gray> <gray>Preis: <yellow>{prize} Coins</yellow> <dark_gray>·</dark_gray> <gray>Anmeldung {seconds}s <green><click:run_command:'/duel turnier join'><hover:show_text:'Mitmachen'>[Mitmachen]</hover></click>");
        m.put("tournament_reminder", "<gold>Duell-Turnier</gold> <gray>startet in {seconds}s! <green><click:run_command:'/duel turnier join'><hover:show_text:'Mitmachen'>[Mitmachen]</hover></click>");
        m.put("tournament_joined", "<green>Du bist im Duell-Turnier! <gray>({count} Spieler)");
        m.put("tournament_left", "<gray>Du hast dich vom Turnier abgemeldet.");
        m.put("tournament_closed", "<red>Gerade ist keine Turnier-Anmeldung offen.");
        m.put("tournament_running", "<red>Es läuft schon ein Turnier.");
        m.put("tournament_too_few", "<red>Turnier abgesagt – zu wenige Spieler (mind. {min}).");
        m.put("tournament_cancelled_admin", "<red>Das Turnier wurde abgebrochen.");
        m.put("tournament_bye", "<gray>Freilos – du bist automatisch in der nächsten Runde.");
        m.put("tournament_round", "<gold>Turnier:</gold> <white>{round}</white> <gray>({left} Spieler) – gleich geht's los!");
        m.put("tournament_winner", "<gold><b>TURNIERSIEGER:</b></gold> <white>{name}</white> <gray>gewinnt <yellow>{prize} Coins</yellow><gray>!");
        m.put("duel_win", "<green><b>ꜱɪᴇɢ!</b> <gray>Du hast das Duell gegen <white>{name}</white> <gray>gewonnen. <yellow>+{coins} Coins");
        m.put("duel_lose", "<red><b>ɴɪᴇᴅᴇʀʟᴀɢᴇ</b> <gray>– <white>{name}</white> <gray>hat das Duell gewonnen.");
        m.put("duel_arena_set", "<green>Duell-Arena <white>{arena}</white> <green>Spawn {pos} gesetzt.");
        m.put("duel_arena_removed", "<red>Duell-Arena <white>{arena}</white> <red>entfernt.");
        m.put("duel_generated", "<green>{count} Duell-Arenen wurden in der Welt <white>{world}</white> <green>gebaut.");
        m.put("duel_not_in", "<red>Du bist in keinem Duell.");
        // ---- Brettspiele
        m.put("board_request_sent", "<gray>Einladung zu <white>{game}</white> <gray>an <white>{name}</white> <gray>gesendet.");
        m.put("board_request", "<white>{name}</white> <gray>lädt dich zu <yellow>{game}</yellow> <gray>ein! <green><click:run_command:'/{cmd} accept {name}'><hover:show_text:'Annehmen'>[Spielen]</hover></click></green> <red><click:run_command:'/{cmd} deny {name}'><hover:show_text:'Ablehnen'>[Ablehnen]</hover></click></red>");
        m.put("board_no_request", "<red>Keine Einladung von <white>{name}</white><red>.");
        m.put("board_win", "<green><b>ɢᴇᴡᴏɴɴᴇɴ!</b> <gray>Du hast <white>{game}</white> <gray>gegen <white>{name}</white> <gray>gewonnen. <yellow>+{coins} Coins");
        m.put("board_lose", "<gray>Du hast <white>{game}</white> <gray>gegen <white>{name}</white> <gray>verloren.");
        m.put("board_draw", "<gray>Unentschieden in <white>{game}</white> <gray>gegen <white>{name}</white><gray>.");
        m.put("board_forfeit", "<white>{name}</white> <gray>hat aufgegeben.");
        // ---- Saison, Kisten, Booster, Votes
        m.put("season_tier", "<gradient:#f7971e:#ffd200><b>ꜱᴀɪꜱᴏɴ</b></gradient> <gray>Stufe <gold>{tier}</gold> <gray>erreicht! Belohnung im Saison-Pass abholen.");
        m.put("season_claimed", "<gray>Belohnung abgeholt: {reward}");
        m.put("season_premium_bought", "<gold>Premium-Spur freigeschaltet!</gold> <gray>Viel Spaß mit den Extra-Belohnungen.");
        m.put("season_not_enough", "<red>Dir fehlen <yellow>{missing} Coins</yellow><red>.");
        m.put("season_over", "<red>Diese Saison ist beendet.");
        m.put("crate_no_key", "<red>Du hast keinen Schlüssel für diese Kiste.");
        m.put("crate_bought", "<gray>Schlüssel gekauft: <white>{crate}</white> <dark_gray>(</dark_gray><yellow>-{price} Coins</yellow><dark_gray>)");
        m.put("crate_win", "<gray>Gewonnen: {rarity} <white>{item}</white>");
        m.put("crate_duplicate", "<gray>Schon im Besitz – umgewandelt in <yellow>{coins} Coins</yellow><gray>.");
        m.put("crate_legendary", "{i_gem} <white>{name}</white> <gray>hat <gold><b>ʟᴇɢᴇɴᴅäʀ</b></gold> <white>{item}</white> <gray>aus einer Kiste gezogen!");
        m.put("crate_set", "<green>Kisten-Station gesetzt.");
        m.put("crate_removed", "<red>Kisten-Station entfernt.");
        m.put("booster_started", "{i_gem} <gold><b>ʙᴏᴏꜱᴛᴇʀ!</b></gold> <white>{owner}</white> <gray>hat einen <yellow>{multiplier}× {type}</yellow><gray>-Booster für <white>{minutes} Minuten</white> <gray>aktiviert!");
        m.put("booster_active", "<gray>Aktive Booster: {boosters}");
        m.put("booster_none", "<gray>Gerade ist kein Booster aktiv.");
        m.put("booster_no_token", "<red>Du hast keinen solchen Booster.");
        m.put("vote_links", "<gray>Vote für uns und erhalte Belohnungen: {links}");
        m.put("vote_thanks", "<green>Danke fürs Voten! <gray>Belohnung: {reward}");
        m.put("vote_streak", "<gray>Vote-Serie: <yellow>{days} Tag(e)</yellow> <dark_gray>·</dark_gray> <gray>noch {next} bis zum Bonus");
        m.put("vote_streak_bonus", "<gold><b>{days} Tage Vote-Serie!</b> <gray>Bonus: {reward}");
        m.put("achievement_unlocked", "<gold>🏆 Erfolg freigeschaltet: {name} <dark_gray>·</dark_gray> <gray>{reward}");
        m.put("achievement_broadcast", "<gold>🏆 <white>{player}</white> <gray>hat den seltenen Erfolg {name} <gray>freigeschaltet!");
        m.put("vote_broadcast", "<white>{name}</white> <gray>hat gevotet und Belohnungen erhalten! <yellow><click:run_command:'/vote'><hover:show_text:'Vote-Links'>[/vote]</hover></click>");
        m.put("afk_now", "<gray>Du bist jetzt <yellow>AFK</yellow><gray> – Keks-Produktion und Spielzeit-XP sind pausiert.");
        m.put("afk_back", "<gray>Willkommen zurück! Keks-Produktion läuft wieder.");
        m.put("cookie_autoclicker", "<red>Autoklicker erkannt – der Riesen-Keks ist für dich 60 Sekunden gesperrt.");
        m.put("clan_color_set", "<gray>Clan-Farbe geändert: <dark_gray>[</dark_gray>{tag}<dark_gray>]");
        m.put("clan_color_invalid", "<red>Unbekannte Farbe. <gray>Möglich: <white>{colors}</white> <dark_gray>(</dark_gray><gray>Hex wie #00c6ff mit Premium-Rang<dark_gray>)");
        m.put("clan_invites_disabled", "<white>{name}</white> <red>nimmt keine Clan-Einladungen an.");
        m.put("friend_jump_disabled", "<white>{name}</white> <red>möchte nicht, dass man nachspringt.");
        m.put("crate_game_win", "<gray>Gewinn für <white>{game}</white><gray>: {item} <dark_gray>(</dark_gray><gray>wird beim nächsten Betreten automatisch gutgeschrieben<dark_gray>)");
        m.put("game_rewards_claimed", "{i_gem} <green>{count} Belohnung(en) aus der Lobby-Kiste gutgeschrieben!");
        m.put("present_found", "<red>🎁</red> <green>Geschenk gefunden! <white>{found}<gray>/<white>{total} <dark_gray>»</dark_gray> {reward}");
        m.put("present_already", "<gray>Dieses Geschenk hast du schon. <dark_gray>(</dark_gray><white>{found}<gray>/<white>{total}<dark_gray>)");
        m.put("present_all", "<gold><b>ALLE GESCHENKE GEFUNDEN!</b> <dark_gray>»</dark_gray> {reward}");
        m.put("present_all_broadcast", "<red>🎁</red> <white>{name}</white> <gray>hat <gold>alle Geschenke</gold> <gray>in der Lobby gefunden!");
        m.put("present_status", "<red>🎁</red> <gray>Geschenkesuche: <white>{found}<gray>/<white>{total} <gray>gefunden. <dark_gray>|</dark_gray> <gray>Alle: {reward}");
        m.put("present_admin_help", "<gray>/geschenke add <dark_gray>(an deiner Position)</dark_gray> · remove <dark_gray>(nächstes)</dark_gray> · clear · list");
        m.put("present_added", "<green>Geschenk #{index} gesetzt.");
        m.put("present_removed", "<gray>Geschenk entfernt.");
        m.put("present_none_near", "<red>Kein Geschenk in der Nähe.");
        m.put("present_cleared", "<gray>Alle Geschenke entfernt.");
        m.put("present_list", "<gray>Geschenke: <white>{list}");
        m.put("parkour_tp", "<gray>Viel Glück beim {course}<gray>! <dark_gray>(</dark_gray><gray>Druckplatte = Start<dark_gray>)");
        m.put("mapsetup_done", "<green>Map-Setup abgeschlossen: <white>{steps}");
        m.put("mapsetup_wrong_map", "<red>Diese Welt ist nicht die Winter-Lobby (kein Diamantblock bei -180 37 843). <gray>Stell dich in die richtige Welt.");
        m.put("cookies_given", "<gray>{name} <dark_gray>»</dark_gray> {i_cookie} <gold>{amount} Kekse</gold> <dark_gray>(</dark_gray><gray>jetzt <white>{total}</white><dark_gray>)");
        m.put("cookies_received", "<gray>Du hast {i_cookie} <gold>{amount} Kekse</gold> <gray>erhalten.");
        m.put("cookie_info", "{i_cookie} <gold><b>ᴄᴏᴏᴋɪᴇ ᴄʟɪᴄᴋᴇʀ</b></gold> <dark_gray>»</dark_gray> <white>{name}</white>"
                + "<newline><dark_gray> » </dark_gray><gray>Kekse: <gold>{cookies}"
                + "<newline><dark_gray> » </dark_gray><gray>Pro Klick: <white>{per_click}</white> <dark_gray>|</dark_gray> <gray>Pro Sekunde: <white>{per_second}"
                + "<newline><dark_gray> » </dark_gray><gray>Insgesamt gebacken: <white>{baked}"
                + "<newline><dark_gray> » </dark_gray><gray>Upgrades: <white>{upgrades}"
                + "<newline><dark_gray> » </dark_gray><gray>Kek-Rang: {kek} <dark_gray>|</dark_gray> <gray>Platz <yellow>#{place}");
        m.put("advent_open", "{i_gem} <red><b>ᴀᴅᴠᴇɴᴛꜱᴋᴀʟᴇɴᴅᴇʀ</b></red> <gray>Türchen <white>{day}</white><gray>: {reward}");
        m.put("advent_reminder", "{i_gem} <gray>Dein <red>Adventskalender</red><gray>-Türchen <white>{day}</white> <gray>wartet! <yellow><click:run_command:'/advent'><hover:show_text:'Öffnen'>[Öffnen]</hover></click>");
        m.put("advent_closed", "<red>Der Adventskalender ist nur vom 1. bis 24. Dezember geöffnet.");
        m.put("cookie_set", "<green>Der Riesen-Keks wurde gesetzt.");
        m.put("cookie_removed", "<red>Der Riesen-Keks wurde entfernt.");
        m.put("cookie_actionbar", "{i_cookie} <gold>{cookies} Kekse</gold> <dark_gray>|</dark_gray> <gray>+{per_second}/s <dark_gray>|</dark_gray> <yellow>Sneak + Klick: Upgrades");
        m.put("kek_unlocked", "<gradient:#c79081:#ffd27f><b>ᴋᴇᴋ!</b></gradient> <gray>Du hast den <gradient:#c79081:#ffd27f><b>Kek-Rang</b></gradient> <gray>freigeschaltet! <dark_gray>(</dark_gray><gold>+{boost}% Kekse</gold><dark_gray>)");
        m.put("kek_broadcast", "{i_cookie} <white>{name}</white> <gray>ist jetzt ein <gradient:#c79081:#ffd27f><b>KEK</b></gradient><gray>! Respekt.");
        m.put("kek_join", "{i_cookie} <gray>Ein <gradient:#c79081:#ffd27f><b>Kek</b></gradient> <gray>betritt die Lobby: <white>{name}");
        m.put("kek_already", "<gray>Du bist bereits ein <gradient:#c79081:#ffd27f><b>Kek</b></gradient><gray>.");
        m.put("cookie_bought", "<gray>Gekauft: <white>{upgrade}</white> <dark_gray>(</dark_gray><gold>{amount}×</gold><dark_gray>)");
        m.put("cookie_not_enough", "<red>Dir fehlen <gold>{missing} Kekse</gold><red>.");
        m.put("cookie_golden", "<gold><b>ɢᴏʟᴅᴇɴᴇʀ ᴋᴇᴋꜱ!</b></gold> <gray>+<gold>{cookies} Kekse");
        m.put("cookie_sold", "<gray>Du hast <gold>{cookies} Kekse</gold> <gray>gegen {i_coin} <yellow>{coins} Coins</yellow> <gray>getauscht.");
        m.put("cookie_sell_limit", "<red>Tageslimit erreicht – morgen kannst du wieder Kekse tauschen.");
        m.put("rankshop_not_enough", "<red>Dir fehlen <white>{missing} Coins</white> für {rank}<red>.");
        m.put("rankshop_no_luckperms", "<red>Der Rang-Shop braucht LuckPerms auf diesem Server.");
        m.put("rankshop_failed", "<red>Der Rang konnte nicht vergeben werden – deine Coins wurden zurückgebucht.");
        m.put("rankshop_bought", "<green>Glückwunsch! <gray>Du hast jetzt {rank} <gray>({days}).");
        m.put("rankshop_broadcast", "<gold>✦ <white>{name}</white> <gray>hat sich {rank} <gray>gekauft! <gold>✦");
        m.put("rankshop_disabled", "<red>Der Rang-Shop ist deaktiviert.");
        m.put("setupranks_done", "<green>{count} LuckPerms-Befehle ausgeführt. <gray>Ränge: Owner, Leitung, Admin, Developer, Sr-Mod, Moderator, Supporter, Builder, Content, YouTuber, Kek, Legende, Elite, Premium+, Premium, VIP");
        m.put("game_offline", "<red>Aktuell ist kein <white>{game}</white><red>-Server erreichbar.");
        m.put("lobby_switch_same", "<red>Du bist bereits auf dieser Lobby.");
        m.put("streak", "<gray>Login-Streak: <gold>{streak} Tage</gold> <dark_gray>(</dark_gray><yellow>+{bonus} Bonus-Coins</yellow><dark_gray>)");
        m.put("state_on", "<green>aktiviert");
        m.put("state_off", "<red>deaktiviert");
        return m;
    }
}
