package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.lobby.CombatManager;
import de.crafterteam.lobbysystem.lobby.DuelQueue;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Duell-Zentrale (/duel): Ranked, 2v2, Party, Turnier, Zuschauen, Kits, Elo-Bestenliste. */
public final class DuelHubMenu extends Menu {

    public DuelHubMenu(LobbySystem plugin, Player player) {
        super(plugin, player);
        create(5, "<dark_gray>»</dark_gray> <red>ᴅᴜᴇʟʟᴇ</red>");
    }

    @Override
    protected void build() {
        var cfg = plugin.configs().cfg().duels;
        DuelQueue q = plugin.duelQueue();
        DuelQueue.Mode mine = q.mode(player);
        if (cfg.ranked.enabled) {
            set(11, new ItemBuilder(Material.NETHERITE_SWORD).name("<gradient:#c471ed:#f64f59><b>ʀᴀɴᴋᴇᴅ 1ᴠ1</b></gradient>")
                    .lore("<dark_gray>↪</dark_gray> <gray>Gegner mit ähnlicher Elo",
                            "<dark_gray>↪</dark_gray> <gray>Sieg: <yellow>+" + cfg.winCoins * 2 + " Coins</yellow> <gray>+ Elo",
                            "<dark_gray>↪</dark_gray> <gray>In der Schlange: <white>" + q.size(DuelQueue.Mode.RANKED),
                            "", mine == DuelQueue.Mode.RANKED ? "<dark_gray>»</dark_gray> <red>Klicke zum Verlassen" : "<dark_gray>»</dark_gray> <yellow>Klicke zum Suchen")
                    .glow(mine == DuelQueue.Mode.RANKED).hideFlags().build(), e -> {
                click();
                q.join(player, DuelQueue.Mode.RANKED);
                player.closeInventory();
            });
        }
        set(13, new ItemBuilder(Material.IRON_SWORD).name("<aqua><b>2ᴠ2</b>")
                .lore("<dark_gray>↪</dark_gray> <gray>Zufällige Teams aus der Warteschlange",
                        "<dark_gray>↪</dark_gray> <gray>In der Schlange: <white>" + q.size(DuelQueue.Mode.TWOS) + "<gray>/4",
                        "", mine == DuelQueue.Mode.TWOS ? "<dark_gray>»</dark_gray> <red>Klicke zum Verlassen" : "<dark_gray>»</dark_gray> <yellow>Klicke zum Suchen")
                .glow(mine == DuelQueue.Mode.TWOS).hideFlags().build(), e -> {
            click();
            q.join(player, DuelQueue.Mode.TWOS);
            player.closeInventory();
        });
        set(15, new ItemBuilder(Material.CAKE).name("<light_purple><b>ᴘᴀʀᴛʏ-ᴅᴜᴇʟʟ</b>")
                .lore("<dark_gray>↪</dark_gray> <gray>Deine Party gegen eine andere",
                        "", "<dark_gray>»</dark_gray> <white>/duel party <Spieler>").build(), e -> {
            click();
            player.closeInventory();
            player.sendMessage(Text.parse("<gray>» <click:suggest_command:'/duel party '><white>/duel party <Spieler></white></click> <gray>(Party-Leader)"));
        });
        var t = plugin.tournament();
        List<String> tl = new ArrayList<>();
        if (t.signupOpen()) {
            tl.add("<dark_gray>↪</dark_gray> <green>Anmeldung offen! <gray>(" + t.signups() + " Spieler)");
            tl.add("");
            tl.add(t.joined(player) ? "<dark_gray>»</dark_gray> <red>Klicke zum Abmelden" : "<dark_gray>»</dark_gray> <yellow>Klicke zum Mitmachen");
        } else if (t.active()) {
            tl.add("<dark_gray>↪</dark_gray> <gold>Turnier läuft gerade");
        } else {
            tl.add("<dark_gray>↪</dark_gray> <gray>Gerade kein Turnier");
            tl.add("<dark_gray>↪</dark_gray> <gray>Preis: <yellow>" + cfg.tournament.prizeCoins + " Coins");
            if (player.hasPermission("lobbysystem.duel.tournament")) {
                tl.add("");
                tl.add("<dark_gray>»</dark_gray> <gold>Klicke zum Starten <dark_gray>(Team)");
            }
        }
        set(22, new ItemBuilder(Material.GOLDEN_HELMET).name("<gold><b>ᴅᴜᴇʟʟ-ᴛᴜʀɴɪᴇʀ</b>").lore(tl).glow(t.signupOpen()).hideFlags().build(), e -> {
            click();
            if (t.signupOpen()) t.join(player);
            else if (!t.active() && player.hasPermission("lobbysystem.duel.tournament")) t.open(player, null);
            else return;
            player.closeInventory();
        });
        set(29, new ItemBuilder(Material.ENDER_EYE).name("<aqua>Zuschauen")
                .lore("<dark_gray>↪</dark_gray> <gray>Laufende Duelle: <white>" + plugin.combat().running().size(), "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").build(), e -> {
            click();
            new Running(plugin, player).open();
        });
        set(31, new ItemBuilder(Material.ANVIL).name("<gold>Meine Kits & Kit-Schmiede")
                .lore("<dark_gray>↪</dark_gray> <gray>Eigene Kits bauen, teilen, Codes einlösen", "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").build(), e -> {
            click();
            plugin.combat().kits().openSlots(player);
        });
        set(33, new ItemBuilder(Material.GOLD_BLOCK).name("<gradient:#c471ed:#f64f59>Elo-Bestenliste</gradient>")
                .lore("", "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").build(), e -> {
            click();
            EloTopMenu.open(plugin, player, "duels");
        });
        set(40, new ItemBuilder(Material.PLAYER_HEAD).skull(player).name("<white>Spieler herausfordern")
                .lore("<dark_gray>↪</dark_gray> <gray>Rechtsklick auf einen Spieler → Profil → Duell", "", "<dark_gray>»</dark_gray> <white>/duel <Spieler>").build(), e -> {
            click();
            player.closeInventory();
            player.sendMessage(Text.parse("<gray>» <click:suggest_command:'/duel '><white>/duel <Spieler></white></click>"));
        });
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }

