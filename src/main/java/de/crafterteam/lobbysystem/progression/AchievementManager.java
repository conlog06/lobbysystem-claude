package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.storage.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Netzwerkweite Erfolge: Werte aus allen Spielmodi (ls_game_stats), Lobby (Spielzeit, Level, Coins, Login-Serie,
 * Votes, Parkour) und Freunde. Freigeschaltet wird beim Join, beim Öffnen des Menüs und nach Votes –
 * gespeichert in PlayerData.extra ("ach.<id>" = Zeitpunkt), Belohnung als Rewards-String.
 */
public final class AchievementManager {

    public record Progress(PluginConfig.Achievement achievement, long value, long unlockedAt) {
        public boolean unlocked() {
            return unlockedAt > 0;
        }
    }

    private static final Set<String> GAME_STATS = Set.of("wins", "kills", "deaths", "games", "level", "elo");

    private final LobbySystem plugin;

    public AchievementManager(LobbySystem plugin) {
        this.plugin = plugin;
    }

    public List<PluginConfig.Achievement> all() {
        return plugin.configs().cfg().achievements.list;
    }

    /** Lobby-Werte, die im Main-Thread gelesen werden */
    private Map<String, Long> local(Player p) {
        PlayerData d = plugin.data().get(p);
        Map<String, Long> m = new HashMap<>();
        m.put("playtime", d.playtime() / 3600);
        m.put("coins", d.coins());
        m.put("streak", (long) d.streak());
        m.put("votes", d.extra("votes"));
        m.put("votestreak", d.extra("vote.streak"));
        try {
            m.put("lobbylevel", (long) plugin.levels().level(p));
        } catch (Throwable ignored) {
            m.put("lobbylevel", 0L);
        }
        return m;
    }

    private static long single(Connection con, String sql, String... args) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setString(i + 1, args[i]);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }

    private static long value(Connection con, UUID id, PluginConfig.Achievement a, Map<String, Long> local, String turnierTable) throws SQLException {
        String type = a.type.toLowerCase(Locale.ROOT);
        switch (type) {
            case "game" -> {
                String stat = a.stat.toLowerCase(Locale.ROOT);
                if (!GAME_STATS.contains(stat)) return 0; // nur bekannte Spalten
                String agg = stat.equals("elo") || stat.equals("level") ? "max" : "sum";
                if (a.game == null || a.game.isBlank() || a.game.equalsIgnoreCase("any"))
                    return single(con, "select coalesce(" + agg + "(" + stat + "), 0) from ls_game_stats where uuid = ?", id.toString());
                return single(con, "select coalesce(" + agg + "(" + stat + "), 0) from ls_game_stats where uuid = ? and game = ?", id.toString(), a.game.toLowerCase(Locale.ROOT));
            }
            case "modes" -> {
                return single(con, "select count(*) from ls_game_stats where uuid = ? and games > 0", id.toString());
            }
            case "modes_won" -> {
                return single(con, "select count(*) from ls_game_stats where uuid = ? and wins > 0 and game not in ("
                        + "'lobby', 'duels', 'duels_tournament', 'spleef', 'tntrun', 'sumo', 'snowball', 'tictactoe', 'connect4', 'turnier')", id.toString());
            }
            case "turnier_wins", "turnier_podiums", "turnier_games" -> {
                String column = type.equals("turnier_wins") ? "wins" : type.equals("turnier_podiums") ? "podiums" : "tournaments";
                return turnierTable == null ? 0 : single(con, "select coalesce(max(" + column + "), 0) from " + turnierTable + " where uuid = ?", id.toString());
            }
            case "tips" -> {
                return single(con, "select count(*) from ls_turnier_tips where uuid = ? and correct = 1", id.toString());
            }
            case "referrals" -> {
                return single(con, "select count(*) from ls_referrals where referrer = ? and done = 1", id.toString());
            }
            case "friends" -> {
                return single(con, "select count(*) from ls_friends where uuid = ?", id.toString());
            }
            case "parkour" -> {
                return single(con, "select coalesce(sum(runs), 0) from ls_parkour_times where uuid = ?", id.toString());
            }
            default -> {
                return local.getOrDefault(type, 0L);
            }
        }
    }

    /** Fortschritt aller Erfolge laden (Main-Thread aufrufen). */
    public CompletableFuture<List<Progress>> load(Player p) {
        UUID id = p.getUniqueId();
        Map<String, Long> local = local(p);
        PlayerData d = plugin.data().get(p);
        List<PluginConfig.Achievement> list = new ArrayList<>(all());
        String turnierTable = plugin.turnier() == null || !plugin.turnier().available() ? null : plugin.turnier().table("turnier_alltime");
        return plugin.database().submit(con -> {
            List<Progress> out = new ArrayList<>();
            for (PluginConfig.Achievement a : list) {
                long v;
                try {
                    v = value(con, id, a, local, turnierTable);
                } catch (SQLException e) {
                    v = 0; // Tabelle fehlt (z. B. ohne BungeeSystem keine ls_friends) → kein Fortschritt
                }
                out.add(new Progress(a, v, d.extra("ach." + a.id)));
            }
            return out;
        });
    }

    /** Prüfen & neu erreichte Erfolge freischalten (mit Belohnung & Meldung). */
    public void check(Player p) {
        if (!plugin.configs().cfg().achievements.enabled) return;
        load(p).thenAccept(list -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            PlayerData d = plugin.data().get(p);
            for (Progress pr : list) {
                PluginConfig.Achievement a = pr.achievement();
                if (pr.unlocked() || pr.value() < a.goal || d.extra("ach." + a.id) > 0) continue;
                d.extra("ach." + a.id, System.currentTimeMillis());
                if (a.rewards != null && !a.rewards.isBlank()) Rewards.give(plugin, p, a.rewards, "achievement");
                plugin.configs().send(p, "achievement_unlocked", "name", de.crafterteam.lobbysystem.util.Text.trusted(a.name),
                        "reward", a.rewards == null || a.rewards.isBlank() ? "-" : Rewards.inline(plugin, a.rewards));
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f);
                if (plugin.configs().cfg().achievements.broadcastRare && a.rare) {
                    plugin.configs().broadcast("achievement_broadcast", "player", de.crafterteam.lobbysystem.util.Text.escape(p.getName()), "name", de.crafterteam.lobbysystem.util.Text.trusted(a.name));
                }
            }
        }));
    }

    /** Getragener Titel (MiniMessage) oder "" */
    public String title(PlayerData d) {
        String id = d.selected("TITLE");
        if (id == null) return "";
        for (PluginConfig.Achievement a : all())
            if (a.id.equals(id) && a.title != null && !a.title.isBlank() && d.extra("ach." + a.id) > 0) return a.title;
        return "";
    }

    public int unlockedCount(Player p) {
        PlayerData d = plugin.data().get(p);
        int n = 0;
        for (PluginConfig.Achievement a : all()) if (d.extra("ach." + a.id) > 0) n++;
        return n;
    }
}
