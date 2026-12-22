package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import org.bukkit.entity.Player;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Wochen-Challenges: Fortschritt = aktueller Zählerstand − Stand zu Wochenbeginn (Baseline in ls_weekly).
 * Quellen: ls_game_stats (alle Spielmodi), Spielzeit und Parkour-Läufe der Lobby.
 */
public final class WeeklyManager {

    public record Progress(PluginConfig.Challenge challenge, long progress, boolean claimed) {
        public boolean done() {
            return progress >= challenge.goal;
        }
    }

    private static final Set<String> GAME_STATS = Set.of("wins", "kills", "deaths", "games");

    private final LobbySystem plugin;

    public WeeklyManager(LobbySystem plugin) {
        this.plugin = plugin;
    }

    public static String week() {
        LocalDate d = LocalDate.now();
        return d.get(IsoFields.WEEK_BASED_YEAR) + "-W" + String.format("%02d", d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    }

    /** Zeitraum-Schlüssel der Tages-Quests (passt in dieselbe Spalte wie die Woche) */
    public static String day() {
        return LocalDate.now().toString();
    }

    public static long secondsUntilMidnight() {
        LocalDateTime now = LocalDateTime.now();
        return java.time.Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).getSeconds();
    }

    /** Tages-Quests: für alle Spieler gleich, wechseln täglich */
    public List<PluginConfig.Challenge> dailyQuests() {
        PluginConfig.Daily cfg = plugin.configs().cfg().daily;
        List<PluginConfig.Challenge> pool = new ArrayList<>(cfg.pool);
        java.util.Collections.shuffle(pool, new java.util.Random(LocalDate.now().toEpochDay() * 7919L));
        return new ArrayList<>(pool.subList(0, Math.min(pool.size(), Math.max(1, Math.min(7, cfg.perDay)))));
    }

    private String lastDay = day();

    /** jede Minute: nach Mitternacht neue Startwerte für alle Online-Spieler */
    public void minute() {
        String now = day();
        if (now.equals(lastDay)) return;
        lastDay = now;
        for (Player p : org.bukkit.Bukkit.getOnlinePlayers()) join(p);
    }

