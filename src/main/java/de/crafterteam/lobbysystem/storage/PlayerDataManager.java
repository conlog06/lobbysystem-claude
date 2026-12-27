package de.crafterteam.lobbysystem.storage;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class PlayerDataManager {

    private final JavaPlugin plugin;
    private final Database db;
    private final Map<UUID, PlayerData> cache = new ConcurrentHashMap<>();

    public PlayerDataManager(JavaPlugin plugin, Database db) {
        this.plugin = plugin;
        this.db = db;
    }

    /** Wird im AsyncPreLogin aufgerufen (eigener Thread) – darf kurz blockieren. */
    public void preload(UUID uuid, String name) {
        try {
            PlayerData data = db.submit(con -> load(con, uuid, name)).get(8, TimeUnit.SECONDS);
            cache.put(uuid, data);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Konnte Daten von " + name + " nicht laden – nutze vorerst Standardwerte, neuer Versuch folgt.", e);
            cache.put(uuid, incomplete(uuid, name));
        }
    }

    private static PlayerData incomplete(UUID uuid, String name) {
        PlayerData d = new PlayerData(uuid, name);
        d.incomplete(true);
        return d;
    }

    /** Alle 30 s: Spieler, deren Daten beim Login nicht geladen werden konnten, nachladen (Coins/XP seitdem bleiben erhalten). */
    public void retryIncomplete() {
        for (PlayerData old : new ArrayList<>(cache.values())) {
            if (!old.incomplete()) continue;
            if (org.bukkit.Bukkit.getPlayer(old.uuid()) == null) continue;
            db.submit(con -> load(con, old.uuid(), old.name())).thenAccept(d -> org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                if (cache.get(old.uuid()) != old) return;   // inzwischen neu geladen oder ausgeloggt
                long[] deltas = old.drainDeltas();
                long playtime = old.drainPlaytime(), xp = old.drainXp();
                if (deltas[2] == 1) d.coins(old.coins());
                else if (deltas[0] != 0) d.addCoins(deltas[0]);
                if (deltas[1] != 0) d.addLose((int) deltas[1]);
                if (playtime != 0) d.addPlaytime(playtime);
                if (xp != 0) d.addXp(xp);
                cache.put(old.uuid(), d);
                plugin.getLogger().info("Daten von " + old.name() + " nachgeladen.");
            }));
        }
    }

    /** Für bereits verbundene Spieler (Plugin-Reload): asynchron laden, danach callback im Main-Thread. */
    public void preloadAsync(Player player, Runnable callback) {
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        db.submit(con -> load(con, uuid, name)).whenComplete((d, err) -> org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
            cache.put(uuid, d != null ? d : incomplete(uuid, name));
            if (player.isOnline()) callback.run();
        }));
    }

    private PlayerData load(Connection con, UUID uuid, String name) throws SQLException {
        PlayerData data = new PlayerData(uuid, name);
        try (PreparedStatement ps = con.prepareStatement("select * from ls_players where uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    data.loadCoins(rs.getLong("coins"));
                    data.loadLose(rs.getInt("lose"));
                    data.loadPlaytime(rs.getLong("playtime"));
                    data.lastDaily(rs.getLong("last_daily"));
                    data.lastPremium(rs.getLong("last_premium"));
                    data.loadSettings(rs.getString("settings"));
                    data.loadSelected(rs.getString("selected"));
                    data.loadOwned(rs.getString("owned"));
                    data.streak(rs.getInt("streak"));
                    data.loadFriendSettings(rs.getString("friend_settings"));
                    data.loadXp(rs.getLong("xp"));
                    data.loadCookies(rs.getDouble("cookies"), rs.getString("cookie_data"));
                    data.loadExtra(rs.getString("extra"));
                } else {
                    try (PreparedStatement ins = con.prepareStatement(
                            "insert into ls_players (uuid, name, settings, selected, owned) values (?, ?, ?, '', '')")) {
                        ins.setString(1, uuid.toString());
                        ins.setString(2, name);
                        ins.setString(3, data.settingsString());
                        ins.executeUpdate();
                        data.firstJoin(true);
                    }
                }
            }
        }
        data.name(name);
        data.markSaved(data.absoluteFields());
        data.clean();
        return data;
    }

    public PlayerData get(Player player) {
        return cache.computeIfAbsent(player.getUniqueId(), id -> new PlayerData(id, player.getName()));
    }

    public Optional<PlayerData> cached(UUID uuid) {
        return Optional.ofNullable(cache.get(uuid));
    }

    public Collection<PlayerData> all() {
        return cache.values();
    }

    public CompletableFuture<Void> save(PlayerData data) {
        if (!data.dirty()) return CompletableFuture.completedFuture(null);
        data.clean();
        long[] deltas = data.drainDeltas();
        long playtime = data.drainPlaytime();
        long xpDelta = data.drainXp();
        long absoluteCoins = data.coins();
        return db.submit(con -> {
            try {
                write(con, data, deltas, playtime, absoluteCoins, xpDelta);
            } catch (SQLException | RuntimeException e) {
                data.restore(deltas, playtime, xpDelta);   // nichts verlieren – beim nächsten Speichern erneut
                throw e;
            }
            return null;
        });
    }

    private void write(Connection con, PlayerData d, long[] deltas, long playtime, long absoluteCoins, long xpDelta) throws SQLException {
        // Differenzen immer, übrige Felder nur bei Änderung (und nie, wenn das Laden fehlgeschlagen war)
        Map<String, Object> changed = d.incomplete() ? Map.of() : d.changedFields();
        StringBuilder sql = new StringBuilder("update ls_players set name = ?, ").append(deltas[2] == 1 ? "coins = ?" : "coins = coins + ?")
                .append(", lose = lose + ?, playtime = playtime + ?, xp = xp + ?");
        for (String column : changed.keySet()) sql.append(", ").append(column).append(" = ?");
        sql.append(" where uuid = ?");
        try (PreparedStatement ps = con.prepareStatement(sql.toString())) {
            int i = 1;
            ps.setString(i++, d.name());
            ps.setLong(i++, deltas[2] == 1 ? absoluteCoins : deltas[0]);
            ps.setLong(i++, deltas[1]);
            ps.setLong(i++, playtime);
            ps.setLong(i++, xpDelta);
            for (Object v : changed.values()) ps.setObject(i++, v);
            ps.setString(i, d.uuid().toString());
            if (ps.executeUpdate() == 0) {
                try (PreparedStatement ins = con.prepareStatement("insert into ls_players "
                        + "(uuid, name, coins, lose, playtime, last_daily, last_premium, settings, selected, owned) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    ins.setString(1, d.uuid().toString());
                    ins.setString(2, d.name());
                    ins.setLong(3, d.coins());
                    ins.setInt(4, d.lose());
                    ins.setLong(5, d.playtime());
                    ins.setLong(6, d.lastDaily());
                    ins.setLong(7, d.lastPremium());
                    ins.setString(8, d.settingsString());
                    ins.setString(9, d.selectedString());
                    ins.setString(10, d.ownedString());
                    ins.executeUpdate();
                }
            }
        }
        d.markSaved(changed);
    }

    public void unload(UUID uuid) {
        PlayerData data = cache.remove(uuid);
        if (data != null) save(data);
    }

    public void saveAll() {
        for (PlayerData d : new ArrayList<>(cache.values())) save(d);
    }

    /** Beim Deaktivieren: alles speichern und warten. */
    public void saveAllBlocking() {
        CompletableFuture<?>[] futures = new ArrayList<>(cache.values()).stream().map(this::save).toArray(CompletableFuture[]::new);
        try {
            CompletableFuture.allOf(futures).get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Nicht alle Spielerdaten konnten gespeichert werden.", e);
        }
    }

    // ---------------------------------------------------------------- Offline-Zugriff (Coins-Befehl)

    public record OfflineCoins(String name, long coins) {
    }

    /** Spieler-Profil aus der Datenbank (für Freunde, Party, Clan). */
    public record Profile(UUID uuid, String name, String server, long lastSeen, String friendSettings) {
        public boolean online() {
            return server != null && !server.isEmpty();
        }

        /** Einstellung aus friend_settings ("req", "party", "notify") – Standard: an */
        public boolean setting(String key) {
            return friendSettings == null || !friendSettings.contains(key + "=0");
        }
    }

    private static Profile profile(ResultSet rs) throws SQLException {
        return new Profile(UUID.fromString(rs.getString("uuid")), rs.getString("name"),
                rs.getString("online_server"), rs.getLong("last_seen"), rs.getString("friend_settings"));
    }

    public CompletableFuture<Optional<Profile>> lookup(String name) {
        return db.submit(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "select p.uuid, p.name, case when s.updated > ? then p.online_server else '' end as online_server, p.last_seen, p.friend_settings "
                            + "from ls_players p left join ls_servers s on s.name = p.online_server where " + de.crafterteam.lobbysystem.storage.Database.nameEq("p.name"))) {
                ps.setLong(1, System.currentTimeMillis() - 45_000L);
                ps.setString(2, name);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(profile(rs)) : Optional.<Profile>empty();
                }
            }
        });
    }

    /** Synchron im DB-Thread nutzbar (innerhalb von db.submit). */
    public static Map<UUID, Profile> profiles(Connection con, Collection<UUID> ids) throws SQLException {
        Map<UUID, Profile> out = new java.util.LinkedHashMap<>();
        if (ids.isEmpty()) return out;
        String in = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        try (PreparedStatement ps = con.prepareStatement(
                "select p.uuid, p.name, case when s.updated > ? then p.online_server else '' end as online_server, p.last_seen, p.friend_settings "
                        + "from ls_players p left join ls_servers s on s.name = p.online_server where p.uuid in (" + in + ")")) {
            ps.setLong(1, System.currentTimeMillis() - 45_000L);
            int i = 2;
            for (UUID id : ids) ps.setString(i++, id.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Profile p = profile(rs);
                    out.put(p.uuid(), p);
                }
            }
        }
        return out;
    }

    /** Online-Status für Freunde (server = Proxy-Name der Lobby, leer = offline). */
    public void presence(UUID uuid, String server) {
        db.submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("update ls_players set online_server = ?, last_seen = ? where uuid = ?")) {
                ps.setString(1, server == null ? "" : server);
                ps.setLong(2, System.currentTimeMillis());
                ps.setString(3, uuid.toString());
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Offline setzen – aber nur, wenn der Spieler nicht schon auf einer anderen Lobby eingetragen ist. */
    public void offline(UUID uuid, String thisServer) {
        db.submit(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "update ls_players set online_server = '', last_seen = ? where uuid = ? and online_server = ?")) {
                ps.setLong(1, System.currentTimeMillis());
                ps.setString(2, uuid.toString());
                ps.setString(3, thisServer);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public Database db() {
        return db;
    }

    public CompletableFuture<Optional<OfflineCoins>> offlineCoins(String name) {
        return db.submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("select name, coins from ls_players where " + de.crafterteam.lobbysystem.storage.Database.nameEq("name"))) {
                ps.setString(1, name);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return Optional.of(new OfflineCoins(rs.getString("name"), rs.getLong("coins")));
                }
            }
            return Optional.empty();
        });
    }

    /** Cookie-Stand eines Spielers (auch offline) inkl. Platz in der Rangliste. */
    public record CookieInfo(String name, double cookies, String data, long place) {
    }

    public CompletableFuture<Optional<CookieInfo>> cookieInfo(String name) {
        return db.submit(con -> {
            String n;
            double cookies;
            String data;
            try (PreparedStatement ps = con.prepareStatement("select name, cookies, cookie_data from ls_players where " + Database.nameEq("name"))) {
                ps.setString(1, name);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Optional.empty();
                    n = rs.getString("name");
                    cookies = rs.getDouble("cookies");
                    data = rs.getString("cookie_data");
                }
            }
            return Optional.of(new CookieInfo(n, cookies, data == null ? "" : data, cookiePlace(con, cookies)));
        });
    }

    public static long cookiePlace(Connection con, double cookies) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("select count(*) from ls_players where cookies > ?")) {
            ps.setDouble(1, cookies);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) + 1 : 1;
            }
        }
    }

    /** Kekse offline gutschreiben. @return neuer Stand oder empty, wenn Spieler unbekannt */
    public CompletableFuture<Optional<CookieInfo>> offlineAddCookies(String name, double amount) {
        return db.submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("update ls_players set cookies = case when cookies + ? < 0 then 0 else cookies + ? end where " + Database.nameEq("name"))) {
                ps.setDouble(1, amount);
                ps.setDouble(2, amount);
                ps.setString(3, name);
                if (ps.executeUpdate() == 0) return Optional.empty();
            }
            try (PreparedStatement ps = con.prepareStatement("select name, cookies from ls_players where " + Database.nameEq("name"))) {
                ps.setString(1, name);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return Optional.of(new CookieInfo(rs.getString("name"), rs.getDouble("cookies"), "", 0));
                }
            }
            return Optional.empty();
        });
    }

    /** mode: add / remove / set  → liefert neuen Stand oder empty, wenn Spieler unbekannt */
    public CompletableFuture<Optional<OfflineCoins>> offlineModify(String name, String mode, long amount) {
        return db.submit(con -> {
            String sql = switch (mode) {
                case "set" -> "update ls_players set coins = ? where " + de.crafterteam.lobbysystem.storage.Database.nameEq("name");
                case "remove" -> "update ls_players set coins = case when coins - ? < 0 then 0 else coins - ? end where " + de.crafterteam.lobbysystem.storage.Database.nameEq("name");
                default -> "update ls_players set coins = coins + ? where " + de.crafterteam.lobbysystem.storage.Database.nameEq("name");
            };
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setLong(1, amount);
                if (mode.equals("remove")) {
                    ps.setLong(2, amount);
                    ps.setString(3, name);
                } else {
                    ps.setString(2, name);
                }
                if (ps.executeUpdate() == 0) return Optional.empty();
            }
            try (PreparedStatement ps = con.prepareStatement("select name, coins from ls_players where " + de.crafterteam.lobbysystem.storage.Database.nameEq("name"))) {
                ps.setString(1, name);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return Optional.of(new OfflineCoins(rs.getString("name"), rs.getLong("coins")));
                }
            }
            return Optional.empty();
        });
    }
}
