package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.storage.PlayerDataManager;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Profil eines anderen Spielers – online (Rechtsklick, /profil Name) oder offline (/profil Name).
 * Buttons: Freund, Party, Duell, Brettspiele, Winken, Melden.
 */
public final class PlayerProfileMenu extends Menu {

    /** Daten aus der Datenbank (auch für Offline-Spieler) */
    private record Info(long playtime, long xp, double cookies, boolean discord, List<ProfileMenu.GameStats> games, boolean friend) {
    }

    private final UUID id;
    private final String name;
    private final Player online;
    private final PlayerDataManager.Profile profile;
    private final Info info;

    private PlayerProfileMenu(LobbySystem plugin, Player viewer, UUID id, String name, Player online, PlayerDataManager.Profile profile, Info info) {
        super(plugin, viewer);
        this.id = id;
        this.name = name;
        this.online = online;
        this.profile = profile;
        this.info = info;
        create(5, "<dark_gray>»</dark_gray> <gradient:#56ab2f:#a8e063>ᴘʀᴏꜰɪʟ</gradient> <dark_gray>·</dark_gray> <white>" + Text.escape(name));
    }

    public static void open(LobbySystem plugin, Player viewer, Player target) {
        if (viewer.equals(target)) {
            ProfileMenu.open(plugin, viewer);
            return;
        }
        load(plugin, viewer, target.getUniqueId(), target.getName(), null);
    }

