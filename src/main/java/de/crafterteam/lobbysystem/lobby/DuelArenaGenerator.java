package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.util.SLoc;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.generator.ChunkGenerator;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Baut Duell-Arenen automatisch in einer eigenen, leeren Welt ("ls_duels"):
 * 33×33-Plattform mit Muster, Glaswänden & Laternen-Säulen, 4 Deckungs-Säulen, rotem & blauem Spawn.
 * Beim ersten Start (keine Arenen gesetzt) passiert das von selbst, sonst mit /setduel generate [Anzahl].
 */
public final class DuelArenaGenerator {

    private static final int R = 16;          // halbe Kantenlänge
    private static final int Y = 64;          // Bodenhöhe
    private static final int SPACING = 300;   // Abstand der Arenen

    /** Leere Welt ohne Gelände, Höhlen, Strukturen oder Mobs. */
    public static final class VoidGenerator extends ChunkGenerator {
        @Override
        public Location getFixedSpawnLocation(@NotNull World world, @NotNull Random random) {
            return new Location(world, 0.5, Y + 1, 0.5);
        }
    }

    private final LobbySystem plugin;

    public DuelArenaGenerator(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.Duels cfg() {
        return plugin.configs().cfg().duels;
    }

    /** Duell-Welt laden oder (leer) erzeugen. */
    public World world() {
        String name = cfg().world;
        World w = Bukkit.getWorld(name);
        if (w == null) {
            w = new WorldCreator(name).generator(new VoidGenerator()).generateStructures(false).createWorld();
        }
        if (w != null) {
            w.setDifficulty(Difficulty.PEACEFUL);
            w.setStorm(false);
            w.setThundering(false);
            w.setTime(6000);
            w.setSpawnLocation(0, Y + 1, 0);
        }
        return w;
    }

    /** Beim Start: Welt laden, wenn Arenen darin liegen – oder automatisch Arenen bauen, wenn noch keine existieren. */
    public void startup() {
        if (!cfg().enabled) return;
        var arenas = plugin.configs().locations().duelArenas;
        boolean usesWorld = arenas.values().stream().flatMap(List::stream)
                .anyMatch(s -> s != null && cfg().world.equalsIgnoreCase(s.world));
        if (usesWorld) world();
        if (arenas.isEmpty() && cfg().autoGenerate) {
            int n = generate(Math.max(1, cfg().autoArenas));
            plugin.getLogger().info("Duelle: " + n + " Arenen automatisch in der Welt '" + cfg().world + "' gebaut.");
        }
    }

    /**
     * Vor jedem Duell: automatisch gebaute Arena prüfen und neu bauen, falls der Boden fehlt
     * (z. B. Welt neu erzeugt/nicht gespeichert) – sonst fallen die Spieler ins Leere.
     */
    public void repair(String arena) {
        if (arena == null || !arena.startsWith("auto")) return;
        int n;
        try {
            n = Integer.parseInt(arena.substring(4));
        } catch (NumberFormatException e) {
            return;
        }
        World w = world();
        if (w == null) return;
        int cx = (n - 1) * SPACING, cz = 0;
        w.getChunkAt(cx >> 4, cz >> 4).load(true);
        if (w.getBlockAt(cx - 12, Y, cz).getType().isAir() || w.getBlockAt(cx + 12, Y, cz).getType().isAir()) {
            build(w, cx, cz);
            plugin.getLogger().info("Duell-Arena " + arena + " war leer – neu gebaut.");
        }
        // Spawnpunkte immer auf die gebaute Arena setzen (falls einer z. B. per /setduel in die Lobby verschoben wurde)
        List<SLoc> spawns = new ArrayList<>();
        spawns.add(SLoc.of(new Location(w, cx - 12 + 0.5, Y + 1, cz + 0.5, -90f, 0f)));
        spawns.add(SLoc.of(new Location(w, cx + 12 + 0.5, Y + 1, cz + 0.5, 90f, 0f)));
        List<SLoc> old = plugin.configs().locations().duelArenas.get(arena);
        if (old == null || old.size() < 2 || !same(old.get(0), spawns.get(0)) || !same(old.get(1), spawns.get(1))) {
            plugin.configs().locations().duelArenas.put(arena, spawns);
            plugin.configs().saveLocations();
            plugin.getLogger().info("Duell-Arena " + arena + ": Spawnpunkte korrigiert.");
        }
    }

    private static boolean same(SLoc a, SLoc b) {
        Location x = a == null ? null : a.toLocation(), y = b.toLocation();
        return x != null && y != null && x.getWorld() == y.getWorld() && x.distanceSquared(y) < 1;
    }

    /** Baut weitere Arenen und trägt sie ein. @return Anzahl gebauter Arenen */
    public int generate(int count) {
        World w = world();
        if (w == null) {
            plugin.getLogger().warning("Duell-Welt konnte nicht erstellt werden.");
            return 0;
        }
        var arenas = plugin.configs().locations().duelArenas;
        int start = 0;
        while (arenas.containsKey("auto" + (start + 1))) start++;
        int built = 0;
        for (int i = start; i < start + Math.min(count, 20); i++) {
            int cx = i * SPACING, cz = 0;
            build(w, cx, cz);
            List<SLoc> spawns = new ArrayList<>();
            spawns.add(SLoc.of(new Location(w, cx - 12 + 0.5, Y + 1, cz + 0.5, -90f, 0f)));
            spawns.add(SLoc.of(new Location(w, cx + 12 + 0.5, Y + 1, cz + 0.5, 90f, 0f)));
            arenas.put("auto" + (i + 1), spawns);
            built++;
        }
        plugin.configs().saveLocations();
        return built;
    }

    private static void set(World w, int x, int y, int z, Material m) {
        Block b = w.getBlockAt(x, y, z);
        if (b.getType() != m) b.setType(m, false);
    }

    /** Eine Arena mit Mittelpunkt (cx, cz). */
    private void build(World w, int cx, int cz) {
        // Chunks laden
        for (int x = cx - R - 2; x <= cx + R + 2; x += 16) for (int z = cz - R - 2; z <= cz + R + 2; z += 16) w.getChunkAt(x >> 4, z >> 4).load(true);

        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                int x = cx + dx, z = cz + dz;
                int ring = Math.max(Math.abs(dx), Math.abs(dz));
                // Unterbau
                set(w, x, Y - 1, z, Material.DEEPSLATE_TILES);
                if (ring >= R - 1) set(w, x, Y - 2, z, Material.POLISHED_BLACKSTONE_BRICKS);
                // Boden-Muster
                Material floor;
                if (ring == R) floor = Material.POLISHED_BLACKSTONE_BRICKS;
                else if (ring == R - 1) floor = Material.POLISHED_BLACKSTONE;
                else if (dx * dx + dz * dz <= 4) floor = Material.CHISELED_QUARTZ_BLOCK;
                else if (dx * dx + dz * dz <= 12) floor = Material.QUARTZ_BRICKS;
                else if (dx == 0 || dz == 0) floor = Material.POLISHED_ANDESITE;
                else floor = ((dx + dz) & 1) == 0 ? Material.SMOOTH_STONE : Material.POLISHED_DIORITE;
                // Team-Seiten: dezente Farbstreifen
                if (ring < R - 1 && Math.abs(dz) <= 1 && Math.abs(dx) >= 6 && Math.abs(dx) <= 9) {
                    floor = dx < 0 ? Material.RED_TERRACOTTA : Material.BLUE_TERRACOTTA;
                }
                set(w, x, Y, z, floor);
                // Luft über der Fläche freiräumen
                for (int y = Y + 1; y <= Y + 8; y++) if (ring < R) set(w, x, y, z, Material.AIR);
                // Wände: Glas mit Säulen, darüber Barrieren gegen Rausspringen
                if (ring == R) {
                    boolean pillar = (Math.abs(dx) == R && Math.abs(dz) % 8 == 0) || (Math.abs(dz) == R && Math.abs(dx) % 8 == 0);
                    for (int y = Y + 1; y <= Y + 3; y++) set(w, x, y, z, pillar ? Material.POLISHED_BLACKSTONE_BRICKS : Material.GLASS);
                    if (pillar) {
                        set(w, x, Y + 4, z, Material.CHISELED_POLISHED_BLACKSTONE);
                        Block l = w.getBlockAt(x, Y + 5, z);
                        l.setType(Material.LANTERN, false);
                        if (l.getBlockData() instanceof Lantern lan) {
                            lan.setHanging(false);
                            l.setBlockData(lan, false);
                        }
                        for (int y = Y + 6; y <= Y + 8; y++) set(w, x, y, z, Material.BARRIER);
                    } else {
                        for (int y = Y + 4; y <= Y + 8; y++) set(w, x, y, z, Material.BARRIER);
                    }
                }
            }
        }
        // Spawn-Plattformen (3×3) rot & blau mit Licht darunter
        for (int sx : new int[]{-12, 12}) {
            Material pad = sx < 0 ? Material.RED_CONCRETE : Material.BLUE_CONCRETE;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(w, cx + sx + dx, Y, cz + dz, pad);
            set(w, cx + sx, Y - 1, cz, Material.SEA_LANTERN);
        }
        // Deckungs-Säulen
        for (int[] p : new int[][]{{-6, -6}, {-6, 6}, {6, -6}, {6, 6}}) {
            for (int y = Y + 1; y <= Y + 3; y++) set(w, cx + p[0], y, cz + p[1], y == Y + 3 ? Material.CHISELED_STONE_BRICKS : Material.STONE_BRICKS);
            Block top = w.getBlockAt(cx + p[0], Y + 4, cz + p[1]);
            top.setType(Material.LANTERN, false);
            // niedrige Deckung daneben
            set(w, cx + p[0] + (p[0] > 0 ? -1 : 1), Y + 1, cz + p[1], Material.MOSSY_STONE_BRICKS);
        }
        // Licht in der Mitte
        set(w, cx, Y - 1, cz, Material.SEA_LANTERN);
        w.getBlockAt(cx, Y + 1, cz).getRelative(BlockFace.UP).setType(Material.AIR, false);
    }
}
