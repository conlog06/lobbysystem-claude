package de.crafterteam.lobbysystem;

import de.crafterteam.lobbysystem.api.CoinAPI;
import de.crafterteam.lobbysystem.api.LobbySystemAPI;
import de.crafterteam.lobbysystem.command.LicenseCommand;
import de.crafterteam.lobbysystem.command.SocialCommands;
import de.crafterteam.lobbysystem.pack.ResourcePackManager;
import de.crafterteam.lobbysystem.social.ClanManager;
import de.crafterteam.lobbysystem.social.FriendManager;
import de.crafterteam.lobbysystem.social.Messenger;
import de.crafterteam.lobbysystem.social.PartyManager;
import de.crafterteam.lobbysystem.social.ServerRegistry;
import de.crafterteam.lobbysystem.storage.CoinService;
import org.bukkit.plugin.ServicePriority;
import de.crafterteam.lobbysystem.command.LobbyCommands;
import de.crafterteam.lobbysystem.config.ConfigManager;
import de.crafterteam.lobbysystem.cosmetics.CosmeticManager;
import de.crafterteam.lobbysystem.display.BarManager;
import de.crafterteam.lobbysystem.display.SidebarManager;
import de.crafterteam.lobbysystem.gui.MenuListener;
import de.crafterteam.lobbysystem.license.LicenseManager;
import de.crafterteam.lobbysystem.lobby.LobbyListener;
import de.crafterteam.lobbysystem.lobby.LobbyManager;
import de.crafterteam.lobbysystem.npc.NpcManager;
import de.crafterteam.lobbysystem.storage.Database;
import de.crafterteam.lobbysystem.storage.PlayerDataManager;
import de.crafterteam.lobbysystem.util.Keys;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

/**
 * LobbySystem für Paper 1.21.10 – 26.3
 * Owner & Lizenzen: SujucDerBreite
 */
public final class LobbySystem extends JavaPlugin {

    private ConfigManager configs;
    private LicenseManager licenses;
    private Database database;
    private PlayerDataManager data;
    private LobbyManager lobby;
    private SidebarManager sidebar;
    private BarManager bars;
    private CosmeticManager cosmetics;
    private NpcManager npcs;
    private CoinService coins;
    private Messenger messenger;
    private FriendManager friends;
    private PartyManager parties;
    private ClanManager clans;
    private ServerRegistry servers;
    private ResourcePackManager pack;
    private de.crafterteam.lobbysystem.display.LeaderboardManager leaderboards;
    private de.crafterteam.lobbysystem.lobby.SitListener sit;
    private de.crafterteam.lobbysystem.proxy.ProxyBridge proxy;
    private de.crafterteam.lobbysystem.storage.GameStatsService gameStats;
    private de.crafterteam.lobbysystem.progression.LevelManager levels;
    private de.crafterteam.lobbysystem.progression.CookieManager cookies;
    private de.crafterteam.lobbysystem.progression.CookieWorld cookieWorld;
    private de.crafterteam.lobbysystem.lobby.ParkourManager parkour;
    private de.crafterteam.lobbysystem.progression.AchievementManager achievements;
    private de.crafterteam.lobbysystem.progression.WeeklyManager weekly;
    private de.crafterteam.lobbysystem.progression.SeasonManager season;
    private de.crafterteam.lobbysystem.progression.CrateManager crates;
    private de.crafterteam.lobbysystem.progression.CrateWorld crateWorld;
    private de.crafterteam.lobbysystem.progression.BoosterManager boosters;
    private de.crafterteam.lobbysystem.lobby.CombatManager combat;
    private de.crafterteam.lobbysystem.lobby.EmoteManager emotes;
    private de.crafterteam.lobbysystem.lobby.DuelQueue duelQueue;
    private de.crafterteam.lobbysystem.event.EventManager events;
    private de.crafterteam.lobbysystem.progression.RankedSeason ranked;
    private de.crafterteam.lobbysystem.web.WebServer web;
    private de.crafterteam.lobbysystem.minigame.MiniGameManager minigames;
    private de.crafterteam.lobbysystem.social.DiscordReward discord;
    private de.crafterteam.lobbysystem.lobby.DuelTournament tournament;
    private de.crafterteam.lobbysystem.turnier.TurnierService turnier;
    private de.crafterteam.lobbysystem.network.NetworkStore networkStore;
    private de.crafterteam.lobbysystem.network.NetworkPack networkPack;
    private de.crafterteam.lobbysystem.update.VersionReport versions;
    private de.crafterteam.lobbysystem.lobby.QuickPlay quickPlay;
    private de.crafterteam.lobbysystem.progression.ReferralManager referrals;
    private de.crafterteam.lobbysystem.update.AutoUpdater updater;
    private de.crafterteam.lobbysystem.lobby.Tutorial tutorial;
    private de.crafterteam.lobbysystem.lobby.DuelArenaGenerator duelArenas;
    private de.crafterteam.lobbysystem.lobby.AfkTracker afk;
    private de.crafterteam.lobbysystem.lobby.BoardGameInvites boardGames;
    private de.crafterteam.lobbysystem.npc.GameNpcManager gameNpcs;
    private de.crafterteam.lobbysystem.progression.VoteListener votes;
    private de.crafterteam.lobbysystem.progression.AdventManager advent;
    private de.crafterteam.lobbysystem.progression.PresentHunt presents;
    private boolean started;

