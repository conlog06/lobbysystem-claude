package de.crafterteam.lobbysystem.turnier;

import com.google.gson.JsonObject;
import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.social.ServerRegistry;
import de.crafterteam.lobbysystem.util.Text;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Verbindung zum Turnier-System (conlog06/turnier-ct) über die gemeinsame Datenbank: Stand der Turniere,
 * An-/Abmeldung aus der Lobby, Ansagen und Verbinden zum Turnier-Server.
 * Läuft ohne Turnier-Plugin auf der Lobby; fehlen die Tabellen, bleibt alles still.
 */
public final class TurnierService {

    /** Zeile der ewigen Bestenliste */
    public record AllTime(String name, int wins, int podiums, int points, int tournaments) {
    }

    public record Records(AllTime own, List<AllTime> top) {
    }

    public enum Request {
        JOIN("@join"), LEAVE("@leave"), TEAM_CREATE("@team-create"), TEAM_JOIN("@team-join"), TEAM_LEAVE("@team-leave");

        final String id;

        Request(String id) {
            this.id = id;
        }
    }

    private record Pending(String tournament, Request type, String team, long until) {
        boolean done(TurnierInfo t, String uuid) {
            TurnierInfo.Entry own = t.teamOf(uuid);
            return switch (type) {
                case JOIN -> t.member(uuid);
                case LEAVE -> !t.member(uuid);
                case TEAM_CREATE, TEAM_JOIN -> own != null && own.name().equalsIgnoreCase(team);
                case TEAM_LEAVE -> own == null;
            };
        }
    }

    /** gleiche Regel wie im Turnier-Plugin */
    private static final java.util.regex.Pattern TEAM_NAME = java.util.regex.Pattern.compile("[\\wäöüÄÖÜß .#\\-]{2,24}");

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM. HH:mm");
    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    /** Ältere Turniere interessieren die Lobby nicht mehr */
    private static final long MAX_AGE = 30L * 24 * 3600_000L;

    private final LobbySystem plugin;
    private final Map<UUID, Pending> pending = new HashMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private final Set<String> reminded = new HashSet<>();
    private final Map<String, Long> lastReminder = new HashMap<>();
    /** nur im Datenbank-Thread */
    private final Map<String, TurnierInfo> cache = new HashMap<>();

    private Map<String, TurnierInfo> tournaments = new LinkedHashMap<>();
    private boolean loaded, loading;
    private volatile boolean available;
    private long nextLoad;
    private final TurnierTips tips;
    private final TurnierPodium podium;

    public TurnierService(LobbySystem plugin) {
        this.plugin = plugin;
        this.tips = new TurnierTips(plugin, this);
        this.podium = new TurnierPodium(plugin);
    }

    public TurnierTips tips() {
        return tips;
    }

    public TurnierPodium podium() {
        return podium;
    }

    private PluginConfig.Turnier cfg() {
        return plugin.configs().cfg().turnier;
    }

    /** Tabellenname, evtl. in einer anderen Datenbank (config: turnier.database) */
    public String table(String name) {
        String db = cfg().database;
        return db == null || !db.matches("[A-Za-z0-9_$-]+") ? name : "`" + db + "`." + name;
    }

    /** Turnier-Tabellen gefunden */
    public boolean available() {
        return available && cfg().enabled;
    }

    // ---------------------------------------------------------------- Laden

    /** Jede Sekunde (Haupt-Thread). */
    public void second() {
        if (!cfg().enabled) return;
        long now = System.currentTimeMillis();
        if (!loading && now >= nextLoad) load();
        if (loaded) reminders(now);
    }

