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

/** Profil eines anderen Spielers (Rechtsklick auf Spieler in der Lobby oder /profil &lt;Name&gt;). */
public final class PlayerProfileMenu extends Menu {

    private final Player target;
    private final List<ProfileMenu.GameStats> games;
    private final boolean friend;

    private PlayerProfileMenu(LobbySystem plugin, Player viewer, Player target, List<ProfileMenu.GameStats> games, boolean friend) {
        super(plugin, viewer);
        this.target = target;
        this.games = games;
        this.friend = friend;
        create(5, "<dark_gray>»</dark_gray> <gradient:#56ab2f:#a8e063>ᴘʀᴏꜰɪʟ</gradient> <dark_gray>·</dark_gray> <white>" + Text.escape(target.getName()));
    }

    public static void open(LobbySystem plugin, Player viewer, Player target) {
        if (viewer.equals(target)) {
            ProfileMenu.open(plugin, viewer);
            return;
        }
        String id = target.getUniqueId().toString();
        var statsF = plugin.database().submit(con -> {
            List<ProfileMenu.GameStats> out = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(
                    "select game, wins, kills, deaths, games, level, elo from ls_game_stats where uuid = ? order by game")) {
                ps.setString(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.add(new ProfileMenu.GameStats(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6), rs.getInt(7)));
                }
            }
            return out;
        }).exceptionally(e -> List.of());
        var friendF = plugin.friends().friends(viewer.getUniqueId())
                .thenApply(list -> list.stream().anyMatch(f -> f.uuid().equals(target.getUniqueId())))
                .exceptionally(e -> false);
        statsF.thenCombine(friendF, (s, f) -> new Object[]{s, f}).thenAccept(r -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!viewer.isOnline() || !target.isOnline()) return;
            @SuppressWarnings("unchecked") List<ProfileMenu.GameStats> s = (List<ProfileMenu.GameStats>) r[0];
            new PlayerProfileMenu(plugin, viewer, target, s, (Boolean) r[1]).open();
        }));
    }

    @Override
    protected void build() {
        PlayerData d = plugin.data().get(target);
        var rank = plugin.sidebar().rank(target);
        List<String> lore = new ArrayList<>();
        lore.add("<dark_gray>↪</dark_gray> <gray>Rang: " + ProfileMenu.badge(rank) + (rank.display == null ? rank.name : rank.display));
        var clan = plugin.clans().cached(target.getUniqueId());
        clan.ifPresent(c -> lore.add("<dark_gray>↪</dark_gray> <gray>Clan: " + c.coloredTag() + " <gray>" + Text.escape(c.name())));
        if (d != null) {
            lore.add("<dark_gray>↪</dark_gray> {i_clock} <gray>Spielzeit: <aqua>" + Text.formatDuration(d.playtime()));
            lore.add("<dark_gray>↪</dark_gray> {i_heart} <gray>Login-Streak: <gold>" + d.streak() + " Tage");
            lore.add("");
            lore.add("<dark_gray>↪</dark_gray> {i_rank} <gray>Lobby-Level: <gold>" + plugin.levels().level(d.xp()));
            lore.add("<dark_gray>↪</dark_gray> " + plugin.levels().bar(d.xp(), 25));
            if (plugin.configs().cfg().cookieClicker.enabled)
                lore.add("<dark_gray>↪</dark_gray> <#dfa579>🍪 <gray>" + de.crafterteam.lobbysystem.progression.CookieManager.format(d.cookies()) + " Kekse");
        }
        set(4, new ItemBuilder(Material.PLAYER_HEAD).skull(target).name("<white>" + Text.escape(target.getName())).lore(lore).build());

        // ---- Spielmodus-Stats
        int[] slots = {19, 20, 21, 22, 23, 24, 25};
        if (games.isEmpty())
            set(22, new ItemBuilder(Material.GRAY_DYE).name("<gray>Noch keine Spielmodus-Stats").build());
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
        String name = target.getName();
        if (friend) {
            set(37, new ItemBuilder(Material.LIME_DYE).name("<green>✔ Ihr seid Freunde").build());
        } else {
            set(37, new ItemBuilder(Material.PLAYER_HEAD).skull(player).name("<dark_aqua>Freundschaftsanfrage senden").build(), e -> {
                click();
                player.closeInventory();
                plugin.friends().add(player, name);
            });
        }
        set(38, new ItemBuilder(Material.CAKE).name("<light_purple>In Party einladen").build(), e -> {
            click();
            player.closeInventory();
            plugin.parties().invite(player, name);
        });
        if (plugin.configs().cfg().duels.enabled && plugin.combat() != null) {
            set(40, new ItemBuilder(Material.DIAMOND_SWORD).name("<red>Zum Duell herausfordern").lore("<dark_gray>↪</dark_gray> <gray>Kit auswählen").hideFlags().build(), e -> {
                click();
                plugin.combat().kits().openSelect(player, target);
            });
        }
        if (plugin.configs().cfg().boardGames.enabled && plugin.boardGames() != null) {
            set(42, new ItemBuilder(Material.PAPER).name("<aqua>TicTacToe spielen").build(), e -> {
                click();
                player.closeInventory();
                plugin.boardGames().invite(player, target, BoardGameMenu.Game.TICTACTOE);
            });
            set(43, new ItemBuilder(Material.YELLOW_CONCRETE).name("<yellow>4 Gewinnt spielen").build(), e -> {
                click();
                player.closeInventory();
                plugin.boardGames().invite(player, target, BoardGameMenu.Game.CONNECT4);
            });
        }
        if (plugin.emotes() != null) {
            set(41, new ItemBuilder(Material.FIREWORK_STAR).name("<gold>Winken 👋").lore("<dark_gray>↪</dark_gray> <gray>" + Text.escape(name) + " zuwinken").build(), e -> {
                click();
                player.closeInventory();
                plugin.emotes().play(player, "wave");
            });
        }
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }
}
