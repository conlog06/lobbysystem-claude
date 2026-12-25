package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.progression.AchievementManager;
import de.crafterteam.lobbysystem.progression.Rewards;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Erfolge mit Fortschritt – freigeschaltete leuchten, gesperrte zeigen den Fortschrittsbalken. */
public final class AchievementMenu extends Menu {

    private static final int PER_PAGE = 28;
    private final List<AchievementManager.Progress> list;
    private final int page;

    private AchievementMenu(LobbySystem plugin, Player player, List<AchievementManager.Progress> list, int page) {
        super(plugin, player);
        this.list = list;
        this.page = page;
        long done = list.stream().filter(AchievementManager.Progress::unlocked).count();
        create(6, "<dark_gray>↪</dark_gray> <gradient:#f7971e:#ffd200>ᴇʀꜰᴏʟɢᴇ</gradient> <dark_gray>(" + done + "/" + list.size() + ")");
    }

    public static void open(LobbySystem plugin, Player player, int page) {
        if (plugin.achievements() == null) return;
        plugin.achievements().check(player);
        plugin.achievements().load(player).exceptionally(e -> List.of()).thenAccept(l -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) new AchievementMenu(plugin, player, l, page).open();
        }));
    }

    @Override
    protected void build() {
        int from = page * PER_PAGE;
        SimpleDateFormat df = new SimpleDateFormat("dd.MM.yyyy");
        for (int i = 0; i < PER_PAGE && from + i < list.size(); i++) {
            AchievementManager.Progress pr = list.get(from + i);
            var a = pr.achievement();
            int slot = 10 + (i / 7) * 9 + i % 7;
            List<String> lore = new ArrayList<>();
            lore.add("<dark_gray>↪</dark_gray> <gray>" + a.description);
            if (pr.unlocked()) {
                lore.add("<dark_gray>↪</dark_gray> <green>✔ Freigeschaltet am " + df.format(new Date(pr.unlockedAt())));
            } else {
                long shown = Math.min(pr.value(), a.goal);
                lore.add("<dark_gray>↪</dark_gray> " + WeeklyMenu.bar(shown, a.goal, 20) + " <gray>" + de.crafterteam.lobbysystem.util.Text.formatNumber(shown)
                        + "/" + de.crafterteam.lobbysystem.util.Text.formatNumber(a.goal));
            }
            if (a.rewards != null && !a.rewards.isBlank()) lore.add("<dark_gray>↪</dark_gray> <gray>Belohnung: " + Rewards.inline(plugin, a.rewards));
            boolean title = a.title != null && !a.title.isBlank(), worn = title && a.id.equals(plugin.data().get(player).selected("TITLE"));
            if (title) {
                lore.add("<dark_gray>↪</dark_gray> <gray>Titel: " + a.title);
                if (pr.unlocked()) lore.add(worn ? "<green>✔ Getragen <gray>(Klicke zum Ablegen)" : "<dark_gray>»</dark_gray> <yellow>Klicke, um den Titel zu tragen");
            }
            if (a.rare) lore.add("<dark_gray>↪</dark_gray> <light_purple>✦ Selten");
            Material icon = pr.unlocked() ? ItemBuilder.material(a.icon, Material.PAPER) : Material.GRAY_DYE;
            set(slot, new ItemBuilder(icon).name("<dark_gray>»</dark_gray> " + (pr.unlocked() ? a.name : "<gray>" + net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().stripTags(a.name)))
                    .lore(lore).glow(pr.unlocked()).hideFlags().build(), !title || !pr.unlocked() ? null : e -> {
                success();
                var data = plugin.data().get(player);
                data.select("TITLE", worn ? null : a.id);
                plugin.data().save(data);
                plugin.configs().send(player, worn ? "title_removed" : "title_set", "name", de.crafterteam.lobbysystem.util.Text.trusted(a.title));
                refresh();
            });
        }
        if (page > 0) set(48, new ItemBuilder(Material.ARROW).name("<gray>« Vorherige Seite").build(), e -> {
            click();
            new AchievementMenu(plugin, player, list, page - 1).open();
        });
        if (from + PER_PAGE < list.size()) set(50, new ItemBuilder(Material.ARROW).name("<gray>Nächste Seite »").build(), e -> {
            click();
            new AchievementMenu(plugin, player, list, page + 1).open();
        });
        set(49, new ItemBuilder(Material.BARRIER).name("<gray>« Zurück zum Profil").build(), e -> {
            click();
            ProfileMenu.open(plugin, player);
        });
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }
}