    /** Laufende Duelle zum Zuschauen */
    public static final class Running extends Menu {
        public Running(LobbySystem plugin, Player player) {
            super(plugin, player);
            create(4, "<dark_gray>»</dark_gray> <aqua>Duelle zuschauen");
        }

        @Override
        protected void build() {
            int slot = 0;
            for (CombatManager.Duel d : plugin.combat().running()) {
                if (slot >= 27) break;
                Player first = null;
                List<String> lore = new ArrayList<>();
                lore.add("<dark_gray>↪</dark_gray> <gray>" + names(d.teamA()) + " <dark_gray>vs</dark_gray> <gray>" + names(d.teamB()));
                if (d.ranked()) lore.add("<dark_gray>↪</dark_gray> <gradient:#c471ed:#f64f59>Ranked</gradient>");
                lore.add("");
                lore.add("<dark_gray>»</dark_gray> <yellow>Klicke zum Zuschauen");
                for (UUID id : d.teamA()) if ((first = Bukkit.getPlayer(id)) != null) break;
                Player target = first;
                set(slot++, new ItemBuilder(Material.PLAYER_HEAD).skull(target != null ? target : player)
                        .name("<white>" + d.teamA().size() + "v" + d.teamB().size() + " <dark_gray>·</dark_gray> <gray>Arena " + d.arena()).lore(lore).build(), e -> {
                    click();
                    player.closeInventory();
                    if (target != null) plugin.combat().watch(player, target);
                });
            }
            if (slot == 0) set(13, new ItemBuilder(Material.BARRIER).name("<gray>Gerade läuft kein Duell").build());
            set(31, new ItemBuilder(Material.ARROW).name("<gray>Zurück").build(), e -> {
                click();
                new DuelHubMenu(plugin, player).open();
            });
            fill(Material.GRAY_STAINED_GLASS_PANE);
        }

        private static String names(List<UUID> ids) {
            List<String> n = new ArrayList<>();
            for (UUID id : ids) {
                Player p = Bukkit.getPlayer(id);
                n.add(p != null ? p.getName() : "?");
            }
            return String.join(" & ", n);
        }
    }
}
