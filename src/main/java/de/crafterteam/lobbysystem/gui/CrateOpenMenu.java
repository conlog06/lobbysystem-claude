package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.cosmetics.Cosmetic;
import de.crafterteam.lobbysystem.progression.CrateManager;
import de.crafterteam.lobbysystem.progression.CrateManager.Rarity;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Kisten-Animation: Eine Walze aus Cosmetics läuft durch die mittlere Reihe und wird langsamer,
 * bis der Gewinn unter dem Pfeil stehen bleibt. Der Gewinn wird schon beim Start gutgeschrieben.
 */
public final class CrateOpenMenu extends Menu {

    private static final int REEL = 40;
    private static final int WIN_INDEX = REEL - 5;
    private final PluginConfig.CrateType crate;
    private final List<CrateManager.Prize> reel = new ArrayList<>();
    private CrateManager.Drop drop;
    private int offset;
    private boolean done;

    public CrateOpenMenu(LobbySystem plugin, Player player, PluginConfig.CrateType crate) {
        super(plugin, player);
        this.crate = crate;
        create(3, crate.name);
    }

    @Override
    public void open() {
        CrateManager cm = plugin.crates();
        drop = cm.open(player, crate);
        if (drop == null) {
            plugin.configs().send(player, "crate_no_key");
            return;
        }
        Map<Rarity, List<Cosmetic>> pool = cm.pool();
        for (int i = 0; i < REEL; i++) {
            if (i == WIN_INDEX) reel.add(new CrateManager.Prize(drop.cosmetic(), drop.game(), drop.rarity()));
            else reel.add(cm.randomPrize(pool, crate));
        }
        super.open();
        step(0);
    }

    /** Ein Schritt der Walze – die Pause wird gegen Ende immer länger. */
    private void step(int n) {
        if (!player.isOnline()) return;
        offset = n;
        refresh();
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.6f + Math.min(0.4f, n / 100f));
        if (n >= WIN_INDEX - 4) {
            finish();
            return;
        }
        int remaining = WIN_INDEX - 4 - n;
        long delay = remaining > 15 ? 1 : remaining > 8 ? 2 : remaining > 4 ? 4 : 7;
        Bukkit.getScheduler().runTaskLater(plugin, () -> step(n + 1), delay);
    }

    private void finish() {
        done = true;
        refresh();
        Rarity r = drop.rarity();
        player.playSound(player.getLocation(), r == Rarity.LEGENDARY ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        player.getWorld().spawnParticle(r == Rarity.LEGENDARY ? Particle.TOTEM_OF_UNDYING : Particle.HAPPY_VILLAGER,
                player.getLocation().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.2);
        plugin.configs().send(player, "crate_win", "rarity", r.label, "item", drop.name());
        if (drop.game() != null) plugin.configs().send(player, "crate_game_win", "game", gameName(drop.game().game), "item", drop.name());
        if (drop.duplicate()) plugin.configs().send(player, "crate_duplicate", "coins", Text.formatNumber(drop.refund()));
        if (r == Rarity.LEGENDARY) {
            plugin.configs().broadcast("crate_legendary", "name", player.getName(), "item", drop.name());
        }
        // Für alle sichtbar: Gewinn schwebt über der Kisten-Station
        if (plugin.crateWorld() != null) plugin.crateWorld().showWin(player, item(WIN_INDEX), r, drop.name());
    }

    private String gameName(String game) {
        return plugin.configs().cfg().integrations.games.getOrDefault(game, game);
    }

    private ItemStack item(int index) {
        CrateManager.Prize prize = index >= 0 && index < reel.size() ? reel.get(index) : null;
        if (prize == null || (prize.cosmetic() == null && prize.game() == null)) return new ItemBuilder(Material.BARRIER).name("<gray>?").build();
        Rarity r = prize.rarity();
        if (prize.game() != null) {
            var g = prize.game();
            return new ItemBuilder(ItemBuilder.material(g.icon, Material.CHEST)).name(g.name)
                    .lore("<dark_gray>↪</dark_gray> " + r.label, "<dark_gray>↪</dark_gray> <gray>Für " + gameName(g.game)).glow(true).hideFlags().build();
        }
        Cosmetic c = prize.cosmetic();
        ItemBuilder b = c.category() == Cosmetic.Category.HEAD ? plugin.cosmetics().headItem(c) : new ItemBuilder(c.icon()).name(c.name());
        return b.lore("<dark_gray>↪</dark_gray> " + r.label).hideFlags().build();
    }

    @Override
    protected void build() {
        for (int col = 0; col < 9; col++) {
            int index = offset + col;
            set(9 + col, item(index));
            Rarity r = index < reel.size() && reel.get(index) != null ? reel.get(index).rarity() : Rarity.COMMON;
            ItemStack pane = new ItemBuilder(col == 4 ? Material.HOPPER : r.pane).name(col == 4 ? "<yellow>▼" : " ").build();
            set(col, pane);
            set(18 + col, col == 4 ? new ItemBuilder(Material.LIGHTNING_ROD).name("<yellow>▲").build() : pane);
        }
        if (done) {
            set(22, new ItemBuilder(Material.LIME_DYE).name("<green>Nochmal öffnen")
                    .lore("<dark_gray>↪</dark_gray> <gray>Schlüssel: <white>" + plugin.crates().keys(player, crate.id)).build(), e -> {
                if (plugin.crates().keys(player, crate.id) > 0) new CrateOpenMenu(plugin, player, crate).open();
                else new CrateMenu(plugin, player).open();
            });
        }
    }
}
