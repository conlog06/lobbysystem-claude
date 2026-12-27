package de.crafterteam.lobbysystem.storage;

import de.crafterteam.lobbysystem.config.PluginConfig;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * MySQL (geteilt mit anderen Servern) oder lokal SQLite. Alle Zugriffe laufen über
 * einen eigenen Thread – der Main-Thread wird nie blockiert.
 */
public final class Database {

    @FunctionalInterface
    public interface SqlTask<T> {
        T run(Connection con) throws SQLException;
    }

    private final JavaPlugin plugin;
    private final PluginConfig.MySql settings;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "LobbySystem-Database");
        t.setDaemon(true);
        return t;
    });
    private Connection connection;

    public Database(JavaPlugin plugin, PluginConfig.MySql settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    public boolean isMySql() {
        return settings.enabled;
    }

    public void connect() throws Exception {
        submit(con -> {
            try (Statement st = con.createStatement()) {
                st.executeUpdate("create table if not exists ls_players ("
                        + "uuid varchar(36) not null primary key, "
                        + "name varchar(16) not null, "
                        + "coins bigint not null default 0, "
                        + "lose int not null default 0, "
                        + "playtime bigint not null default 0, "
                        + "last_daily bigint not null default 0, "
                        + "last_premium bigint not null default 0, "
                        + "settings varchar(255) not null default '', "
                        + "selected varchar(255) not null default '', "
                        + "owned text)");
                st.executeUpdate("create table if not exists ls_licenses ("
                        + "id varchar(36) not null primary key, "
                        + "holder varchar(64) not null, "
                        + "created bigint not null, "
                        + "expires bigint not null, "
                        + "created_by varchar(16) not null, "
                        + "license_key text not null)");
                // ---- Social: Freunde, Party, Clan, Server-Registry
                st.executeUpdate("create table if not exists ls_friends ("
                        + "uuid varchar(36) not null, friend varchar(36) not null, since bigint not null, "
                        + "primary key (uuid, friend))");
                st.executeUpdate("create table if not exists ls_friend_requests ("
                        + "sender varchar(36) not null, receiver varchar(36) not null, created bigint not null, "
                        + "primary key (sender, receiver))");
                st.executeUpdate("create table if not exists ls_parties ("
                        + "id varchar(36) not null primary key, leader varchar(36) not null, created bigint not null)");
                st.executeUpdate("create table if not exists ls_party_members ("
                        + "uuid varchar(36) not null primary key, party_id varchar(36) not null, joined bigint not null)");
                st.executeUpdate("create table if not exists ls_party_invites ("
                        + "party_id varchar(36) not null, uuid varchar(36) not null, expires bigint not null, "
                        + "primary key (party_id, uuid))");
                st.executeUpdate("create table if not exists ls_clans ("
                        + "id varchar(36) not null primary key, name varchar(32) not null, tag varchar(8) not null, "
                        + "owner varchar(36) not null, created bigint not null)");
                st.executeUpdate("create table if not exists ls_clan_members ("
                        + "uuid varchar(36) not null primary key, clan_id varchar(36) not null, role int not null default 0, "
                        + "joined bigint not null)");
                st.executeUpdate("create table if not exists ls_clan_invites ("
                        + "clan_id varchar(36) not null, uuid varchar(36) not null, expires bigint not null, "
                        + "primary key (clan_id, uuid))");
                st.executeUpdate("create table if not exists ls_servers ("
                        + "name varchar(64) not null primary key, online int not null default 0, "
                        + "max_players int not null default 0, updated bigint not null default 0)");
            }
            // ---- Spalten-Migration für bestehende Installationen (v2.0 -> v2.1)
            addColumn(con, "ls_players", "online_server", "varchar(64) not null default ''");
            addColumn(con, "ls_players", "last_seen", "bigint not null default 0");
            addColumn(con, "ls_players", "streak", "int not null default 0");
            addColumn(con, "ls_players", "friend_settings", "varchar(64) not null default ''");
            addColumn(con, "ls_clans", "color", "varchar(16) not null default 'yellow'");
            // ---- Level & Cookie Clicker (v2.5)
            addColumn(con, "ls_players", "xp", "bigint not null default 0");
            addColumn(con, "ls_players", "cookies", "double not null default 0");
            addColumn(con, "ls_players", "cookie_data", "varchar(512) not null default ''");
            // ---- 2.13: Saison-Pass, Kisten, Booster, PvP, Votes
            addColumn(con, "ls_players", "extra", "text");
            // ---- 2.14: Indizes für schnelle Namens-Lookups & Bestenlisten
            mysqlMode = isMySql();
            index(con, "ls_players", "idx_ls_players_name", "name");
            index(con, "ls_players", "idx_ls_players_coins", "coins");
            index(con, "ls_players", "idx_ls_players_xp", "xp");
            index(con, "ls_players", "idx_ls_players_server", "online_server");
            try (Statement st = con.createStatement()) {
                st.executeUpdate("create table if not exists ls_boosters (id varchar(36) not null primary key, "
                        + "type varchar(8) not null, multiplier double not null, ends bigint not null, owner varchar(16) not null default '')");
                st.executeUpdate("create table if not exists ls_pending (id varchar(36) not null primary key, "
                        + "name varchar(16) not null, reward varchar(255) not null, created bigint not null)");
            }
            // ---- Spielmodus-Integration (MissileWars & Co.)
            addColumn(con, "ls_servers", "state", "varchar(32) not null default ''");
            addColumn(con, "ls_servers", "game", "varchar(32) not null default ''");
            try (Statement st = con.createStatement()) {
                st.executeUpdate("create table if not exists ls_duel_kits (uuid varchar(36) not null primary key, data mediumtext not null, updated bigint not null)");
                st.executeUpdate("create table if not exists ls_kit_codes (code varchar(8) not null primary key, owner varchar(36) not null, "
                        + "name varchar(32) not null, data mediumtext not null, created bigint not null)");
                st.executeUpdate("create table if not exists ls_duel_kit_slots (uuid varchar(36) not null, slot int not null, name varchar(32) not null, "
                        + "data mediumtext not null, updated bigint not null, primary key (uuid, slot))");
                st.executeUpdate("create table if not exists ls_game_commands (id varchar(36) not null primary key, uuid varchar(36) not null, "
                        + "game varchar(32) not null, command varchar(255) not null, created bigint not null)");
                st.executeUpdate("create table if not exists ls_game_stats (uuid varchar(36) not null, game varchar(32) not null, "
                        + "name varchar(16) not null, wins int not null default 0, kills int not null default 0, "
                        + "deaths int not null default 0, games int not null default 0, level int not null default 0, "
                        + "updated bigint not null default 0, primary key (uuid, game))");
            }
            try (Statement st = con.createStatement()) {
                // Lobby-Auswahl für Spielmodi mit mehreren Runden (MissileWars) + Beitrittswünsche
                st.executeUpdate("create table if not exists ls_game_lobbies (server varchar(64) not null, game varchar(32) not null, "
                        + "lobby_id int not null, map varchar(64) not null, state varchar(16) not null, players int not null default 0, "
                        + "max_players int not null default 0, updated bigint not null default 0, primary key (server, game, lobby_id))");
                st.executeUpdate("create table if not exists ls_game_joins (uuid varchar(36) not null primary key, server varchar(64) not null, "
                        + "game varchar(32) not null, lobby_id int not null, created bigint not null)");
            }
            addColumn(con, "ls_game_stats", "elo", "int not null default 0");
            index(con, "ls_game_commands", "idx_ls_game_commands_uuid", "uuid, game");
            try (Statement st = con.createStatement()) {
                // Parkour-Bestzeiten & Wochen-Challenges
                st.executeUpdate("create table if not exists ls_parkour_times (uuid varchar(36) not null, course varchar(32) not null, "
                        + "name varchar(16) not null, best_ms bigint not null, runs int not null default 0, updated bigint not null default 0, "
                        + "primary key (uuid, course))");
                st.executeUpdate("create table if not exists ls_parkour_ghosts (uuid varchar(36) not null, course varchar(32) not null, "
                        + "name varchar(16) not null, time_ms bigint not null, data mediumtext not null, primary key (uuid, course))");
                st.executeUpdate("create table if not exists ls_ranked_state (id int not null primary key, season varchar(7) not null)");
                st.executeUpdate("create table if not exists ls_elo_seasons (season varchar(7) not null, uuid varchar(36) not null, "
                        + "name varchar(16) not null, elo int not null, place int not null, claimed int not null default 0, primary key (season, uuid))");
                st.executeUpdate("create table if not exists ls_event_log (id varchar(64) not null primary key, created bigint not null)");
                st.executeUpdate("create table if not exists ls_network (id varchar(32) not null primary key, data text not null, updated bigint not null default 0)");
                st.executeUpdate("create table if not exists ls_plugins (server varchar(64) not null, plugin varchar(64) not null, "
                        + "version varchar(32) not null, pending varchar(32) not null default '', updated bigint not null default 0, primary key (server, plugin))");
                st.executeUpdate("create table if not exists ls_turnier_tips (tournament_id varchar(36) not null, uuid varchar(36) not null, name varchar(16) not null, "
                        + "pick varchar(36) not null, created bigint not null, settled int not null default 0, correct int not null default 0, primary key (tournament_id, uuid))");
                st.executeUpdate("create table if not exists ls_referrals (uuid varchar(36) not null primary key, name varchar(16) not null, referrer varchar(36) not null, "
                        + "referrer_name varchar(16) not null, created bigint not null, done int not null default 0, paid int not null default 0)");
                st.executeUpdate("create table if not exists ls_weekly (uuid varchar(36) not null, week varchar(10) not null, "
                        + "challenge varchar(32) not null, baseline bigint not null default 0, claimed int not null default 0, "
                        + "primary key (uuid, week, challenge))");
            }
            index(con, "ls_referrals", "idx_ls_referrals_referrer", "referrer");
            return null;
        }).get(15, TimeUnit.SECONDS);
    }

    private static volatile boolean mysqlMode;

    /**
     * Groß-/kleinschreibungs-unabhängiger Namensvergleich, der den Index nutzt
     * (statt lower(name) = lower(?), das jeden Lookup zum Full-Table-Scan macht).
     */
    public static String nameEq(String column) {
        return mysqlMode ? column + " = ?" : column + " = ? collate nocase";
    }

    private static void index(Connection con, String table, String name, String columns) throws SQLException {
        try (java.sql.ResultSet rs = con.getMetaData().getIndexInfo(con.getCatalog(), null, table, false, false)) {
            while (rs.next()) if (name.equalsIgnoreCase(rs.getString("INDEX_NAME"))) return;
        }
        try (Statement st = con.createStatement()) {
            st.executeUpdate("create index " + name + " on " + table + " (" + columns + ")");
        }
    }

    private static void addColumn(Connection con, String table, String column, String definition) throws SQLException {
        boolean exists = false;
        try (java.sql.ResultSet rs = con.getMetaData().getColumns(con.getCatalog(), null, table, null)) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("COLUMN_NAME"))) {
                    exists = true;
                    break;
                }
            }
        }
        if (!exists) {
            try (Statement st = con.createStatement()) {
                st.executeUpdate("alter table " + table + " add column " + column + " " + definition);
            }
        }
    }

    /** letzte erfolgreiche Abfrage / nächster Verbindungsversuch / letzte Fehlermeldung (nur Datenbank-Thread) */
    private long lastOk, retryAt, lastDownLog;

    /** Verbindungsfehler kurz melden (höchstens einmal pro Minute) statt für jede Abfrage einen Stacktrace */
    private void failed(SQLException e) {
        lastOk = 0; // nächste Abfrage prüft die Verbindung
        if (e.getSQLState() == null || !e.getSQLState().startsWith("08")) {
            plugin.getLogger().log(Level.WARNING, "Datenbank-Fehler: " + e.getMessage(), e);
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastDownLog < 60_000L) return;
        lastDownLog = now;
        plugin.getLogger().warning("Datenbank nicht erreichbar, neuer Versuch alle 5 Sekunden: " + e.getMessage());
    }

    private static String withTimeouts(String properties) {
        String p = properties == null ? "" : properties;
        // ohne Limit hing der Datenbank-Thread bei einem Ausfall minutenlang
        if (!p.contains("connectTimeout")) p += (p.isBlank() ? "" : "&") + "connectTimeout=4000";
        if (!p.contains("socketTimeout")) p += "&socketTimeout=30000";
        return p;
    }

    private Connection connection() throws SQLException {
        long now = System.currentTimeMillis();
        // Nur nach einer Pause anpingen – vorher kostete jede Abfrage einen zusätzlichen Weg zum Server
        if (connection != null && (now - lastOk < 5000L || connection.isValid(2))) return connection;
        if (now < retryAt) throw new SQLException("Datenbank nicht erreichbar", "08001");
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
            }
        }
        if (settings.enabled) {
            tryDriver("com.mysql.cj.jdbc.Driver");
            String url = "jdbc:mysql://" + settings.host + ":" + settings.port + "/" + settings.database
                    + "?" + withTimeouts(settings.properties);
            connection = null;
            try {
                connection = DriverManager.getConnection(url, settings.user, settings.password);
            } catch (SQLException e) {
                retryAt = System.currentTimeMillis() + 5000L;
                throw e;
            }
        } else {
            tryDriver("org.sqlite.JDBC");
            File file = new File(plugin.getDataFolder(), "data.db");
            connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        }
        return connection;
    }

    private static void tryDriver(String name) {
        try {
            Class.forName(name);
        } catch (ClassNotFoundException ignored) {
            // Treiber wird ggf. über den ServiceLoader gefunden
        }
    }

    public <T> CompletableFuture<T> submit(SqlTask<T> task) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                T result = task.run(connection());
                lastOk = System.currentTimeMillis();
                return result;
            } catch (SQLException e) {
                failed(e);
                throw new RuntimeException(e);
            }
        }, executor);
    }

    public void shutdown() {
        executor.shutdown();
        try {
            executor.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
            }
        }
    }
}
