package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Brettspiele für zwei Spieler in EINEM geteilten Inventar: TicTacToe (3×3) und 4 Gewinnt (7×6).
 * Spieler A = rot, Spieler B = gelb/blau. Schließen = Aufgeben.
 */
public final class BoardGameMenu extends Menu {

    public enum Game {
        TICTACTOE("TicTacToe", "tictactoe", 3, 3),
        CONNECT4("4 Gewinnt", "connect4", 7, 6);

        public final String label, id;
        final int cols, rows;

        Game(String label, String id, int cols, int rows) {
            this.label = label;
            this.id = id;
            this.cols = cols;
            this.rows = rows;
        }
    }

    private final Game game;
    private final Player a, b;
    private final int[][] board; // 0 leer, 1 = A, 2 = B
    private int turn = 1;
    private boolean finished;

    public BoardGameMenu(LobbySystem plugin, Game game, Player a, Player b) {
        super(plugin, a);
        this.game = game;
        this.a = a;
        this.b = b;
        this.board = new int[game.cols][game.rows];
        create(game == Game.TICTACTOE ? 3 : 6, "<dark_gray>»</dark_gray> <gold>" + game.label + " <dark_gray>|</dark_gray> <red>"
                + a.getName() + " <gray>vs <yellow>" + b.getName());
    }

    /** Für beide Spieler öffnen. */
    public void start() {
        open();
        b.openInventory(getInventory());
    }

    private int slot(int col, int row) {
        if (game == Game.TICTACTOE) return row * 9 + 3 + col;
        return row * 9 + 1 + col;
    }

    @Override
    protected void build() {
        for (int col = 0; col < game.cols; col++) {
            for (int row = 0; row < game.rows; row++) {
                int v = board[col][row];
                Material m = v == 1 ? (game == Game.TICTACTOE ? Material.RED_CONCRETE : Material.RED_CONCRETE)
                        : v == 2 ? (game == Game.TICTACTOE ? Material.LIGHT_BLUE_CONCRETE : Material.YELLOW_CONCRETE)
                        : Material.WHITE_STAINED_GLASS_PANE;
                String name = v == 1 ? "<red>" + a.getName() : v == 2 ? (game == Game.TICTACTOE ? "<aqua>" : "<yellow>") + b.getName() : " ";
                int c = col, r = row;
                set(slot(col, row), new ItemBuilder(m).name(name).build(), e -> move(e.getWhoClicked() instanceof Player p ? p : null, c, r));
            }
        }
        // Spieler-Anzeige
        int left = game == Game.TICTACTOE ? 0 : 0, right = 8;
        set(left, new ItemBuilder(Material.PLAYER_HEAD).skull(a).name("<red>" + a.getName())
                .lore(turn == 1 && !finished ? "<dark_gray>»</dark_gray> <green>Am Zug" : "").glow(turn == 1 && !finished).build());
        set(right, new ItemBuilder(Material.PLAYER_HEAD).skull(b).name((game == Game.TICTACTOE ? "<aqua>" : "<yellow>") + b.getName())
                .lore(turn == 2 && !finished ? "<dark_gray>»</dark_gray> <green>Am Zug" : "").glow(turn == 2 && !finished).build());
        fill(Material.BLACK_STAINED_GLASS_PANE);
    }

    private void move(Player p, int col, int row) {
        if (finished || p == null) return;
        int who = p.getUniqueId().equals(a.getUniqueId()) ? 1 : p.getUniqueId().equals(b.getUniqueId()) ? 2 : 0;
        if (who == 0 || who != turn) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.5f, 1f);
            return;
        }
        if (game == Game.CONNECT4) {
            // Stein fällt in die tiefste freie Zeile
            row = -1;
            for (int r = game.rows - 1; r >= 0; r--) if (board[col][r] == 0) {
                row = r;
                break;
            }
            if (row < 0) return;
        } else if (board[col][row] != 0) {
            return;
        }
        board[col][row] = who;
        for (Player x : new Player[]{a, b}) x.playSound(x.getLocation(), Sound.BLOCK_STONE_PLACE, 0.7f, who == 1 ? 1.2f : 0.9f);
        if (wins(who)) {
            finish(who);
            return;
        }
        if (full()) {
            finish(0);
            return;
        }
        turn = 3 - turn;
        refresh();
    }

    private boolean full() {
        for (int[] col : board) for (int v : col) if (v == 0) return false;
        return true;
    }

    private boolean wins(int who) {
        int need = game == Game.TICTACTOE ? 3 : 4;
        int[][] dirs = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};
        for (int c = 0; c < game.cols; c++) {
            for (int r = 0; r < game.rows; r++) {
                if (board[c][r] != who) continue;
                for (int[] d : dirs) {
                    int n = 1;
                    while (n < need) {
                        int cc = c + d[0] * n, rr = r + d[1] * n;
                        if (cc < 0 || rr < 0 || cc >= game.cols || rr >= game.rows || board[cc][rr] != who) break;
                        n++;
                    }
                    if (n >= need) return true;
                }
            }
        }
        return false;
    }

    /** who: 1 = A gewinnt, 2 = B gewinnt, 0 = Unentschieden */
    private void finish(int who) {
        finished = true;
        refresh();
        PluginConfig.BoardGames cfg = plugin.configs().cfg().boardGames;
        for (Player p : new Player[]{a, b}) {
            boolean isA = p.equals(a);
            Player other = isA ? b : a;
            int me = isA ? 1 : 2;
            if (who == 0) {
                plugin.configs().send(p, "board_draw", "game", game.label, "name", other.getName());
            } else if (who == me) {
                plugin.coins().change(p.getUniqueId(), cfg.winCoins, "minigame");
                plugin.levels().addXp(p, cfg.winXp);
                plugin.configs().send(p, "board_win", "game", game.label, "name", other.getName(), "coins", Long.toString(cfg.winCoins));
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.3f);
            } else {
                plugin.configs().send(p, "board_lose", "game", game.label, "name", other.getName());
            }
            plugin.gameStats().addStatsFor(game.id, p.getUniqueId(), p.getName(), who == me ? 1 : 0, 0, who != 0 && who != me ? 1 : 0, 1);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Player p : new Player[]{a, b}) {
                if (p.isOnline() && p.getOpenInventory().getTopInventory().getHolder(false) == this) p.closeInventory();
            }
        }, 60L);
    }

    @Override
    public void onClose(Player who) {
        if (finished) return;
        finished = true;
        Player other = who.getUniqueId().equals(a.getUniqueId()) ? b : a;
        if (other.isOnline()) {
            plugin.configs().send(other, "board_forfeit", "name", who.getName());
            finishForfeit(other.getUniqueId());
            if (other.getOpenInventory().getTopInventory().getHolder(false) == this) {
                Bukkit.getScheduler().runTask(plugin, () -> other.closeInventory());
            }
        }
    }

    private void finishForfeit(UUID winner) {
        PluginConfig.BoardGames cfg = plugin.configs().cfg().boardGames;
        Player w = Bukkit.getPlayer(winner);
        if (w == null) return;
        plugin.coins().change(winner, cfg.winCoins, "minigame");
        plugin.gameStats().addStatsFor(game.id, winner, w.getName(), 1, 0, 0, 1);
    }
}
