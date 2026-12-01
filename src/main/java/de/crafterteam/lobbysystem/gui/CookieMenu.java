package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.progression.CookieManager;
import de.crafterteam.lobbysystem.progression.CookieManager.Upgrade;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.inventory.ItemStack;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/** Cookie Clicker – großer Keks, Upgrades, goldene Kekse, Tausch in Coins. Aktualisiert sich jede Sekunde. */
public final class CookieMenu extends Menu {

    private static final int COOKIE = 20;
    private static final int[] UPGRADE_SLOTS = {14, 15, 16, 23, 24, 25, 32, 33};
    private BukkitTask task;

    public CookieMenu(LobbySystem plugin, Player player) {
        super(plugin, player);
        create(6, "<dark_gray>»</dark_gray> <gradient:#c79081:#dfa579>ᴄᴏᴏᴋɪᴇ ᴄʟɪᴄᴋᴇʀ</gradient> <dark_gray>|</dark_gray> <gray>ᴜᴘɢʀᴀᴅᴇꜱ");
    }

    private CookieManager cm() {
        return plugin.cookies();
    }

    @Override
    public void open() {
        super.open();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory().getHolder(false) != this) {
                task.cancel();
                return;
            }
            refresh();
        }, 20L, 20L);
    }

    @Override
    public void onClose() {
        if (task != null) task.cancel();
    }

    @Override
    protected void build() {
        PlayerData d = plugin.data().get(player);
        long xp = d.xp();
        int level = plugin.levels().level(xp);

        set(4, new ItemBuilder(Material.KNOWLEDGE_BOOK).name("<gold>" + CookieManager.format(d.cookies()) + " Kekse")
                .lore("<dark_gray>↪</dark_gray> <gray>Pro Klick: <white>" + CookieManager.format(cm().perClick(d)),
                        "<dark_gray>↪</dark_gray> <gray>Pro Sekunde: <white>" + CookieManager.format(cm().perSecond(d)),
                        "<dark_gray>↪</dark_gray> <gray>Insgesamt gebacken: <white>" + CookieManager.format(d.cookie("baked")),
                        "",
                        "<dark_gray>↪</dark_gray> <gray>Lobby-Level: <gold>" + level,
                        "<dark_gray>↪</dark_gray> " + plugin.levels().bar(xp, 30)).build());

        // Der Keks wird in der Welt geklickt (/setcookie) – hier nur Info + Kek-Rang
        boolean world = plugin.configs().locations().cookie != null;
        set(COOKIE, new ItemBuilder(Material.PLAYER_HEAD).skull(plugin.configs().cfg().cookieClicker.head)
                .name("<gold><b>ʀɪᴇꜱᴇɴ-ᴋᴇᴋꜱ</b>")
                .lore("<dark_gray>↪</dark_gray> <gray>+" + CookieManager.format(cm().perClick(d)) + " Kekse pro Klick",
                        "<dark_gray>↪</dark_gray> <gray>" + (world ? "Klick den Riesen-Keks in der Lobby!" : "Noch kein Riesen-Keks gesetzt (/setcookie)"),
                        "<dark_gray>↪</dark_gray> <gray>Goldene Kekse erscheinen rund um ihn")
                .glow(true).build());

        boolean kek = d.cookie("kekrank") == 1;
        long kekCost = plugin.configs().cfg().cookieClicker.kekRankCookies;
        int boost = (int) Math.round(plugin.configs().cfg().cookieClicker.kekBoost * 100);
        set(38, new ItemBuilder(Material.PLAYER_HEAD).skull(plugin.configs().cfg().cookieClicker.head)
                .name((Text.icon("r_kek") == null ? "" : Text.icon("r_kek") + " ") + "<gradient:#c79081:#ffd27f><b>ᴋᴇᴋ-ʀᴀɴɢ</b></gradient>")
                .lore("<dark_gray>↪</dark_gray> <gray>Der krasseste Rang der Lobby",
                        "<dark_gray>↪</dark_gray> <gold>+" + boost + "% <gray>Kekse pro Klick & Sekunde",
                        "<dark_gray>↪</dark_gray> <gray>Kek-Badge in Chat, Tab & über dem Kopf",
                        "<dark_gray>↪</dark_gray> <gray>Keks-Krümel-Spur & Join-Nachricht",
                        "",
                        kek ? "<dark_gray>»</dark_gray> <green>Freigeschaltet" : "<dark_gray>»</dark_gray> " + (d.cookies() >= kekCost ? "<green>" : "<red>")
                                + "Preis: " + CookieManager.format(kekCost) + " Kekse")
                .glow(kek).build(), e -> {
            if (cm().hasKekFlag(player)) {
                plugin.configs().send(player, "kek_already");
                return;
            }
            if (!cm().unlockKek(player)) {
                deny();
                plugin.configs().send(player, "cookie_not_enough", "missing",
                        CookieManager.format(Math.max(0, kekCost - plugin.data().get(player).cookies())));
                return;
            }
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            player.getWorld().spawnParticle(Particle.ITEM, player.getLocation().add(0, 1, 0), 80, 0.6, 0.8, 0.6, 0.15, new ItemStack(Material.COOKIE));
            plugin.configs().send(player, "kek_unlocked", "boost", Integer.toString(boost));
            Bukkit.broadcast(plugin.configs().msg("kek_broadcast", "name", player.getName()));
            refresh();
        });

        for (int i = 0; i < Upgrade.values().length && i < UPGRADE_SLOTS.length; i++) {
            Upgrade u = Upgrade.values()[i];
            long owned = cm().owned(d, u);
            double cost = cm().cost(d, u, 1);
            double cost10 = cm().cost(d, u, 10);
            boolean affordable = d.cookies() >= cost && owned < u.max();
            List<String> lore = new ArrayList<>(List.of(
                    "<dark_gray>↪</dark_gray> <gray>" + u.description,
                    "<dark_gray>↪</dark_gray> <gray>Besitz: <white>" + owned + (u == Upgrade.MOLD ? "/" + u.max() : ""),
                    ""));
            if (owned >= u.max()) lore.add("<dark_gray>»</dark_gray> <green>Maximal ausgebaut");
            else {
                lore.add("<dark_gray>»</dark_gray> " + (affordable ? "<green>" : "<red>") + "Links: " + CookieManager.format(cost) + " Kekse");
                if (u != Upgrade.MOLD) lore.add("<dark_gray>»</dark_gray> <gray>Shift: 10× für " + CookieManager.format(cost10));
            }
            set(UPGRADE_SLOTS[i], new ItemBuilder(u.icon).name((affordable ? "<green>" : "<gray>") + u.label)
                    .lore(lore).amount((int) Math.max(1, Math.min(64, owned))).glow(affordable).hideFlags().build(), e -> {
                int amount = e.getClick().isShiftClick() ? 10 : 1;
                if (cm().buy(player, u, amount)) {
                    success();
                    plugin.configs().send(player, "cookie_bought", "upgrade", u.label, "amount", Integer.toString(amount));
                } else {
                    deny();
                    double missing = cm().cost(plugin.data().get(player), u, amount) - plugin.data().get(player).cookies();
                    if (missing > 0) plugin.configs().send(player, "cookie_not_enough", "missing", CookieManager.format(missing));
                }
                refresh();
            });
        }

        long rate = plugin.configs().cfg().cookieClicker.cookiesPerCoin;
        if (rate > 0) {
            set(48, new ItemBuilder(Material.SUNFLOWER).name("<yellow>Kekse tauschen")
                    .lore("<dark_gray>↪</dark_gray> <gray>" + CookieManager.format(rate) + " Kekse = 1 Coin",
                            "<dark_gray>↪</dark_gray> <gray>Heute getauscht: <white>" + soldToday(d) + "<dark_gray>/</dark_gray><white>"
                                    + plugin.configs().cfg().cookieClicker.maxCoinsPerDay + " Coins",
                            "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Tauschen").build(), e -> {
                long[] res = cm().sell(player);
                if (res == null) return;
                if (res[1] <= 0) {
                    deny();
                    plugin.configs().send(player, "cookie_sell_limit");
                } else {
                    success();
                    plugin.configs().send(player, "cookie_sold", "cookies", CookieManager.format(res[0]), "coins", Text.formatNumber(res[1]));
                }
                refresh();
            });
        }
        set(50, new ItemBuilder(Material.BARRIER).name("<red>Schließen").build(), e -> player.closeInventory());
        fill(Material.BROWN_STAINED_GLASS_PANE);
    }

    private long soldToday(PlayerData d) {
        long today = Long.parseLong(java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE));
        return d.cookie("day") == today ? d.cookie("sold") : 0;
    }
}
