package de.crafterteam.lobbysystem.web;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.gui.EloTopMenu;
import de.crafterteam.lobbysystem.storage.Database;
import de.crafterteam.lobbysystem.turnier.TurnierInfo;
import de.crafterteam.lobbysystem.util.Text;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Statistik-Webseite (nur lesend): Bestenlisten, Spielerprofile und Clans aus der Datenbank.
 * Antworten werden zwischengespeichert und die Zahl gleichzeitiger Abfragen begrenzt, damit Besucher die Lobby nicht bremsen.
 */
public final class WebServer {

    private record Cached(byte[] body, int status, long until) {
    }

    private record Board(String title, String unit, String sql, String arg) {
    }

    private static final int MAX_CACHE = 500;
    private static final Gson GSON = new Gson();

    private final LobbySystem plugin;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private final Semaphore queries = new Semaphore(3);
    private HttpServer server;
    private ExecutorService pool;
    private byte[] page = new byte[0];

    public WebServer(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.Web cfg() {
        return plugin.configs().cfg().web;
    }

    public void start() {
        stop();
        if (!cfg().enabled) return;
        try (InputStream in = plugin.getResource("web/index.html")) {
            if (in == null) throw new IOException("web/index.html fehlt");
            page = in.readAllBytes();
            server = HttpServer.create(new InetSocketAddress(cfg().bind == null || cfg().bind.isBlank() ? "0.0.0.0" : cfg().bind, cfg().port), 0);
            server.createContext("/", this::handle);
            pool = Executors.newFixedThreadPool(4, r -> {
                Thread t = new Thread(r, "LobbySystem-Web");
                t.setDaemon(true);
                return t;
            });
            server.setExecutor(pool);
            server.start();
            plugin.getLogger().info("Statistik-Webseite läuft auf Port " + cfg().port + ".");
        } catch (Exception e) {
            stop();
            plugin.getLogger().log(Level.WARNING, "Statistik-Webseite konnte nicht starten (Port " + cfg().port + " belegt?)", e);
        }
    }

    public void stop() {
        if (server != null) server.stop(0);
        server = null;
        if (pool != null) pool.shutdownNow();
        pool = null;
        cache.clear();
    }

    private void handle(HttpExchange ex) throws IOException {
        try (ex) {
            String path = ex.getRequestURI().getPath();
            if (!ex.getRequestMethod().equals("GET")) send(ex, 405, "text/plain", "405".getBytes(StandardCharsets.UTF_8));
            else if (path.equals("/")) send(ex, 200, "text/html; charset=utf-8", page);
            else if (path.startsWith("/api/")) api(ex, path.substring(5), query(ex.getRequestURI().getRawQuery()));
            else send(ex, 404, "text/plain", "404".getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void send(HttpExchange ex, int status, String type, byte[] body) throws IOException {
        var h = ex.getResponseHeaders();
        h.set("Content-Type", type);
        h.set("X-Content-Type-Options", "nosniff");
        h.set("Referrer-Policy", "no-referrer");
        h.set("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src https://mc-heads.net; connect-src 'self'");
        ex.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) try (OutputStream out = ex.getResponseBody()) {
            out.write(body);
        }
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> m = new HashMap<>();
        if (raw == null || raw.length() > 300) return m;
        for (String part : raw.split("&")) {
            int i = part.indexOf('=');
            if (i <= 0) continue;
            try {
                m.put(part.substring(0, i), URLDecoder.decode(part.substring(i + 1), StandardCharsets.UTF_8));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return m;
    }

    private void api(HttpExchange ex, String what, Map<String, String> q) throws IOException {
        String arg = switch (what) {
            case "top" -> q.getOrDefault("board", "level");
            case "player" -> q.getOrDefault("name", "");
            default -> "";
        };
        boolean valid = switch (what) {
            case "overview", "clans", "tournaments" -> true;
            case "top" -> arg.matches("[a-z0-9_:\\-]{1,48}");
            case "player" -> arg.matches("[A-Za-z0-9_.*\\-]{1,17}");
            default -> false;
        };
        if (!valid) {
            send(ex, 400, "application/json", "{\"error\":\"bad request\"}".getBytes(StandardCharsets.UTF_8));
            return;
        }
        String key = what + "|" + arg.toLowerCase();
        long now = System.currentTimeMillis();
        Cached c = cache.get(key);
        if (c == null || c.until() < now) {
            if (!queries.tryAcquire()) {
                if (c == null) {
                    send(ex, 503, "application/json", "{\"error\":\"busy\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
            } else try {
                Object result = plugin.database().submit(task(what, arg)).get(5, TimeUnit.SECONDS);
                if (cache.size() >= MAX_CACHE) cache.clear();
                c = new Cached((result == null ? "{\"error\":\"not found\"}" : GSON.toJson(result)).getBytes(StandardCharsets.UTF_8),
                        result == null ? 404 : 200, now + Math.max(5, cfg().cacheSeconds) * 1000L);
                cache.put(key, c);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                send(ex, 500, "application/json", "{\"error\":\"database\"}".getBytes(StandardCharsets.UTF_8));
                return;
            } finally {
                queries.release();
            }
        }
        send(ex, c.status(), "application/json; charset=utf-8", c.body());
    }

    private Database.SqlTask<Object> task(String what, String arg) {
        return switch (what) {
            case "overview" -> this::overview;
            case "clans" -> this::clans;
            case "tournaments" -> this::tournaments;
            case "top" -> con -> top(con, arg);
            default -> con -> player(con, arg);
        };
    }

    // ---------------------------------------------------------------- Abfragen

    private static String game(String id) {
        return switch (id) {
            case "duels" -> "Duelle";
            case "duels_tournament" -> "Duell-Turniere";
            case "missilewars" -> "MissileWars";
            case "blockparty" -> "BlockParty";
            case "hideandseek" -> "HideAndSeek";
            case "worldevolution" -> "WorldEvolution";
            case "marioparty" -> "Minecraft Party";
            case "bedwars" -> "BedWars";
            case "skywars" -> "SkyWars";
            case "buildbattle" -> "BuildBattle";
            case "tntrun" -> "TNT-Run";
            case "snowball" -> "Schneeballschlacht";
            case "tictactoe" -> "TicTacToe";
            case "connect4" -> "4 Gewinnt";
            default -> id.isEmpty() ? "?" : Character.toUpperCase(id.charAt(0)) + id.substring(1);
        };
    }

    private Object overview(Connection con) throws SQLException {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("title", cfg().title);
        out.put("players", one(con, "select count(*) from ls_players"));
        out.put("online", one(con, "select count(*) from ls_players where online_server <> ''"));
        out.put("clans", one(con, "select count(*) from ls_clans"));
        out.put("tournaments", plugin.turnier() != null && plugin.turnier().available());
        List<Map<String, String>> boards = new ArrayList<>();
        if (plugin.turnier() != null && plugin.turnier().available()) board(boards, "turnier", "Turniersiege");
        board(boards, "level", "Lobby-Level");
        board(boards, "coins", "Coins");
        board(boards, "playtime", "Spielzeit");
        board(boards, "elo", "Ranked-Elo");
        try (PreparedStatement ps = con.prepareStatement("select distinct course from ls_parkour_times order by course"); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) if (rs.getString(1).matches("[a-z0-9_\\-]{1,32}") && !rs.getString(1).endsWith("_alt")) board(boards, "parkour:" + rs.getString(1), "Parkour " + game(rs.getString(1)));
        }
        try (PreparedStatement ps = con.prepareStatement("select game from ls_game_stats group by game having sum(wins) > 0 order by sum(games) desc"); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) if (rs.getString(1).matches("[a-z0-9_\\-]{1,32}")) board(boards, "wins:" + rs.getString(1), "Siege " + game(rs.getString(1)));
        }
        out.put("boards", boards);
        return out;
    }

    private static void board(List<Map<String, String>> list, String id, String title) {
        list.add(Map.of("id", id, "title", title));
    }

    private Object top(Connection con, String id) throws SQLException {
        int i = id.indexOf(':');
        String kind = i < 0 ? id : id.substring(0, i), arg = i < 0 ? null : id.substring(i + 1);
        Board b = switch (kind) {
            case "turnier" -> plugin.turnier() == null || !plugin.turnier().available() ? null : new Board("Turniersiege", "number",
                    "select uuid, name, wins from " + plugin.turnier().table("turnier_alltime") + " where wins > 0 order by wins desc, podiums desc, points desc limit 50", null);
            case "level" -> new Board("Lobby-Level", "level", "select uuid, name, xp from ls_players where xp > 0 order by xp desc limit 50", null);
            case "coins" -> new Board("Coins", "number", "select uuid, name, coins from ls_players where coins > 0 order by coins desc limit 50", null);
            case "playtime" -> new Board("Spielzeit", "seconds", "select uuid, name, playtime from ls_players where playtime > 0 order by playtime desc limit 50", null);
            case "elo" -> new Board("Ranked-Elo", "elo", "select uuid, name, elo from ls_game_stats where game = 'duels' and elo > 0 order by elo desc limit 50", null);
            case "parkour" -> arg == null ? null : new Board("Parkour " + game(arg), "ms", "select uuid, name, best_ms from ls_parkour_times where course = ? order by best_ms asc limit 50", arg);
            case "wins" -> arg == null ? null : new Board("Siege " + game(arg), "number", "select uuid, name, wins from ls_game_stats where game = ? and wins > 0 order by wins desc limit 50", arg);
            default -> null;
        };
        if (b == null) return null;
        List<Map<String, Object>> rows = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement(b.sql())) {
            if (b.arg() != null) ps.setString(1, b.arg());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> r = new LinkedHashMap<>();
                    r.put("uuid", rs.getString(1));
                    r.put("name", rs.getString(2));
                    long v = rs.getLong(3);
                    r.put("value", b.unit().equals("level") ? plugin.levels().level(v) : v);
                    if (b.unit().equals("elo")) r.put("tier", Text.plain(Text.parse(EloTopMenu.tier((int) v))));
                    rows.add(r);
                }
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("title", b.title());
        out.put("unit", b.unit());
        out.put("rows", rows);
        return out;
    }

    private Object player(Connection con, String name) throws SQLException {
        Map<String, Object> out = new LinkedHashMap<>();
        String id;
        try (PreparedStatement ps = con.prepareStatement("select uuid, name, coins, playtime, xp, streak, online_server from ls_players where lower(name) = ? order by last_seen desc limit 1")) {
            ps.setString(1, name.toLowerCase());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                id = rs.getString(1);
                out.put("uuid", id);
                out.put("name", rs.getString(2));
                out.put("coins", rs.getLong(3));
                out.put("playtime", rs.getLong(4));
                out.put("level", plugin.levels().level(rs.getLong(5)));
                out.put("streak", rs.getInt(6));
                out.put("online", rs.getString(7) != null && !rs.getString(7).isBlank());
            }
        }
        try (PreparedStatement ps = con.prepareStatement("select c.name, c.tag from ls_clans c join ls_clan_members m on m.clan_id = c.id where m.uuid = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) out.put("clan", Map.of("name", rs.getString(1), "tag", rs.getString(2)));
            }
        }
        List<Map<String, Object>> games = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement("select game, wins, kills, deaths, games, elo from ls_game_stats where uuid = ? and games > 0 order by games desc")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> g = new LinkedHashMap<>();
                    g.put("title", game(rs.getString(1)));
                    g.put("wins", rs.getInt(2));
                    g.put("kills", rs.getInt(3));
                    g.put("deaths", rs.getInt(4));
                    g.put("games", rs.getInt(5));
                    if (rs.getInt(6) > 0) {
                        g.put("elo", rs.getInt(6));
                        g.put("tier", Text.plain(Text.parse(EloTopMenu.tier(rs.getInt(6)))));
                    }
                    games.add(g);
                }
            }
        }
        out.put("games", games);
        List<Map<String, Object>> parkour = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement("select course, best_ms, runs from ls_parkour_times where uuid = ? order by course")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) if (!rs.getString(1).endsWith("_alt")) parkour.add(Map.of("title", game(rs.getString(1)), "best", rs.getLong(2), "runs", rs.getInt(3)));
            }
        }
        out.put("parkour", parkour);
        List<Map<String, Object>> seasons = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement("select season, place, elo from ls_elo_seasons where uuid = ? order by season desc limit 12")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) seasons.add(Map.of("season", rs.getString(1), "place", rs.getInt(2), "elo", rs.getInt(3)));
            }
        }
        out.put("seasons", seasons);
        return out;
    }

    /** Turniere der letzten 30 Tage mit Rangliste und Spielplan (neueste zuerst) */
    private Object tournaments(Connection con) throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (plugin.turnier() == null || !plugin.turnier().available()) return Map.of("rows", rows);
        try (PreparedStatement ps = con.prepareStatement("select data, updated from " + plugin.turnier().table("turnier_tournaments") + " where updated > ? order by updated desc limit 20")) {
            ps.setLong(1, System.currentTimeMillis() - 30L * 86_400_000L);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    TurnierInfo t = TurnierInfo.read(rs.getString(1), rs.getLong(2));
                    if (t == null || "SETUP".equals(t.state)) continue;
                    Map<String, Object> o = new LinkedHashMap<>();
                    o.put("name", t.name);
                    o.put("state", t.state);
                    o.put("format", t.formatName());
                    o.put("league", "LEAGUE".equals(t.format));
                    o.put("team", t.team ? t.teamSize : 0);
                    o.put("players", t.players);
                    o.put("capacity", t.capacity());
                    o.put("startAt", t.startAt);
                    o.put("winner", t.winner);
                    List<String> modes = new ArrayList<>();
                    for (String m : t.modes) if (!modes.contains(game(m))) modes.add(m.equals("minecraftparty") ? "Minecraft Party" : game(m));
                    o.put("modes", modes);
                    List<Map<String, Object>> entries = new ArrayList<>();
                    for (TurnierInfo.Entry e : t.ranking.isEmpty() ? t.entries : t.ranking) {
                        if (entries.size() >= 64) break;
                        Map<String, Object> x = new LinkedHashMap<>();
                        x.put("name", e.name());
                        x.put("members", t.team ? new ArrayList<>(e.members().values()) : List.of());
                        x.put("points", e.points());
                        x.put("wins", e.wins());
                        x.put("kills", e.kills());
                        x.put("out", e.eliminatedRound() >= 0);
                        entries.add(x);
                    }
                    o.put("entries", entries);
                    int koRounds = 0;
                    for (TurnierInfo.Duel d : t.duels) if (d.stage().equals("KO")) koRounds = Math.max(koRounds, d.round() + 1);
                    List<Map<String, Object>> duels = new ArrayList<>();
                    for (TurnierInfo.Duel d : t.duels) {
                        Map<String, Object> x = new LinkedHashMap<>();
                        x.put("stage", stage(d, koRounds));
                        x.put("a", d.a());
                        x.put("b", d.b());
                        x.put("score", d.winsA() + ":" + d.winsB());
                        x.put("winner", d.winner());
                        x.put("draw", d.draw());
                        x.put("done", d.done());
                        duels.add(x);
                    }
                    o.put("duels", duels);
                    rows.add(o);
                }
            }
        }
        return Map.of("rows", rows);
    }

    private static String stage(TurnierInfo.Duel d, int koRounds) {
        return switch (d.stage()) {
            case "GROUP" -> "Gruppe " + (char) ('A' + Math.max(0, d.group()));
            case "THIRD" -> "Spiel um Platz 3";
            case "DKO" -> d.group() == 2 ? "Finale" : (d.group() == 0 ? "Winner-Runde " : "Loser-Runde ") + (d.round() + 1);
            default -> switch (koRounds - d.round()) {
                case 1 -> "Finale";
                case 2 -> "Halbfinale";
                case 3 -> "Viertelfinale";
                case 4 -> "Achtelfinale";
                default -> "K.-o.-Runde " + (d.round() + 1);
            };
        };
    }

    private Object clans(Connection con) throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement("select c.name, c.tag, count(m.uuid) as members, coalesce(sum(p.playtime), 0) as playtime, coalesce(sum(p.xp), 0) as xp "
                + "from ls_clans c join ls_clan_members m on m.clan_id = c.id left join ls_players p on p.uuid = m.uuid "
                + "group by c.id, c.name, c.tag order by xp desc limit 50"); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) rows.add(Map.of("name", rs.getString(1), "tag", rs.getString(2), "members", rs.getInt(3), "playtime", rs.getLong(4), "xp", rs.getLong(5)));
        }
        return Map.of("rows", rows);
    }

    private static long one(Connection con, String sql) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }
}
