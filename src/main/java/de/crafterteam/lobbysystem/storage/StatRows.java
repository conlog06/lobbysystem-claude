package de.crafterteam.lobbysystem.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Spielmodus-Statistiken eines Spielers: einmal gelesen statt eine Abfrage pro Erfolg/Quest.
 * Andere Zähler werden pro Ladevorgang gemerkt. Nur im Datenbank-Thread benutzen.
 */
public final class StatRows {

    private static final List<String> COLUMNS = List.of("wins", "kills", "deaths", "games", "level", "elo");

    private final Connection con;
    private final UUID uuid;
    private Map<String, long[]> rows;
    private final Map<String, Long> memo = new HashMap<>();

    public StatRows(Connection con, UUID uuid) {
        this.con = con;
        this.uuid = uuid;
    }

    private Map<String, long[]> rows() throws SQLException {
        if (rows != null) return rows;
        Map<String, long[]> out = new HashMap<>();
        try (PreparedStatement ps = con.prepareStatement("select game, wins, kills, deaths, games, level, elo from ls_game_stats where uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long[] v = new long[COLUMNS.size()];
                    for (int i = 0; i < v.length; i++) v[i] = rs.getLong(i + 2);
                    out.put(rs.getString(1).toLowerCase(java.util.Locale.ROOT), v);
                }
            }
        }
        return rows = out;
    }

    private List<long[]> of(Collection<String> games) throws SQLException {
        if (games == null) return new ArrayList<>(rows().values());
        List<long[]> out = new ArrayList<>();
        for (String g : games) if (rows().get(g.toLowerCase(java.util.Locale.ROOT)) != null) out.add(rows().get(g.toLowerCase(java.util.Locale.ROOT)));
        return out;
    }

    /** games = null: alle Modi */
    public long sum(String stat, Collection<String> games) throws SQLException {
        int i = COLUMNS.indexOf(stat);
        long n = 0;
        if (i >= 0) for (long[] r : of(games)) n += r[i];
        return n;
    }

    public long max(String stat, Collection<String> games) throws SQLException {
        int i = COLUMNS.indexOf(stat);
        long n = 0;
        if (i >= 0) for (long[] r : of(games)) n = Math.max(n, r[i]);
        return n;
    }

    /** Anzahl Modi mit mindestens 1 in dieser Spalte, ohne die genannten */
    public long count(String stat, Collection<String> without) throws SQLException {
        int i = COLUMNS.indexOf(stat);
        long n = 0;
        for (Map.Entry<String, long[]> e : rows().entrySet()) if (!without.contains(e.getKey()) && e.getValue()[i] > 0) n++;
        return n;
    }

    /** Einzelwert zu diesem Spieler (Abfrage mit genau einem ?), pro Ladevorgang nur einmal gelesen */
    public long single(String sql) throws SQLException {
        Long known = memo.get(sql);
        if (known != null) return known;
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                long v = rs.next() ? rs.getLong(1) : 0;
                memo.put(sql, v);
                return v;
            }
        }
    }
}
