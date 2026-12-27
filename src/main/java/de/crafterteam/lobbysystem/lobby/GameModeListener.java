package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Modus "game": LobbySystem auf einem Spielserver. Lädt nur Spielerdaten (Coins, Einstellungen),
 * setzt den Online-Status für Freunde und hält Clan/Freunde aktuell – greift NICHT ins Spiel ein
 * (keine Hotbar, kein Schutz, kein Scoreboard).
 */
public final class GameModeListener implements Listener {

    private final LobbySystem plugin;

    public GameModeListener(LobbySystem plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        plugin.data().preload(event.getUniqueId(), event.getName());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        var data = plugin.data().get(p);
        plugin.data().joined(p);
        if (!data.name().equals(p.getName())) data.name(p.getName());
        plugin.data().presence(p.getUniqueId(), plugin.configs().cfg().proxyServerName);
        plugin.clans().refresh(p.getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) plugin.friends().announce(p, true);
        }, 40L);
        // Gewinne aus Lobby-Kisten für diesen Spielmodus einlösen
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // gemeinsamer Turnier-Server: Belohnungen aller hier installierten Spielmodi
            for (String game : plugin.gameStats().localGames()) claimGameRewards(p, game);
        }, 60L);
    }

    private void claimGameRewards(Player p, String game) {
        if (!p.isOnline() || game == null || game.isBlank()) return;
        java.util.UUID id = p.getUniqueId();
        plugin.database().submit(con -> {
            java.util.List<String[]> list = new java.util.ArrayList<>();
            try (var ps = con.prepareStatement("select id, command from ls_game_commands where uuid = ? and game = ?")) {
                ps.setString(1, id.toString());
                ps.setString(2, game);
                try (var rs = ps.executeQuery()) {
                    while (rs.next()) list.add(new String[]{rs.getString(1), rs.getString(2)});
                }
            }
            // erst löschen, dann ausführen → nie doppelt
            java.util.List<String> claimed = new java.util.ArrayList<>();
            for (String[] row : list) {
                try (var ps = con.prepareStatement("delete from ls_game_commands where id = ?")) {
                    ps.setString(1, row[0]);
                    if (ps.executeUpdate() > 0) claimed.add(row[1]);
                }
            }
            return claimed;
        }).thenAccept(cmds -> {
            if (cmds == null || cmds.isEmpty()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (String cmd : cmds) {
                    String c = cmd.replace("{player}", p.getName()).replace("{uuid}", id.toString());
                    try {
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.startsWith("/") ? c.substring(1) : c);
                    } catch (Exception e) {
                        plugin.getLogger().warning("Kisten-Belohnung fehlgeschlagen (" + c + "): " + e.getMessage());
                    }
                }
                if (p.isOnline()) plugin.configs().send(p, "game_rewards_claimed", "count", Integer.toString(cmds.size()));
            });
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        plugin.proxy().forget(p.getUniqueId());
        plugin.data().offline(p.getUniqueId(), plugin.configs().cfg().proxyServerName);
        plugin.friends().announce(p, false);
        plugin.friends().forget(p.getUniqueId());
        plugin.clans().forget(p.getUniqueId());
        plugin.data().unload(p.getUniqueId());
    }
}
