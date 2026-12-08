package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.cosmetics.Cosmetic;
import de.crafterteam.lobbysystem.progression.CrateManager;
import de.crafterteam.lobbysystem.progression.CrateManager.Rarity;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Was steckt in der Kiste? Alle möglichen Gewinne mit Seltenheit und Chance – seltenste zuerst. */
public final class CratePreviewMenu extends Menu {

    private static final int[] CONTENT = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};

    private final PluginConfig.CrateType crate;
    private int page;

    public CratePreviewMenu(LobbySystem plugin, Player player, PluginConfig.CrateType crate) {
        super(plugin, player);
        this.crate = crate;
        create(6, "<dark_gray>»</dark_gray> " + crate.name + " <dark_gray>· Inhalt");
    }

    private record Entry(ItemStack item, Rarity rarity) {
    }

    private static String pct(double v) {
        if (v <= 0) return "0 %";
        if (v < 0.01) return "< 0,01 %";
        return String.format(Locale.GERMANY, v < 1 ? "%.2f %%" : "%.1f %%", v);
    }

    private List<Entry> entries() {
        CrateManager cm = plugin.crates();
        Map<Rarity, List<Cosmetic>> pool = cm.pool();
        List<PluginConfig.GameReward> games = cm.cfg().gameRewards == null ? List.of() : cm.cfg().gameRewards;
        int total = Math.max(1, crate.common + crate.rare + crate.epic + crate.legendary);
        double gameShare = games.isEmpty() ? 0 : Math.max(0, Math.min(100, cm.cfg().gameRewardChance)) / 100.0;
        List<Entry> out = new ArrayList<>();
        Rarity[] order = {Rarity.LEGENDARY, Rarity.EPIC, Rarity.RARE, Rarity.COMMON};
        for (Rarity r : order) {
            int w = switch (r) {
                case COMMON -> crate.common;
                case RARE -> crate.rare;
                case EPIC -> crate.epic;
                case LEGENDARY -> crate.legendary;
            };
            double pr = 100.0 * Math.max(0, w) / total;
            if (pr <= 0) continue;
            // Spielmodus-Gewinne dieser Seltenheit (gibt es keine, wird aus allen gezogen)
            List<PluginConfig.GameReward> sameGames = games.stream().filter(g -> CrateManager.rarityOf(g) == r).toList();
            for (PluginConfig.GameReward g : sameGames) {
                double chance = pr * gameShare / sameGames.size();
                out.add(new Entry(new ItemBuilder(ItemBuilder.material(g.icon, Material.CHEST)).name(g.name)
                        .lore("<dark_gray>↪</dark_gray> " + r.label,
                                "<dark_gray>↪</dark_gray> <gray>Chance: <white>" + pct(chance),
                                "<dark_gray>↪</dark_gray> <gray>Für <white>" + plugin.configs().cfg().integrations.games.getOrDefault(g.game, g.game),
                                "<dark_gray>  (wird beim Betreten gutgeschrieben)")
                        .glow(true).hideFlags().build(), r));
            }
            List<Cosmetic> cos = pool.getOrDefault(r, List.of());
            // ohne Spielmodus-Gewinn dieser Seltenheit wird einer aus allen gezogen → Cosmetic-Anteil bleibt gleich
            double cosShare = games.isEmpty() ? 1 : 1 - gameShare;
            for (Cosmetic c : cos) {
                double chance = pr * cosShare / cos.size();
                boolean owned = plugin.cosmetics().owns(player, c);
                ItemBuilder b = c.category() == Cosmetic.Category.HEAD ? plugin.cosmetics().headItem(c) : new ItemBuilder(c.icon()).name(c.name());
                out.add(new Entry(b.lore("<dark_gray>↪</dark_gray> " + r.label,
                        "<dark_gray>↪</dark_gray> <gray>Chance: <white>" + pct(chance),
                        "<dark_gray>↪</dark_gray> <gray>" + categoryName(c.category()),
                        owned ? "<dark_gray>↪</dark_gray> <green>✔ Schon im Besitz <dark_gray>(→ Coins)" : "<dark_gray>↪</dark_gray> <red>✘ Noch nicht freigeschaltet")
                        .glow(!owned).hideFlags().build(), r));
            }
        }
        return out;
    }

    private static String categoryName(Cosmetic.Category cat) {
        return cat.title;
    }

    @Override
    protected void build() {
        List<Entry> list = entries();
        int pages = Math.max(1, (list.size() + CONTENT.length - 1) / CONTENT.length);
        page = Math.max(0, Math.min(page, pages - 1));
        // Kopfzeile: Seltenheiten mit Gesamtchance
        int total = Math.max(1, crate.common + crate.rare + crate.epic + crate.legendary);
        int[] w = {crate.common, crate.rare, crate.epic, crate.legendary};
        Rarity[] rs = {Rarity.COMMON, Rarity.RARE, Rarity.EPIC, Rarity.LEGENDARY};
        int[] head = {1, 3, 5, 7};
        for (int i = 0; i < 4; i++) {
            set(head[i], new ItemBuilder(rs[i].pane).name(rs[i].label)
                    .lore("<dark_gray>↪</dark_gray> <gray>Gesamt: <white>" + pct(100.0 * Math.max(0, w[i]) / total)).build());
        }
        set(4, new ItemBuilder(ItemBuilder.material(crate.material, Material.CHEST)).name(crate.name)
                .lore("<dark_gray>↪</dark_gray> <white>" + list.size() + " <gray>mögliche Gewinne",
                        "<dark_gray>↪</dark_gray> <gray>Spielmodus-Gewinne: <white>" + plugin.crates().cfg().gameRewardChance + " %",
                        "<dark_gray>↪</dark_gray> <gray>Doppelte Cosmetics werden zu Coins").build());
        for (int i = 0; i < CONTENT.length; i++) {
            int idx = page * CONTENT.length + i;
            if (idx < list.size()) set(CONTENT[i], list.get(idx).item());
        }
        if (page > 0) set(45, new ItemBuilder(Material.ARROW).name("<yellow>« Zurück").build(), e -> {
            page--;
            click();
            refresh();
        });
        if (page < pages - 1) set(53, new ItemBuilder(Material.ARROW).name("<yellow>Weiter »").build(), e -> {
            page++;
            click();
            refresh();
        });
        set(49, new ItemBuilder(Material.BARRIER).name("<red>Zurück zu den Kisten").build(), e -> {
            click();
            new CrateMenu(plugin, player).open();
        });
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }
}
