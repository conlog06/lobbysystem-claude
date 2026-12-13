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
        SLoc forge = plugin.configs().locations().kitEditor;
        if (forge != null && cfg().world.equalsIgnoreCase(forge.world)) usesWorld = true;
        if (usesWorld) world();
        if (arenas.isEmpty() && cfg().autoGenerate) {
            int n = generate(Math.max(1, cfg().autoArenas));
            plugin.getLogger().info("Duelle: " + n + " Arenen automatisch in der Welt '" + cfg().world + "' gebaut.");
        }
        // Kit-Schmiede automatisch bauen, wenn noch keine gesetzt ist – bzw. neu bauen, falls der Boden fehlt
        if (cfg().editor.enabled && cfg().autoGenerate) {
            if (forge == null) {
                if (buildForge() != null) plugin.getLogger().info("Duelle: Kit-Schmiede automatisch in der Welt '" + cfg().world + "' gebaut.");
            } else if (cfg().world.equalsIgnoreCase(forge.world)) {
                World w = world();
                if (w != null) {
                    w.getChunkAt(FORGE_X >> 4, FORGE_Z >> 4).load(true);
                    w.getChunkAt((FORGE_X - 1) >> 4, (FORGE_Z - 4) >> 4).load(true);
                    // fehlender Boden oder ältere Version ohne Item-Truhe → neu bauen
                    if (w.getBlockAt(FORGE_X, Y, FORGE_Z).getType().isAir()
                            || w.getBlockAt(FORGE_X - 1, Y + 1, FORGE_Z - 4).getType() != Material.CHEST) buildForge();
                }
            }
        }
    }

    // ---------------------------------------------------------------- Kit-Schmiede

    private static final int FORGE_X = 0, FORGE_Z = -150, FR = 9;
    private static final org.bukkit.NamespacedKey FORGE_TAG = new org.bukkit.NamespacedKey("lobbysystem", "forge_label");

    /**
     * Baut die Kit-Schmiede in der Duell-Welt (19×19-Plattform mit Amboss, Zaubertisch, Bücherregalen, Esse & Laternen)
     * und trägt sie als Kit-Schmiede-Zone ein. @return Mittelpunkt oder null
     */
    public Location buildForge() {
        World w = world();
        if (w == null) return null;
        int cx = FORGE_X, cz = FORGE_Z;
        for (int x = (cx - FR - 2) >> 4; x <= (cx + FR + 2) >> 4; x++)
            for (int z = (cz - FR - 2) >> 4; z <= (cz + FR + 2) >> 4; z++) w.getChunkAt(x, z).load(true);
        // aufräumen
        for (int x = -FR - 1; x <= FR + 1; x++)
            for (int z = -FR - 1; z <= FR + 1; z++)
                for (int y = Y; y <= Y + 7; y++) w.getBlockAt(cx + x, y, cz + z).setType(Material.AIR, false);
        // Boden: Muster aus Tiefenschiefer, Rand aus gemeißelten Steinziegeln, darunter Stein
        for (int x = -FR; x <= FR; x++) {
            for (int z = -FR; z <= FR; z++) {
                int ax = Math.abs(x), az = Math.abs(z);
                Material m;
                if (ax == FR || az == FR) m = Material.CHISELED_STONE_BRICKS;
                else if (ax <= 1 && az <= 1) m = Material.CHISELED_POLISHED_BLACKSTONE;
                else if ((ax + az) % 4 == 0) m = Material.POLISHED_BLACKSTONE_BRICKS;
                else if ((x + z & 1) == 0) m = Material.POLISHED_DEEPSLATE;
                else m = Material.DEEPSLATE_TILES;
                w.getBlockAt(cx + x, Y, cz + z).setType(m, false);
                w.getBlockAt(cx + x, Y - 1, cz + z).setType(Material.STONE_BRICKS, false);
                // Mauer + unsichtbare Barriere, damit niemand runterfällt
                if (ax == FR || az == FR) {
                    boolean corner = ax == FR && az == FR;
                    w.getBlockAt(cx + x, Y + 1, cz + z).setType(corner ? Material.POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE_BRICK_WALL, true);
                    if (corner) {
                        w.getBlockAt(cx + x, Y + 2, cz + z).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
                        w.getBlockAt(cx + x, Y + 3, cz + z).setType(Material.LANTERN, false);
                    } else {
                        w.getBlockAt(cx + x, Y + 2, cz + z).setType(Material.BARRIER, false);
                        w.getBlockAt(cx + x, Y + 3, cz + z).setType(Material.BARRIER, false);
                    }
                }
            }
        }
        // Stationen im Norden (Spieler steht in der Mitte und schaut nach Norden)
        int sz = cz - 4;
        w.getBlockAt(cx - 3, Y + 1, sz).setType(Material.ANVIL, false);
        w.getBlockAt(cx + 3, Y + 1, sz).setType(Material.ENCHANTING_TABLE, false);
        // Item-Truhe & Verzauberungs-Endertruhe zwischen Amboss und Zaubertisch
        setFacing(w.getBlockAt(cx - 1, Y + 1, sz), Material.CHEST);
        setFacing(w.getBlockAt(cx + 1, Y + 1, sz), Material.ENDER_CHEST);
        // Bücherregale hinter dem Zaubertisch (Abstand 1 Block → volle Stärke)
        for (int x = 1; x <= 5; x++) {
            for (int y = 1; y <= 2; y++) w.getBlockAt(cx + x, Y + y, sz - 2).setType(Material.BOOKSHELF, false);
        }
        for (int y = 1; y <= 2; y++) {
            w.getBlockAt(cx + 5, Y + y, sz - 1).setType(Material.BOOKSHELF, false);
            w.getBlockAt(cx + 5, Y + y, sz).setType(Material.BOOKSHELF, false);
            w.getBlockAt(cx + 1, Y + y, sz - 1).setType(Material.BOOKSHELF, false);
        }
        // Esse hinter dem Amboss: Lava-Kessel, Schmiede-Deko, Ketten mit Laternen
        w.getBlockAt(cx - 3, Y + 1, sz - 2).setType(Material.LAVA_CAULDRON, false);
        w.getBlockAt(cx - 4, Y + 1, sz - 2).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
        w.getBlockAt(cx - 2, Y + 1, sz - 2).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
        for (int x = -4; x <= -2; x++) w.getBlockAt(cx + x, Y + 2, sz - 2).setType(Material.POLISHED_BLACKSTONE_BRICK_SLAB, false);
        w.getBlockAt(cx - 5, Y + 1, sz - 1).setType(Material.CHIPPED_ANVIL, false);
        // Laternen-Säulen links & rechts
        for (int s : new int[]{-1, 1}) {
            for (int z : new int[]{cz - 6, cz + 5}) {
                int x = cx + s * 7;
                w.getBlockAt(x, Y + 1, z).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
                w.getBlockAt(x, Y + 2, z).setType(Material.POLISHED_BLACKSTONE_BRICK_WALL, true);
                w.getBlockAt(x, Y + 3, z).setType(Material.SOUL_LANTERN, false);
            }
        }
        // Schild-Text über den Stationen
        for (var e : w.getNearbyEntities(new Location(w, cx, Y + 3, sz), 12, 6, 12)) {
            if (e.getPersistentDataContainer().has(FORGE_TAG)) e.remove();
        }
        spawnLabel(w, new Location(w, cx + 0.5, Y + 3.6, sz + 0.5),
                "<gradient:#f7971e:#ffd200><b>ᴋɪᴛ-ꜱᴄʜᴍɪᴇᴅᴇ</b></gradient><newline><gray>Truhe oder <yellow>F</yellow><gray>: Items holen<newline><gray>Endertruhe: Verzaubern <dark_gray>·</dark_gray> <green>/duel kit save");
        spawnLabel(w, new Location(w, cx - 2.5, Y + 2.4, sz + 0.5), "<white>Amboss");
        spawnLabel(w, new Location(w, cx - 0.5, Y + 2.2, sz + 0.5), "<gold>Items <gray>(F)");
        spawnLabel(w, new Location(w, cx + 1.5, Y + 2.2, sz + 0.5), "<light_purple>Verzaubern");
        spawnLabel(w, new Location(w, cx + 3.5, Y + 2.4, sz + 0.5), "<light_purple>Zaubertisch");

        Location center = new Location(w, cx + 0.5, Y + 1, cz + 2.5, 180f, 0f);
        plugin.configs().locations().kitEditor = SLoc.of(center);
        plugin.configs().saveLocations();
        return center;
    }

    private static void setFacing(Block b, Material m) {
        b.setType(m, false);
        if (b.getBlockData() instanceof org.bukkit.block.data.Directional d) {
            d.setFacing(BlockFace.SOUTH);
            b.setBlockData(d, false);
        }
    }

    private void spawnLabel(World w, Location l, String text) {
        w.spawn(l, org.bukkit.entity.TextDisplay.class, t -> {
            t.text(de.crafterteam.lobbysystem.util.Text.parse(text));
            t.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            t.setPersistent(true);
            t.setShadowed(true);
            t.getPersistentDataContainer().set(FORGE_TAG, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        });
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
