package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.update.VersionReport;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Plugin-Versionen aller Server: grün = aktuell, gelb = Neustart nötig, rot = veraltet. */
public final class VersionsMenu extends Menu {

    private final VersionReport.Overview data;

    private VersionsMenu(LobbySystem plugin, Player player, VersionReport.Overview data) {
        super(plugin, player);
        this.data = data;
        create(6, "<dark_gray>↪</dark_gray> <aqua><b>ᴠᴇʀꜱɪᴏɴᴇɴ</b>");
    }

    public static void open(LobbySystem plugin, Player player) {
        plugin.versions().load().thenAccept(d -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) new VersionsMenu(plugin, player, d).open();
        }));
    }

    @Override
    protected void build() {
        int restart = 0, old = 0, i = 0;
        for (VersionReport.Server s : data.servers()) {
            int worst = 0;
            List<String> lore = new ArrayList<>();
            lore.add("<dark_gray>↪</dark_gray> " + (s.online() ? "<green>● Online" : "<red>● Offline <gray>– letzter Stand"));
            lore.add("");
            for (VersionReport.Row r : s.plugins()) {
                int st = data.state(r);
                worst = Math.max(worst, st);
                lore.add("<gray>" + Text.escape(r.plugin()) + " <white>" + Text.escape(r.version()) + (st == 0 ? " <green>✔"
                        : st == 1 ? " <yellow>→ " + Text.escape(r.pending()) + " nach Neustart" : " <red>→ " + Text.escape(data.newest().get(r.plugin()))));
            }
            if (worst == 1) restart++;
            if (worst == 2) old++;
            if (i >= 28) continue;
            Material mat = !s.online() ? Material.GRAY_CONCRETE : worst == 0 ? Material.LIME_CONCRETE : worst == 1 ? Material.YELLOW_CONCRETE : Material.RED_CONCRETE;
            set(10 + (i / 7) * 9 + i % 7, new ItemBuilder(mat).name("<dark_gray>»</dark_gray> <white><b>" + Text.escape(s.name()) + "</b>").lore(lore).build());
            i++;
        }
        set(49, new ItemBuilder(Material.CLOCK).name("<aqua>Nach Updates suchen")
                .lore("<dark_gray>↪</dark_gray> <gray>Neustart nötig: <yellow>" + restart + "</yellow> Server", "<dark_gray>↪</dark_gray> <gray>Veraltet: <red>" + old + "</red> Server", "",
                        "<dark_gray>»</dark_gray> <yellow>Klicke: diesen Server prüfen").build(), e -> {
            click();
            player.closeInventory();
            player.performCommand("lobbysystem update");
        });
        border(Material.BLACK_STAINED_GLASS_PANE);
    }
}
