package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.npc.NpcManager;
import de.crafterteam.lobbysystem.util.SLoc;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Fertiges Layout für die Winter-Lobby-Map (Lobby-15, Spawn-Platz mit Diamantblock bei -180 37 843).
 * Positionen aus der Map berechnet:
 * <ul>
 *   <li>Spielmodus-NPCs vor den Marktständen in der Straße nördlich des Spawns (Richtung Tor)</li>
 *   <li>Parkour-NPC direkt vor dem Spawn, der Parkour selbst schwebt über der Straße (Himmels-Parkour)</li>
 *   <li>20 Geschenke in der ganzen Lobby versteckt</li>
 * </ul>
 * <pre>/lobbysystem mapsetup</pre>
 */
public final class MapSetup {

    /** Versteckte Geschenke (x, Füße y, z) – an Wänden/Ecken, begehbar */
    private static final int[][] PRESENTS = {
            {-179, 36, 856}, {-151, 43, 870}, {-206, 28, 777}, {-106, 32, 838}, {-134, 35, 795},
            {-136, 43, 876}, {-118, 41, 825}, {-146, 27, 766}, {-251, 43, 887}, {-117, 45, 787},
            {-201, 33, 810}, {-121, 49, 848}, {-201, 36, 848}, {-253, 25, 839}, {-237, 38, 897},
            {-139, 49, 849}, {-196, 26, 750}, {-240, 25, 847}, {-157, 32, 792}, {-132, 49, 835}};

    private final LobbySystem plugin;

    public MapSetup(LobbySystem plugin) {
        this.plugin = plugin;
    }

    /**
     * Stehhöhe: oberster fester Block (inkl. Stufen/Teppich-Höhe) unterhalb von guess+2.
     * Verhindert, dass NPCs in Stufen stecken oder über Teppichen schweben.
     */
    static double standY(World w, int x, int guess, int z) {
        for (int y = guess + 2; y > guess - 8; y--) {
            Block b = w.getBlockAt(x, y, z);
            if (b.isPassable() || b.getType().isAir()) continue;
            return b.getBoundingBox().getMaxY();
        }
        return guess;
    }

    private static Location at(World w, double x, int guessY, double z, float yaw) {
        double y = standY(w, (int) Math.floor(x), guessY, (int) Math.floor(z));
        return new Location(w, x, y, z, yaw, 0f);
    }

    /** @return erledigte Schritte (leer = falsche Map) */
    public List<String> apply(Player p) {
        World w = p.getWorld();
        List<String> done = new ArrayList<>();
        if (w.getBlockAt(-180, 37, 843).getType() != Material.DIAMOND_BLOCK) return done;

        var c = plugin.configs();
        // Spawn auf dem Platz, Blick nach Norden die Marktstraße hinunter
        Location spawn = new Location(w, -179.5, 38, 843.5, 180f, 0f);
        c.locations().spawn = SLoc.of(spawn);
        c.saveLocations();
        w.setSpawnLocation(spawn);
        done.add("Spawn");

        // Spielmodus-NPCs vor den Marktständen (West-Stand schaut nach Osten, Ost-Stand nach Westen)
        if (plugin.gameNpcs() != null) {
            Object[][] npcs = {
                    {"missilewars", -190.5, 784.5, -90f}, {"zombies", -190.5, 789.5, -90f},
                    {"hideandseek", -168.5, 784.5, 90f}, {"worldevolution", -168.5, 789.5, 90f},
                    // Cookies mittig vor dem Tor am Ende der Marktstraße (Blick Richtung Spawn)
                    {"cookies", -179.5, 781.5, 0f},
                    // Turniere daneben
                    {"turnier", -184.5, 781.5, 0f},
                    // Parkour-NPC vor dem Spawn (Blick zum Spawn)
                    {"parkour", -179.5, 835.5, 0f}};
            int n = 0;
            for (Object[] o : npcs) {
                PluginConfig.GameNpc npc = plugin.gameNpcs().find((String) o[0]);
                if (npc == null) continue;
                plugin.gameNpcs().set(npc, at(w, (double) o[1], o[0].equals("parkour") ? 36 : 25, (double) o[2], (float) o[3]));
                n++;
            }
            done.add(n + " NPCs (Marktstände + Parkour)");
        }
        // Riesen-Keks (Osten) & Kisten-Station (Westen) am Spawn-Platz
        if (plugin.cookieWorld() != null) {
            plugin.cookieWorld().set(at(w, -172.5, 37, 844.5, 0));
            done.add("Riesen-Keks");
        }
        if (plugin.crateWorld() != null) {
            plugin.crateWorld().set(at(w, -186.5, 37, 844.5, 0));
            done.add("Kisten-Station");
        }
        if (plugin.npcs() != null) {
            plugin.npcs().set(NpcManager.Type.REWARD, at(w, -175.5, 37, 848.5, 141f));
            plugin.npcs().set(NpcManager.Type.SETTINGS, at(w, -183.5, 37, 848.5, -141f));
            done.add("Belohnungs-Hexe & Einstellungs-NPC");
        }
        if (plugin.leaderboards() != null) {
            var lb = plugin.leaderboards();
            lb.set(lb.board("coins"), at(w, -188.5, 37, 839.5, 0));
            lb.set(lb.board("level"), at(w, -170.5, 37, 839.5, 0));
            lb.set(lb.board("cookies"), at(w, -179.5, 37, 850.5, 0));
            done.add("3 Bestenlisten");
        }
        // Himmels-Parkour über der Marktstraße (Start auf y 72, Spirale nach oben)
        if (plugin.parkour() != null) {
            if (plugin.parkour().courses().containsKey("winter")) done.add("Parkour existiert schon (neu bauen: /parkour undo winter)");
            else {
                int jumps = plugin.parkour().generate(p, "winter", new Location(w, -180.5, 72, 805.5), 0f, 40, ParkourGenerator.Difficulty.MEDIUM);
                if (jumps > 0) {
                    done.add("Himmels-Parkour (" + jumps + " Sprünge, Start über der Marktstraße)");
                    if (plugin.parkour().extendLevels(null, "winter", 18)) done.add("Parkour-Level 2–4 (Mittel, Schwer, Extrem)");
                }
            }
        }
        // Kit-Schmiede für eigene Duell-Kits (eigene Plattform in der Duell-Welt – die Lobby-Map hat keinen freien, ebenen Platz)
        if (plugin.duelArenas() != null && plugin.configs().cfg().duels.enabled && plugin.configs().cfg().duels.editor.enabled) {
            var forge = plugin.configs().locations().kitEditor;
            if (forge == null || plugin.configs().cfg().duels.world.equalsIgnoreCase(forge.world)) {
                if (plugin.duelArenas().buildForge() != null) done.add("Kit-Schmiede (Duell-Welt, /duel kit)");
            } else done.add("Kit-Schmiede existiert schon (eigener Ort)");
        }
        // Geschenkesuche
        if (plugin.presents() != null && plugin.presents().spots().isEmpty()) {
            int n = 0;
            for (int[] s : PRESENTS) {
                double y = standY(w, s[0], s[1], s[2]);
                if (plugin.presents().add(new Location(w, s[0] + 0.5, y, s[2] + 0.5))) n++;
            }
            done.add(n + " Geschenke versteckt");
        }
        return done;
    }
}
