package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.util.SLoc;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Lantern;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Baut eine Parkour-Strecke automatisch in die Welt – ab der Position des Spielers in Blickrichtung,
 * mit leichten Kurven und langsamem Anstieg über Bäume und Häuser hinweg.
 * <ul>
 *   <li>Es werden nur Luft-Blöcke ersetzt; jeder Sprung braucht 3 Blöcke Kopffreiheit und eine freie Flugbahn</li>
 *   <li>Sprungweiten passen zur Schwierigkeit und sind immer schaffbar (Vanilla-Sprungphysik)</li>
 *   <li>Checkpoints (Druckplatten + Laterne) alle paar Sprünge, Ziel-Plattform aus Gold</li>
 *   <li>Alle gesetzten Blöcke werden gespeichert → /parkour undo stellt den Ursprungszustand wieder her</li>
 * </ul>
 */
public final class ParkourGenerator {

    public enum Difficulty {
        EASY(2, 3, 0.35), MEDIUM(3, 4, 0.45), HARD(4, 5, 0.5), EXTREME(4, 5, 0.65);

        final int minDist, maxDist;
        final double upChance;

        Difficulty(int minDist, int maxDist, double upChance) {
            this.minDist = minDist;
            this.maxDist = maxDist;
            this.upChance = upChance;
        }

        public static Difficulty parse(String s) {
            if (s == null) return MEDIUM;
            return switch (s.toLowerCase()) {
                case "easy", "leicht" -> EASY;
                case "hard", "schwer" -> HARD;
                case "extreme", "extrem" -> EXTREME;
                default -> MEDIUM;
            };
        }
    }

    /** Ergebnis: Start, Checkpoints, Ziel (Positionen der Druckplatten). */
    public record Result(SLoc start, List<SLoc> checkpoints, SLoc finish, int jumps) {
    }

    /** Winter-Thema passend zur Lobby-Map (Schnee, Eis, Fichte). */
    private static final Material[] THEME = {Material.PACKED_ICE, Material.SNOW_BLOCK, Material.SPRUCE_PLANKS,
            Material.BLUE_ICE, Material.SNOW_BLOCK, Material.STRIPPED_SPRUCE_WOOD, Material.PACKED_ICE, Material.POLISHED_DIORITE};

    private final LobbySystem plugin;
    private final Random random = new Random();
    /** gesetzte Blöcke: "x,y,z" → vorheriges Material */
    private final Map<String, String> placed = new LinkedHashMap<>();
    private final Set<String> course = new HashSet<>();

