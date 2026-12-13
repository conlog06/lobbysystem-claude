package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;

/**
 * WorldEvolution (github.com/conlog06/worldevolution): Skyblock oder Citybuild direkt aus dem Navigator.
 * Zeigt den Stand des aktiven Profils (gleiche MySQL-Datenbank) und speichert das Ziel in ls_game_joins
 * (lobby_id 1 = Skyblock, 2 = Citybuild, -1 = weiterspielen) – WorldEvolution setzt den Spieler beim Join in die richtige Welt.
 * Navigator-Ziel: {@code worldevolution:WorldEvolution}
 */
public final class WorldEvolutionMenu extends Menu {

    /** Stand aus den WorldEvolution-Tabellen (null = noch kein Profil / andere Datenbank). */
    public record Status(String start, boolean sky, boolean city, int level) {}

    public static final int SKYBLOCK = 1, CITYBUILD = 2, CONTINUE = -1;

    private final String server;
    private final Status status;

    private WorldEvolutionMenu(LobbySystem plugin, Player player, String server, Status status) {
        super(plugin, player);
        this.server = server;
        this.status = status;
        create(3, "<dark_gray>↪</dark_gray> <gradient:#56ab2f:#a8e063>World Evolution</gradient>");
    }

    private static volatile boolean warned;

