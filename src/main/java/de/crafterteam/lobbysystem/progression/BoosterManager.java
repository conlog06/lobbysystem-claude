package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import org.bukkit.Bukkit;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Globale Coin-/XP-Booster (über MySQL auf allen Servern gleichzeitig aktiv) und zeitgesteuerte Events
 * wie das Doppel-Coins-Wochenende. Es zählt jeweils der höchste aktive Multiplikator.
 */
public final class BoosterManager {

    public record Booster(String type, double multiplier, long ends, String owner) {
        public long minutesLeft() {
            return Math.max(0, (ends - System.currentTimeMillis()) / 60_000L);
        }
    }

    private final LobbySystem plugin;
    private volatile List<Booster> active = List.of();

    public BoosterManager(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.Boosters cfg() {
        return plugin.configs().cfg().boosters;
    }

    /** Alle 30 Sekunden aus der DB laden. */
    public void refresh() {
        if (!cfg().enabled) {
            active = List.of();
            return;
        }
        plugin.database().submit(con -> {
            List<Booster> list = new ArrayList<>();
            long now = System.currentTimeMillis();
            try (PreparedStatement ps = con.prepareStatement("delete from ls_boosters where ends < ?")) {
                ps.setLong(1, now - 3_600_000L);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = con.prepareStatement("select type, multiplier, ends, owner from ls_boosters where ends > ?")) {
                ps.setLong(1, now);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) list.add(new Booster(rs.getString(1), rs.getDouble(2), rs.getLong(3), rs.getString(4)));
                }
            }
            active = list;
            cacheUntil = 0;
            return null;
        });
    }

    public void start(String type, double multiplier, int minutes, String owner) {
        String t = type.equalsIgnoreCase("xp") ? "xp" : "coins";
        long ends = System.currentTimeMillis() + minutes * 60_000L;
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("insert into ls_boosters (id, type, multiplier, ends, owner) values (?, ?, ?, ?, ?)")) {
                ps.setString(1, UUID.randomUUID().toString());
                ps.setString(2, t);
                ps.setDouble(3, multiplier);
                ps.setLong(4, ends);
                ps.setString(5, owner);
                ps.executeUpdate();
            }
            return null;
        }).thenRun(() -> {
            refresh();
            Bukkit.getScheduler().runTask(plugin, () -> Bukkit.broadcast(plugin.configs().msg("booster_started", "owner", owner,
                    "multiplier", fmt(multiplier), "type", t.equals("xp") ? "XP" : "Coin", "minutes", Integer.toString(minutes))));
        });
    }

    // Performance: Ergebnis 1 Sekunde cachen (wird bei jeder Coin-/XP-Änderung & im Scoreboard gefragt)
    private volatile long cacheUntil;
    private volatile double cachedCoins = 1.0, cachedXp = 1.0;
    private volatile String cachedSummary = "<gray>-";

    /** Höchster aktiver Multiplikator (Booster oder Event). */
    public double multiplier(String type) {
        if (!cfg().enabled) return 1.0;
        recache();
        return "xp".equalsIgnoreCase(type) ? cachedXp : cachedCoins;
    }

    private void recache() {
        long now = System.currentTimeMillis();
        if (now < cacheUntil) return;
        cachedCoins = compute("coins");
        cachedXp = compute("xp");
        cachedSummary = buildSummary(cachedCoins, cachedXp);
        cacheUntil = now + 1000;
    }

    private double compute(String type) {
        double m = 1.0;
        for (Booster b : active) if (b.type().equalsIgnoreCase(type) && b.ends() > System.currentTimeMillis()) m = Math.max(m, b.multiplier());
        for (PluginConfig.TimedEvent e : cfg().events) if (e.type.equalsIgnoreCase(type) && running(e)) m = Math.max(m, e.multiplier);
        return m;
    }

    public List<Booster> active() {
        return active;
    }

    public List<PluginConfig.TimedEvent> runningEvents() {
        List<PluginConfig.TimedEvent> out = new ArrayList<>();
        for (PluginConfig.TimedEvent e : cfg().events) if (running(e)) out.add(e);
        return out;
    }

    private boolean running(PluginConfig.TimedEvent e) {
        try {
            ZonedDateTime now = ZonedDateTime.now(java.time.ZoneId.of(plugin.configs().cfg().actionbar.timezone));
            DayOfWeek day = now.getDayOfWeek();
            if (e.days != null && !e.days.isEmpty() && e.days.stream().noneMatch(d -> d.equalsIgnoreCase(day.name()))) return false;
            LocalTime t = now.toLocalTime();
            return !t.isBefore(LocalTime.parse(e.from)) && !t.isAfter(LocalTime.parse(e.to));
        } catch (Exception ex) {
            return false;
        }
    }

    /** Text für Scoreboard/Tab: "2× Coins" oder "-" */
    public String summary() {
        if (!cfg().enabled) return "<gray>-";
        recache();
        return cachedSummary;
    }

    private static String buildSummary(double c, double x) {
        if (c <= 1.0 && x <= 1.0) return "<gray>-";
        List<String> parts = new ArrayList<>();
        if (c > 1.0) parts.add("<yellow>" + fmt(c) + "× Coins");
        if (x > 1.0) parts.add("<aqua>" + fmt(x) + "× XP");
        return String.join(" <dark_gray>·</dark_gray> ", parts);
    }

    public boolean boostsCoins(String reason) {
        return reason != null && cfg().coinReasons.stream().anyMatch(r -> r.equalsIgnoreCase(reason));
    }

    public static String fmt(double m) {
        return m == Math.floor(m) ? Long.toString((long) m) : String.format(java.util.Locale.GERMANY, "%.1f", m);
    }
}
