package de.crafterteam.lobbysystem.storage;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.api.GameAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.util.UUID;

/** Implementierung der GameAPI – schreibt in ls_game_stats / ls_servers / ls_players. */
public final class GameStatsService implements GameAPI {

    private final LobbySystem plugin;

    public GameStatsService(LobbySystem plugin) {
        this.plugin = plugin;
    }

    /**
     * Auf dem gemeinsamen Turnier-Server melden sich mehrere Spielmodi: Jedes Plugin behält seine eigene Spiel-ID für Stats,
     * nach außen (Navigator, Lobby) zählt dort nur das Turnier.
     */
    private final java.util.Map<String, String> games = new java.util.concurrent.ConcurrentHashMap<>();

    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    /** Name des Plugins, das die API gerade aufruft (null = LobbySystem selbst) */
    private String caller() {
        ClassLoader own = getClass().getClassLoader();
        return WALKER.walk(frames -> frames.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(c -> c.getClassLoader() != null && c.getClassLoader() != own)
                .map(c -> {
                    try {
                        return org.bukkit.plugin.java.JavaPlugin.getProvidingPlugin(c).getName();
                    } catch (IllegalArgumentException | IllegalStateException e) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull).findFirst().orElse(null));
    }

    /** true, wenn dieser Server dem Turnier gehört und ein anderes Plugin fragt */
    private boolean foreign(String caller) {
        return games.containsKey("Turnier") && !"Turnier".equals(caller);
    }

    /** Alle Spielmodi auf diesem Server (normalerweise genau einer) */
    public java.util.Set<String> localGames() {
        java.util.Set<String> out = new java.util.LinkedHashSet<>(games.values());
        if (plugin.servers().game() != null) out.add(plugin.servers().game());
        return out;
    }

    @Override
    public void setGame(String gameId) {
        String caller = caller();
        if (caller != null) games.put(caller, gameId);
        if (foreign(caller)) return;
        plugin.servers().game(gameId);
        plugin.servers().heartbeat();
    }

    @Override
    public String game() {
        String caller = caller();
        String own = caller == null ? null : games.get(caller);
        return own == null ? plugin.servers().game() : own;
    }

    @Override
    public void setState(String state) {
        if (foreign(caller())) return;
        plugin.servers().state(state);
        plugin.servers().heartbeat();
    }

    @Override
    public void addStats(UUID uuid, String name, int wins, int kills, int deaths, int games) {
        addStatsFor(game(), uuid, name, wins, kills, deaths, games);
    }

    /** Elo eines Spielers in einem Modus (0 = noch keine) */
    public java.util.concurrent.CompletableFuture<Integer> elo(String game, UUID uuid) {
        return plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("select elo from ls_game_stats where uuid = ? and game = ?")) {
                ps.setString(1, uuid.toString());
                ps.setString(2, game);
                try (java.sql.ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }

    public void setElo(String game, UUID uuid, String name, int elo) {
        addStatsFor(game, uuid, name, 0, 0, 0, 0);
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("update ls_game_stats set elo = ? where uuid = ? and game = ?")) {
                ps.setInt(1, elo);
                ps.setString(2, uuid.toString());
                ps.setString(3, game);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Stats für einen bestimmten Spielmodus (z. B. Lobby-Minispiele "duels", "tictactoe", "connect4"). */
    public void addStatsFor(String game, UUID uuid, String name, int wins, int kills, int deaths, int games) {
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("update ls_game_stats set name = ?, wins = wins + ?, kills = kills + ?, "
                    + "deaths = deaths + ?, games = games + ?, updated = ? where uuid = ? and game = ?")) {
                ps.setString(1, name);
                ps.setInt(2, wins);
                ps.setInt(3, kills);
                ps.setInt(4, deaths);
                ps.setInt(5, games);
                ps.setLong(6, System.currentTimeMillis());
                ps.setString(7, uuid.toString());
                ps.setString(8, game);
                if (ps.executeUpdate() > 0) return null;
            }
            try (PreparedStatement ps = con.prepareStatement("insert into ls_game_stats (uuid, game, name, wins, kills, deaths, games, level, updated) "
                    + "values (?, ?, ?, ?, ?, ?, ?, 0, ?)")) {
                ps.setString(1, uuid.toString());
                ps.setString(2, game);
                ps.setString(3, name);
                ps.setInt(4, Math.max(0, wins));
                ps.setInt(5, Math.max(0, kills));
                ps.setInt(6, Math.max(0, deaths));
                ps.setInt(7, Math.max(0, games));
                ps.setLong(8, System.currentTimeMillis());
                ps.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public void setLevel(UUID uuid, String name, int level) {
        addStats(uuid, name, 0, 0, 0, 0);
        String game = game();
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("update ls_game_stats set level = ? where uuid = ? and game = ?")) {
                ps.setInt(1, level);
                ps.setString(2, uuid.toString());
                ps.setString(3, game);
                ps.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public void addXp(UUID uuid, long xp) {
        if (xp <= 0) return;
        Runnable r = () -> {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                if (plugin.lobbyMode()) plugin.levels().addXp(p, xp);
                else plugin.data().get(p).addXp(xp);
                return;
            }
            plugin.database().submit(con -> {
                try (PreparedStatement ps = con.prepareStatement("update ls_players set xp = xp + ? where uuid = ?")) {
                    ps.setLong(1, xp);
                    ps.setString(2, uuid.toString());
                    ps.executeUpdate();
                }
                return null;
            });
        };
        if (Bukkit.isPrimaryThread()) r.run();
        else Bukkit.getScheduler().runTask(plugin, r);
    }
}
