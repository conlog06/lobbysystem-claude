package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;

/**
 * Ranked-Saison: läuft einen Kalendermonat. Am Monatswechsel werden die Platzierungen gesichert (ls_elo_seasons),
 * die Elo aller Spieler zur Mitte hin zurückgesetzt und Belohnungen für die Top 10 bereitgelegt (Auszahlung beim Join).
 * Der Wechsel läuft in einer Transaktion und nur auf einem Server, auch wenn mehrere Lobbys dieselbe Datenbank nutzen.
 */
public final class RankedSeason {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final String GAME = "duels";

    private final LobbySystem plugin;
    private String checked = "";

    public RankedSeason(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.RankedSeasonCfg cfg() {
        return plugin.configs().cfg().duels.ranked.season;
    }

    public boolean enabled() {
        return cfg().enabled;
    }

    /** Sekunden bis zum nächsten Reset */
    public static long secondsLeft() {
        LocalDateTime now = LocalDateTime.now(ZONE);
        return Duration.between(now, YearMonth.from(now).plusMonths(1).atDay(1).atStartOfDay()).getSeconds();
    }

    public String reward(int place) {
        return place == 1 ? cfg().first : place == 2 ? cfg().second : place == 3 ? cfg().third : place <= 10 ? cfg().top10 : "";
    }

    /** jede Minute: Monatswechsel? */
    public void minute() {
        if (!cfg().enabled) return;
        YearMonth month = YearMonth.now(ZONE);
        String now = month.toString();
        if (now.equals(checked)) return;
        checked = now;
        int start = plugin.configs().cfg().duels.ranked.startElo;
        double keep = Math.max(0, Math.min(1, cfg().keepPercent / 100.0));
        plugin.database().submit(con -> rollover(con, now, start, keep)).whenComplete((old, e) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (e != null) {
                checked = "";   // nächste Minute erneut
                return;
            }
            if (old == null) return;
            plugin.getLogger().info("Ranked-Saison " + old + " beendet, neue Saison " + now + ".");
            plugin.configs().broadcast("ranked_season_new", "old", old);
            for (Player p : Bukkit.getOnlinePlayers()) join(p);
        }));
    }

    /** @return beendete Saison oder null (kein Wechsel nötig / anderer Server war schneller) */
    private static String rollover(Connection con, String now, int startElo, double keep) throws SQLException {
        String old = null;
        try (PreparedStatement ps = con.prepareStatement("select season from ls_ranked_state where id = 1"); ResultSet rs = ps.executeQuery()) {
            if (rs.next()) old = rs.getString(1);
        }
        if (old == null) {
            // erste Einrichtung: laufende Wertung wird zur aktuellen Saison
            try (PreparedStatement ps = con.prepareStatement("insert into ls_ranked_state (id, season) values (1, ?)")) {
                ps.setString(1, now);
                ps.executeUpdate();
            }
            return null;
        }
        if (old.compareTo(now) >= 0) return null;
        boolean auto = con.getAutoCommit();
        con.setAutoCommit(false);
        try {
            try (PreparedStatement ps = con.prepareStatement("update ls_ranked_state set season = ? where id = 1 and season = ?")) {
                ps.setString(1, now);
                ps.setString(2, old);
                if (ps.executeUpdate() != 1) {
                    con.rollback();
                    return null;
                }
            }
            long since = YearMonth.parse(old).atDay(1).atStartOfDay(ZONE).toInstant().toEpochMilli();
            try (PreparedStatement sel = con.prepareStatement("select uuid, name, elo from ls_game_stats where game = ? and elo > 0 and updated >= ? order by elo desc, wins desc");
                 PreparedStatement ins = con.prepareStatement("insert into ls_elo_seasons (season, uuid, name, elo, place, claimed) values (?, ?, ?, ?, ?, 0)")) {
                sel.setString(1, GAME);
                sel.setLong(2, since);
                int place = 0;
                try (ResultSet rs = sel.executeQuery()) {
                    while (rs.next()) {
                        ins.setString(1, old);
                        ins.setString(2, rs.getString(1));
                        ins.setString(3, rs.getString(2));
                        ins.setInt(4, rs.getInt(3));
                        ins.setInt(5, ++place);
                        ins.addBatch();
                    }
                }
                if (place > 0) ins.executeBatch();
            }
            try (PreparedStatement sel = con.prepareStatement("select uuid, elo from ls_game_stats where game = ? and elo > 0");
                 PreparedStatement up = con.prepareStatement("update ls_game_stats set elo = ? where uuid = ? and game = ?")) {
                sel.setString(1, GAME);
                int n = 0;
                try (ResultSet rs = sel.executeQuery()) {
                    while (rs.next()) {
                        up.setInt(1, Math.max(1, (int) Math.round(startElo + (rs.getInt(2) - startElo) * keep)));
                        up.setString(2, rs.getString(1));
                        up.setString(3, GAME);
                        up.addBatch();
                        n++;
                    }
                }
                if (n > 0) up.executeBatch();
            }
            con.commit();
            return old;
        } catch (SQLException | RuntimeException e) {
            con.rollback();
            throw e;
        } finally {
            con.setAutoCommit(auto);
        }
    }

    /** offene Saison-Belohnung auszahlen */
    public void join(Player p) {
        if (!cfg().enabled) return;
        String id = p.getUniqueId().toString();
        plugin.database().submit(con -> {
            String season;
            int place, elo;
            try (PreparedStatement ps = con.prepareStatement("select season, place, elo from ls_elo_seasons where uuid = ? and claimed = 0 order by season desc")) {
                ps.setString(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return null;
                    season = rs.getString(1);
                    place = rs.getInt(2);
                    elo = rs.getInt(3);
                }
            }
            try (PreparedStatement ps = con.prepareStatement("update ls_elo_seasons set claimed = 1 where uuid = ? and season = ? and claimed = 0")) {
                ps.setString(1, id);
                ps.setString(2, season);
                if (ps.executeUpdate() != 1) return null;
            }
            return new Object[]{season, place, elo};
        }).thenAccept(r -> {
            if (r == null) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                int place = (Integer) r[1];
                String reward = reward(place);
                if (!p.isOnline()) {
                    reopen(id, (String) r[0]);
                    return;
                }
                plugin.configs().send(p, "ranked_season_result", "season", (String) r[0], "place", Integer.toString(place), "elo", Integer.toString((Integer) r[2]));
                if (reward == null || reward.isBlank()) return;
                Rewards.give(plugin, p, reward, "ranked_season", false);
                plugin.configs().send(p, "event_reward", "reward", Rewards.inline(plugin, reward));
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
            });
        });
    }

    /** Spieler war beim Auszahlen schon wieder weg → beim nächsten Join erneut */
    private void reopen(String uuid, String season) {
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("update ls_elo_seasons set claimed = 0 where uuid = ? and season = ?")) {
                ps.setString(1, uuid);
                ps.setString(2, season);
                return ps.executeUpdate();
            }
        });
    }
}
