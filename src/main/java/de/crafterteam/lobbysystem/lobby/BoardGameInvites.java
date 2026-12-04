package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.gui.BoardGameMenu;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Einladungen zu TicTacToe & 4 Gewinnt (/tictactoe <Spieler>, /viergewinnt <Spieler>). */
public final class BoardGameInvites {

    private record Invite(UUID from, BoardGameMenu.Game game, long until) {
    }

    private final LobbySystem plugin;
    /** Ziel → (Absender → Einladung) */
    private final Map<UUID, Map<UUID, Invite>> invites = new HashMap<>();

    public BoardGameInvites(LobbySystem plugin) {
        this.plugin = plugin;
    }

    public static String command(BoardGameMenu.Game g) {
        return g == BoardGameMenu.Game.TICTACTOE ? "tictactoe" : "viergewinnt";
    }

    public void invite(Player from, Player to, BoardGameMenu.Game game) {
        if (!plugin.configs().cfg().boardGames.enabled || from.equals(to)) return;
        if (plugin.combat().fighting(to)) {
            plugin.configs().send(from, "duel_busy", "name", to.getName());
            return;
        }
        long until = System.currentTimeMillis() + plugin.configs().cfg().boardGames.requestSeconds * 1000L;
        invites.computeIfAbsent(to.getUniqueId(), k -> new HashMap<>()).put(from.getUniqueId(), new Invite(from.getUniqueId(), game, until));
        plugin.configs().send(from, "board_request_sent", "game", game.label, "name", to.getName());
        to.sendMessage(plugin.configs().msg("board_request", "game", game.label, "name", from.getName(), "cmd", command(game)));
        to.playSound(to.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
    }

    public void accept(Player p, Player from, BoardGameMenu.Game game) {
        Map<UUID, Invite> m = invites.get(p.getUniqueId());
        Invite inv = m == null ? null : m.get(from.getUniqueId());
        if (inv == null || inv.game() != game || inv.until() < System.currentTimeMillis()) {
            plugin.configs().send(p, "board_no_request", "name", from.getName());
            return;
        }
        m.remove(from.getUniqueId());
        if (plugin.combat().fighting(from) || plugin.combat().fighting(p)) {
            plugin.configs().send(p, "duel_busy", "name", from.getName());
            return;
        }
        new BoardGameMenu(plugin, game, from, p).start();
    }

    public void deny(Player p, Player from) {
        Map<UUID, Invite> m = invites.get(p.getUniqueId());
        if (m != null) m.remove(from.getUniqueId());
    }

    public void quit(UUID id) {
        invites.remove(id);
    }
}