    /** /profil Name – auch für Offline-Spieler */
    public static void open(LobbySystem plugin, Player viewer, String name) {
        Player on = Bukkit.getPlayerExact(name);
        if (on != null) {
            open(plugin, viewer, on);
            return;
        }
        plugin.data().lookup(name).thenAccept(opt -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!viewer.isOnline()) return;
            if (opt.isEmpty()) {
                plugin.configs().send(viewer, "player_not_found", "name", name);
                return;
            }
            var pr = opt.get();
            if (pr.uuid().equals(viewer.getUniqueId())) ProfileMenu.open(plugin, viewer);
            else load(plugin, viewer, pr.uuid(), pr.name(), pr);
        }));
    }

    private static void load(LobbySystem plugin, Player viewer, UUID id, String name, PlayerDataManager.Profile profile) {
        String sid = id.toString();
        var infoF = plugin.database().submit(con -> {
            long playtime = 0, xp = 0;
            double cookies = 0;
            boolean discord = false;
            try (PreparedStatement ps = con.prepareStatement("select playtime, xp, cookies from ls_players where uuid = ?")) {
                ps.setString(1, sid);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        playtime = rs.getLong(1);
                        xp = rs.getLong(2);
                        cookies = rs.getDouble(3);
                    }
                }
            }
            try (PreparedStatement ps = con.prepareStatement("select discord_id from bs_players where uuid = ?")) {
                ps.setString(1, sid);
                try (ResultSet rs = ps.executeQuery()) {
                    discord = rs.next() && rs.getString(1) != null && !rs.getString(1).isBlank();
                }
            } catch (Exception ignored) {
                // BungeeSystem nicht in derselben Datenbank
            }
            List<ProfileMenu.GameStats> games = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(
                    "select game, wins, kills, deaths, games, level, elo from ls_game_stats where uuid = ? order by game")) {
                ps.setString(1, sid);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) games.add(new ProfileMenu.GameStats(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6), rs.getInt(7)));
                }
            }
            return new Info(playtime, xp, cookies, discord, games, false);
        });
        var friendF = plugin.friends().friends(viewer.getUniqueId())
                .thenApply(list -> list.stream().anyMatch(f -> f.uuid().equals(id)))
                .exceptionally(e -> false);
        infoF.thenCombine(friendF, (i, f) -> new Info(i.playtime(), i.xp(), i.cookies(), i.discord(), i.games(), f))
                .thenAccept(info -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!viewer.isOnline()) return;
                    new PlayerProfileMenu(plugin, viewer, id, name, Bukkit.getPlayer(id), profile, info).open();
                }))
                .exceptionally(e -> {
                    plugin.getLogger().warning("Profil laden fehlgeschlagen: " + e.getMessage());
                    return null;
                });
    }

    @Override
    protected void build() {
        List<String> lore = new ArrayList<>();
        if (online != null) {
            var rank = plugin.sidebar().rank(online);
            lore.add("<dark_gray>↪</dark_gray> <gray>Rang: " + ProfileMenu.badge(rank) + (rank.display == null ? rank.name : rank.display));
            String title = plugin.achievements() == null ? "" : plugin.achievements().title(plugin.data().get(online));
            if (!title.isEmpty()) lore.add("<dark_gray>↪</dark_gray> <gray>Titel: " + title);
            lore.add("<dark_gray>↪</dark_gray> <green>● Online");
        } else {
            String last = profile != null && profile.lastSeen() > 0
                    ? new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(new Date(profile.lastSeen())) : "unbekannt";
            boolean elsewhere = profile != null && profile.server() != null && !profile.server().isBlank();
            lore.add(elsewhere ? "<dark_gray>↪</dark_gray> <green>● Online auf <white>" + profile.server()
                    : "<dark_gray>↪</dark_gray> <red>● Offline <gray>– zuletzt " + last);
        }
        var clan = plugin.clans().cached(id);
        clan.ifPresent(c -> lore.add("<dark_gray>↪</dark_gray> <gray>Clan: " + c.coloredTag() + " <gray>" + Text.escape(c.name())));
        lore.add("<dark_gray>↪</dark_gray> {i_clock} <gray>Spielzeit: <aqua>" + Text.formatDuration(info.playtime()));
        lore.add("<dark_gray>↪</dark_gray> {i_rank} <gray>Lobby-Level: <gold>" + plugin.levels().level(info.xp()));
        lore.add("<dark_gray>↪</dark_gray> " + plugin.levels().bar(info.xp(), 25));
        if (plugin.configs().cfg().cookieClicker.enabled)
            lore.add("<dark_gray>↪</dark_gray> <#dfa579>🍪 <gray>" + de.crafterteam.lobbysystem.progression.CookieManager.format(info.cookies()) + " Kekse");
        lore.add("<dark_gray>↪</dark_gray> <#5865F2>Discord: " + (info.discord() ? "<green>✔ verknüpft" : "<gray>nicht verknüpft"));
        OfflinePlayer off = Bukkit.getOfflinePlayer(id);
        set(4, new ItemBuilder(Material.PLAYER_HEAD).skull(off).name("<white>" + Text.escape(name)).lore(lore).build());

        // ---- Spielmodus-Stats
        int[] slots = {19, 20, 21, 22, 23, 24, 25};
        List<ProfileMenu.GameStats> games = info.games();
        if (games.isEmpty()) set(22, new ItemBuilder(Material.GRAY_DYE).name("<gray>Noch keine Spielmodus-Stats").build());
        for (int i = 0; i < games.size() && i < slots.length; i++) {
            ProfileMenu.GameStats g = games.get(i);
            double kd = g.deaths() == 0 ? g.kills() : (double) g.kills() / g.deaths();
            double wr = g.games() == 0 ? 0 : 100.0 * g.wins() / g.games();
            List<String> gl = new ArrayList<>();
            gl.add("<dark_gray>↪</dark_gray> <gray>Level: <gold>" + g.level());
            if (g.elo() > 0) gl.add("<dark_gray>↪</dark_gray> <gray>Elo: <white>" + g.elo() + " <dark_gray>·</dark_gray> " + EloTopMenu.tier(g.elo()));
            gl.add("<dark_gray>↪</dark_gray> <gray>Siege: <green>" + g.wins() + " <dark_gray>(" + String.format(Locale.GERMANY, "%.0f", wr) + " %)");
            gl.add("<dark_gray>↪</dark_gray> <gray>Runden: <white>" + g.games());
            gl.add("<dark_gray>↪</dark_gray> <gray>Kills: <white>" + g.kills() + " <dark_gray>|</dark_gray> <gray>Tode: <white>" + g.deaths());
            gl.add("<dark_gray>↪</dark_gray> <gray>K/D: <aqua>" + String.format(Locale.GERMANY, "%.2f", kd));
            set(slots[i], new ItemBuilder(ProfileMenu.icon(g.game())).hideAttributes().icon(player, "mode_" + g.game())
                    .name("<dark_gray>»</dark_gray> " + ProfileMenu.title(g.game())).lore(gl).build());
        }

        // ---- Aktionen
        if (info.friend()) {
            set(37, new ItemBuilder(Material.LIME_DYE).name("<green>✔ Ihr seid Freunde").build());
        } else {
            set(37, new ItemBuilder(Material.PLAYER_HEAD).skull(player).name("<dark_aqua>Freundschaftsanfrage senden").build(), e -> {
                click();
                player.closeInventory();
                plugin.friends().add(player, name);
            });
        }
        if (online != null) {
            set(38, new ItemBuilder(Material.CAKE).name("<light_purple>In Party einladen").build(), e -> {
                click();
                player.closeInventory();
                plugin.parties().invite(player, name);
            });
            if (plugin.configs().cfg().duels.enabled && plugin.combat() != null) {
                set(39, new ItemBuilder(Material.DIAMOND_SWORD).name("<red>Zum Duell herausfordern").lore("<dark_gray>↪</dark_gray> <gray>Kit auswählen").hideFlags().build(), e -> {
                    click();
                    plugin.combat().kits().openSelect(player, online);
                });
                if (plugin.combat().inDuel(online)) {
                    set(40, new ItemBuilder(Material.ENDER_EYE).name("<aqua>Duell zuschauen").build(), e -> {
                        click();
                        player.closeInventory();
                        plugin.combat().watch(player, online);
                    });
                }
            }
            if (plugin.configs().cfg().boardGames.enabled && plugin.boardGames() != null) {
                set(41, new ItemBuilder(Material.PAPER).name("<aqua>TicTacToe spielen").build(), e -> {
                    click();
                    player.closeInventory();
                    plugin.boardGames().invite(player, online, BoardGameMenu.Game.TICTACTOE);
                });
                set(42, new ItemBuilder(Material.YELLOW_CONCRETE).name("<yellow>4 Gewinnt spielen").build(), e -> {
                    click();
                    player.closeInventory();
                    plugin.boardGames().invite(player, online, BoardGameMenu.Game.CONNECT4);
                });
            }
        }
        set(43, new ItemBuilder(Material.RED_BANNER).name("<red>Spieler melden").lore("<dark_gray>↪</dark_gray> <gray>Regelverstoß an das Team melden",
                "<dark_gray>↪</dark_gray> <gray>Geht auch, wenn er offline ist").hideFlags().build(), e -> {
            click();
            new ReportMenu(plugin, player, name).open();
        });
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }

    /** Grund auswählen → /report Name Grund über das BungeeSystem */
    public static final class ReportMenu extends Menu {
        private final String target;

        public ReportMenu(LobbySystem plugin, Player player, String target) {
            super(plugin, player);
            this.target = target;
            create(3, "<dark_gray>»</dark_gray> <red>ᴍᴇʟᴅᴇɴ</red> <dark_gray>·</dark_gray> <white>" + Text.escape(target));
        }

        @Override
        protected void build() {
            List<String> reasons = plugin.configs().cfg().reportReasons;
            Material[] icons = {Material.DIAMOND_SWORD, Material.WRITABLE_BOOK, Material.PAPER, Material.OAK_SIGN, Material.SHIELD,
                    Material.SPIDER_EYE, Material.LEATHER_CHESTPLATE, Material.NAME_TAG, Material.BOOK};
            int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
            for (int i = 0; i < reasons.size() && i < slots.length; i++) {
                String reason = reasons.get(i);
                set(slots[i], new ItemBuilder(icons[i % icons.length]).name("<red>" + Text.escape(reason))
                        .lore("", "<dark_gray>»</dark_gray> <yellow>Klicke, um <white>" + Text.escape(target) + "</white> zu melden").hideFlags().build(), e -> {
                    click();
                    player.closeInventory();
                    if (plugin.proxy() == null || !plugin.proxy().forward(player, "report", "report", target + " " + reason))
                        plugin.configs().send(player, "report_unavailable");
                });
            }
            fill(Material.GRAY_STAINED_GLASS_PANE);
        }
    }
}