    public ParkourGenerator(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private static String k(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    private void place(World w, int x, int y, int z, Material m) {
        Block b = w.getBlockAt(x, y, z);
        placed.putIfAbsent(k(x, y, z), b.getType().name());
        b.setType(m, false);
    }

    private static boolean air(World w, int x, int y, int z) {
        Material m = w.getBlockAt(x, y, z).getType();
        return m.isAir();
    }

    /** Platz für eine Plattform: Block + 3 darüber frei, nicht direkt neben alter Strecke (Abkürzungen). */
    private boolean free(World w, int x, int y, int z, int[] prev) {
        for (int dy = 0; dy <= 3; dy++) if (!air(w, x, y + dy, z)) return false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = -2; dy <= 3; dy++) {
                    String key = k(x + dx, y + dy, z + dz);
                    if (course.contains(key) && !(prev != null && Math.abs(x + dx - prev[0]) <= 0 && Math.abs(z + dz - prev[2]) <= 0)) return false;
                }
            }
        }
        return true;
    }

    /** Flugbahn zwischen zwei Plattformen frei (Körperhöhe + Sprunghöhe). */
    private static boolean path(World w, int[] a, int[] b) {
        int steps = 8;
        for (int i = 1; i < steps; i++) {
            double t = i / (double) steps;
            int x = (int) Math.floor(a[0] + 0.5 + (b[0] - a[0]) * t);
            int z = (int) Math.floor(a[2] + 0.5 + (b[2] - a[2]) * t);
            int base = Math.max(a[1], b[1]) + 1;
            if ((x == a[0] && z == a[2]) || (x == b[0] && z == b[2])) continue; // Start-/Zielsäule selbst (Platte, Schnee)
            for (int y = base; y <= base + 2; y++) if (!air(w, x, y, z)) return false;
        }
        return true;
    }

    /**
     * @param start  Block, auf dem der Spieler steht (Startplatte wird darüber gesetzt)
     * @param yaw    Startrichtung (Blickrichtung des Spielers)
     */
    public Result generate(Location start, float yaw, int jumps, Difficulty diff, int checkpointEvery, Path undoFile) {
        placed.clear();
        course.clear();
        World w = start.getWorld();
        int sx = start.getBlockX(), sy = start.getBlockY(), sz = start.getBlockZ();
        // Start steckt im Boden/Schnee → nach oben, bis 3 Blöcke Luft frei sind
        for (int guard = 0; guard < 40 && !(air(w, sx, sy, sz) && air(w, sx, sy + 1, sz) && air(w, sx, sy + 2, sz)); guard++) sy++;

        // Startplattform (3×3) direkt auf dem Boden + Druckplatte
        int floorY = sy - 1;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (air(w, sx + dx, floorY, sz + dz) || w.getBlockAt(sx + dx, floorY, sz + dz).isPassable()) place(w, sx + dx, floorY, sz + dz, Material.PACKED_ICE);
            else place(w, sx + dx, floorY, sz + dz, Material.POLISHED_DIORITE);
        }
        place(w, sx, sy, sz, Material.LIGHT_WEIGHTED_PRESSURE_PLATE);
        SLoc startLoc = SLoc.of(new Location(w, sx, sy, sz));

        double heading = Math.toRadians(yaw);          // 0 = Süden (+z)
        int[] cur = {sx, floorY, sz};
        int maxY = Math.min(w.getMaxHeight() - 6, floorY + 45);
        List<SLoc> checkpoints = new ArrayList<>();
        int done = 0, sinceCp = 0;
        double cpY = floorY;

        while (done < jumps) {
            int[] next = null;
            for (int attempt = 0; attempt < 60 && next == null; attempt++) {
                double turn = (random.nextGaussian() * 0.35) + (attempt / 10) * (random.nextBoolean() ? 0.5 : -0.5);
                // nicht zu weit weg: ab 35 Blöcken Richtung Start zurückbiegen (Spirale)
                double distStart = Math.hypot(cur[0] - sx, cur[2] - sz);
                if (distStart > 35) {
                    double back = Math.atan2(-(sx - cur[0]), sz - cur[2]);
                    double diffA = Math.atan2(Math.sin(back - heading), Math.cos(back - heading));
                    turn += diffA * 0.35;
                }
                double h = heading + turn;
                int dist = diff.minDist + random.nextInt(diff.maxDist - diff.minDist + 1);
                int dy;
                double r = random.nextDouble();
                if (cur[1] < floorY + 4) dy = 1;                       // am Anfang erst mal hoch über Boden & Deko
                else if (cur[1] >= maxY) dy = r < 0.5 ? -1 : 0;
                else dy = r < diff.upChance ? 1 : r < 0.9 ? 0 : -1;
                if (cur[1] + dy < cpY - 2) dy = 0;                     // nie weit unter den letzten Checkpoint
                if (dy == 1) dist = Math.min(dist, 4);                  // hoch: max. 3 Blöcke Lücke
                if (attempt > 30) dist = Math.max(2, dist - 1);
                if (attempt > 45) dy = 1;                               // festgefahren → hoch
                int nx = cur[0] + (int) Math.round(-Math.sin(h) * dist);
                int nz = cur[2] + (int) Math.round(Math.cos(h) * dist);
                int ny = cur[1] + dy;
                double real = Math.hypot(nx - cur[0], nz - cur[2]);
                if (real < 2 || real > diff.maxDist + 0.5 || (dy == 1 && real > 4.3)) continue;
                int[] cand = {nx, ny, nz};
                if (!free(w, nx, ny, nz, cur) || !path(w, cur, cand)) continue;
                next = cand;
                heading = h;
            }
            if (next == null) break; // kein Platz mehr → hier enden

            boolean checkpoint = ++sinceCp >= checkpointEvery && done < jumps - 2;
            Material m = checkpoint ? Material.GOLD_BLOCK : THEME[random.nextInt(THEME.length)];
            place(w, next[0], next[1], next[2], m);
            course.add(k(next[0], next[1], next[2]));
            if (checkpoint) {
                place(w, next[0], next[1] + 1, next[2], Material.LIGHT_WEIGHTED_PRESSURE_PLATE);
                // hängende Laterne darunter (Winter-Deko)
                if (air(w, next[0], next[1] - 1, next[2])) {
                    place(w, next[0], next[1] - 1, next[2], Material.LANTERN);
                    Block l = w.getBlockAt(next[0], next[1] - 1, next[2]);
                    if (l.getBlockData() instanceof Lantern lan) {
                        lan.setHanging(true);
                        l.setBlockData(lan, false);
                    }
                }
                checkpoints.add(SLoc.of(new Location(w, next[0], next[1] + 1, next[2])));
                sinceCp = 0;
                cpY = next[1];
            } else if (random.nextInt(6) == 0 && air(w, next[0], next[1] + 1, next[2])) {
                place(w, next[0], next[1] + 1, next[2], Material.SNOW);   // Schneedecke
            }
            cur = next;
            done++;
        }

        // Ziel: 3×3 aus Gold & Eis + Druckplatte
        int fy = cur[1];
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            if (air(w, cur[0] + dx, fy, cur[2] + dz)) place(w, cur[0] + dx, fy, cur[2] + dz, (dx + dz) % 2 == 0 ? Material.GOLD_BLOCK : Material.PACKED_ICE);
        }
        place(w, cur[0], fy, cur[2], Material.EMERALD_BLOCK);
        if (w.getBlockAt(cur[0], fy + 1, cur[2]).getType() == Material.SNOW) w.getBlockAt(cur[0], fy + 1, cur[2]).setType(Material.AIR, false);
        place(w, cur[0], fy + 1, cur[2], Material.HEAVY_WEIGHTED_PRESSURE_PLATE);
        SLoc finish = SLoc.of(new Location(w, cur[0], fy + 1, cur[2]));

        // Undo-Datei schreiben
        try {
            Files.createDirectories(undoFile.getParent());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("world", w.getName());
            data.put("blocks", placed);
            Files.writeString(undoFile, de.crafterteam.lobbysystem.config.ConfigManager.GSON.toJson(data), StandardCharsets.UTF_8);
        } catch (Exception e) {
            plugin.getLogger().warning("Parkour-Undo-Datei konnte nicht gespeichert werden: " + e.getMessage());
        }
        return new Result(startLoc, checkpoints, finish, done);
    }

    /** Block-Paletten je Level (Level 2 Mittel, 3 Schwer, 4 Extrem …) – damit man sieht, wo man ist */
    private static final Material[][] LEVEL_THEME = {
            {Material.SPRUCE_PLANKS, Material.STRIPPED_SPRUCE_WOOD, Material.SNOW_BLOCK, Material.PACKED_ICE},
            {Material.BLUE_ICE, Material.PACKED_ICE, Material.LIGHT_BLUE_CONCRETE, Material.CYAN_TERRACOTTA},
            {Material.PURPUR_BLOCK, Material.AMETHYST_BLOCK, Material.MAGENTA_TERRACOTTA, Material.BLUE_ICE},
            {Material.RED_NETHER_BRICKS, Material.CRIMSON_PLANKS, Material.RED_CONCRETE, Material.POLISHED_BLACKSTONE}};
    /** Block unter der Level-Checkpoint-Platte */
    private static final Material[] LEVEL_MARK = {Material.EMERALD_BLOCK, Material.DIAMOND_BLOCK, Material.AMETHYST_BLOCK, Material.REDSTONE_BLOCK};

    /** Ergebnis einer Erweiterung: neue Checkpoints, neues Ziel, Index (in den neuen Checkpoints) je Level-Start */
    public record Extension(List<SLoc> checkpoints, List<Integer> levelStarts, SLoc finish, int jumps) {
    }

    /**
     * Bestehende generierte Strecke ab ihrem Ziel weiterbauen – Level für Level schwerer.
     * Das alte Ziel wird zum Level-Checkpoint, am Ende entsteht ein neues Ziel. Die Undo-Datei wird ergänzt.
     *
     * @param oldFinish   Druckplatte des bisherigen Ziels
     * @param before      letzter Checkpoint davor (für die Richtung)
     * @param origin      Startplatte (Mittelpunkt der Spirale)
     */
    @SuppressWarnings("unchecked")
    public Extension extend(SLoc oldFinish, SLoc before, SLoc origin, List<Difficulty> levels, int jumpsPerLevel, int checkpointEvery, Path undoFile) {
        placed.clear();
        course.clear();
        Location fin = oldFinish.toLocation();
        if (fin == null) return null;
        World w = fin.getWorld();
        // bisherige Blöcke übernehmen (Undo bleibt vollständig, keine Abkürzungen neben der alten Strecke)
        try {
            if (Files.exists(undoFile)) {
                Map<String, Object> data = de.crafterteam.lobbysystem.config.ConfigManager.GSON.fromJson(Files.readString(undoFile, StandardCharsets.UTF_8), Map.class);
                Object b = data.get("blocks");
                if (b instanceof Map<?, ?> m) for (var e : m.entrySet()) {
                    placed.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
                    course.add(String.valueOf(e.getKey()));
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Parkour-Undo-Datei konnte nicht gelesen werden: " + e.getMessage());
        }
        int[] cur = {fin.getBlockX(), fin.getBlockY() - 1, fin.getBlockZ()};
        // altes Ziel → Level-Checkpoint (leichte Platte statt schwerer)
        place(w, cur[0], cur[1] + 1, cur[2], Material.LIGHT_WEIGHTED_PRESSURE_PLATE);
        place(w, cur[0], cur[1], cur[2], LEVEL_MARK[0]);
        Location b = before == null ? null : before.toLocation();
        double heading = b == null ? 0 : Math.atan2(-(cur[0] - b.getBlockX()), cur[2] - b.getBlockZ());
        Location o = origin == null ? null : origin.toLocation();
        int sx = o == null ? cur[0] : o.getBlockX(), sz = o == null ? cur[2] : o.getBlockZ();
        int maxY = Math.min(w.getMaxHeight() - 6, cur[1] + 40);
        List<SLoc> checkpoints = new ArrayList<>();
        List<Integer> levelStarts = new ArrayList<>();
        int total = 0;
        double cpY = cur[1];
        boolean stuck = false;
        for (int li = 0; li < levels.size() && !stuck; li++) {
            Difficulty diff = levels.get(li);
            Material[] theme = LEVEL_THEME[Math.min(li, LEVEL_THEME.length - 1)];
            int sinceCp = 0;
            for (int done = 0; done < jumpsPerLevel; done++) {
                int[] next = null;
                for (int attempt = 0; attempt < 60 && next == null; attempt++) {
                    double turn = (random.nextGaussian() * 0.35) + (attempt / 10) * (random.nextBoolean() ? 0.5 : -0.5);
                    double distStart = Math.hypot(cur[0] - sx, cur[2] - sz);
                    if (distStart > 40) {
                        double back = Math.atan2(-(sx - cur[0]), sz - cur[2]);
                        double diffA = Math.atan2(Math.sin(back - heading), Math.cos(back - heading));
                        turn += diffA * 0.35;
                    }
                    double h = heading + turn;
                    int dist = diff.minDist + random.nextInt(diff.maxDist - diff.minDist + 1);
                    double r = random.nextDouble();
                    int dy = cur[1] >= maxY ? (r < 0.5 ? -1 : 0) : r < diff.upChance ? 1 : r < 0.9 ? 0 : -1;
                    if (cur[1] + dy < cpY - 2) dy = 0;
                    if (dy == 1) dist = Math.min(dist, 4);
                    if (attempt > 30) dist = Math.max(2, dist - 1);
                    if (attempt > 45) dy = 1;
                    int nx = cur[0] + (int) Math.round(-Math.sin(h) * dist);
                    int nz = cur[2] + (int) Math.round(Math.cos(h) * dist);
                    int ny = cur[1] + dy;
                    double real = Math.hypot(nx - cur[0], nz - cur[2]);
                    if (real < 2 || real > diff.maxDist + 0.5 || (dy == 1 && real > 4.3)) continue;
                    int[] cand = {nx, ny, nz};
                    if (!free(w, nx, ny, nz, cur) || !path(w, cur, cand)) continue;
                    next = cand;
                    heading = h;
                }
                if (next == null) {
                    stuck = true;
                    break;
                }
                boolean levelEnd = done == jumpsPerLevel - 1 && li < levels.size() - 1;
                boolean checkpoint = levelEnd || (++sinceCp >= checkpointEvery && done < jumpsPerLevel - 2);
                Material m = levelEnd ? LEVEL_MARK[Math.min(li + 1, LEVEL_MARK.length - 1)]
                        : checkpoint ? Material.GOLD_BLOCK : theme[random.nextInt(theme.length)];
                place(w, next[0], next[1], next[2], m);
                course.add(k(next[0], next[1], next[2]));
                if (checkpoint) {
                    place(w, next[0], next[1] + 1, next[2], Material.LIGHT_WEIGHTED_PRESSURE_PLATE);
                    if (air(w, next[0], next[1] - 1, next[2])) {
                        place(w, next[0], next[1] - 1, next[2], levelEnd ? Material.SOUL_LANTERN : Material.LANTERN);
                        Block l = w.getBlockAt(next[0], next[1] - 1, next[2]);
                        if (l.getBlockData() instanceof Lantern lan) {
                            lan.setHanging(true);
                            l.setBlockData(lan, false);
                        }
                    }
                    if (levelEnd) levelStarts.add(checkpoints.size());
                    checkpoints.add(SLoc.of(new Location(w, next[0], next[1] + 1, next[2])));
                    sinceCp = 0;
                    cpY = next[1];
                } else if (random.nextInt(7) == 0 && air(w, next[0], next[1] + 1, next[2])) {
                    place(w, next[0], next[1] + 1, next[2], Material.SNOW);
                }
                cur = next;
                total++;
            }
        }
        // neues Ziel
        int fy = cur[1];
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            if (air(w, cur[0] + dx, fy, cur[2] + dz)) place(w, cur[0] + dx, fy, cur[2] + dz, (dx + dz) % 2 == 0 ? Material.GOLD_BLOCK : Material.PACKED_ICE);
        }
        place(w, cur[0], fy, cur[2], Material.EMERALD_BLOCK);
        if (w.getBlockAt(cur[0], fy + 1, cur[2]).getType() == Material.SNOW) w.getBlockAt(cur[0], fy + 1, cur[2]).setType(Material.AIR, false);
        place(w, cur[0], fy + 1, cur[2], Material.HEAVY_WEIGHTED_PRESSURE_PLATE);
        SLoc finish = SLoc.of(new Location(w, cur[0], fy + 1, cur[2]));
        try {
            Files.createDirectories(undoFile.getParent());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("world", w.getName());
            data.put("blocks", placed);
            Files.writeString(undoFile, de.crafterteam.lobbysystem.config.ConfigManager.GSON.toJson(data), StandardCharsets.UTF_8);
        } catch (Exception e) {
            plugin.getLogger().warning("Parkour-Undo-Datei konnte nicht gespeichert werden: " + e.getMessage());
        }
        return new Extension(checkpoints, levelStarts, finish, total);
    }

    /** Stellt den Zustand vor dem Generieren wieder her. @return Anzahl Blöcke */
    @SuppressWarnings("unchecked")
    public static int undo(Path undoFile) throws Exception {
        if (!Files.exists(undoFile)) return 0;
        Map<String, Object> data = de.crafterteam.lobbysystem.config.ConfigManager.GSON.fromJson(
                Files.readString(undoFile, StandardCharsets.UTF_8), Map.class);
        World w = org.bukkit.Bukkit.getWorld(String.valueOf(data.get("world")));
        if (w == null) return 0;
        Map<String, String> blocks = (Map<String, String>) data.get("blocks");
        int n = 0;
        // rückwärts, damit Platten vor ihren Trägern entfernt werden
        List<Map.Entry<String, String>> list = new ArrayList<>(blocks.entrySet());
        for (int i = list.size() - 1; i >= 0; i--) {
            String[] p = list.get(i).getKey().split(",");
            Material m = Material.matchMaterial(list.get(i).getValue());
            w.getBlockAt(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])).setType(m == null ? Material.AIR : m, false);
            n++;
        }
        Files.delete(undoFile);
        return n;
    }
}
