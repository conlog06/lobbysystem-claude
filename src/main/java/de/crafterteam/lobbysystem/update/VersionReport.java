package de.crafterteam.lobbysystem.update;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

/** Jeder Server meldet einmal pro Minute seine CrafterTeam-Plugins (ls_plugins) – Übersicht mit /lobbysystem versionen. */
public final class VersionReport {

    public record Row(String plugin, String version, String pending) {
    }

    public record Server(String name, long updated, List<Row> plugins) {
        public boolean online() {
            return System.currentTimeMillis() - updated < 180_000L;
        }
    }

    public record Overview(List<Server> servers, Map<String, String> newest) {
        /** 0 = aktuell, 1 = Neustart nötig, 2 = veraltet */
        public int state(Row r) {
            if (AutoUpdater.compare(r.version(), newest.getOrDefault(r.plugin(), r.version())) >= 0) return 0;
            return !r.pending().isBlank() && AutoUpdater.compare(r.pending(), newest.get(r.plugin())) >= 0 ? 1 : 2;
        }
    }

    private static final List<String> KNOWN = List.of("LobbySystem", "BungeeSystemAddon", "Turnier", "WorldEvolution", "Cookies", "MissileWars", "Zombies",
            "HideAndSeek", "BlockParty", "MarioParty", "Monopoly");

    private final LobbySystem plugin;

    public VersionReport(LobbySystem plugin) {
        this.plugin = plugin;
    }

    public void report() {
        String server = plugin.configs().cfg().proxyServerName;
        Set<String> names = new LinkedHashSet<>(KNOWN);
        for (PluginConfig.UpdateSource s : plugin.configs().cfg().updater.plugins) names.add(s.plugin);
        List<Row> rows = new ArrayList<>();
        for (String name : names) {
            Plugin p = Bukkit.getPluginManager().getPlugin(name);
            if (p == null) continue;
            String waiting = plugin.updater() == null ? "" : plugin.updater().pending().getOrDefault(name, "");
            rows.add(new Row(name, cut(p.getPluginMeta().getVersion()), cut(waiting)));
        }
        plugin.database().submit(con -> {
            long now = System.currentTimeMillis();
            for (Row r : rows) {
                try (PreparedStatement up = con.prepareStatement("update ls_plugins set version = ?, pending = ?, updated = ? where server = ? and plugin = ?")) {
                    up.setString(1, r.version());
                    up.setString(2, r.pending());
                    up.setLong(3, now);
                    up.setString(4, server);
                    up.setString(5, r.plugin());
                    if (up.executeUpdate() > 0) continue;
                }
                try (PreparedStatement ins = con.prepareStatement("insert into ls_plugins (server, plugin, version, pending, updated) values (?, ?, ?, ?, ?)")) {
                    ins.setString(1, server);
                    ins.setString(2, r.plugin());
                    ins.setString(3, r.version());
                    ins.setString(4, r.pending());
                    ins.setLong(5, now);
                    ins.executeUpdate();
                }
            }
            // entfernte Plugins dieses Servers und lange verschwundene Server
            try (PreparedStatement del = con.prepareStatement("delete from ls_plugins where (server = ? and updated < ?) or updated < ?")) {
                del.setString(1, server);
                del.setLong(2, now);
                del.setLong(3, now - 14L * 86_400_000L);
                del.executeUpdate();
            }
            return null;
        });
    }

    private static String cut(String s) {
        return s.length() > 32 ? s.substring(0, 32) : s;
    }

    public CompletableFuture<Overview> load() {
        return plugin.database().submit(con -> {
            Map<String, List<Row>> rows = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            Map<String, Long> seen = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            Map<String, String> newest = new TreeMap<>();
            try (PreparedStatement ps = con.prepareStatement("select server, plugin, version, pending, updated from ls_plugins order by server, plugin"); ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Row r = new Row(rs.getString(2), rs.getString(3), rs.getString(4));
                    rows.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(r);
                    seen.merge(rs.getString(1), rs.getLong(5), Math::max);
                    for (String v : new String[]{r.version(), r.pending()})
                        if (!v.isBlank()) newest.merge(r.plugin(), v, (a, b) -> AutoUpdater.compare(a, b) >= 0 ? a : b);
                }
            }
            List<Server> out = new ArrayList<>();
            rows.forEach((name, list) -> out.add(new Server(name, seen.get(name), list)));
            return new Overview(out, newest);
        });
    }
}
