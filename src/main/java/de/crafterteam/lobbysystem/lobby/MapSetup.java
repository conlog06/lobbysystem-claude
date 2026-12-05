package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.npc.NpcManager;
import de.crafterteam.lobbysystem.util.SLoc;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Fertiges Layout für die Winter-Lobby-Map (Lobby-15, Spawn-Platz mit Diamantblock bei -180 37 843).
 * Die Positionen wurden aus der Map berechnet: freier Ring des Spawn-Platzes (Radius 6–8, Laufhöhe y 37),
 * Parkour-Start auf der offenen Schneefläche südlich davon.
 * <pre>/lobbysystem mapsetup</pre>
 */
public final class MapSetup {

    private final LobbySystem plugin;

    public MapSetup(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private static Location at(World w, double x, double y, double z, float yaw) {
        return new Location(w, x, y, z, yaw, 0f);
    }

    /** @return erledigte Schritte (leer = falsche Map) */
    public List<String> apply(Player p) {
        World w = p.getWorld();
        List<String> done = new ArrayList<>();
        // Erkennung: Diamantblock in der Mitte des Spawn-Platzes
        if (w.getBlockAt(-180, 37, 843).getType() != Material.DIAMOND_BLOCK) return done;

        var c = plugin.configs();
        // Spawn (Blick nach Norden auf die Spielmodus-NPCs)
        Location spawn = at(w, -179.5, 38, 843.5, 180f);
        c.locations().spawn = SLoc.of(spawn);
        c.saveLocations();
        w.setSpawnLocation(spawn);
        done.add("Spawn");

        // Spielmodus-NPCs im Halbkreis nördlich des Spawns
        if (plugin.gameNpcs() != null) {
            Object[][] npcs = {
                    {"missilewars", -184.5, 838.5, -45f}, {"zombies", -181.5, 836.5, -16f},
                    {"hideandseek", -177.5, 836.5, 16f}, {"worldevolution", -174.5, 838.5, 45f}};
            int n = 0;
            for (Object[] o : npcs) {
                PluginConfig.GameNpc npc = plugin.gameNpcs().find((String) o[0]);
                if (npc == null) continue;
                // Blick zum Platz-Mittelpunkt
                plugin.gameNpcs().set(npc, at(w, (double) o[1], 37, (double) o[2], (float) o[3] + 180f));
                n++;
            }
            done.add(n + " Spielmodus-NPCs");
        }
        // Riesen-Keks (Osten) & Kisten-Station (Westen)
        if (plugin.cookieWorld() != null) {
            plugin.cookieWorld().set(at(w, -172.5, 37, 844.5, 0));
            done.add("Riesen-Keks");
        }
        if (plugin.crateWorld() != null) {
            plugin.crateWorld().set(at(w, -186.5, 37, 844.5, 0));
            done.add("Kisten-Station");
        }
        // Daily-Reward-Hexe & Einstellungs-Dorfbewohner (Süden, rechts/links hinter dem Spawn)
        if (plugin.npcs() != null) {
            plugin.npcs().set(NpcManager.Type.REWARD, at(w, -175.5, 37, 848.5, 141f + 180f));
            plugin.npcs().set(NpcManager.Type.SETTINGS, at(w, -183.5, 37, 848.5, -141f + 180f));
            done.add("Belohnungs-Hexe & Einstellungs-NPC");
        }
        // Bestenlisten
        if (plugin.leaderboards() != null) {
            var lb = plugin.leaderboards();
            lb.set(lb.board("coins"), at(w, -188.5, 37, 839.5, 0));
            lb.set(lb.board("level"), at(w, -170.5, 37, 839.5, 0));
            lb.set(lb.board("cookies"), at(w, -179.5, 37, 850.5, 0));
            done.add("3 Bestenlisten");
        }
        // Parkour auf der Schneefläche südlich des Platzes (Richtung Süden)
        if (plugin.parkour() != null && !plugin.parkour().courses().containsKey("winter")) {
            int jumps = plugin.parkour().generate(p, "winter", at(w, -183.5, 38, 857.5, 0f), 0f, 30, ParkourGenerator.Difficulty.MEDIUM);
            if (jumps > 0) done.add("Winter-Parkour (" + jumps + " Sprünge)");
        }
        return done;
    }
}
