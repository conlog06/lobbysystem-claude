package de.crafterteam.lobbysystem.storage;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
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
        PlayerData data = new PlayerData(uuid, name);
        // Doppel-Login: der alte Stand ist noch da → erst sichern, dann neu laden (gleicher Datenbank-Thread, also in dieser Reihenfolge)
        PlayerData old = cache.put(uuid, data);
        if (old != null) save(old);
        try {
            db.submit(con -> {
                sync(con, data, false);
                return null;
            }).get(8, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            // Nicht schlimm: Vor dem ersten Speichern wird immer erst gelesen, es geht also nichts verloren
            plugin.getLogger().warning("Daten von " + name + " kommen verspätet (Datenbank langsam oder nicht erreichbar).");
        }
    }

    /** Für bereits verbundene Spieler (Plugin-Reload): asynchron laden, danach callback im Main-Thread. */
    public void preloadAsync(Player player, Runnable callback) {
        PlayerData data = new PlayerData(player.getUniqueId(), player.getName());
        data.joined(true);
        cache.put(player.getUniqueId(), data);
        db.submit(con -> {
            sync(con, data, false);
            return null;
        }).whenComplete((d, err) -> org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) callback.run();
        }));
    }

    /** Beim Join aufrufen: Der vorherige Server speichert erst jetzt – kurz danach zweimal mit der Datenbank abgleichen. */
    public void joined(Player player) {
        PlayerData data = get(player);
        data.joined(true);
        for (long delay : new long[]{30L, 120L}) {
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && cache.get(player.getUniqueId()) == data) refresh(data);
            }, delay);
        }
        retry(player, data);
    }

    /** Datenbank war beim Login weg: alle 30 Sekunden nachladen, bis es klappt */
    private void retry(Player player, PlayerData data) {
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (data.loaded() || !player.isOnline() || cache.get(player.getUniqueId()) != data) return;
            refresh(data);
            retry(player, data);
        }, 600L);
    }

    private void refresh(PlayerData data) {
        db.submit(con -> {
            sync(con, data, false);
            return null;
        });
    }

    private static PlayerData.Row row(ResultSet rs) throws SQLException {
        return new PlayerData.Row(rs.getLong("coins"), rs.getInt("lose"), rs.getLong("playtime"), rs.getLong("xp"), rs.getDouble("cookies"),
                rs.getLong("last_daily"), rs.getLong("last_premium"), rs.getInt("streak"), text(rs, "settings"), text(rs, "selected"), text(rs, "owned"),
                text(rs, "friend_settings"), text(rs, "cookie_data"), text(rs, "extra"));
    }

    private static String text(ResultSet rs, String column) throws SQLException {
        String s = rs.getString(column);
        return s == null ? "" : s;
    }

    private static final String SELECT = "select coins, lose, playtime, xp, cookies, last_daily, last_premium, streak, settings, selected, owned, "
            + "friend_settings, cookie_data, extra from ls_players where uuid = ?";

    /**
     * Abgleich im Datenbank-Thread: Zeile lesen, eigene Änderungen einrechnen und (bei write) nur geänderte Spalten schreiben.
     * Ohne write bleiben eigene Änderungen als ungespeichert vorgemerkt.
     */
    private void sync(Connection con, PlayerData d, boolean write) throws SQLException {
        PlayerData.Row before = select(con, d.uuid());
        if (before == null) {
            try (PreparedStatement ins = con.prepareStatement("insert into ls_players (uuid, name, settings, selected, owned) values (?, ?, ?, '', '')")) {
                ins.setString(1, d.uuid().toString());
                ins.setString(2, d.name());
                ins.setString(3, new PlayerData(d.uuid(), d.name()).settingsString());
                ins.executeUpdate();
                if (!d.loaded()) d.firstJoin(true);
            } catch (SQLException e) {
                // anderer Server war schneller → dessen Zeile nehmen
                if (select(con, d.uuid()) == null) throw e;
            }
            before = select(con, d.uuid());
            if (before == null) throw new SQLException("Spieler " + d.name() + " konnte nicht angelegt werden");
        }
        PlayerData.Row after = d.merge(before);
        if (!write) {
            // eigene Änderungen gehören noch nicht der Datenbank
            if (!after.equals(PlayerData.normal(before))) d.rollback(before);
            return;
        }
        try {
            update(con, d, before, after);
        } catch (SQLException | RuntimeException e) {
            d.rollback(before);
            throw e;
        }
    }

    private static PlayerData.Row select(Connection con, UUID uuid) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? row(rs) : null;
            }
        }
    }

    private static void update(Connection con, PlayerData d, PlayerData.Row a, PlayerData.Row b) throws SQLException {
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("name = ?");
        args.add(d.name());
        // Zahlen als Differenz: gleichzeitige Buchungen (Turnier-Wetten, andere Server) bleiben erhalten
        delta(sets, args, "coins", b.coins() - a.coins());
        delta(sets, args, "lose", b.lose() - a.lose());
        delta(sets, args, "playtime", b.playtime() - a.playtime());
        delta(sets, args, "xp", b.xp() - a.xp());
        if (b.cookies() != a.cookies()) {
            sets.add("cookies = cookies + ?");
            args.add(b.cookies() - a.cookies());
        }
        changed(sets, args, "last_daily", a.lastDaily(), b.lastDaily());
        changed(sets, args, "last_premium", a.lastPremium(), b.lastPremium());
        changed(sets, args, "streak", a.streak(), b.streak());
        changed(sets, args, "settings", a.settings(), b.settings());
        changed(sets, args, "selected", a.selected(), b.selected());
        changed(sets, args, "owned", a.owned(), b.owned());
        changed(sets, args, "friend_settings", a.friendSettings(), b.friendSettings());
        changed(sets, args, "cookie_data", a.cookieData(), b.cookieData());
        changed(sets, args, "extra", a.extra(), b.extra());
        try (PreparedStatement ps = con.prepareStatement("update ls_players set " + String.join(", ", sets) + " where uuid = ?")) {
            int i = 1;
            for (Object o : args) ps.setObject(i++, o);
            ps.setString(i, d.uuid().toString());
            ps.executeUpdate();
        }
    }

    private static void delta(List<String> sets, List<Object> args, String column, long value) {
        if (value == 0) return;
        sets.add(column + " = " + column + " + ?");
        args.add(value);
    }

    private static void changed(List<String> sets, List<Object> args, String column, Object a, Object b) {
        if (a.equals(b)) return;
        sets.add(column + " = ?");
        args.add(b);
    }

    public PlayerData get(Player player) {
        PlayerData d = cache.get(player.getUniqueId());
        if (d != null) return d;
        PlayerData fresh = new PlayerData(player.getUniqueId(), player.getName());
        // schon weg (verspäteter Task nach dem Verlassen) → nicht wieder in den Cache legen
        if (!player.isOnline()) return fresh;
        PlayerData old = cache.putIfAbsent(player.getUniqueId(), fresh);
        if (old != null) return old;
        fresh.joined(true);
        refresh(fresh);
        return fresh;
    }

    public Optional<PlayerData> cached(UUID uuid) {
        return Optional.ofNullable(cache.get(uuid));
    }

    public Collection<PlayerData> all() {
        return cache.values();
    }

    public CompletableFuture<Void> save(PlayerData data) {
        if (!data.dirty()) return CompletableFuture.completedFuture(null);
        return db.submit(con -> {
            if (!data.dirty()) return null; // ein früherer Auftrag hat schon alles gespeichert
            data.clean();
            try {
                sync(con, data, true);
            } catch (SQLException | RuntimeException e) {
                data.markDirty(); // beim nächsten Durchlauf noch einmal
                throw e;
            }
            return null;
        });
    }

    public void unload(UUID uuid) {
        PlayerData data = cache.get(uuid);
        // Doppel-Login: im Cache liegt schon der Stand der neuen Verbindung
        if (data == null || !data.joined()) return;
        cache.remove(uuid, data);
        save(data);
    }

    public void saveAll() {
        long old = System.currentTimeMillis() - 300_000L;
        for (PlayerData d : new ArrayList<>(cache.values())) {
            // Login abgebrochen (nie gejoint) → aus dem Speicher
            if (!d.joined() && d.created() < old) cache.remove(d.uuid(), d);
            else save(d);
        }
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
