package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.progression.Rewards;
import de.crafterteam.lobbysystem.progression.SeasonManager;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Saison-Pass: oben kostenlose Spur, Mitte Stufen-Leiste, unten Premium-Spur – 7 Stufen pro Seite. */
public final class SeasonMenu extends Menu {

    private static final int PER_PAGE = 7;
    private int page;

    public SeasonMenu(LobbySystem plugin, Player player) {
        super(plugin, player);
        create(6, "<dark_gray>»</dark_gray> <gradient:#f7971e:#ffd200>ꜱᴀɪꜱᴏɴ-ᴘᴀꜱꜱ</gradient>");
        int tier = plugin.season().tier(plugin.data().get(player));
        page = Math.max(0, Math.min((plugin.season().maxTier() - 1) / PER_PAGE, Math.max(0, tier - 1) / PER_PAGE));
    }

    @Override
    protected void build() {
        SeasonManager sm = plugin.season();
        PluginConfig.Season cfg = plugin.configs().cfg().season;
        PlayerData d = plugin.data().get(player);
        int tier = sm.tier(d);
        long points = sm.points(d);
        long per = Math.max(1, cfg.pointsPerTier);
        boolean prem = sm.premium(player);
        int filled = tier >= sm.maxTier() ? 20 : (int) ((points % per) * 20 / per);

        set(4, new ItemBuilder(Material.NETHER_STAR).name(cfg.name)
                .lore("<dark_gray>↪</dark_gray> <gray>Stufe: <gold>" + tier + "<dark_gray>/</dark_gray><gold>" + sm.maxTier(),
                        "<dark_gray>↪</dark_gray> <gray>Punkte: <white>" + Text.formatNumber(points),
                        "<dark_gray>↪</dark_gray> <gradient:#f7971e:#ffd200>" + "|".repeat(filled) + "</gradient><dark_gray>" + "|".repeat(20 - filled),
                        "<dark_gray>↪</dark_gray> <gray>Endet in <white>" + sm.daysLeft() + " Tagen",
                        "",
                        "<dark_gray>»</dark_gray> <gray>Punkte gibt es für Lobby-XP,",
                        "<dark_gray>»</dark_gray> <gray>Wochen-Challenges und Votes")
                .glow(true).build());

        if (prem) {
            set(8, new ItemBuilder(Material.GOLD_BLOCK).name("<gold><b>ᴘʀᴇᴍɪᴜᴍ-ꜱᴘᴜʀ</b>").lore("<dark_gray>↪</dark_gray> <green>Freigeschaltet").glow(true).build());
        } else {
            set(8, new ItemBuilder(Material.GOLD_INGOT).name("<gold><b>ᴘʀᴇᴍɪᴜᴍ-ꜱᴘᴜʀ</b>")
                    .lore("<dark_gray>↪</dark_gray> <gray>Doppelt so viele Belohnungen",
                            cfg.premiumCost > 0 ? "<dark_gray>»</dark_gray> <yellow>Klicke: " + Text.formatNumber(cfg.premiumCost) + " Coins"
                                    : "<dark_gray>»</dark_gray> <gray>Im Rang-Shop erhältlich").build(), e -> {
                if (!sm.running()) {
                    deny();
                    plugin.configs().send(player, "season_over");
                    return;
                }
                if (sm.buyPremium(player)) {
                    success();
                    plugin.configs().send(player, "season_premium_bought");
                    refresh();
                } else if (cfg.premiumCost > 0) {
                    deny();
                    plugin.configs().send(player, "season_not_enough", "missing",
                            Text.formatNumber(Math.max(0, cfg.premiumCost - d.coins())));
                }
            });
        }
        set(0, new ItemBuilder(Material.CHEST_MINECART).name("<green>Alle abholen").lore("<dark_gray>↪</dark_gray> <gray>Holt alle erreichten Belohnungen").build(), e -> {
            int n = sm.claimAll(player);
            if (n > 0) success();
            else deny();
            refresh();
        });

        int start = page * PER_PAGE + 1;
        for (int i = 0; i < PER_PAGE; i++) {
            int t = start + i;
            if (t > sm.maxTier()) break;
            int col = 1 + i;
            boolean reached = t <= tier;
            set(18 + col, new ItemBuilder(reached ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE)
                    .name((reached ? "<green>" : "<gray>") + "Stufe " + t).amount(t)
                    .lore("<dark_gray>↪</dark_gray> <gray>" + Text.formatNumber(t * per) + " Punkte").build());
            set(9 + col, rewardItem(t, false, reached, true), e -> claimClick(t, false));
            set(27 + col, rewardItem(t, true, reached, prem), e -> claimClick(t, true));
        }
        set(9, new ItemBuilder(Material.IRON_INGOT).name("<white><b>ᴋᴏꜱᴛᴇɴʟᴏꜱ</b>").build());
        set(27, new ItemBuilder(Material.GOLD_INGOT).name("<gold><b>ᴘʀᴇᴍɪᴜᴍ</b>").build());
        if (page > 0) set(45, new ItemBuilder(Material.ARROW).name("<gray>« Vorherige Stufen").build(), e -> {
            page--;
            refresh();
        });
        if ((page + 1) * PER_PAGE < sm.maxTier()) set(53, new ItemBuilder(Material.ARROW).name("<gray>Nächste Stufen »").build(), e -> {
            page++;
            refresh();
        });
        fill(Material.BLACK_STAINED_GLASS_PANE);
    }

    private org.bukkit.inventory.ItemStack rewardItem(int t, boolean premiumTrack, boolean reached, boolean unlocked) {
        SeasonManager sm = plugin.season();
        PlayerData d = plugin.data().get(player);
        String reward = sm.reward(t, premiumTrack);
        boolean claimed = sm.claimed(d, t, premiumTrack);
        Material mat = reward.isBlank() ? Material.LIGHT_GRAY_STAINED_GLASS_PANE
                : claimed ? Material.MINECART
                : reward.contains("keys:legendary") ? Material.SHULKER_BOX
                : reward.contains("keys:epic") ? Material.ENDER_CHEST
                : reward.contains("keys") ? Material.CHEST
                : reward.contains("booster") ? Material.EXPERIENCE_BOTTLE
                : reward.contains("cosmetic") ? Material.NETHER_STAR
                : reward.contains("cookies") ? Material.COOKIE
                : Material.SUNFLOWER;
        List<String> lore = new ArrayList<>();
        for (String line : Rewards.describe(plugin, reward)) lore.add("<dark_gray>↪</dark_gray> " + line);
        lore.add("");
        if (claimed) lore.add("<dark_gray>»</dark_gray> <gray>Abgeholt");
        else if (!unlocked) lore.add("<dark_gray>»</dark_gray> <gold>Premium benötigt");
        else if (reached) lore.add("<dark_gray>»</dark_gray> <green>Klicke zum Abholen!");
        else lore.add("<dark_gray>»</dark_gray> <red>Stufe " + t + " noch nicht erreicht");
        return new ItemBuilder(mat).name((premiumTrack ? "<gold>Premium" : "<white>Belohnung") + " <dark_gray>·</dark_gray> <gray>Stufe " + t)
                .lore(lore).glow(reached && !claimed && unlocked && !reward.isBlank()).hideFlags().build();
    }

    private void claimClick(int t, boolean premiumTrack) {
        if (plugin.season().claim(player, t, premiumTrack)) success();
        else deny();
        refresh();
    }
}
