package de.crafterteam.lobbysystem.minigame;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.gui.Menu;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Auswahl der Lobby-Minispiele (/minigame) */
public final class MiniGameMenu extends Menu {

    public MiniGameMenu(LobbySystem plugin, Player player) {
        super(plugin, player);
        create(3, "<dark_gray>»</dark_gray> <gradient:#43cea2:#185a9d>ʟᴏʙʙʏ-ᴍɪɴɪꜱᴘɪᴇʟᴇ</gradient>");
    }

    @Override
    protected void build() {
        MiniGameManager mg = plugin.minigames();
        var cfg = plugin.configs().cfg().minigames;
        int[] slots = {10, 12, 14, 16};
        MiniGameManager.Game mine = mg.gameOf(player);
        for (MiniGameManager.Game g : MiniGameManager.Game.values()) {
            var r = mg.round(g);
            List<String> lore = new ArrayList<>();
            lore.add("<dark_gray>↪</dark_gray> <gray>" + g.hint);
            lore.add("");
            lore.add("<dark_gray>↪</dark_gray> <gray>Status: " + switch (r.state()) {
                case WAITING -> "<yellow>Wartet auf Spieler";
                case COUNTDOWN -> "<green>Startet gleich";
                case RUNNING -> "<red>Läuft <gray>(" + r.aliveCount() + " übrig)";
                case ENDING -> "<gray>Endet";
            });
            lore.add("<dark_gray>↪</dark_gray> <gray>Warteschlange: <white>" + r.waitingCount() + "<gray>/" + cfg.maxPlayers + " <dark_gray>(ab " + Math.max(2, cfg.minPlayers) + ")");
            lore.add("<dark_gray>↪</dark_gray> <gray>Sieg: <yellow>+" + cfg.winCoins + " Coins");
            lore.add("");
            lore.add(mine == g ? "<dark_gray>»</dark_gray> <red>Klicke zum Verlassen" : "<dark_gray>»</dark_gray> <yellow>Klicke zum Mitspielen");
            set(slots[g.ordinal()], new ItemBuilder(g.icon).name("<b>" + g.title + "</b>").lore(lore).glow(mine == g).hideFlags().build(), e -> {
                click();
                player.closeInventory();
                mg.join(player, g);
            });
        }
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }
}