    public static void open(LobbySystem plugin, Player player, String server) {
        String id = player.getUniqueId().toString();
        // WorldEvolution-Tabellen liegen evtl. in einer anderen Datenbank (config: integrations.worldEvolutionDatabase)
        String schema = plugin.configs().cfg().integrations.worldEvolutionDatabase;
        String px = schema == null || schema.isBlank() ? "" : schema.trim() + ".";
        plugin.database().submit(con -> {
          try {
            // aktives Profil – sonst das erste eigene (ältere Profile haben evtl. keinen ct_active_island-Eintrag)
            try (PreparedStatement ps = con.prepareStatement("select i.start_path, i.sky_unlocked, i.city_unlocked, i.phase, i.broken, "
                    + "(select count(*) from " + px + "ct_island_themes t where t.island_id = i.id) "
                    + "from " + px + "ct_islands i left join " + px + "ct_active_island a on a.uuid = ? and a.island_id = i.id "
                    + "where i.owner = ? or i.id in (select island_id from " + px + "ct_island_members where uuid = ?) "
                    + "order by (a.island_id is not null) desc, i.id limit 1")) {
                ps.setString(1, id);
                ps.setString(2, id);
                ps.setString(3, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return null;
                    int level = 1 + rs.getInt(4) * 10 + rs.getInt(5) / 50 + rs.getInt(6) * 5;
                    return new Status(rs.getString(1), rs.getBoolean(2), rs.getBoolean(3), level);
                }
            }
          } catch (java.sql.SQLException e) {
            // WorldEvolution-Tabellen nicht erreichbar → Menü ohne Fortschritt, nur einmal melden
            if (!warned) {
                warned = true;
                plugin.getLogger().info("WorldEvolution-Fortschritt nicht lesbar (" + e.getMessage()
                        + ") – Datenbankname in config.json → integrations.worldEvolutionDatabase eintragen.");
            }
            return null;
          }
        }).exceptionally(e -> null).thenAccept(status -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) new WorldEvolutionMenu(plugin, player, server, status).open();
        }));
    }

    @Override
    protected void build() {
        boolean fresh = status == null;
        boolean citySt = !fresh && "CITY".equalsIgnoreCase(status.start());

        set(11, new ItemBuilder(Material.GRASS_BLOCK).name("<dark_gray>»</dark_gray> <aqua><b>☁ Skyblock</b>"
                        + (fresh || status.sky() ? "" : " <dark_gray>🔒"))
                .lore("<dark_gray>↪</dark_gray> <gray>Ein Block im Nichts – OneBlock, Phasen,",
                        "<dark_gray>↪</dark_gray> <gray>LuckyBlocks & 8 Themen-Inseln.", "",
                        fresh ? "<dark_gray>»</dark_gray> <yellow>Klicke, um mit Skyblock zu starten"
                                : status.sky() ? "<dark_gray>»</dark_gray> <green>✔ Freigeschaltet <gray>– Klicke zum Spielen"
                                : "<dark_gray>»</dark_gray> <gold>🔒 Freischalten auf WorldEvolution")
                .glow(fresh || status.sky()).build(), e -> join(SKYBLOCK));

        set(13, new ItemBuilder(Material.COMPASS).name("<dark_gray>»</dark_gray> <green><b>Weiterspielen</b>")
                .lore(fresh ? new String[]{"<dark_gray>↪</dark_gray> <gray>Du hast noch kein Profil.",
                        "<dark_gray>↪</dark_gray> <gray>Wähle links oder rechts deinen Start –",
                        "<dark_gray>↪</dark_gray> <gray>die andere Welt schaltest du später frei.", "",
                        "<dark_gray>»</dark_gray> <gray>Eigene Währung: <white>WorldEvolution-Coins"}
                        : new String[]{"<dark_gray>↪</dark_gray> <gray>Gestartet als: " + (citySt ? "<gold>Citybuild" : "<aqua>Skyblock"),
                        "<dark_gray>↪</dark_gray> <gray>Skyblock: " + (status.sky() ? "<green>✔" : "<red>🔒")
                                + " <dark_gray>· <gray>Citybuild: " + (status.city() ? "<green>✔" : "<red>🔒"),
                        "<dark_gray>↪</dark_gray> <gray>Level: <white>" + status.level(), "",
                        "<dark_gray>»</dark_gray> <yellow>Klicke zum Spielen"})
                .icon(player, "mode_worldevolution").build(), e -> join(CONTINUE));

        set(15, new ItemBuilder(Material.BRICKS).name("<dark_gray>»</dark_gray> <gold><b>🏙 Citybuild</b>"
                        + (fresh || status.city() ? "" : " <dark_gray>🔒"))
                .lore("<dark_gray>↪</dark_gray> <gray>Riesige Grundstücke in der Stadt,",
                        "<dark_gray>↪</dark_gray> <gray>Farmwelten, Shop & Auktionshaus.", "",
                        fresh ? "<dark_gray>»</dark_gray> <yellow>Klicke, um mit Citybuild zu starten"
                                : status.city() ? "<dark_gray>»</dark_gray> <green>✔ Freigeschaltet <gray>– Klicke zum Spielen"
                                : "<dark_gray>»</dark_gray> <gold>🔒 Freischalten auf WorldEvolution")
                .glow(fresh || status.city()).build(), e -> join(CITYBUILD));

        set(18, new ItemBuilder(Material.ARROW).name("<dark_gray>»</dark_gray> <gray>Zurück zum Navigator").icon(player, "back").build(), e -> {
            click();
            new NavigatorMenu(plugin, player).open();
        });
        border(Material.BLACK_STAINED_GLASS_PANE);
    }

    /** Ziel in ls_game_joins speichern und auf den leersten WorldEvolution-Server verbinden. */
    private void join(int target) {
        click();
        player.closeInventory();
        var best = plugin.servers().best(server);
        if (best == null) {
            plugin.configs().send(player, "game_offline", "game", server);
            return;
        }
        String srv = best.name(), id = player.getUniqueId().toString();
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("delete from ls_game_joins where uuid = ?")) {
                ps.setString(1, id);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = con.prepareStatement("insert into ls_game_joins (uuid, server, game, lobby_id, created) values (?, ?, ?, ?, ?)")) {
                ps.setString(1, id);
                ps.setString(2, srv);
                ps.setString(3, "worldevolution");
                ps.setInt(4, target);
                ps.setLong(5, System.currentTimeMillis());
                ps.executeUpdate();
            }
            return null;
        }).whenComplete((v, ex) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) plugin.lobby().connect(player, srv);
        }));
    }
}
