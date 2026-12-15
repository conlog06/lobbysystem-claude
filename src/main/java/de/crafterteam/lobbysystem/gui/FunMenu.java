package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.progression.BoosterManager;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Minispiele & Events: PvP, Duelle, Brettspiele, Saison-Pass, Kisten, Booster, Voten. */
public final class FunMenu extends Menu {

    public FunMenu(LobbySystem plugin, Player player) {
        super(plugin, player);
        create(5, "<dark_gray>»</dark_gray> <gradient:#f7971e:#ffd200>ᴍɪɴɪꜱᴘɪᴇʟᴇ & ᴇᴠᴇɴᴛꜱ</gradient>");
    }

    @Override
    protected void build() {
        PlayerData d = plugin.data().get(player);
        var cfg = plugin.configs().cfg();

        if (cfg.pvp.enabled) {
            boolean on = plugin.combat().inPvp(player);
            set(10, new ItemBuilder(Material.IRON_SWORD).name("<red><b>ᴘᴠᴘ</b> " + (on ? "<green>ᴀɴ" : "<red>ᴀᴜꜱ"))
                    .lore("<dark_gray>↪</dark_gray> <gray>Kämpfe gegen andere PvP-Spieler",
                            "<dark_gray>↪</dark_gray> <gray>Kein Itemverlust, Kills: <white>" + d.extra("pvp.kills")
                                    + " <dark_gray>|</dark_gray> <gray>Tode: <white>" + d.extra("pvp.deaths"),
                            "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Umschalten").glow(on).hideFlags().build(), e -> {
                player.closeInventory();
                plugin.combat().togglePvp(player);
            });
        }
        if (plugin.minigames() != null) {
            set(4, new ItemBuilder(Material.SNOWBALL).name("<gradient:#43cea2:#185a9d><b>ʟᴏʙʙʏ-ᴍɪɴɪꜱᴘɪᴇʟᴇ</b></gradient>")
                    .lore("<dark_gray>↪</dark_gray> <gray>Spleef, TNT-Run, Sumo, Schneeballschlacht",
                            "<dark_gray>↪</dark_gray> <gray>Sieg: <yellow>+" + cfg.minigames.winCoins + " Coins",
                            "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen <dark_gray>(/mg)").build(), e -> {
                click();
                new de.crafterteam.lobbysystem.minigame.MiniGameMenu(plugin, player).open();
            });
        }
        if (cfg.duels.enabled) {
            set(12, new ItemBuilder(Material.DIAMOND_SWORD).name("<gold><b>ᴅᴜᴇʟʟᴇ</b>")
                    .lore("<dark_gray>↪</dark_gray> <gray>Ranked, 2v2, Party-Duelle, Turniere",
                            "<dark_gray>↪</dark_gray> <gray>Zuschauen, eigene Kits, Elo-Bestenliste",
                            "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen <dark_gray>(/duel)").hideFlags().build(), e -> {
                click();
                new DuelHubMenu(plugin, player).open();
            });
        }
        if (cfg.boardGames.enabled) {
            set(14, new ItemBuilder(Material.PAPER).name("<aqua><b>ᴛɪᴄᴛᴀᴄᴛᴏᴇ</b>")
                    .lore("<dark_gray>↪</dark_gray> <gray>3 in einer Reihe gewinnt", "", "<dark_gray>»</dark_gray> <white>/tictactoe <Spieler>").build(),
                    e -> suggest("/tictactoe "));
            set(16, new ItemBuilder(Material.YELLOW_CONCRETE).name("<yellow><b>4 ɢᴇᴡɪɴɴᴛ</b>")
                    .lore("<dark_gray>↪</dark_gray> <gray>4 in einer Reihe gewinnt", "", "<dark_gray>»</dark_gray> <white>/viergewinnt <Spieler>").build(),
                    e -> suggest("/viergewinnt "));
        }
        if (cfg.season.enabled) {
            var sm = plugin.season();
            set(28, new ItemBuilder(Material.NETHER_STAR).name("<gradient:#f7971e:#ffd200><b>ꜱᴀɪꜱᴏɴ-ᴘᴀꜱꜱ</b></gradient>")
                    .lore("<dark_gray>↪</dark_gray> " + cfg.season.name,
                            "<dark_gray>↪</dark_gray> <gray>Stufe <gold>" + sm.tier(d) + "<dark_gray>/</dark_gray><gold>" + sm.maxTier(),
                            "<dark_gray>↪</dark_gray> <gray>Noch <white>" + sm.daysLeft() + " Tage",
                            "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").glow(true).build(), e -> new SeasonMenu(plugin, player).open());
        }
        if (cfg.crates.enabled) {
            long keys = 0;
            for (var t : cfg.crates.types) keys += plugin.crates().keys(player, t.id);
            set(30, new ItemBuilder(Material.ENDER_CHEST).name("<gradient:#b06ab3:#4568dc><b>ᴋɪꜱᴛᴇɴ</b></gradient>")
                    .lore("<dark_gray>↪</dark_gray> <gray>Cosmetics nach Seltenheit",
                            "<dark_gray>↪</dark_gray> <gray>Deine Schlüssel: <white>" + keys,
                            "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").glow(keys > 0).build(), e -> new CrateMenu(plugin, player).open());
        }
        if (cfg.boosters.enabled) {
            List<String> lore = new ArrayList<>();
            lore.add("<dark_gray>↪</dark_gray> <gray>Aktiv: " + plugin.boosters().summary());
            for (var ev : plugin.boosters().runningEvents()) lore.add("<dark_gray>↪</dark_gray> " + ev.name);
            lore.add("");
            long cTok = d.extra("booster.coins"), xTok = d.extra("booster.xp");
            lore.add("<dark_gray>↪</dark_gray> <gray>Deine Booster: <yellow>" + cTok + "× Coins <dark_gray>|</dark_gray> <aqua>" + xTok + "× XP");
            lore.add("<dark_gray>»</dark_gray> <yellow>Links: Coin-Booster starten · Rechts: XP-Booster");
            set(32, new ItemBuilder(Material.EXPERIENCE_BOTTLE).name("<light_purple><b>ʙᴏᴏꜱᴛᴇʀ</b>")
                    .lore(lore).glow(cTok + xTok > 0).build(), e -> {
                String type = e.getClick().isRightClick() ? "xp" : "coins";
                if (d.extra("booster." + type) <= 0) {
                    deny();
                    plugin.configs().send(player, "booster_no_token");
                    return;
                }
                d.addExtra("booster." + type, -1);
                plugin.data().save(d);
                plugin.boosters().start(type, cfg.boosters.tokenMultiplier, cfg.boosters.tokenMinutes, player.getName());
                success();
                player.closeInventory();
            });
        }
        if (cfg.votes.enabled) {
            set(34, new ItemBuilder(Material.WRITABLE_BOOK).name("<green><b>ᴠᴏᴛᴇɴ</b>")
                    .lore("<dark_gray>↪</dark_gray> <gray>Belohnung: " + de.crafterteam.lobbysystem.progression.Rewards.inline(plugin, cfg.votes.rewards),
                            "<dark_gray>↪</dark_gray> <gray>Deine Votes: <white>" + d.extra("votes"),
                            "", "<dark_gray>»</dark_gray> <yellow>Klicke für die Vote-Links").build(), e -> {
                player.closeInventory();
                player.performCommand("vote");
            });
        }
        // Winter-Features: Parkour, Geschenkesuche, Adventskalender
        if (plugin.parkour() != null && !plugin.parkour().courses().isEmpty()) {
            set(20, new ItemBuilder(Material.FEATHER).name("<gradient:#a1c4fd:#c2e9fb><b>ᴘᴀʀᴋᴏᴜʀ</b></gradient>")
                    .lore("<dark_gray>↪</dark_gray> <gray>" + plugin.parkour().courses().size() + " Strecke(n)",
                            "", "<dark_gray>»</dark_gray> <yellow>Klicke für Strecken & Bestzeiten").build(), e -> player.performCommand("parkour"));
        }
        if (plugin.presents() != null && cfg.presents.enabled && !plugin.presents().spots().isEmpty()) {
            int found = plugin.presents().found(d), total = plugin.presents().spots().size();
            set(22, new ItemBuilder(Material.RED_SHULKER_BOX).name("<red><b>ɢᴇꜱᴄʜᴇɴᴋᴇꜱᴜᴄʜᴇ</b>")
                    .lore("<dark_gray>↪</dark_gray> <gray>Gefunden: <white>" + found + "<gray>/<white>" + total,
                            "<dark_gray>↪</dark_gray> <gray>Alle: " + de.crafterteam.lobbysystem.progression.Rewards.inline(plugin, cfg.presents.rewardAll),
                            "", "<dark_gray>»</dark_gray> <gray>Unentdeckte Geschenke <white>glitzern</white><gray>, wenn du nah bist").glow(found >= total).build());
        }
        if (plugin.emotes() != null && cfg.emotes.enabled) {
            set(40, new ItemBuilder(Material.FIREWORK_STAR).name("<gradient:#f7971e:#ffd200><b>ᴇᴍᴏᴛᴇꜱ</b></gradient>")
                    .lore("<dark_gray>↪</dark_gray> <gray>Winken, Tanzen, GG & mehr", "<dark_gray>↪</dark_gray> <gold>✦ Premium-Emotes ab Premium",
                            "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen <dark_gray>(/emote)").build(), e -> {
                click();
                plugin.emotes().open(player);
            });
        }
        if (plugin.advent() != null && plugin.advent().today() > 0) {
            boolean open = plugin.advent().opened(d, plugin.advent().today());
            set(24, new ItemBuilder(open ? Material.CHEST_MINECART : Material.CHEST).name("<red><b>ᴀᴅᴠᴇɴᴛꜱᴋᴀʟᴇɴᴅᴇʀ</b>")
                    .lore("<dark_gray>↪</dark_gray> <gray>Türchen " + plugin.advent().today() + ": " + (open ? "<green>geöffnet" : "<yellow>wartet!"),
                            "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").glow(!open).build(), e -> plugin.advent().open(player));
        }
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }

    private void suggest(String command) {
        player.closeInventory();
        player.sendMessage(Text.parse(plugin.configs().cfg().prefix + "<yellow><click:suggest_command:'" + command + "'>"
                + "<hover:show_text:'Klicke zum Ausfüllen'>[Klicke hier: " + command.trim() + " <Spieler>]</hover></click>"));
    }

    @SuppressWarnings("unused")
    private static String fmt(double v) {
        return BoosterManager.fmt(v);
    }
}