    /** Sekunden bis Montag 00:00 */
    public static long secondsUntilReset() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime next = now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atStartOfDay();
        return java.time.Duration.between(now, next).getSeconds();
    }

    private List<PluginConfig.Challenge> challenges() {
        return plugin.configs().cfg().weekly.challenges;
    }

    /** Zählerstände, die im Speicher liegen (nicht in ls_game_stats) */
    private record Live(long playtime, long votes, long pvpKills) {
    }

    private static long value(Connection con, UUID id, PluginConfig.Challenge c, Live live) throws SQLException {
        if ("lobby".equalsIgnoreCase(c.game)) {
            return switch (c.stat.toLowerCase()) {
                case "playtime" -> live.playtime();
                case "votes" -> live.votes();
                case "pvp" -> live.pvpKills();
                case "minigames" -> single(con, "select coalesce(sum(games), 0) from ls_game_stats where uuid = ? and game in ('spleef', 'tntrun', 'sumo', 'snowball')", id.toString());
                case "parkour" -> single(con, "select coalesce(sum(runs), 0) from ls_parkour_times where uuid = ?", id.toString());
                default -> 0;
            };
        }
        String stat = c.stat.toLowerCase();
        if (!GAME_STATS.contains(stat)) return 0;   // nur bekannte Spalten (kein SQL aus der Config)
        if ("any".equalsIgnoreCase(c.game)) return single(con, "select coalesce(sum(" + stat + "), 0) from ls_game_stats where uuid = ?", id.toString());
        return single(con, "select coalesce(sum(" + stat + "), 0) from ls_game_stats where uuid = ? and game = ?", id.toString(), c.game.toLowerCase());
    }

    private static long single(Connection con, String sql, String... args) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setString(i + 1, args[i]);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }

    /** Fortschritt laden – legt fehlende Baselines (erster Besuch der Woche) gleich an. Im Main-Thread aufrufen. */
    public CompletableFuture<List<Progress>> load(Player p, boolean daily) {
        UUID id = p.getUniqueId();
        var d = plugin.data().get(p);
        Live playtime = new Live(d.playtime() / 60, d.extra("votes"), d.extra("pvp.kills"));
        List<PluginConfig.Challenge> list = daily ? dailyQuests() : new ArrayList<>(challenges());
        String thisWeek = week(), today = day();
        String week = daily ? today : thisWeek;
        return plugin.database().submit(con -> {
            Map<String, long[]> stored = new HashMap<>();
            try (PreparedStatement ps = con.prepareStatement("select challenge, baseline, claimed from ls_weekly where uuid = ? and week = ?")) {
                ps.setString(1, id.toString());
                ps.setString(2, week);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) stored.put(rs.getString(1), new long[]{rs.getLong(2), rs.getInt(3)});
                }
            }
            List<Progress> out = new ArrayList<>();
            for (PluginConfig.Challenge c : list) {
                long now = value(con, id, c, playtime);
                long[] s = stored.get(c.id);
                if (s == null) {
                    try (PreparedStatement ps = con.prepareStatement("insert into ls_weekly (uuid, week, challenge, baseline, claimed) values (?, ?, ?, ?, 0)")) {
                        ps.setString(1, id.toString());
                        ps.setString(2, week);
                        ps.setString(3, c.id);
                        ps.setLong(4, now);
                        ps.executeUpdate();
                    }
                    s = new long[]{now, 0};
                }
                out.add(new Progress(c, Math.max(0, now - s[0]), s[1] != 0));
            }
            // alte Wochen aufräumen (einmal pro Laden reicht, ist indexiert über den Primärschlüssel)
            try (PreparedStatement ps = con.prepareStatement("delete from ls_weekly where uuid = ? and week <> ? and week <> ?")) {
                ps.setString(1, id.toString());
                ps.setString(2, thisWeek);
                ps.setString(3, today);
                ps.executeUpdate();
            }
            return out;
        });
    }

    /** Belohnung abholen. true = ausgezahlt. */
    public CompletableFuture<Boolean> claim(Player p, Progress pr, boolean daily) {
        if (!pr.done() || pr.claimed()) return CompletableFuture.completedFuture(false);
        UUID id = p.getUniqueId();
        String week = daily ? day() : week();
        int all = daily ? dailyQuests().size() : 0;
        // Ergebnis: 0 = nicht abgeholt, 1 = abgeholt, 2 = abgeholt und damit alle Tages-Quests geschafft
        return plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("update ls_weekly set claimed = 1 where uuid = ? and week = ? and challenge = ? and claimed = 0")) {
                ps.setString(1, id.toString());
                ps.setString(2, week);
                ps.setString(3, pr.challenge().id);
                if (ps.executeUpdate() != 1) return 0;
            }
            return daily && single(con, "select count(*) from ls_weekly where uuid = ? and week = ? and claimed = 1", id.toString(), week) == all ? 2 : 1;
        }).thenApply(res -> {
            if (res > 0) org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                plugin.coins().change(id, pr.challenge().reward, "weekly");
                if (!p.isOnline()) return;
                PluginConfig.Daily dc = plugin.configs().cfg().daily;
                if (plugin.season() != null) plugin.season().addPoints(p, daily ? dc.seasonPoints : plugin.configs().cfg().season.pointsPerChallenge);
                if (res == 2 && dc.bonus != null && !dc.bonus.isBlank()) {
                    Rewards.give(plugin, p, dc.bonus, "daily_quests");
                    plugin.configs().send(p, "daily_all", "reward", Rewards.inline(plugin, dc.bonus));
                }
            });
            return res > 0;
        });
    }

    /** Beim Join: Baselines für die neue Woche anlegen, damit der Fortschritt ab Wochenstart zählt. */
    public void join(Player p) {
        if (plugin.configs().cfg().weekly.enabled) remind(p, load(p, false));
        if (plugin.configs().cfg().daily.enabled) remind(p, load(p, true));
    }

    /** Hinweis, wenn geschaffte Quests noch nicht abgeholt sind (z. B. nach einer Runde MissileWars) */
    private void remind(Player p, CompletableFuture<List<Progress>> f) {
        f.thenAccept(l -> {
            long ready = l.stream().filter(x -> x.done() && !x.claimed()).count();
            if (ready > 0) org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && plugin.lobbyMode()) plugin.configs().send(p, "quests_ready", "count", Long.toString(ready));
            }, 70L);
        });
    }
}