    @Override
    public void onEnable() {
        Keys.init(this);
        configs = new ConfigManager(this);
        configs.loadAll();

        licenses = new LicenseManager(this);
        if (!licenses.check(configs.cfg().license)) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        database = new Database(this, configs.cfg().mysql);
        try {
            database.connect();
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Keine Verbindung zur Datenbank (" + (database.isMySql() ? "MySQL" : "SQLite")
                    + ") – bitte config.json prüfen!", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getLogger().info("Datenbank verbunden: " + (database.isMySql() ? "MySQL" : "SQLite (lokal)"));

        boolean lobbyMode = lobbyMode();
        data = new PlayerDataManager(this, database);
        coins = new CoinService(this);
        gameStats = new de.crafterteam.lobbysystem.storage.GameStatsService(this);
        messenger = new Messenger(this);
        proxy = new de.crafterteam.lobbysystem.proxy.ProxyBridge(this);
        proxy.start();
        friends = new FriendManager(this);
        parties = new PartyManager(this);
        clans = new ClanManager(this);
        servers = new ServerRegistry(this);
        networkStore = new de.crafterteam.lobbysystem.network.NetworkStore(this);
        networkPack = new de.crafterteam.lobbysystem.network.NetworkPack(this);
        versions = new de.crafterteam.lobbysystem.update.VersionReport(this);
        levels = new de.crafterteam.lobbysystem.progression.LevelManager(this);
        boosters = new de.crafterteam.lobbysystem.progression.BoosterManager(this);
        season = new de.crafterteam.lobbysystem.progression.SeasonManager(this);
        crates = new de.crafterteam.lobbysystem.progression.CrateManager(this);
        cookies = new de.crafterteam.lobbysystem.progression.CookieManager(this);
        weekly = new de.crafterteam.lobbysystem.progression.WeeklyManager(this);
        achievements = new de.crafterteam.lobbysystem.progression.AchievementManager(this);
        pack = new ResourcePackManager(this);
        lobby = new LobbyManager(this);
        sidebar = new SidebarManager(this);

        var pm = getServer().getPluginManager();
        pm.registerEvents(new MenuListener(), this);
        getServer().getMessenger().registerOutgoingPluginChannel(this, LobbyManager.BUNGEE_CHANNEL);
        LobbyCommands commands = new LobbyCommands(this);
        SocialCommands social = new SocialCommands(this);
        for (String cmd : new String[]{"friend", "party", "clan"}) register(cmd, social);
        for (String cmd : new String[]{"lobbysystem", "pay", "level", "lobbyswitcher", "rankshop"}) register(cmd, commands);
        register("license", new LicenseCommand(this));

        if (lobbyMode) {
            pack.start();
            bars = new BarManager(this);
            cosmetics = new CosmeticManager(this);
            npcs = new NpcManager(this);
            leaderboards = new de.crafterteam.lobbysystem.display.LeaderboardManager(this);
            sit = new de.crafterteam.lobbysystem.lobby.SitListener(this);
            pm.registerEvents(new LobbyListener(this), this);
            pm.registerEvents(cosmetics, this);
            pm.registerEvents(npcs, this);
            pm.registerEvents(pack, this);
            pm.registerEvents(leaderboards, this);
            pm.registerEvents(sit, this);
            cookieWorld = new de.crafterteam.lobbysystem.progression.CookieWorld(this);
            pm.registerEvents(cookieWorld, this);
            // 2.13: Spielmodus-NPCs, PvP/Duelle, Brettspiele, Kisten-Station, Votes
            combat = new de.crafterteam.lobbysystem.lobby.CombatManager(this);
            pm.registerEvents(combat, this);
            duelQueue = new de.crafterteam.lobbysystem.lobby.DuelQueue(this);
            tournament = new de.crafterteam.lobbysystem.lobby.DuelTournament(this);
            duelArenas = new de.crafterteam.lobbysystem.lobby.DuelArenaGenerator(this);
            try {
                duelArenas.startup();
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "Duell-Arenen konnten nicht vorbereitet werden", e);
            }
            afk = new de.crafterteam.lobbysystem.lobby.AfkTracker(this);
            pm.registerEvents(afk, this);
            boardGames = new de.crafterteam.lobbysystem.lobby.BoardGameInvites(this);
            crateWorld = new de.crafterteam.lobbysystem.progression.CrateWorld(this);
            pm.registerEvents(crateWorld, this);
            try {
                gameNpcs = new de.crafterteam.lobbysystem.npc.GameNpcManager(this);
                pm.registerEvents(gameNpcs, this);
            } catch (Throwable t) {
                gameNpcs = null;
                getLogger().warning("Spielmodus-NPCs benötigen Paper 1.21.9+ (Mannequin): " + t.getMessage());
            }
            advent = new de.crafterteam.lobbysystem.progression.AdventManager(this);
            presents = new de.crafterteam.lobbysystem.progression.PresentHunt(this);
            pm.registerEvents(presents, this);
            votes = new de.crafterteam.lobbysystem.progression.VoteListener(this);
            if (configs.cfg().votes.enabled && pm.getPlugin("Votifier") != null) votes.register();
            pm.registerEvents(cosmetics.pets(), this);
            emotes = new de.crafterteam.lobbysystem.lobby.EmoteManager(this);
            pm.registerEvents(emotes, this);
            register("emote", emotes);
            register("profil", emotes);
            if (configs.cfg().minigames.enabled && duelArenas != null) {
                minigames = new de.crafterteam.lobbysystem.minigame.MiniGameManager(this);
                pm.registerEvents(minigames, this);
                register("minigame", minigames);
            }
            turnier = new de.crafterteam.lobbysystem.turnier.TurnierService(this);
            // liegt das Turnier-Plugin selbst auf der Lobby, gehört ihm der Befehl /turnier
            if (configs.cfg().turnier.enabled && pm.getPlugin("Turnier") == null)
                Bukkit.getCommandMap().register("lobbysystem", new de.crafterteam.lobbysystem.turnier.TurnierCommand(this));
            quickPlay = new de.crafterteam.lobbysystem.lobby.QuickPlay(this);
            register("schnell", quickPlay);
            referrals = new de.crafterteam.lobbysystem.progression.ReferralManager(this);
            register("werben", referrals);
            events = new de.crafterteam.lobbysystem.event.EventManager(this);
            register("event", events);
            ranked = new de.crafterteam.lobbysystem.progression.RankedSeason(this);
            web = new de.crafterteam.lobbysystem.web.WebServer(this);
            web.start();
            pm.registerEvents(new de.crafterteam.lobbysystem.command.AliasFix(this), this);
            discord = new de.crafterteam.lobbysystem.social.DiscordReward(this);
            tutorial = new de.crafterteam.lobbysystem.lobby.Tutorial(this);
            pm.registerEvents(tutorial, this);
            register("tutorial", tutorial);
            if (configs.cfg().parkour.enabled) {
                parkour = new de.crafterteam.lobbysystem.lobby.ParkourManager(this);
                // Winter-Parkour einmalig um Level erweitern (wenn die Welt geladen ist)
                Bukkit.getScheduler().runTaskLater(this, () -> safe("Parkour-Level", parkour::autoLevels), 100L);
                pm.registerEvents(parkour, this);
                register("parkour", parkour);
            }
            for (String cmd : new String[]{"build", "lobbycoins", "setreward", "setsettings", "setspawn", "setwarp", "warp", "spawn",
                    "tpcoord", "setleaderboard", "cookie", "setcookie", "minigames", "season", "crates", "setcrate",
                    "setgamenpc", "duel", "setduel", "tictactoe", "viergewinnt", "booster", "vote", "givecookies", "advent", "geschenke", "quests"}) {
                register(cmd, commands);
            }
        } else {
            // Spielserver: nur Brücke (Coins, Freunde/Party/Clan, Online-Status, Stats-API)
            pack.applyIcons();
            networkPack.loadAndInject();
            pack.startGameMode();
            pm.registerEvents(pack, this);
            servers.state(de.crafterteam.lobbysystem.api.GameAPI.WAITING);
            servers.game(configs.cfg().proxyServerName.replaceAll("[-_ ]?\\d+$", "").toLowerCase());
            pm.registerEvents(new de.crafterteam.lobbysystem.lobby.GameModeListener(this), this);
            register("lobbycoins", commands);
            getLogger().info("Modus: GAME – LobbySystem läuft als Brücke (Spielmodus: " + servers.game() + ").");
        }

        updater = new de.crafterteam.lobbysystem.update.AutoUpdater(this);
        updater.start();

        // ---- API für andere Plugins
        getServer().getServicesManager().register(CoinAPI.class, coins, this, ServicePriority.Normal);
        getServer().getServicesManager().register(de.crafterteam.lobbysystem.api.GameAPI.class, gameStats, this, ServicePriority.Normal);
        LobbySystemAPI.init(coins, new LobbySystemAPI.SocialAPI() {
            @Override
            public java.util.Optional<String> clanTag(java.util.UUID uuid) {
                return clans.cached(uuid).map(ClanManager.Clan::tag);
            }

            @Override
            public java.util.Optional<String> clanName(java.util.UUID uuid) {
                return clans.cached(uuid).map(ClanManager.Clan::name);
            }

            @Override
            public int[] friendCount(java.util.UUID uuid) {
                return friends.count(uuid);
            }

            @Override
            public String rankName(Player player) {
                return sidebar.rank(player).name;
            }

            @Override
            public int level(Player player) {
                return levels.level(player);
            }
        }, gameStats);
        if (pm.getPlugin("PlaceholderAPI") != null) {
            try {
                new de.crafterteam.lobbysystem.hook.LobbyPlaceholders(this).register();
                getLogger().info("PlaceholderAPI-Expansion registriert (%lobbysystem_...%).");
            } catch (Throwable t) {
                getLogger().warning("PlaceholderAPI-Hook fehlgeschlagen: " + t.getMessage());
            }
        }
        if (configs.cfg().integrations.vault && pm.getPlugin("Vault") != null) {
            try {
                de.crafterteam.lobbysystem.hook.VaultEconomy.register(this);
            } catch (Throwable t) {
                getLogger().warning("Vault-Hook fehlgeschlagen: " + t.getMessage());
            }
        }
        if (configs.cfg().integrations.luckPermsRanks) {
            getLogger().info(pm.getPlugin("LuckPerms") != null ? "Ränge kommen aus LuckPerms." : "luckPermsRanks aktiv, aber LuckPerms fehlt – nutze ranks.json.");
        }

        if (lobbyMode) applyWorldRules();
        startTasks(lobbyMode);

        // Reload-sicher: bereits verbundene Spieler übernehmen
        for (Player p : Bukkit.getOnlinePlayers()) {
            data.preloadAsync(p, () -> {
                if (lobbyMode) initPlayer(p, false);
                data.presence(p.getUniqueId(), configs.cfg().proxyServerName);
                clans.refresh(p.getUniqueId());
                friends.refreshCount(p.getUniqueId());
            });
        }
        if (lobbyMode) npcs.cleanup();
        started = true;
        getLogger().info("LobbySystem v" + getPluginMeta().getVersion() + " gestartet (Paper 1.21.10 – 26.3, Modus: "
                + (lobbyMode ? "LOBBY" : "GAME") + ").");
    }

    /** Leichter Schneefall um jeden Spieler (clientseitig, nur für ihn sichtbar). */
    private void ambience() {
        var a = configs.cfg().ambience;
        if (!a.snow || a.snowDensity <= 0) return;
        String duelWorld = configs.cfg().duels.world;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().getName().equals(duelWorld) || !configs.cfg().protection.noWeather && p.getWorld().hasStorm()) continue;
            p.spawnParticle(org.bukkit.Particle.SNOWFLAKE, p.getLocation().add(0, 6, 0), a.snowDensity * 4, 8, 2, 8, 0.01);
        }
    }

    public de.crafterteam.lobbysystem.progression.PresentHunt presents() {
        return presents;
    }

    public de.crafterteam.lobbysystem.progression.AdventManager advent() {
        return advent;
    }

    public boolean lobbyMode() {
        return !"game".equalsIgnoreCase(configs.cfg().mode);
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd == null) return;
        cmd.setExecutor(executor);
        cmd.setTabCompleter(executor);
    }

    private void applyWorldRules() {
        for (World w : Bukkit.getWorlds()) {
            if (configs.cfg().protection.noWeather) {
                w.setStorm(false);
                w.setThundering(false);
            }
        }
    }

    private void startTasks(boolean lobbyMode) {
        if (lobbyMode) {
            // jede Sekunde: Scoreboard, Tab, Bossbar, Actionbar, Cookie-Produktion
            Bukkit.getScheduler().runTaskTimer(this, () -> {
                safe("Scoreboard & Tab", sidebar::tick);
                safe("Bossbar/Actionbar", bars::tick);
                safe("Cookie-Produktion", cookies::second);
                safe("Riesen-Keks (Sekunde)", cookieWorld::second);
                if (afk != null) safe("AFK", () -> {
                    for (Player p : Bukkit.getOnlinePlayers()) afk.check(p);
                });
                safe("Ambience", this::ambience);
                if (presents != null) safe("Geschenke", presents::second);
                if (events != null) safe("Events", events::second);
                if (turnier != null) safe("Turnier", turnier::second);
                // Duell-Welt: immer Tag (ohne GameRules – versionssicher)
                if (configs.cfg().duels.enabled) {
                    World dw = Bukkit.getWorld(configs.cfg().duels.world);
                    if (dw != null && dw.getTime() > 12000) dw.setTime(6000);
                }
                if (gameNpcs != null && Bukkit.getCurrentTick() % 40 < 20) safe("Spielmodus-NPC-Hologramme", gameNpcs::update);
                if (configs.cfg().protection.alwaysDay) {
                    for (World w : Bukkit.getWorlds()) w.setTime(6000);
                }
            }, 20L, 20L);
            // jeden Tick: EIN gemeinsamer Task für Ballone/Partikel, Riesen-Keks, Kisten-Station & NPC-Blicke
            Bukkit.getScheduler().runTaskTimer(this, () -> {
                int t = Bukkit.getCurrentTick();
                safe("Cosmetics", cosmetics::tick);
                safe("Riesen-Keks", cookieWorld::tick);
                safe("Kisten-Station", crateWorld::tick);
                if (gameNpcs != null && t % 5 == 0) safe("Spielmodus-NPCs", gameNpcs::look);
            }, 1L, 1L);
            // alle 2 Sekunden: NPCs prüfen, alle 5 Sekunden: Bestenlisten-Hologramme
            Bukkit.getScheduler().runTaskTimer(this, () -> safe("NPCs", npcs::tick), 40L, 40L);
            Bukkit.getScheduler().runTaskTimer(this, () -> safe("Bestenlisten (Spawn)", leaderboards::tick), 100L, 100L);
            long lbTicks = Math.max(10, configs.cfg().leaderboards.updateSeconds) * 20L;
            Bukkit.getScheduler().runTaskTimer(this, () -> safe("Bestenlisten (Laden)", leaderboards::refresh), 60L, lbTicks);
        }
        // jede Minute: Spielzeit, Level-XP, Freunde-Zähler, Clan-Cache, Party-Aufräumen
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) data.get(p).addPlaytime(60);
            if (lobbyMode) {
                levels.minute();
                safe("Quests (Tageswechsel)", weekly::minute);
                if (ranked != null) safe("Ranked-Saison", ranked::minute);
                if (referrals != null) safe("Freunde werben", referrals::minute);
            }
            friends.refreshAll();
            clans.refreshAll();
            parties.cleanup();
        }, 1200L, 1200L);
        // Plugin-Versionen für /lobbysystem versionen
        Bukkit.getScheduler().runTaskTimer(this, versions::report, 200L, 1200L);
        // alle 10 Sekunden: Server-Heartbeat (Lobby-Switcher, Navigator, Online-Status)
        servers.heartbeat();
        Bukkit.getScheduler().runTaskTimer(this, servers::heartbeat, 200L, 200L);
        // alle 30 Sekunden: Booster (auf allen Servern geteilt)
        boosters.refresh();
        Bukkit.getScheduler().runTaskTimer(this, boosters::refresh, 600L, 600L);
        // alle 30 Sekunden: Spieler nachladen, bei denen die Datenbank beim Login nicht erreichbar war
        Bukkit.getScheduler().runTaskTimer(this, data::retryIncomplete, 600L, 600L);
        // alle 5 Minuten: Autosave
        Bukkit.getScheduler().runTaskTimer(this, data::saveAll, 6000L, 6000L);
    }

    /** Ein Fehler in einem Teilsystem darf nicht den ganzen Tick-Task stoppen. */
    private final java.util.Set<String> loggedErrors = new java.util.HashSet<>();

    /** Laufzeit-Messung der Lobby-Tasks: Name → {Summe ns, Aufrufe, Max ns} (für /lobbysystem perf) */
    private final java.util.Map<String, long[]> perf = new java.util.concurrent.ConcurrentHashMap<>();
    private long perfSince = System.currentTimeMillis();
    private long lastSlowWarn;

    private void safe(String name, Runnable r) {
        long start = System.nanoTime();
        try {
            r.run();
        } catch (Exception e) {
            if (loggedErrors.add(name)) getLogger().log(Level.WARNING, "Fehler im Tick (" + name + ")", e);
        } finally {
            long dt = System.nanoTime() - start;
            long[] a = perf.computeIfAbsent(name, k -> new long[3]);
            a[0] += dt;
            a[1]++;
            if (dt > a[2]) a[2] = dt;
            // einzelner Ausreißer über 50 ms → höchstens alle 5 Minuten in die Konsole
            if (dt > 50_000_000L && System.currentTimeMillis() - lastSlowWarn > 300_000L) {
                lastSlowWarn = System.currentTimeMillis();
                getLogger().warning("Langsamer Lobby-Task: " + name + " brauchte " + (dt / 1_000_000L) + " ms (Details: /lobbysystem perf)");
            }
        }
    }

    /** Messwerte seit dem letzten Zurücksetzen, teuerste zuerst */
    public java.util.List<String> perfReport(boolean reset) {
        long secs = Math.max(1, (System.currentTimeMillis() - perfSince) / 1000);
        java.util.List<java.util.Map.Entry<String, long[]>> list = new java.util.ArrayList<>(perf.entrySet());
        list.sort((x, y) -> Long.compare(y.getValue()[0], x.getValue()[0]));
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add("<gray>Messzeit: <white>" + secs + "s</white> <dark_gray>·</dark_gray> <gray>TPS: <white>"
                + String.format(java.util.Locale.ROOT, "%.1f", Math.min(20, Bukkit.getTPS()[0])) + " <dark_gray>·</dark_gray> <gray>Tick-Ø: <white>"
                + String.format(java.util.Locale.ROOT, "%.1f ms", Bukkit.getAverageTickTime()));
        for (var e : list) {
            long[] a = e.getValue();
            double perTick = a[0] / 1_000_000.0 / (secs * 20.0);
            String col = perTick > 2 ? "<red>" : perTick > 0.5 ? "<yellow>" : "<green>";
            out.add("<dark_gray>»</dark_gray> <white>" + e.getKey() + "</white> " + col
                    + String.format(java.util.Locale.ROOT, "%.3f ms/Tick", perTick) + " <dark_gray>·</dark_gray> <gray>max "
                    + String.format(java.util.Locale.ROOT, "%.1f ms", a[2] / 1_000_000.0) + " <dark_gray>(" + a[1] + "×)");
        }
        if (reset) {
            perf.clear();
            perfSince = System.currentTimeMillis();
        }
        return out;
    }

    /** Spieler komplett einrichten (Join oder Reload). */
    public void initPlayer(Player p, boolean teleport) {
        lobby.setup(p, teleport);
        weekly.join(p);
        // Erfolge kurz nach dem Join prüfen (Daten & Stats geladen)
        getServer().getScheduler().runTaskLater(this, () -> {
            if (p.isOnline() && achievements != null) achievements.check(p);
        }, 100L);
        if (votes != null) votes.join(p);
        if (advent != null) advent.join(p);
        if (events != null) events.join(p);
        if (turnier != null) turnier.join(p);
        if (ranked != null) ranked.join(p);
        if (referrals != null) referrals.join(p);
        sidebar.create(p);
        bars.show(p);
        lobby.updateVisibility();
    }

    public void reload() {
        configs.loadAll();
        de.crafterteam.lobbysystem.util.Text.clearCache();
        if (!lobbyMode()) {
            pack.applyIcons();
            return;
        }
        cosmetics.reload();
        leaderboards.despawnAll();
        cookieWorld.despawn();
        crateWorld.despawn();
        if (gameNpcs != null) gameNpcs.despawnAll();
        leaderboards.refresh();
        bars.reload();
        pack.start();
        if (web != null) web.start();
        applyWorldRules();
        npcs.despawnAll();
        npcs.tick();
        for (Player p : Bukkit.getOnlinePlayers()) {
            lobby.giveHotbar(p);
            cosmetics.apply(p);
            sidebar.create(p);
        }
        lobby.updateVisibility();
    }

    @Override
    public void onDisable() {
        if (!started) {
            if (database != null) database.shutdown();
            return;
        }
        Bukkit.getScheduler().cancelTasks(this);
        if (parkour != null) parkour.shutdown();
        if (events != null) events.shutdown();
        if (web != null) web.stop();
        if (emotes != null) emotes.shutdown();
        if (minigames != null) minigames.shutdown();
        if (tutorial != null) tutorial.shutdown();
        if (cosmetics != null) cosmetics.shutdown();
        if (npcs != null) npcs.despawnAll();
        if (leaderboards != null) leaderboards.despawnAll();
        if (cookieWorld != null) cookieWorld.despawn();
        if (crateWorld != null) crateWorld.despawn();
        if (gameNpcs != null) gameNpcs.despawnAll();
        if (combat != null) combat.shutdown();
        if (sit != null) sit.shutdown();
        if (bars != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                bars.hide(p);
                cosmetics.clear(p);
                if (lobby.isBuilding(p)) lobby.toggleBuild(p);
            }
        }
        pack.stop();
        getServer().getServicesManager().unregisterAll(this);
        data.saveAllBlocking();
        servers.shutdown();
        database.shutdown();
    }

    // ---------------------------------------------------------------- Zugriff

    public ConfigManager configs() {
        return configs;
    }

    public LicenseManager licenses() {
        return licenses;
    }

    public Database database() {
        return database;
    }

    public PlayerDataManager data() {
        return data;
    }

    public LobbyManager lobby() {
        return lobby;
    }

    public SidebarManager sidebar() {
        return sidebar;
    }

    public de.crafterteam.lobbysystem.event.EventManager events() {
        return events;
    }

    public de.crafterteam.lobbysystem.progression.RankedSeason ranked() {
        return ranked;
    }

    public BarManager bars() {
        return bars;
    }

    public CosmeticManager cosmetics() {
        return cosmetics;
    }

    public NpcManager npcs() {
        return npcs;
    }

    public CoinService coins() {
        return coins;
    }

    public Messenger messenger() {
        return messenger;
    }

    public de.crafterteam.lobbysystem.proxy.ProxyBridge proxy() {
        return proxy;
    }

    public FriendManager friends() {
        return friends;
    }

    public PartyManager parties() {
        return parties;
    }

    public ClanManager clans() {
        return clans;
    }

    public ServerRegistry servers() {
        return servers;
    }

    public de.crafterteam.lobbysystem.display.LeaderboardManager leaderboards() {
        return leaderboards;
    }

    public de.crafterteam.lobbysystem.progression.LevelManager levels() {
        return levels;
    }

    public de.crafterteam.lobbysystem.lobby.ParkourManager parkour() {
        return parkour;
    }

    public de.crafterteam.lobbysystem.progression.AchievementManager achievements() {
        return achievements;
    }

    public de.crafterteam.lobbysystem.progression.WeeklyManager weekly() {
        return weekly;
    }

    public de.crafterteam.lobbysystem.progression.SeasonManager season() {
        return season;
    }

    public de.crafterteam.lobbysystem.progression.CrateManager crates() {
        return crates;
    }

    public de.crafterteam.lobbysystem.progression.CrateWorld crateWorld() {
        return crateWorld;
    }

    public de.crafterteam.lobbysystem.progression.BoosterManager boosters() {
        return boosters;
    }

    public de.crafterteam.lobbysystem.lobby.DuelArenaGenerator duelArenas() {
        return duelArenas;
    }

    public de.crafterteam.lobbysystem.lobby.AfkTracker afk() {
        return afk;
    }

    public de.crafterteam.lobbysystem.lobby.Tutorial tutorial() {
        return tutorial;
    }

    public de.crafterteam.lobbysystem.update.AutoUpdater updater() {
        return updater;
    }

    public de.crafterteam.lobbysystem.social.DiscordReward discord() {
        return discord;
    }

    public de.crafterteam.lobbysystem.minigame.MiniGameManager minigames() {
        return minigames;
    }

    public de.crafterteam.lobbysystem.lobby.DuelQueue duelQueue() {
        return duelQueue;
    }

    public de.crafterteam.lobbysystem.network.NetworkStore networkStore() {
        return networkStore;
    }

    public de.crafterteam.lobbysystem.network.NetworkPack networkPack() {
        return networkPack;
    }

    public de.crafterteam.lobbysystem.update.VersionReport versions() {
        return versions;
    }

    /** null im Modus "game" */
    public de.crafterteam.lobbysystem.lobby.QuickPlay quickPlay() {
        return quickPlay;
    }

    /** null im Modus "game" */
    public de.crafterteam.lobbysystem.progression.ReferralManager referrals() {
        return referrals;
    }

    /** Verbindung zum Turnier-System (eigener Server); null im Modus "game" */
    public de.crafterteam.lobbysystem.turnier.TurnierService turnier() {
        return turnier;
    }

    public de.crafterteam.lobbysystem.lobby.DuelTournament tournament() {
        return tournament;
    }

    public de.crafterteam.lobbysystem.lobby.EmoteManager emotes() {
        return emotes;
    }

    public de.crafterteam.lobbysystem.lobby.CombatManager combat() {
        return combat;
    }

    public de.crafterteam.lobbysystem.lobby.BoardGameInvites boardGames() {
        return boardGames;
    }

    public de.crafterteam.lobbysystem.npc.GameNpcManager gameNpcs() {
        return gameNpcs;
    }

    public de.crafterteam.lobbysystem.progression.CookieWorld cookieWorld() {
        return cookieWorld;
    }

    public de.crafterteam.lobbysystem.progression.CookieManager cookies() {
        return cookies;
    }

    public de.crafterteam.lobbysystem.storage.GameStatsService gameStats() {
        return gameStats;
    }

    public ResourcePackManager pack() {
        return pack;
    }
}
