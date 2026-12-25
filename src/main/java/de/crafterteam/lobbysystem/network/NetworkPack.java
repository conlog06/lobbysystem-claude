package de.crafterteam.lobbysystem.network;

import de.crafterteam.lobbysystem.LobbySystem;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Ein Ressourcenpaket für alle Server: Die Lobby hinterlegt URL und SHA-1 in ls_network. Spielserver lesen beides beim Start
 * und geben es an die Spielmodus-Plugins weiter (nur im Speicher, deren config.yml bleibt unverändert).
 */
public final class NetworkPack {

    /** offizielles Pack aus den GitHub-Releases (wird automatisch auf die passende Version gestellt) */
    public static final Pattern OFFICIAL = Pattern.compile("https://github\\.com/conlog06/lobbysystem-claude/releases/download/[^/]+/LobbyPack-[0-9.]+\\.zip");

    /** Plugin → Config-Bereich */
    private static final Map<String, String> MODES = new LinkedHashMap<>();

    static {
        for (String name : List.of("Cookies", "HideAndSeek", "MarioParty", "Monopoly")) MODES.put(name, "resource-pack");
        MODES.put("Zombies", "resourcepack");
    }

    private final LobbySystem plugin;
    private volatile String url = "", sha1 = "";
    private final List<String> injected = new ArrayList<>();

    public NetworkPack(LobbySystem plugin) {
        this.plugin = plugin;
    }

    public String url() {
        return url;
    }

    public String sha1() {
        return sha1;
    }

    /** Spielmodi auf diesem Server, die das Pack selbst verschicken */
    public List<String> injected() {
        return injected;
    }

    public static String official(String version) {
        return "https://github.com/conlog06/lobbysystem-claude/releases/download/latest/LobbyPack-" + version + ".zip";
    }

    /** Lobby: aktuelles Pack für alle Server hinterlegen */
    public void publish(String newUrl, String newSha) {
        if (newUrl == null || newUrl.isBlank() || newSha == null || !newSha.matches("[0-9a-f]{40}")) return;
        if (newUrl.equals(url) && newSha.equals(sha1)) return;
        url = newUrl;
        sha1 = newSha;
        // URL und SHA-1 in einer Zeile, damit nie beides auseinanderläuft
        plugin.networkStore().put("pack", newSha + " " + newUrl);
    }

    /** Spielserver, beim Start (vor den Spielmodus-Plugins): laden und weitergeben */
    public void loadAndInject() {
        try {
            String row = plugin.database().submit(con -> {
                try (PreparedStatement ps = con.prepareStatement("select data from ls_network where id = 'pack'"); ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getString(1) : null;
                }
            }).get(5, TimeUnit.SECONDS);
            if (row == null || !row.matches("[0-9a-f]{40} https?://\\S+")) return;
            sha1 = row.substring(0, 40);
            url = row.substring(41);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        } catch (Exception e) {
            plugin.getLogger().warning("Netzwerk-Pack konnte nicht geladen werden: " + e.getMessage());
            return;
        }
        if (!plugin.configs().cfg().resourcepack.syncModes) return;
        for (Map.Entry<String, String> e : MODES.entrySet()) {
            Plugin target = Bukkit.getPluginManager().getPlugin(e.getKey());
            if (!(target instanceof JavaPlugin mode) || mode.isEnabled()) continue;
            try {
                FileConfiguration c = mode.getConfig();
                if (!c.getBoolean(e.getValue() + ".enabled", true)) continue;
                String own = c.getString(e.getValue() + ".url", "");
                // eigene Packs des Betreibers nicht überschreiben
                if (own != null && !own.isBlank() && !own.equals(url) && !OFFICIAL.matcher(own.trim()).matches()) continue;
                c.set(e.getValue() + ".url", url);
                c.set(e.getValue() + ".sha1", sha1);
                injected.add(e.getKey());
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Netzwerk-Pack für " + e.getKey() + ": " + ex.getMessage());
            }
        }
        if (!injected.isEmpty()) plugin.getLogger().info("Netzwerk-Pack an " + String.join(", ", injected) + " weitergegeben.");
    }
}
