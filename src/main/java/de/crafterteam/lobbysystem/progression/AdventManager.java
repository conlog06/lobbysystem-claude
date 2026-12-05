package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.gui.Menu;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;

/**
 * Adventskalender (1.–24. Dezember): jeden Tag ein Türchen, verpasste Türchen bleiben zu.
 * Gespeichert als Bitmaske im Extra-Wert "advent.<Jahr>".
 */
public final class AdventManager {

    /** Türchen-Reihenfolge im GUI (gemischt wie ein echter Kalender) */
    private static final int[] ORDER = {13, 4, 21, 9, 17, 1, 24, 7, 15, 11, 3, 19, 6, 22, 10, 2, 16, 8, 23, 12, 5, 20, 14, 18};
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 39, 40, 41};

    private final LobbySystem plugin;

    public AdventManager(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.Advent cfg() {
        return plugin.configs().cfg().advent;
    }

    /** Heutiger Tag 1–24 oder 0 außerhalb des Kalenders */
    public int today() {
        LocalDate d = LocalDate.now();
        return cfg().enabled && d.getMonth() == Month.DECEMBER && d.getDayOfMonth() <= 24 ? d.getDayOfMonth() : 0;
    }

    private static String key() {
        return "advent." + LocalDate.now().getYear();
    }

    public boolean opened(PlayerData d, int day) {
        return (d.extra(key()) & (1L << day)) != 0;
    }

    public boolean open(Player p, int day) {
        PlayerData d = plugin.data().get(p);
        if (day != today() || opened(d, day)) return false;
        d.extra(key(), d.extra(key()) | (1L << day));
        String reward = cfg().rewards.getOrDefault(Integer.toString(day), "coins:250");
        Rewards.give(plugin, p, reward, "advent");
        plugin.configs().send(p, "advent_open", "day", Integer.toString(day), "reward", Rewards.inline(plugin, reward));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
        p.getWorld().spawnParticle(Particle.SNOWFLAKE, p.getLocation().add(0, 1.5, 0), 40, 0.5, 0.6, 0.5, 0.05);
        return true;
    }

    /** Beim Join: Erinnerung, wenn das heutige Türchen noch zu ist. */
    public void join(Player p) {
        int day = today();
        if (day == 0) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && !opened(plugin.data().get(p), day)) plugin.configs().send(p, "advent_reminder", "day", Integer.toString(day));
        }, 80L);
    }

    public void open(Player p) {
        if (today() == 0) {
            plugin.configs().send(p, "advent_closed");
            return;
        }
        new CalendarMenu(p).open();
    }

    private final class CalendarMenu extends Menu {
        CalendarMenu(Player player) {
            super(AdventManager.this.plugin, player);
            create(6, "<dark_gray>»</dark_gray> <gradient:#ff416c:#ff4b2b>ᴀᴅᴠᴇɴᴛꜱᴋᴀʟᴇɴᴅᴇʀ</gradient>");
        }

        @Override
        protected void build() {
            PlayerData d = plugin.data().get(player);
            int today = today();
            for (int i = 0; i < 24; i++) {
                int day = ORDER[i];
                String reward = cfg().rewards.getOrDefault(Integer.toString(day), "coins:250");
                ItemBuilder b;
                if (opened(d, day)) {
                    b = new ItemBuilder(Material.MINECART).name("<gray>Türchen " + day).lore("<dark_gray>↪</dark_gray> <green>Geöffnet");
                } else if (day == today) {
                    List<String> lore = new ArrayList<>();
                    lore.add("<dark_gray>↪</dark_gray> <gray>Heute:");
                    for (String r : Rewards.describe(plugin, reward)) lore.add("<dark_gray>  » </dark_gray>" + r);
                    lore.add("");
                    lore.add("<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen");
                    b = new ItemBuilder(day == 24 ? Material.NETHER_STAR : Material.CHEST).name("<red><b>Türchen " + day).lore(lore).glow(true);
                } else if (day < today) {
                    b = new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name("<dark_gray>Türchen " + day).lore("<dark_gray>↪</dark_gray> <red>Verpasst");
                } else {
                    b = new ItemBuilder(day == 24 ? Material.RED_STAINED_GLASS : Material.GREEN_STAINED_GLASS).name("<white>Türchen " + day)
                            .lore("<dark_gray>↪</dark_gray> <gray>Öffnet am <white>" + day + ". Dezember");
                }
                set(SLOTS[i], b.build(), e -> {
                    if (AdventManager.this.open(player, day)) {
                        success();
                        refresh();
                    } else deny();
                });
            }
        }
    }
}