    private void load() {
        loading = true;
        String table = table("turnier_tournaments");
        plugin.database().submit(con -> {
            long since = System.currentTimeMillis() - MAX_AGE;
            Map<String, Long> stamps = new LinkedHashMap<>();
            try (PreparedStatement ps = con.prepareStatement("select id, updated from " + table + " where updated > ? order by updated desc")) {
                ps.setLong(1, since);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) stamps.put(rs.getString(1), rs.getLong(2));
                }
            } catch (SQLException e) {
                return null; // Turnier-System (noch) nicht eingerichtet
            }
            cache.keySet().retainAll(stamps.keySet());
            Map<String, TurnierInfo> out = new LinkedHashMap<>();
            for (Map.Entry<String, Long> e : stamps.entrySet()) {
                TurnierInfo info = cache.get(e.getKey());
                if (info == null || info.updated != e.getValue()) {
                    info = null;
                    // nur geänderte Turniere neu lesen
                    try (PreparedStatement ps = con.prepareStatement("select data, updated from " + table + " where id = ?")) {
                        ps.setString(1, e.getKey());
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) info = TurnierInfo.read(rs.getString(1), rs.getLong(2));
                        }
                    }
                    if (info == null) continue;
                    cache.put(e.getKey(), info);
                }
                out.put(info.id, info);
            }
            return out;
        }).whenComplete((map, error) -> {
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                loading = false;
                // Tabellen fehlen → jede Minute schauen; kurzer Datenbank-Aussetzer → gleich wieder
                if (map != null || !loaded) available = map != null;
                long wait = map == null ? (loaded ? 10_000L : 60_000L) : pending.isEmpty() ? Math.max(3, cfg().pollSeconds) * 1000L : 2000L;
                nextLoad = System.currentTimeMillis() + wait;
                if (map != null) apply(map);
            });
        });
    }

    private void apply(Map<String, TurnierInfo> now) {
        Map<String, TurnierInfo> before = tournaments;
        tournaments = now;
        boolean first = !loaded;
        loaded = true;
        checkPending();
        podium.update(now.values());
        if (first) {
            // nach einem Neustart nichts doppelt ansagen
            for (TurnierInfo t : now.values()) lastReminder.put(t.id, System.currentTimeMillis());
            return;
        }
        for (TurnierInfo t : now.values()) {
            TurnierInfo old = before.get(t.id);
            String was = old == null ? "" : old.state;
            if (was.equals(t.state)) continue;
            if (t.open()) opened(t);
            else if (t.running() && old != null) started(t);
            else if (t.finished() && "RUNNING".equals(was)) finished(t);
        }
        lastReminder.keySet().retainAll(now.keySet());
    }

    // ---------------------------------------------------------------- Ansagen

    private void opened(TurnierInfo t) {
        lastReminder.put(t.id, System.currentTimeMillis());
        if (!cfg().announce) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (busy(p)) continue;
            plugin.configs().send(p, "turnier_open", "name", t.name, "modes", modes(t), "id", t.id, "time", startText(p, t));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.2f);
        }
    }

    private void started(TurnierInfo t) {
        List<Player> move = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (t.member(p.getUniqueId().toString())) {
                boolean auto = cfg().autoConnect && !busy(p);
                plugin.configs().send(p, auto ? "turnier_start_auto" : "turnier_start_member", "name", t.name,
                        "seconds", Integer.toString(Math.max(1, cfg().autoConnectSeconds)));
                p.showTitle(Title.title(Text.parse("<gold><b>" + Text.escape(t.name)),
                        Text.parse(plugin.configs().raw(p, "turnier_start_subtitle"))));
                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 1f, 1f);
                if (auto) move.add(p);
            } else if (cfg().announce && !busy(p)) {
                plugin.configs().send(p, "turnier_start", "name", t.name, "count", Integer.toString(t.players));
            }
        }
        if (cfg().tips) for (Player p : Bukkit.getOnlinePlayers())
            if (!t.member(p.getUniqueId().toString()) && !busy(p)) plugin.configs().send(p, "turnier_tip_open", "name", t.name);
        if (move.isEmpty()) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Player p : move) if (p.isOnline() && !busy(p)) connect(p, t);
        }, Math.max(1, cfg().autoConnectSeconds) * 20L);
    }

    private void finished(TurnierInfo t) {
        for (Player p : Bukkit.getOnlinePlayers()) tips.settle(p);
        if (!cfg().announce || t.winner == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!busy(p)) plugin.configs().send(p, "turnier_finished", "name", t.name, "input", t.winner);
        }
    }

    private void reminders(long now) {
        for (TurnierInfo t : tournaments.values()) {
            if (!t.open()) continue;
            if (t.startAt > now) {
                long left = (t.startAt - now) / 1000;
                for (int mark : new int[]{300, 60}) {
                    if (left > mark || left <= mark - 15 || !reminded.add(t.id + ":" + t.startAt + ":" + mark)) continue;
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (t.member(p.getUniqueId().toString())) {
                            plugin.configs().send(p, "turnier_soon", "name", t.name, "minutes", Integer.toString(mark / 60));
                            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1f);
                        }
                    }
                }
            }
            if (!cfg().announce || cfg().reminderMinutes <= 0 || t.full()) continue;
            if (now - lastReminder.getOrDefault(t.id, 0L) < cfg().reminderMinutes * 60_000L) continue;
            lastReminder.put(t.id, now);
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (busy(p) || t.member(p.getUniqueId().toString())) continue;
                plugin.configs().send(p, "turnier_open", "name", t.name, "modes", modes(t), "id", t.id, "time", startText(p, t));
            }
        }
    }

    /** Beim Betreten der Lobby: Hinweis auf das eigene laufende oder ein offenes Turnier. */
    public void join(Player p) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !available()) return;
            tips.settle(p);
            String uuid = p.getUniqueId().toString();
            for (TurnierInfo t : tournaments.values()) {
                if (t.running() && t.stillIn(uuid)) {
                    plugin.configs().send(p, "turnier_start_member", "name", t.name);
                    return;
                }
            }
            if (!cfg().announce) return;
            for (TurnierInfo t : tournaments.values()) {
                if (t.open() && !t.member(uuid) && !t.full()) {
                    plugin.configs().send(p, "turnier_open", "name", t.name, "modes", modes(t), "id", t.id, "time", startText(p, t));
                    return;
                }
            }
        }, 80L);
    }

    public void quit(Player p) {
        pending.remove(p.getUniqueId());
        cooldown.remove(p.getUniqueId());
    }

    private boolean busy(Player p) {
        return (plugin.combat() != null && plugin.combat().inDuel(p)) || (plugin.minigames() != null && plugin.minigames().playing(p));
    }

    // ---------------------------------------------------------------- An- und Abmelden

    /** Meldet an – der Turnier-Server prüft und trägt ein (Tabelle turnier_reports, "@join"). */
    public void signup(Player p, TurnierInfo t) {
        request(p, t, Request.JOIN, null);
    }

    public void leave(Player p, TurnierInfo t) {
        request(p, t, Request.LEAVE, null);
    }

    public void team(Player p, TurnierInfo t, Request type, String team) {
        request(p, t, type, team);
    }

    /** Meldung, warum die Team-Aktion nicht geht, oder null */
    private static String teamProblem(TurnierInfo t, String uuid, Request type, String team) {
        if (!t.team) return "turnier_no_teams";
        TurnierInfo.Entry own = t.teamOf(uuid);
        if (type == Request.TEAM_LEAVE) return own == null ? "turnier_team_none" : null;
        if (own != null) return "turnier_team_already";
        if (!t.member(uuid) && t.full()) return "turnier_full";
        TurnierInfo.Entry target = null;
        for (TurnierInfo.Entry e : t.entries) if (e.name().equalsIgnoreCase(team)) target = e;
        if (type == Request.TEAM_CREATE) {
            if (!TEAM_NAME.matcher(team).matches() || team.isBlank()) return "turnier_team_name";
            return target != null ? "turnier_team_taken" : t.entries.size() >= t.max ? "turnier_team_max" : null;
        }
        return target == null ? "turnier_team_unknown" : target.members().size() >= t.teamSize ? "turnier_team_full" : null;
    }

    private void request(Player p, TurnierInfo t, Request type, String team) {
        boolean join = type == Request.JOIN, teams = type.id.startsWith("@team-");
        var c = plugin.configs();
        String uuid = p.getUniqueId().toString();
        if (!t.open()) {
            c.send(p, "turnier_closed");
            return;
        }
        if (join && t.member(uuid)) {
            c.send(p, "turnier_already", "name", t.name);
            return;
        }
        if (join && t.full()) {
            c.send(p, "turnier_full");
            return;
        }
        String problem = teams ? teamProblem(t, uuid, type, team) : null;
        if (problem != null) {
            c.send(p, problem, "name", team == null ? "" : team);
            return;
        }
        if (type == Request.LEAVE && !t.member(uuid)) {
            c.send(p, "turnier_not_member");
            return;
        }
        long now = System.currentTimeMillis();
        if (pending.containsKey(p.getUniqueId()) || now - cooldown.getOrDefault(p.getUniqueId(), 0L) < 3000L) {
            c.send(p, "turnier_wait");
            return;
        }
        cooldown.put(p.getUniqueId(), now);
        pending.put(p.getUniqueId(), new Pending(t.id, type, team, now + 15_000L));
        JsonObject payload = new JsonObject();
        payload.addProperty("uuid", uuid);
        payload.addProperty("name", p.getName());
        if (team != null) payload.addProperty("team", team);
        String table = table("turnier_reports");
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("insert into " + table
                    + " (id, tournament_id, session_id, payload, created, processed) values (?, ?, ?, ?, ?, 0)")) {
                ps.setString(1, UUID.randomUUID().toString());
                ps.setString(2, t.id);
                ps.setString(3, type.id);
                ps.setString(4, payload.toString());
                ps.setLong(5, now);
                ps.executeUpdate();
            }
            return null;
        });
        c.send(p, teams ? "turnier_team_sending" : join ? "turnier_sending" : "turnier_leaving", "name", t.name);
        nextLoad = Math.min(nextLoad, now + 2000L);
    }

    private void checkPending() {
        long now = System.currentTimeMillis();
        for (UUID id : new ArrayList<>(pending.keySet())) {
            Pending request = pending.get(id);
            Player p = Bukkit.getPlayer(id);
            TurnierInfo t = tournaments.get(request.tournament());
            if (p == null || t == null) {
                pending.remove(id);
                if (p != null) plugin.configs().send(p, "turnier_failed", "name", "");
                continue;
            }
            if (request.done(t, id.toString())) {
                pending.remove(id);
                String key = switch (request.type()) {
                    case JOIN -> t.team ? "turnier_joined_pickteam" : "turnier_joined";
                    case LEAVE -> "turnier_left";
                    case TEAM_CREATE -> "turnier_team_created";
                    case TEAM_JOIN -> "turnier_team_joined";
                    case TEAM_LEAVE -> "turnier_team_left";
                };
                plugin.configs().send(p, key, "name", request.team() == null ? t.name : request.team());
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
            } else if (now > request.until()) {
                pending.remove(id);
                plugin.configs().send(p, t.open() && !t.full() ? (request.type().id.startsWith("@team-") ? "turnier_team_failed" : "turnier_unconfirmed") : "turnier_failed", "name", t.name);
            }
        }
    }

    // ---------------------------------------------------------------- Abfragen

    public Collection<TurnierInfo> all() {
        return tournaments.values();
    }

    public TurnierInfo find(String idOrName) {
        TurnierInfo t = tournaments.get(idOrName);
        if (t != null) return t;
        for (TurnierInfo x : tournaments.values()) if (!"SETUP".equals(x.state) && x.name.equalsIgnoreCase(idOrName)) return x;
        return null;
    }

    /** Einziges/erstes Turnier mit offener Anmeldung */
    public TurnierInfo open() {
        for (TurnierInfo t : tournaments.values()) if (t.open()) return t;
        return null;
    }

    public TurnierInfo running() {
        for (TurnierInfo t : tournaments.values()) if (t.running()) return t;
        return null;
    }

    /** Turnier des Spielers (laufend zuerst) */
    public TurnierInfo of(Player p) {
        String uuid = p.getUniqueId().toString();
        TurnierInfo found = null;
        for (TurnierInfo t : tournaments.values()) {
            if (!t.member(uuid)) continue;
            if (t.running()) return t;
            if (t.open() && found == null) found = t;
        }
        return found;
    }

    /** Großes Turnier läuft oder startet in der nächsten Stunde → das automatische Duell-Turnier der Lobby pausiert. */
    public boolean blocksDuelTournament() {
        if (!available() || !cfg().pauseDuelTournament) return false;
        if (running() != null) return true;
        long now = System.currentTimeMillis();
        for (TurnierInfo t : tournaments.values()) if (t.open() && t.startAt > now && t.startAt - now < 3600_000L) return true;
        return false;
    }

    /** Status für Navigator und NPC */
    public String status() {
        TurnierInfo t = open();
        if (t != null) return "<green>● Anmeldung offen <dark_gray>(</dark_gray><white>" + t.players + "<dark_gray>/</dark_gray>" + t.capacity() + "</white><dark_gray>)</dark_gray>";
        t = running();
        if (t != null) return "<gold>● " + Text.escape(t.name) + " läuft";
        return "<gray>● Gerade kein Turnier";
    }

    public String modes(TurnierInfo t) {
        Set<String> names = new java.util.LinkedHashSet<>();
        for (String m : t.modes) names.add(modeName(m));
        return names.isEmpty() ? "Überraschung" : String.join(", ", names);
    }

    public static String modeName(String id) {
        return switch (id) {
            case "bedwars" -> "BedWars";
            case "skywars" -> "SkyWars";
            case "buildbattle" -> "BuildBattle";
            case "hideandseek" -> "HideAndSeek";
            case "missilewars" -> "MissileWars";
            case "minecraftparty" -> "Minecraft Party";
            case "blockparty" -> "BlockParty";
            default -> id.isEmpty() ? "?" : Text.escape(Character.toUpperCase(id.charAt(0)) + id.substring(1));
        };
    }

    public static String clock(long millis) {
        var at = Instant.ofEpochMilli(millis).atZone(ZONE);
        return at.toLocalDate().equals(java.time.LocalDate.now(ZONE)) ? at.format(TIME) : at.format(DATE);
    }

    private String startText(CommandSender to, TurnierInfo t) {
        return t.startAt <= 0 ? "" : plugin.configs().raw(to, "turnier_time").replace("{clock}", clock(t.startAt));
    }

    /** Eigener Rekord + Top der ewigen Bestenliste */
    public CompletableFuture<Records> records(UUID uuid, int limit) {
        String table = table("turnier_alltime");
        return plugin.database().submit(con -> {
            AllTime own = null;
            List<AllTime> top = new ArrayList<>();
            try {
                try (PreparedStatement ps = con.prepareStatement("select name, wins, podiums, points, tournaments from " + table + " where uuid = ?")) {
                    ps.setString(1, uuid.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) own = row(rs);
                    }
                }
                try (PreparedStatement ps = con.prepareStatement("select name, wins, podiums, points, tournaments from " + table
                        + " order by wins desc, podiums desc, points desc limit ?")) {
                    ps.setInt(1, limit);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) top.add(row(rs));
                    }
                }
            } catch (SQLException e) {
                return new Records(null, List.of());
            }
            return new Records(own, top);
        });
    }

    private static AllTime row(ResultSet rs) throws SQLException {
        return new AllTime(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getInt(5));
    }

    // ---------------------------------------------------------------- Verbinden

    /** Turnier-Server: der des Turniers, sonst der als "turnier" gemeldete, sonst nach Namen. null = keiner online */
    private String server(TurnierInfo t) {
        ServerRegistry.ServerInfo byGame = plugin.servers().byGame("turnier");
        if (t != null && !t.hostServer.isBlank()) {
            // Namen können sich nach dem Setup geändert haben → gemeldeten Server bevorzugen, wenn der alte weg ist
            if (byGame == null || !plugin.servers().match(t.hostServer).isEmpty()) return t.hostServer;
        }
        if (byGame != null) return byGame.name();
        ServerRegistry.ServerInfo best = cfg().server == null || cfg().server.isBlank() ? null : plugin.servers().best(cfg().server);
        return best == null ? null : best.name();
    }

    public void connect(Player p, TurnierInfo t) {
        if (t == null) t = of(p);
        if (t == null) t = running();
        if (t == null) t = open();
        String server = server(t);
        if (server == null) plugin.configs().send(p, "game_offline", "game", "Turnier");
        else plugin.lobby().connect(p, server);
    }
}
