package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.progression.CrateManager;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Kisten-Auswahl: Schlüssel-Anzahl, Kauf (Rechtsklick), Öffnen (Linksklick). */
public final class CrateMenu extends Menu {

    private static final int[] SLOTS = {11, 13, 15, 20, 22, 24};

    public CrateMenu(LobbySystem plugin, Player player) {
        super(plugin, player);
        create(4, "<dark_gray>»</dark_gray> <gradient:#b06ab3:#4568dc>ᴋɪꜱᴛᴇɴ</gradient>");
    }

    @Override
    protected void build() {
        CrateManager cm = plugin.crates();
        List<PluginConfig.CrateType> types = cm.cfg().types;
        for (int i = 0; i < types.size() && i < SLOTS.length; i++) {
            PluginConfig.CrateType t = types.get(i);
            long keys = cm.keys(player, t.id);
            int total = Math.max(1, t.common + t.rare + t.epic + t.legendary);
            set(SLOTS[i], new ItemBuilder(ItemBuilder.material(t.material, Material.CHEST)).name(t.name)
                    .lore("<dark_gray>↪</dark_gray> <gray>Schlüssel: <white>" + keys,
                            "",
                            "<dark_gray>↪</dark_gray> " + CrateManager.Rarity.COMMON.label + " <gray>" + pct(t.common, total),
                            "<dark_gray>↪</dark_gray> " + CrateManager.Rarity.RARE.label + " <gray>" + pct(t.rare, total),
                            "<dark_gray>↪</dark_gray> " + CrateManager.Rarity.EPIC.label + " <gray>" + pct(t.epic, total),
                            "<dark_gray>↪</dark_gray> " + CrateManager.Rarity.LEGENDARY.label + " <gray>" + pct(t.legendary, total),
                            "",
                            keys > 0 ? "<dark_gray>»</dark_gray> <green>Linksklick: Öffnen" : "<dark_gray>»</dark_gray> <gray>Kein Schlüssel – Linksklick: Inhalt ansehen",
                            t.keyPrice > 0 ? "<dark_gray>»</dark_gray> <yellow>Rechtsklick: Schlüssel kaufen (" + Text.formatNumber(t.keyPrice) + " Coins)" : "",
                            "<dark_gray>»</dark_gray> <aqua>Shift-Klick: Inhalt ansehen")
                    .amount((int) Math.max(1, Math.min(64, keys))).glow(keys > 0).hideFlags().build(), e -> {
                if (e.getClick().isShiftClick()) {
                    click();
                    new CratePreviewMenu(plugin, player, t).open();
                    return;
                }
                if (e.getClick().isRightClick()) {
                    if (cm.buyKey(player, t)) {
                        success();
                        plugin.configs().send(player, "crate_bought", "crate", t.name, "price", Text.formatNumber(t.keyPrice));
                    } else {
                        deny();
                        plugin.configs().send(player, "season_not_enough", "missing",
                                Text.formatNumber(Math.max(0, t.keyPrice - plugin.data().get(player).coins())));
                    }
                    refresh();
                    return;
                }
                if (cm.keys(player, t.id) <= 0) {
                    // ohne Schlüssel: zumindest anschauen, was drin ist
                    click();
                    new CratePreviewMenu(plugin, player, t).open();
                    return;
                }
                new CrateOpenMenu(plugin, player, t).open();
            });
        }
        // eigene „Inhalt ansehen“-Knöpfe in der untersten Reihe
        int[] previewSlots = {29, 31, 33, 28, 30, 32};
        for (int i = 0; types.size() <= 3 && i < types.size(); i++) {
            PluginConfig.CrateType t = types.get(i);
            set(previewSlots[i], new ItemBuilder(Material.SPYGLASS).name("<aqua>Inhalt: " + t.name)
                    .lore("<dark_gray>↪</dark_gray> <gray>Alle möglichen Gewinne mit Chance", "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Ansehen").build(), e -> {
                click();
                new CratePreviewMenu(plugin, player, t).open();
            });
        }
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }

    private static String pct(int w, int total) {
        return String.format(java.util.Locale.GERMANY, "%.1f %%", 100.0 * Math.max(0, w) / total);
    }
}
