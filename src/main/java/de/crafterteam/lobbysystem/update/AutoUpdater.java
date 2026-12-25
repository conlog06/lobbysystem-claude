package de.crafterteam.lobbysystem.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Automatische Plugin-Updates von GitHub-Releases (LobbySystem + alle CrafterTeam-Plugins auf diesem Server).
 * Neue Versionen landen in plugins/update/ (gleicher Dateiname wie die laufende JAR) – Paper tauscht sie beim nächsten Start aus.
 * Optional startet der Server von selbst neu, sobald er leer ist (start.sh mit Neustart-Schleife nötig).
 */
public final class AutoUpdater {

    private final LobbySystem plugin;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10)).build();
    /** Plugin-Name → heruntergeladene Version (wartet auf Neustart) */
    private final Map<String, String> pending = new ConcurrentHashMap<>();
    private final long started = System.currentTimeMillis();
    private volatile boolean checking;

    public AutoUpdater(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.Updater cfg() {
        return plugin.configs().cfg().updater;
    }

    public Map<String, String> pending() {
        return pending;
    }

    public void start() {
        if (!cfg().enabled) return;
        if (cfg().renameJars) renameJars();
        long period = Math.max(10, cfg().checkMinutes) * 60L * 20L;
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> check(null), 20L * 60, period);
        // jede Minute: leer + Update wartet → Neustart
        Bukkit.getScheduler().runTaskTimer(plugin, this::restartIfEmpty, 20L * 90, 20L * 60);
    }

    /**
     * JAR-Dateien nach der installierten Version benennen (z. B. LobbySystem-2.25.0.jar → LobbySystem-2.26.0.jar,
     * nachdem Paper das Update aus plugins/update eingespielt hat). Unter Linux kann eine geladene JAR umbenannt werden.
     */
    private void renameJars() {
        for (PluginConfig.UpdateSource src : cfg().plugins) {
            Plugin target = Bukkit.getPluginManager().getPlugin(src.plugin);
            if (target == null) continue;
            File jar = jarOf(target);
            if (jar == null) continue;
            String want = src.assetPrefix + target.getPluginMeta().getVersion() + ".jar";
            if (jar.getName().equals(want) || !jar.getName().startsWith(src.assetPrefix)) continue;
            Path dest = jar.toPath().resolveSibling(want);
            if (Files.exists(dest)) continue;
            try {
                Files.move(jar.toPath(), dest);
                plugin.getLogger().info("Umbenannt: " + jar.getName() + " → " + want);
            } catch (IOException e) {
                plugin.getLogger().fine("Konnte " + jar.getName() + " nicht umbenennen: " + e.getMessage());
            }
        }
    }

    // ---------------------------------------------------------------- Prüfen & Laden

    public CompletableFuture<Void> check(CommandSender reporter) {
        if (checking) return CompletableFuture.completedFuture(null);
        checking = true;
        return CompletableFuture.runAsync(() -> {
            try {
                for (PluginConfig.UpdateSource src : cfg().plugins) {
                    try {
                        checkOne(src, reporter);
                    } catch (Exception e) {
                        plugin.getLogger().warning("Update-Prüfung für " + src.plugin + " fehlgeschlagen: " + e.getMessage());
                        tell(reporter, "<red>" + src.plugin + ": " + e.getMessage());
                    }
                }
            } finally {
                checking = false;
            }
        });
    }

    private void checkOne(PluginConfig.UpdateSource src, CommandSender reporter) throws Exception {
        Plugin target = Bukkit.getPluginManager().getPlugin(src.plugin);
        if (target == null) return;                          // nicht auf diesem Server installiert
        String current = target.getPluginMeta().getVersion();
        File jar = jarOf(target);
        if (jar == null) return;
        // nach dem Umbenennen beim Start zeigt die CodeSource noch auf den alten Namen
        File renamed = new File(jar.getParentFile(), src.assetPrefix + current + ".jar");
        if (!jar.exists() && renamed.exists()) jar = renamed;

        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create("https://api.github.com/repos/" + src.repo + "/releases?per_page=15"))
                .timeout(Duration.ofSeconds(20)).header("Accept", "application/vnd.github+json").header("User-Agent", "LobbySystem-Updater");
        if (!cfg().githubToken.isBlank()) req.header("Authorization", "Bearer " + cfg().githubToken);
        HttpResponse<String> res = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() == 404) return;                 // privat oder nicht vorhanden
        if (res.statusCode() != 200) throw new IOException("GitHub antwortet " + res.statusCode());

        Pattern pat = Pattern.compile("^" + Pattern.quote(src.assetPrefix) + "(\\d+(?:\\.\\d+)*)\\.jar$");
        String bestVer = null, bestUrl = null;
        JsonArray releases = JsonParser.parseString(res.body()).getAsJsonArray();
        for (JsonElement r : releases) {
            JsonObject rel = r.getAsJsonObject();
            if (rel.has("draft") && rel.get("draft").getAsBoolean()) continue;
            for (JsonElement a : rel.getAsJsonArray("assets")) {
                JsonObject asset = a.getAsJsonObject();
                Matcher m = pat.matcher(asset.get("name").getAsString());
                if (!m.matches()) continue;
                if (bestVer == null || compare(m.group(1), bestVer) > 0) {
                    bestVer = m.group(1);
                    // private Repos: Download nur über die API-Adresse mit Token
                    bestUrl = asset.get(cfg().githubToken.isBlank() ? "browser_download_url" : "url").getAsString();
                }
            }
        }
        if (bestVer == null) return;
        String already = pending.get(src.plugin);
        if (compare(bestVer, current) <= 0 || bestVer.equals(already)) {
            tell(reporter, "<gray>" + src.plugin + " <white>" + current + "</white> <green>ist aktuell"
                    + (already != null ? " <yellow>(" + already + " wartet auf Neustart)" : ""));
            return;
        }
        // herunterladen
        Path dir = Bukkit.getUpdateFolderFile().toPath();
        Files.createDirectories(dir);
        Path tmp = dir.resolve(jar.getName() + ".part");
        HttpResponse<Path> dl = download(bestUrl, tmp);
        if (dl.statusCode() != 200 || Files.size(tmp) < 10_000) {
            Files.deleteIfExists(tmp);
            throw new IOException("Download fehlgeschlagen (" + dl.statusCode() + ")");
        }
        if (!looksLikeJar(tmp)) {
            Files.deleteIfExists(tmp);
            throw new IOException("Download ist keine gültige JAR");
        }
        Files.move(tmp, dir.resolve(jar.getName()), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        pending.put(src.plugin, bestVer);
        String ver = bestVer;
        plugin.getLogger().info("Update geladen: " + src.plugin + " " + current + " → " + ver + " (wird beim nächsten Neustart installiert)");
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers())
                if (p.hasPermission("lobbysystem.update"))
                    plugin.configs().send(p, "update_downloaded", "plugin", src.plugin, "old", current, "version", ver);
        });
        tell(reporter, "<green>" + src.plugin + " " + current + " → " + ver + " geladen <gray>(Neustart nötig)");
    }

    private HttpResponse<Path> download(String url, Path to) throws IOException, InterruptedException {
        URI target = URI.create(url);
        if (!cfg().githubToken.isBlank()) {
            // GitHub leitet auf einen Speicher-Server um – der Token darf dort nicht mitgeschickt werden
            HttpClient direct = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(10)).build();
            HttpResponse<Path> first = direct.send(HttpRequest.newBuilder(target).timeout(Duration.ofMinutes(3)).header("Accept", "application/octet-stream")
                    .header("User-Agent", "LobbySystem-Updater").header("Authorization", "Bearer " + cfg().githubToken).build(), HttpResponse.BodyHandlers.ofFile(to));
            String next = first.headers().firstValue("Location").orElse(null);
            if (first.statusCode() / 100 != 3 || next == null) return first;
            target = target.resolve(next);
        }
        return http.send(HttpRequest.newBuilder(target).timeout(Duration.ofMinutes(3)).header("User-Agent", "LobbySystem-Updater").build(),
                HttpResponse.BodyHandlers.ofFile(to));
    }

    private static boolean looksLikeJar(Path p) throws IOException {
        try (var in = Files.newInputStream(p)) {
            byte[] b = in.readNBytes(2);
            return b.length == 2 && b[0] == 'P' && b[1] == 'K';
        }
    }

    private static File jarOf(Plugin p) {
        try {
            var src = p.getClass().getProtectionDomain().getCodeSource();
            if (src == null) return null;
            File f = new File(src.getLocation().toURI());
            return f.isFile() && f.getName().endsWith(".jar") ? f : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Versionsvergleich "2.24.0" vs "2.3.1" (numerisch je Teil) */
    public static int compare(String a, String b) {
        String[] x = a.split("[.\\-]"), y = b.split("[.\\-]");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int u = i < x.length ? num(x[i]) : 0, v = i < y.length ? num(y[i]) : 0;
            if (u != v) return Integer.compare(u, v);
        }
        return 0;
    }

    private static int num(String s) {
        try {
            return Integer.parseInt(s.replaceAll("\\D", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void tell(CommandSender s, String msg) {
        if (s == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> s.sendMessage(de.crafterteam.lobbysystem.util.Text.parse(plugin.configs().cfg().prefix + msg)));
    }

    // ---------------------------------------------------------------- Neustart

    private void restartIfEmpty() {
        if (pending.isEmpty() || !cfg().restartWhenEmpty || !Bukkit.getOnlinePlayers().isEmpty()) return;
        if (System.currentTimeMillis() - started < 10 * 60_000L) return;   // nicht direkt nach dem Start (Schleifen-Schutz)
        // Schutz: wurde für genau diese Versionen schon einmal neu gestartet, ohne dass das Update griff → nicht nochmal
        File state = new File(plugin.getDataFolder(), "updater-last-restart.txt");
        String key = new java.util.TreeMap<>(pending).toString();
        try {
            if (state.isFile() && Files.readString(state.toPath()).trim().equals(key)) return;
            Files.writeString(state.toPath(), key);
        } catch (IOException ignored) {
        }
        plugin.getLogger().info("Server ist leer – Neustart für Updates: " + key);
        Bukkit.shutdown();
    }

    public List<String> describe() {
        List<String> out = new ArrayList<>();
        pending.forEach((k, v) -> out.add(k + " → " + v));
        return out;
    }
}
