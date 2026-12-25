package de.crafterteam.lobbysystem.network;

import de.crafterteam.lobbysystem.LobbySystem;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.concurrent.CompletableFuture;

/** Kleine netzwerkweite Werte (Tabelle ls_network), z. B. Pack-URL und letztes Siegerpodest. */
public final class NetworkStore {

    private final LobbySystem plugin;

    public NetworkStore(LobbySystem plugin) {
        this.plugin = plugin;
    }

    public CompletableFuture<Void> put(String id, String data) {
        return plugin.database().submit(con -> {
            for (int attempt = 0; attempt < 2; attempt++) {
                try (PreparedStatement ps = con.prepareStatement("update ls_network set data = ?, updated = ? where id = ?")) {
                    ps.setString(1, data);
                    ps.setLong(2, System.currentTimeMillis());
                    ps.setString(3, id);
                    if (ps.executeUpdate() > 0) return null;
                }
                try (PreparedStatement ps = con.prepareStatement("insert into ls_network (id, data, updated) values (?, ?, ?)")) {
                    ps.setString(1, id);
                    ps.setString(2, data);
                    ps.setLong(3, System.currentTimeMillis());
                    ps.executeUpdate();
                    return null;
                } catch (java.sql.SQLException duplicate) {
                    if (attempt == 1) throw duplicate; // andere Lobby war schneller → noch einmal als update
                }
            }
            return null;
        });
    }

    public CompletableFuture<String> get(String id) {
        return plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("select data from ls_network where id = ?")) {
                ps.setString(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getString(1) : null;
                }
            }
        });
    }
}
