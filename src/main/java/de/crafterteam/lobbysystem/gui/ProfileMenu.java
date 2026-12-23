package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Profil mit Lobby-Stats und Spielmodus-Stats (z. B. MissileWars) aus ls_game_stats. */
public final class ProfileMenu extends Menu {

    /** Stats eines Spielmodus */
    public record GameStats(String game, int wins, int kills, int deaths, int games, int level, int elo) {
    }

    private final List<GameStats> games;

    private ProfileMenu(LobbySystem plugin, Player player, List<GameStats> games) {
        super(plugin, player);
        this.games = games;
        create(4, "<dark_gray>↪</dark_gray> <gradient:#56ab2f:#a8e063>ᴘʀᴏꜰɪʟ</gradient>");
    }

    public static void open(LobbySystem plugin, Player player) {
        String id = player.getUniqueId().toString();
        plugin.database().submit(con -> {
            List<GameStats> out = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(
                    "select game, wins, kills, deaths, games, level, elo from ls_game_stats where uuid = ? order by game")) {
                ps.setString(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.add(new GameStats(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6), rs.getInt(7)));
                }
            }
            return out;
        }).exceptionally(e -> List.of()).thenAccept(list -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) new ProfileMenu(plugin, player, list).open();
        }));
    }

    @Override
    protected void build() {
        PlayerData d = plugin.data().get(player);
        var rank = plugin.sidebar().rank(player);
        set(11, new ItemBuilder(Material.PLAYER_HEAD).skull(player)
                .name("<dark_gray>»</dark_gray> <white>" + Text.escape(player.getName()))
                .lore("<dark_gray>↪</dark_gray> <gray>Rang: " + badge(rank) + (rank.display == null ? rank.name : rank.display),
                        "<dark_gray>↪</dark_gray> {i_coin} <gray>Coins: <yellow>" + Text.formatNumber(d.coins()),
                        "<dark_gray>↪</dark_gray> {i_ticket} <gray>Lose: <yellow>" + d.lose(),
                        "<dark_gray>↪</dark_gray> {i_clock} <gray>Spielzeit: <aqua>" + Text.formatDuration(d.playtime()),
                        "<dark_gray>↪</dark_gray> {i_heart} <gray>Login-Streak: <gold>" + d.streak() + " Tage",
                        "",
                        "<dark_gray>↪</dark_gray> {i_rank} <gray>Lobby-Level: <gold>" + plugin.levels().level(d.xp()),
                        "<dark_gray>↪</dark_gray> " + plugin.levels().bar(d.xp(), 25)).build());
        set(13, new ItemBuilder(Material.COMPARATOR).name("<dark_gray>»</dark_gray> <aqua>Einstellungen")
                .lore("<dark_gray>↪</dark_gray> <gray>Passe deine Lobby an").icon(player, "settings").build(), e -> {
            click();
            new SettingsMenu(plugin, player).open();
        });
        if (plugin.configs().cfg().cookieClicker.enabled) {
            set(31, new ItemBuilder(Material.COOKIE).name("<dark_gray>»</dark_gray> <#dfa579>Cookie Clicker")
                    .lore("<dark_gray>↪</dark_gray> <gray>" + de.crafterteam.lobbysystem.progression.CookieManager.format(d.cookies()) + " Kekse",
                            "<dark_gray>↪</dark_gray> <gray>Backe Kekse und steige im Level auf!", "",
                            "<dark_gray>»</dark_gray> <yellow>Klicke zum Spielen").glow(true).build(), e -> {
                click();
                new CookieMenu(plugin, player).open();
            });
        }
        // Kiste statt Uhr: die Uhr wird bei manchen Clients/Packs als "fehlende Textur" angezeigt
        set(15, new ItemBuilder(Material.CHEST).name("<dark_gray>»</dark_gray> <light_purple>Tägliche Belohnung")
                .lore("<dark_gray>↪</dark_gray> <gray>Hol dir Coins & Lose").icon(player, "daily").build(), e -> {
            click();
            new DailyRewardMenu(plugin, player).open();
        });

        // Rang-Shop
        if (plugin.configs().cfg().rankShop.enabled) {
            set(4, new ItemBuilder(Material.GOLD_INGOT).name("<dark_gray>»</dark_gray> <gradient:#f9d423:#ff4e50><b>Rang-Shop</b></gradient>")
                    .lore("<dark_gray>↪</dark_gray> <gray>VIP, Premium, Premium+, Elite & Legende", "<dark_gray>↪</dark_gray> <gray>mit Coins freischalten", "",
                            "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").glow(true).icon(player, "coins").build(), e -> {
                click();
                new RankShopMenu(plugin, player).open();
            });
        }
        // Sichtbarkeit (früher eigenes Hotbar-Item) & Tutorial
        set(2, new ItemBuilder(Material.ENDER_EYE).name("<dark_gray>»</dark_gray> <aqua>Spieler-Sichtbarkeit")
                .lore("<dark_gray>↪</dark_gray> <gray>Aktuell: " + plugin.lobby().visibilityLabel(d.visibility()), "",
                        "<dark_gray>»</dark_gray> <yellow>Klicke zum Ändern").icon(player, "visibility").build(), e -> {
            click();
            new VisibilityMenu(plugin, player).open();
        });
        if (plugin.discord() != null && plugin.discord().available() && plugin.configs().cfg().discord.enabled) {
            boolean linked = plugin.discord().linked(player.getUniqueId());
            var cfgD = plugin.configs().cfg().discord;
            set(27, new ItemBuilder(Material.LIGHT_BLUE_DYE).name("<#5865F2><b>Discord</b>")
                    .lore(linked ? new String[]{"<dark_gray>↪</dark_gray> <green>✔ Verknüpft", "<dark_gray>↪</dark_gray> <gray>Rang-Rollen werden automatisch vergeben"}
                            : new String[]{"<dark_gray>↪</dark_gray> <gray>Verknüpfe Minecraft & Discord", "<dark_gray>↪</dark_gray> <gray>Rang-Rollen + einmalig <yellow>" + cfgD.rewardCoins + " Coins",
                            "<dark_gray>↪</dark_gray> <gray>Server: <white>" + cfgD.invite, "", "<dark_gray>»</dark_gray> <yellow>Klicke für deinen Code"}).glow(linked).build(), e -> {
                if (linked) return;
                click();
                player.closeInventory();
                plugin.discord().link(player);
            });
        }
        if (plugin.tutorial() != null) {
            set(6, new ItemBuilder(Material.KNOWLEDGE_BOOK).name("<dark_gray>»</dark_gray> <green>Tutorial")
                    .lore("<dark_gray>↪</dark_gray> <gray>Kurze Tour durch die Lobby", "",
                            "<dark_gray>»</dark_gray> <yellow>Klicke zum Starten <dark_gray>(/tutorial)").build(), e -> {
                player.closeInventory();
                plugin.tutorial().start(player);
            });
        }
        // Lotterie & Lobby-Switcher (vorher eigene Hotbar-Items)
        set(29, new ItemBuilder(Material.NAME_TAG).name("<dark_gray>»</dark_gray> <yellow>Lotterie")
                .lore("<dark_gray>↪</dark_gray> <gray>Du hast <yellow>" + d.lose() + "</yellow> <gray>Lose", "",
                        "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").icon(player, "lottery").build(), e -> {
            click();
            new LotteryMenu(plugin, player).open();
        });
        set(33, new ItemBuilder(Material.END_CRYSTAL).name("<dark_gray>»</dark_gray> <aqua>Lobby wechseln")
                .lore("<dark_gray>↪</dark_gray> <gray>Alle Lobbys mit Spielerzahl", "",
                        "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").icon(player, "switcher").build(), e -> {
            click();
            LobbySwitcherMenu.open(plugin, player);
        });

        TITLES = plugin.configs().cfg().integrations.games;
        // ---- Spielmodus-Stats
        int[] slots = {20, 21, 22, 23, 24};
        if (games.isEmpty()) {
            set(22, new ItemBuilder(Material.TNT).name("<dark_gray>»</dark_gray> <red>Missile Wars")
                    .lore("<dark_gray>↪</dark_gray> <gray>Noch keine Runde gespielt", "<dark_gray>»</dark_gray> <yellow>Über den Navigator spielen")
                    .icon(player, "mode_missilewars").build());
        }
        for (int i = 0; i < games.size() && i < slots.length; i++) {
            GameStats g = games.get(i);
            double kd = g.deaths() == 0 ? g.kills() : (double) g.kills() / g.deaths();
            double wr = g.games() == 0 ? 0 : 100.0 * g.wins() / g.games();
            List<String> lore = new ArrayList<>();
            lore.add("<dark_gray>↪</dark_gray> <gray>Level: <gold>" + g.level());
            if (g.elo() > 0) lore.add("<dark_gray>↪</dark_gray> <gray>Elo: <white>" + g.elo() + " <dark_gray>·</dark_gray> " + EloTopMenu.tier(g.elo()));
            set(slots[i], new ItemBuilder(icon(g.game())).hideAttributes().icon(player, "mode_" + g.game()).name("<dark_gray>»</dark_gray> " + title(g.game()))
                    .lore(lore).lore(
                            "<dark_gray>↪</dark_gray> <gray>Siege: <green>" + g.wins() + " <dark_gray>(" + String.format(Locale.GERMANY, "%.0f", wr) + " %)",
                            "<dark_gray>↪</dark_gray> <gray>Runden: <white>" + g.games(),
                            "<dark_gray>↪</dark_gray> <gray>Kills: <white>" + g.kills() + " <dark_gray>|</dark_gray> <gray>Tode: <white>" + g.deaths(),
                            "<dark_gray>↪</dark_gray> <gray>K/D: <aqua>" + String.format(Locale.GERMANY, "%.2f", kd)).build());
        }
        // ---- Wochen-Challenges, Parkour, Elo-Bestenliste
        if (plugin.configs().cfg().weekly.enabled || plugin.configs().cfg().daily.enabled) {
            set(28, new ItemBuilder(Material.WRITABLE_BOOK).name("<dark_gray>»</dark_gray> <gradient:#f7971e:#ffd200>Quests & Challenges</gradient>")
                    .lore("<dark_gray>↪</dark_gray> <gray>Täglich und wöchentlich neue Ziele", "",
                            "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").build(), e -> {
                click();
                WeeklyMenu.open(plugin, player, true);
            });
        }
        if (plugin.parkour() != null && !plugin.parkour().courses().isEmpty()) {
            set(30, new ItemBuilder(Material.LIGHT_WEIGHTED_PRESSURE_PLATE).name("<dark_gray>»</dark_gray> <aqua>Parkour")
                    .lore("<dark_gray>↪</dark_gray> <gray>Bestzeiten & Bestenliste", "",
                            "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").build(), e -> {
                click();
                ParkourMenu.open(plugin, player);
            });
        }
        set(32, new ItemBuilder(Material.NETHER_STAR).name("<dark_gray>»</dark_gray> <gradient:#c471ed:#f64f59>Elo-Bestenliste</gradient>")
                .lore("<dark_gray>↪</dark_gray> <gray>Die besten MissileWars-Spieler", "",
                        "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").build(), e -> {
            click();
            EloTopMenu.open(plugin, player, "missilewars");
        });
        if (plugin.configs().cfg().achievements.enabled && plugin.achievements() != null) {
            set(34, new ItemBuilder(Material.GOLDEN_APPLE).name("<dark_gray>»</dark_gray> <gradient:#f7971e:#ffd200>Erfolge</gradient>")
                    .lore("<dark_gray>↪</dark_gray> <gray>Freigeschaltet: <yellow>" + plugin.achievements().unlockedCount(player) + "<gray>/" + plugin.achievements().all().size(), "",
                            "<dark_gray>»</dark_gray> <yellow>Klicke zum Öffnen").hideFlags().build(), e -> {
                click();
                AchievementMenu.open(plugin, player, 0);
            });
        }
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }

    static String badge(de.crafterteam.lobbysystem.config.ConfigManager.Rank rank) {
        String icon = Text.icon("r_" + de.crafterteam.lobbysystem.display.SidebarManager.badgeKey(rank));
        return icon == null ? "" : icon + " ";
    }

    static String title(String game) {
        String t = TITLES.get(game);
        if (t != null) return t;
        return switch (game) {
            case "tictactoe" -> "<gold>TicTacToe";
            case "connect4" -> "<red>4 Gewinnt";
            case "worldevolution" -> "<green>World Evolution";
            case "duels" -> "<red>Duelle";
            case "monopoly" -> "<gold>Monopoly";
            case "blockparty" -> "<light_purple>BlockParty";
            case "marioparty" -> "<gradient:#ff6a88:#ffd86f>Minecraft Party</gradient>";
            case "duels_tournament" -> "<gold>Duell-Turniere";
            case "spleef" -> "<aqua>Spleef";
            case "tntrun" -> "<red>TNT-Run";
            case "sumo" -> "<gold>Sumo";
            case "snowball" -> "<white>Schneeballschlacht";
            default -> "<aqua>" + Text.escape(Character.toUpperCase(game.charAt(0)) + game.substring(1));
        };
    }

    /** wird beim Bauen aus integrations.games befüllt */
    private static java.util.Map<String, String> TITLES = java.util.Map.of();

    static Material icon(String game) {
        return switch (game) {
            case "missilewars" -> Material.TNT;
            case "bedwars" -> Material.RED_BED;
            case "skywars" -> Material.FEATHER;
            case "hideandseek" -> Material.SPYGLASS;
            case "zombies" -> Material.ZOMBIE_HEAD;
            case "worldevolution" -> Material.GRASS_BLOCK;
            case "tictactoe" -> Material.OAK_SIGN;
            case "connect4" -> Material.RED_CONCRETE;
            case "cookies" -> Material.COOKIE;
            case "duels" -> Material.DIAMOND_SWORD;
            case "monopoly" -> Material.GOLD_INGOT;
            case "blockparty" -> Material.JUKEBOX;
            case "marioparty" -> Material.CAKE;
            case "duels_tournament" -> Material.GOLDEN_HELMET;
            case "spleef" -> Material.DIAMOND_SHOVEL;
            case "tntrun" -> Material.TNT_MINECART;
            case "sumo" -> Material.SLIME_BALL;
            case "snowball" -> Material.SNOWBALL;
            default -> Material.IRON_SWORD;
        };
    }
}
