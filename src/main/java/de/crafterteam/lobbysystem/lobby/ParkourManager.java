package de.crafterteam.lobbysystem.lobby;

import com.google.gson.reflect.TypeToken;
import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.ConfigManager;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Keys;
import de.crafterteam.lobbysystem.util.SLoc;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Parkour in der Lobby: Start, Checkpoints & Ziel sind Blöcke (am besten Druckplatten), Zeit in der Actionbar,
 * Bestzeiten in der Datenbank (ls_parkour_times) inkl. Bestenliste. Doppelsprung & Fliegen sind während des Laufs aus.
 */
public final class ParkourManager implements Listener, TabExecutor {

    public static final class Course {
        public String display = "<aqua>Parkour";
        public SLoc start;
        public List<SLoc> checkpoints = new ArrayList<>();
        public SLoc finish;
        /** Coins für den ersten Abschluss */
        public long reward = 250;
        /** Coins für eine neue persönliche Bestzeit */
        public long rewardBest = 25;
        /** Automatisch gebaut (/parkour generate): Sturz von mehr als X Blöcken unter den letzten Checkpoint = zurück */
        public boolean generated;
        /**
         * Anti-Abkürzung: Wer während des Laufs auf einem Block steht, der weiter als X Blöcke von der Strecke
         * (Linie Start → Checkpoints → Ziel) entfernt ist, muss zurück zum Checkpoint. 0 = aus.
         * Bei generierten Strecken zählen nur die gebauten Blöcke.
         */
        public int corridor = 4;
        /** Level: Checkpoint-Index, an dem Level 2, 3, 4 … beginnt (nur bei Level-Strecken) */
        public List<Integer> levelCheckpoints = new ArrayList<>();
        public List<String> levelNames = new ArrayList<>();
        /** Coins beim ersten Erreichen eines Levels (× Level-1) */
        public long levelReward = 75;
        /** Automatische Level-Erweiterung schon versucht (nicht bei jedem Start erneut) */
        public boolean levelsTried;
        public transient double minY;
        /** gebaute Blöcke ("x,y,z") – nur generierte Strecken */
        public transient java.util.Set<String> blocks = java.util.Set.of();
    }

    private enum Kind { START, CHECKPOINT, FINISH }

    private record Marker(String course, Kind kind, int index) {
    }

    private static final class Run {
        final String course;
        final long started = System.currentTimeMillis();
        int reached;
        Location respawn;

        Run(String course, Location respawn) {
            this.course = course;
            this.respawn = respawn;
        }

        long time() {
            return System.currentTimeMillis() - started;
        }
    }

    private final LobbySystem plugin;
    private final Path file;
    private Map<String, Course> courses = new LinkedHashMap<>();
    private final Map<String, Marker> markers = new HashMap<>();
    private final Map<UUID, Run> runs = new HashMap<>();
    private final List<TextDisplay> holograms = new ArrayList<>();
    /** eigene Teleports (Checkpoint/Neustart) beenden den Lauf nicht */
    private final java.util.Set<UUID> ownTeleport = new java.util.HashSet<>();

    private final ParkourGhosts ghosts;

    public ParkourManager(LobbySystem plugin) {
        this.plugin = plugin;
        this.ghosts = new ParkourGhosts(plugin);
        this.file = plugin.getDataFolder().toPath().resolve("parkour.json");
        load();
    }

    // ---------------------------------------------------------------- Laden & Speichern

    public void load() {
        try {
            if (Files.exists(file)) {
                Map<String, Course> read = ConfigManager.GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8),
                        new TypeToken<LinkedHashMap<String, Course>>() {}.getType());
                if (read != null) courses = read;
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "parkour.json konnte nicht gelesen werden", e);
        }
        index();
    }

    private void save() {
        try {
            Files.writeString(file, ConfigManager.GSON.toJson(courses), StandardCharsets.UTF_8);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "parkour.json konnte nicht gespeichert werden", e);
        }
        index();
    }

    private static String key(Location l) {
        return l.getWorld().getName() + ":" + l.getBlockX() + ":" + l.getBlockY() + ":" + l.getBlockZ();
    }

    private static String key(SLoc s) {
        return s.world + ":" + (int) Math.floor(s.x) + ":" + (int) Math.floor(s.y) + ":" + (int) Math.floor(s.z);
    }

    /** Block-Lookup aufbauen (O(1) beim Laufen statt alle Kurse zu prüfen) + Hologramme. */
    private void index() {
        markers.clear();
        for (Map.Entry<String, Course> e : courses.entrySet()) {
            Course c = e.getValue();
            double min = Double.MAX_VALUE;
            if (c.start != null) {
                markers.put(key(c.start), new Marker(e.getKey(), Kind.START, 0));
                min = Math.min(min, c.start.y);
            }
            for (int i = 0; i < c.checkpoints.size(); i++) {
                markers.put(key(c.checkpoints.get(i)), new Marker(e.getKey(), Kind.CHECKPOINT, i));
                min = Math.min(min, c.checkpoints.get(i).y);
            }
            if (c.finish != null) {
                markers.put(key(c.finish), new Marker(e.getKey(), Kind.FINISH, 0));
                min = Math.min(min, c.finish.y);
            }
            c.minY = min == Double.MAX_VALUE ? -64 : min;
            c.blocks = c.generated ? loadBlocks(e.getKey()) : java.util.Set.of();
        }
        respawnHolograms();
    }

    @SuppressWarnings("unchecked")
    private java.util.Set<String> loadBlocks(String id) {
        try {
            Path f = undoFile(id);
            if (!java.nio.file.Files.exists(f)) return java.util.Set.of();
            Map<String, Object> data = de.crafterteam.lobbysystem.config.ConfigManager.GSON.fromJson(java.nio.file.Files.readString(f), Map.class);
            Object b = data.get("blocks");
            return b instanceof Map<?, ?> m ? new java.util.HashSet<>((java.util.Set<String>) m.keySet()) : java.util.Set.of();
        } catch (Exception e) {
            return java.util.Set.of();
        }
    }

    /** Steht der Spieler abseits der Strecke? (nur wenn er auf festem Boden steht) */
    private boolean offTrack(Player p, Course c) {
        if (c.corridor <= 0 || !((org.bukkit.entity.Entity) p).isOnGround()) return false;
        Location l = p.getLocation();
        org.bukkit.block.Block below = l.clone().subtract(0, 0.1, 0).getBlock();
        if (below.isPassable()) return false;
        int bx = below.getX(), by = below.getY(), bz = below.getZ();
        if (c.generated && !c.blocks.isEmpty()) {
            // Startplattform (3×3) & alle gebauten Blöcke inkl. Nachbarn (Kanten-Landungen)
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    if (c.blocks.contains((bx + dx) + "," + by + "," + (bz + dz))) return false;
            return true;
        }
        List<SLoc> path = new ArrayList<>();
        if (c.start != null) path.add(c.start);
        path.addAll(c.checkpoints);
        if (c.finish != null) path.add(c.finish);
        if (path.size() < 2) return false;
        double best = Double.MAX_VALUE;
        for (int i = 0; i + 1 < path.size(); i++) best = Math.min(best, segmentDistance(l, path.get(i), path.get(i + 1)));
        return best > c.corridor + 1.5;
    }

    /** Abstand Punkt → Strecke (Höhe zählt halb, damit Sprünge nach oben/unten nicht stören). */
    private static double segmentDistance(Location l, SLoc a, SLoc b) {
        double ax = a.x, ay = a.y * 0.5, az = a.z, bx = b.x - ax, by = b.y * 0.5 - ay, bz = b.z - az;
        double px = l.getX() - ax, py = l.getY() * 0.5 - ay, pz = l.getZ() - az;
        double len = bx * bx + by * by + bz * bz;
        double t = len <= 0 ? 0 : Math.max(0, Math.min(1, (px * bx + py * by + pz * bz) / len));
        double dx = px - bx * t, dy = py - by * t, dz = pz - bz * t;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private void respawnHolograms() {
        despawn();
        if (!plugin.configs().cfg().parkour.holograms) return;
        for (Map.Entry<String, Course> e : courses.entrySet()) {
            Course c = e.getValue();
            if (c.start != null) hologram(c.start, c.display + "\n<gray>ᴘᴀʀᴋᴏᴜʀ ꜱᴛᴀʀᴛ");
            for (int i = 0; i < c.checkpoints.size(); i++) hologram(c.checkpoints.get(i), "<yellow>Checkpoint <white>#" + (i + 1));
            if (c.finish != null) hologram(c.finish, "<green><b>ZIEL</b>\n" + c.display);
        }
    }

    private void hologram(SLoc s, String text) {
        Location l = s.toLocation();
        if (l == null || !l.isWorldLoaded()) return;
        l = l.getBlock().getLocation().add(0.5, 1.6, 0.5);
        holograms.add(l.getWorld().spawn(l, TextDisplay.class, d -> {
            d.text(Text.parse(text));
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
            d.setShadowed(true);
            d.getPersistentDataContainer().set(Keys.GADGET, PersistentDataType.STRING, "parkour");
        }));
    }

    public void despawn() {
        holograms.forEach(org.bukkit.entity.Entity::remove);
        holograms.clear();
    }

    public void shutdown() {
        despawn();
        ghosts.cleanup(java.util.Set.of());
        for (UUID id : new ArrayList<>(runs.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) stop(p, false);
        }
    }

    public Map<String, Course> courses() {
        return courses;
    }

    public boolean running(Player p) {
        return runs.containsKey(p.getUniqueId());
    }

    // ---------------------------------------------------------------- Ablauf

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        Location from = event.getFrom();
        if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY() && from.getBlockZ() == to.getBlockZ()) return;
        Player p = event.getPlayer();
        Run run = runs.get(p.getUniqueId());
        if (run != null) {
            Course c = courses.get(run.course);
            if (c == null) {
                stop(p, true);
                return;
            }
            boolean fell = to.getY() < c.minY - plugin.configs().cfg().parkour.fallDistance
                    || (c.generated && run.respawn != null && to.getY() < run.respawn.getY() - 3 - plugin.configs().cfg().parkour.fallDistance);
            if (fell) {
                toCheckpoint(p, run);
                return;
            }
            if (p.isGliding() || p.isFlying() || p.isInsideVehicle()) {
                send(p, "parkour_no_fly");
                stop(p, false);
                return;
            }
            if (offTrack(p, c)) {
                send(p, "parkour_offtrack");
                toCheckpoint(p, run);
                return;
            }
            if (run.time() > plugin.configs().cfg().parkour.maxMinutes * 60_000L) {
                send(p, "parkour_timeout");
                stop(p, true);
                return;
            }
        }
        if (markers.isEmpty()) return;
        Marker m = markers.get(key(to));
        if (m == null) return;
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR || plugin.lobby().isBuilding(p)) return;
        Course c = courses.get(m.course());
        switch (m.kind()) {
            case START -> start(p, m.course(), c);
            case CHECKPOINT -> {
                if (run == null || !run.course.equals(m.course())) return;
                if (m.index() == run.reached) {
                    run.reached++;
                    // genau auf die Checkpoint-Platte (nicht daneben, falls nur die Kante berührt wurde)
                    Location cp = c.checkpoints.get(m.index()).toLocation();
                    run.respawn = (cp != null ? cp : p.getLocation()).getBlock().getLocation().add(0.5, 0.1, 0.5);
                    run.respawn.setYaw(p.getLocation().getYaw());
                    int lvl = c.levelCheckpoints.indexOf(m.index());
                    if (lvl >= 0) levelUp(p, run, c, lvl + 2);
                    else {
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);
                        send(p, "parkour_checkpoint", "number", Integer.toString(run.reached), "total", Integer.toString(c.checkpoints.size()),
                                "time", format(run.time()));
                    }
                } else if (m.index() > run.reached) {
                    send(p, "parkour_skipped", "number", Integer.toString(run.reached + 1));
                }
            }
            case FINISH -> {
                if (run == null || !run.course.equals(m.course())) return;
                if (run.reached < c.checkpoints.size()) {
                    send(p, "parkour_skipped", "number", Integer.toString(run.reached + 1));
                    return;
                }
                finish(p, run, c);
            }
        }
    }

    private void start(Player p, String id, Course c) {
        Run old = runs.get(p.getUniqueId());
        if (old != null && old.course.equals(id) && old.time() < 1500) return; // nicht bei jedem Schritt auf der Platte neu starten
        if (p.isFlying() || p.isGliding()) {
            send(p, "parkour_no_fly");
            return;
        }
        Location respawn = p.getLocation().getBlock().getLocation().add(0.5, 0.1, 0.5);
        respawn.setYaw(p.getLocation().getYaw());
        runs.put(p.getUniqueId(), new Run(id, respawn));
        p.setAllowFlight(false);
        p.setFlying(false);
        // keine Sprung-/Speed-Vorteile
        for (var type : new org.bukkit.potion.PotionEffectType[]{org.bukkit.potion.PotionEffectType.SPEED,
                org.bukkit.potion.PotionEffectType.JUMP_BOOST, org.bukkit.potion.PotionEffectType.LEVITATION,
                org.bukkit.potion.PotionEffectType.SLOW_FALLING}) p.removePotionEffect(type);
        if (old == null) {
            var inv = p.getInventory();
            inv.clear();
            inv.setItem(3, new ItemBuilder(Material.LIGHT_WEIGHTED_PRESSURE_PLATE).name("<yellow>Zum Checkpoint").tag("parkour_cp").build());
            inv.setItem(4, new ItemBuilder(Material.SLIME_BALL).name("<aqua>Neu starten").tag("parkour_restart").build());
            inv.setItem(5, new ItemBuilder(Material.RED_BED).name("<red>Parkour verlassen").tag("parkour_leave").build());
            if (ghosts.enabled()) inv.setItem(6, new ItemBuilder(Material.PHANTOM_MEMBRANE).name("<aqua>Geist an/aus")
                    .lore("<gray>Lauf gegen deine Bestzeit").tag("parkour_ghost").build());
            inv.setHeldItemSlot(4);
            plugin.cosmetics().hidePet(p, true);
        }
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
        send(p, old == null ? "parkour_start" : "parkour_restart", "course", c.display);
    }

    /** Neues Level erreicht: Titel, Sound, beim ersten Mal Bonus-Coins */
    private void levelUp(Player p, Run run, Course c, int level) {
        String name = level - 2 < c.levelNames.size() ? c.levelNames.get(level - 2) : "";
        p.showTitle(net.kyori.adventure.title.Title.title(Text.parse("<gold><b>Level " + level + "</b>"), Text.parse(name),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(200), java.time.Duration.ofMillis(1800), java.time.Duration.ofMillis(400))));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.2f);
        send(p, "parkour_level", "level", Integer.toString(level), "name", Text.trusted(name), "time", format(run.time()));
        var d = plugin.data().get(p);
        String key = "parkour." + run.course + ".level";
        if (d != null && d.extra(key) < level) {
            d.extra(key, level);
            long coins = c.levelReward * (level - 1);
            if (coins > 0) {
                plugin.coins().change(p.getUniqueId(), coins, "parkour");
                send(p, "parkour_level_bonus", "level", Integer.toString(level), "coins", Long.toString(coins));
            }
        }
    }

    /** Level-Namen je Schwierigkeit */
    private static String levelName(ParkourGenerator.Difficulty d) {
        return switch (d) {
            case EASY -> "<green>Leicht";
            case MEDIUM -> "<yellow>Mittel";
            case HARD -> "<red>Schwer";
            case EXTREME -> "<dark_red><b>Extrem</b>";
        };
    }

    /**
     * Generierte Strecke ab ihrem Ziel um Level erweitern (Level 2 Mittel → 3 Schwer → 4 Extrem).
     * Alte Bestzeiten bleiben unter „<id>_alt“ erhalten, die Bestenliste startet neu.
     */
    public boolean extendLevels(org.bukkit.command.CommandSender sender, String id, int jumpsPerLevel) {
        Course c = courses.get(id);
        if (c == null || !c.generated || c.finish == null) {
            if (sender != null) plugin.configs().send(sender, "parkour_unknown", "course", id);
            return false;
        }
        List<ParkourGenerator.Difficulty> levels = List.of(ParkourGenerator.Difficulty.MEDIUM, ParkourGenerator.Difficulty.HARD, ParkourGenerator.Difficulty.EXTREME);
        SLoc before = c.checkpoints.isEmpty() ? c.start : c.checkpoints.get(c.checkpoints.size() - 1);
        ParkourGenerator.Extension ext = new ParkourGenerator(plugin).extend(c.finish, before, c.start, levels, jumpsPerLevel,
                Math.max(4, jumpsPerLevel / 3), undoFile(id));
        c.levelsTried = true;
        if (ext == null || ext.jumps() < 6) {
            save();
            if (sender != null) plugin.configs().send(sender, "parkour_no_space");
            return false;
        }
        int base = c.checkpoints.size();
        c.checkpoints.add(c.finish);                         // altes Ziel = Start von Level 2
        c.levelCheckpoints.add(base);
        for (int idx : ext.levelStarts()) c.levelCheckpoints.add(base + 1 + idx);
        c.checkpoints.addAll(ext.checkpoints());
        c.finish = ext.finish();
        c.levelNames = new ArrayList<>();
        for (var d : levels) c.levelNames.add(levelName(d));
        c.display = "<gradient:#a1c4fd:#c2e9fb><b>ᴡɪɴᴛᴇʀ-ᴘᴀʀᴋᴏᴜʀ</b></gradient> <dark_gray>(" + (levels.size() + 1) + " Level)";
        c.reward = Math.max(c.reward, 750);
        save();
        ghosts.forget(id);
        // Bestzeiten der kürzeren Strecke aufheben, Bestenliste neu
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("delete from ls_parkour_times where course = ?")) {
                ps.setString(1, id + "_alt");
                ps.executeUpdate();
            }
            try (PreparedStatement ps = con.prepareStatement("update ls_parkour_times set course = ? where course = ?")) {
                ps.setString(1, id + "_alt");
                ps.setString(2, id);
                ps.executeUpdate();
            }
            return null;
        });
        plugin.getLogger().info("Parkour " + id + " um " + levels.size() + " Level erweitert (" + ext.jumps() + " Sprünge, " + c.checkpoints.size() + " Checkpoints).");
        if (sender != null) plugin.configs().send(sender, "parkour_extended", "course", id, "levels", Integer.toString(levels.size() + 1),
                "jumps", Integer.toString(ext.jumps()));
        return true;
    }

    /** Beim Start einmalig: generierte Winter-Strecke ohne Level automatisch erweitern */
    public void autoLevels() {
        if (!plugin.configs().cfg().parkour.autoLevels) return;
        for (var e : new ArrayList<>(courses.entrySet())) {
            Course c = e.getValue();
            if (c.generated && c.levelCheckpoints.isEmpty() && !c.levelsTried) extendLevels(null, e.getKey(), 18);
        }
    }

    private void toCheckpoint(Player p, Run run) {
        ownTeleport.add(p.getUniqueId());
        p.setFallDistance(0);
        p.setVelocity(new org.bukkit.util.Vector());
        p.teleport(run.respawn);
        p.setVelocity(new org.bukkit.util.Vector());
        ownTeleport.remove(p.getUniqueId());
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.4f);
    }

    /** Lauf beenden (ohne Wertung). */
    public void stop(Player p, boolean message) {
        if (runs.remove(p.getUniqueId()) == null) return;
        p.sendActionBar(net.kyori.adventure.text.Component.empty());
        if (message) send(p, "parkour_left");
        plugin.lobby().giveHotbar(p);
        plugin.cosmetics().hidePet(p, false);
    }

    private void finish(Player p, Run run, Course c) {
        long time = run.time();
        runs.remove(p.getUniqueId());
        plugin.lobby().giveHotbar(p);
        plugin.cosmetics().hidePet(p, false);
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        plugin.lobby().spawnFirework(p.getLocation(), false);
        UUID id = p.getUniqueId();
        String name = p.getName(), course = run.course;
        ParkourGhosts.Track track = ghosts.take(id, run);
        plugin.database().submit(con -> {
            long best = -1;
            try (PreparedStatement ps = con.prepareStatement("select best_ms from ls_parkour_times where uuid = ? and course = ?")) {
                ps.setString(1, id.toString());
                ps.setString(2, course);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) best = rs.getLong(1);
                }
            }
            long record;
            try (PreparedStatement ps = con.prepareStatement("select min(best_ms) from ls_parkour_times where course = ?")) {
                ps.setString(1, course);
                try (ResultSet rs = ps.executeQuery()) {
                    record = rs.next() ? rs.getLong(1) : 0;
                }
            }
            long now = System.currentTimeMillis();
            if (best < 0) {
                try (PreparedStatement ps = con.prepareStatement("insert into ls_parkour_times (uuid, course, name, best_ms, runs, updated) values (?, ?, ?, ?, 1, ?)")) {
                    ps.setString(1, id.toString());
                    ps.setString(2, course);
                    ps.setString(3, name);
                    ps.setLong(4, time);
                    ps.setLong(5, now);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = con.prepareStatement("update ls_parkour_times set name = ?, runs = runs + 1, updated = ?, "
                        + "best_ms = case when best_ms > ? then ? else best_ms end where uuid = ? and course = ?")) {
                    ps.setString(1, name);
                    ps.setLong(2, now);
                    ps.setLong(3, time);
                    ps.setLong(4, time);
                    ps.setString(5, id.toString());
                    ps.setString(6, course);
                    ps.executeUpdate();
                }
            }
            int rank;
            try (PreparedStatement ps = con.prepareStatement("select count(*) from ls_parkour_times where course = ? and best_ms < ?")) {
                ps.setString(1, course);
                ps.setLong(2, Math.min(time, best < 0 ? time : best));
                try (ResultSet rs = ps.executeQuery()) {
                    rank = (rs.next() ? rs.getInt(1) : 0) + 1;
                }
            }
            return new long[]{best, record, rank};
        }).thenAccept(r -> Bukkit.getScheduler().runTask(plugin, () -> {
            long best = r[0], record = r[1];
            boolean first = best < 0, newBest = !first && time < best;
            if (first || newBest) ghosts.save(id, name, course, time, track);
            send(p, "parkour_finish", "course", c.display, "time", format(time), "rank", Long.toString(r[2]));
            if (first) {
                if (c.reward > 0) plugin.coins().change(id, c.reward, "parkour");
                send(p, "parkour_first", "coins", Text.formatNumber(c.reward));
            } else if (newBest) {
                if (c.rewardBest > 0) plugin.coins().change(id, c.rewardBest, "parkour");
                send(p, "parkour_best", "old", format(best), "coins", Text.formatNumber(c.rewardBest));
            } else {
                send(p, "parkour_no_best", "best", format(best));
            }
            if ((record <= 0 || time < record) && (first || newBest)) {
                plugin.configs().broadcast("parkour_record", "name", Text.escape(p.getName()), "course", c.display, "time", format(time));
            }
        }));
    }

    /** Actionbar mit laufender Zeit – alle 2 Ticks vom Cosmetics-Tick aus. */
    public void tick() {
        ghosts.cleanup(runs.keySet());
        if (runs.isEmpty()) return;
        for (Map.Entry<UUID, Run> e : runs.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) continue;
            Run run = e.getValue();
            Course c = courses.get(run.course);
            int total = c == null ? 0 : c.checkpoints.size();
            ghosts.tick(p, run.course, run, run.time());
            p.sendActionBar(Text.parse("<gray>⏱ <white>" + format(run.time()) + " <dark_gray>|</dark_gray> <yellow>Checkpoint " + run.reached + "/" + total));
        }
    }

    public static String format(long ms) {
        return String.format(Locale.ROOT, "%d:%02d.%03d", ms / 60_000, (ms / 1000) % 60, ms % 1000);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.OFF_HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        String tag = Keys.itemTag(event.getItem());
        if (tag == null || !tag.startsWith("parkour_")) return;
        event.setCancelled(true);
        Player p = event.getPlayer();
        Run run = runs.get(p.getUniqueId());
        if (run == null) {
            plugin.lobby().giveHotbar(p);
            return;
        }
        switch (tag) {
            case "parkour_cp" -> toCheckpoint(p, run);
            case "parkour_restart" -> {
                Course c = courses.get(run.course);
                if (c == null || c.start == null) return;
                runs.remove(p.getUniqueId());
                Location l = c.start.toLocation();
                if (l == null) return;
                ownTeleport.add(p.getUniqueId());
                p.teleport(l.getBlock().getLocation().add(0.5, 0.1, 0.5).setDirection(p.getLocation().getDirection()));
                ownTeleport.remove(p.getUniqueId());
                Location respawn = l.getBlock().getLocation().add(0.5, 0.1, 0.5);
                respawn.setYaw(p.getLocation().getYaw());
                runs.put(p.getUniqueId(), new Run(run.course, respawn));
                send(p, "parkour_restart", "course", c.display);
            }
            case "parkour_ghost" -> ghosts.toggle(p);
            case "parkour_leave" -> stop(p, true);
            default -> {
            }
        }
    }

    @EventHandler
    public void onTeleport(PlayerTeleportEvent event) {
        Player p = event.getPlayer();
        if (!runs.containsKey(p.getUniqueId()) || ownTeleport.contains(p.getUniqueId())) return;
        if (event.getFrom().getWorld() != event.getTo().getWorld() || event.getFrom().distanceSquared(event.getTo()) > 16) {
            Bukkit.getScheduler().runTask(plugin, () -> stop(p, true));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        runs.remove(event.getPlayer().getUniqueId());
    }

    private void send(Player p, String key, String... ph) {
        plugin.configs().send(p, key, ph);
    }

    // ---------------------------------------------------------------- Befehl

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        boolean admin = plugin.configs().has(sender, "parkour_admin");
        Player p = sender instanceof Player pl ? pl : null;
        if (args.length == 0 && p != null) {
            de.crafterteam.lobbysystem.gui.ParkourMenu.open(plugin, p);
            return true;
        }
        String sub = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "tp", "start", "join" -> {
                if (p == null) return true;
                String id = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : courses.keySet().stream().findFirst().orElse(null);
                Course c = id == null ? null : courses.get(id);
                Location l = c == null || c.start == null ? null : c.start.toLocation();
                if (l == null) {
                    plugin.configs().send(sender, id == null ? "parkour_none" : "parkour_unknown", "course", String.valueOf(id));
                    return true;
                }
                stop(p, false);
                // hinter die Startplatte, Blick in Laufrichtung (zum ersten Checkpoint bzw. Ziel)
                Location target = l.getBlock().getLocation().add(0.5, 0.1, 0.5);
                SLoc next = c.checkpoints.isEmpty() ? c.finish : c.checkpoints.get(0);
                Location nl = next == null ? null : next.toLocation();
                if (nl != null && nl.getWorld() == target.getWorld()) target.setDirection(nl.toVector().subtract(target.toVector()).setY(0));
                Location behind = target.clone().subtract(target.getDirection().setY(0).normalize());
                behind.setDirection(target.getDirection());
                p.teleport(c.generated ? behind : target);
                plugin.configs().send(p, "parkour_tp", "course", c.display);
            }
            case "list" -> {
                if (courses.isEmpty()) {
                    plugin.configs().send(sender, "parkour_none");
                    return true;
                }
                plugin.configs().send(sender, "parkour_list", "courses", String.join("<gray>, </gray>", courses.entrySet().stream()
                        .map(e -> e.getValue().display + " <dark_gray>(" + e.getKey() + ")</dark_gray>").toList()));
            }
            case "leave", "verlassen" -> {
                if (p != null) stop(p, true);
            }
            case "top", "bestenliste" -> {
                String id = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : courses.keySet().stream().findFirst().orElse(null);
                if (id == null || !courses.containsKey(id)) {
                    plugin.configs().send(sender, "parkour_unknown", "course", args.length > 1 ? args[1] : "-");
                    return true;
                }
                top(id, 10).thenAccept(list -> Bukkit.getScheduler().runTask(plugin, () -> {
                    plugin.configs().send(sender, "parkour_top_header", "course", courses.get(id).display);
                    if (list.isEmpty()) plugin.configs().send(sender, "parkour_top_empty");
                    for (int i = 0; i < list.size(); i++) {
                        sender.sendMessage(Text.parse(" <gold>" + (i + 1) + ". <white>" + Text.escape(list.get(i)[0]) + " <dark_gray>»</dark_gray> <aqua>" + list.get(i)[1]));
                    }
                }));
            }
            case "generate", "generieren" -> {
                if (!admin) {
                    plugin.configs().send(sender, "no_permission");
                    return true;
                }
                if (p == null || args.length < 2) {
                    plugin.configs().send(sender, "parkour_admin_help");
                    return true;
                }
                int jumps = 30;
                try {
                    if (args.length > 2) jumps = Math.max(8, Math.min(120, Integer.parseInt(args[2])));
                } catch (NumberFormatException e) {
                    plugin.configs().send(sender, "invalid_number");
                    return true;
                }
                var diff = ParkourGenerator.Difficulty.parse(args.length > 3 ? args[3] : null);
                generate(p, args[1].toLowerCase(Locale.ROOT), p.getLocation(), p.getLocation().getYaw(), jumps, diff);
            }
            case "levels", "level", "extend", "erweitern" -> {
                if (!admin) {
                    plugin.configs().send(sender, "no_permission");
                    return true;
                }
                if (args.length < 2) {
                    plugin.configs().send(sender, "parkour_admin_help");
                    return true;
                }
                int per = 18;
                try {
                    if (args.length > 2) per = Math.max(6, Math.min(60, Integer.parseInt(args[2])));
                } catch (NumberFormatException e) {
                    plugin.configs().send(sender, "invalid_number");
                    return true;
                }
                extendLevels(sender, args[1].toLowerCase(Locale.ROOT), per);
            }
            case "undo" -> {
                if (!admin) {
                    plugin.configs().send(sender, "no_permission");
                    return true;
                }
                if (args.length < 2) {
                    plugin.configs().send(sender, "parkour_admin_help");
                    return true;
                }
                String id = args[1].toLowerCase(Locale.ROOT);
                try {
                    int n = ParkourGenerator.undo(undoFile(id));
                    courses.remove(id);
                    save();
                    plugin.configs().send(sender, "parkour_undone", "course", id, "blocks", Integer.toString(n));
                } catch (Exception e) {
                    plugin.configs().send(sender, "parkour_unknown", "course", id);
                }
            }
            case "create", "setstart", "addcp", "removecp", "setfinish", "delete", "setreward", "setname", "setcorridor" -> {
                if (!admin) {
                    plugin.configs().send(sender, "no_permission");
                    return true;
                }
                if (p == null || args.length < 2) {
                    plugin.configs().send(sender, "parkour_admin_help");
                    return true;
                }
                admin(p, sub, args[1].toLowerCase(Locale.ROOT), args);
            }
            default -> plugin.configs().send(sender, admin ? "parkour_admin_help" : "parkour_help");
        }
        return true;
    }

    private void admin(Player p, String sub, String id, String[] args) {
        Course c = courses.get(id);
        if (!sub.equals("create") && c == null) {
            send(p, "parkour_unknown", "course", id);
            return;
        }
        Block b = p.getLocation().getBlock();
        SLoc here = SLoc.of(b.getLocation());
        switch (sub) {
            case "create" -> {
                if (c != null) {
                    send(p, "parkour_exists", "course", id);
                    return;
                }
                c = new Course();
                c.display = args.length > 2 ? String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length)) : "<aqua>" + id;
                c.start = here;
                courses.put(id, c);
            }
            case "setstart" -> c.start = here;
            case "addcp" -> c.checkpoints.add(here);
            case "removecp" -> {
                if (!c.checkpoints.isEmpty()) c.checkpoints.remove(c.checkpoints.size() - 1);
            }
            case "setfinish" -> c.finish = here;
            case "delete" -> courses.remove(id);
            case "setcorridor" -> {
                try {
                    c.corridor = Math.max(0, Integer.parseInt(args[2]));
                } catch (Exception e) {
                    send(p, "parkour_admin_help");
                    return;
                }
            }
            case "setreward" -> {
                try {
                    c.reward = Long.parseLong(args[2]);
                    if (args.length > 3) c.rewardBest = Long.parseLong(args[3]);
                } catch (Exception e) {
                    send(p, "parkour_admin_help");
                    return;
                }
            }
            case "setname" -> {
                if (args.length < 3) return;
                c.display = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
            }
            default -> {
            }
        }
        save();
        send(p, "parkour_saved", "course", id, "action", sub, "checkpoints", c == null ? "0" : Integer.toString(c.checkpoints.size()));
    }

    private Path undoFile(String id) {
        return plugin.getDataFolder().toPath().resolve("parkour-generated").resolve(id + ".json");
    }

    /** Strecke automatisch bauen und als Kurs eintragen. @return Anzahl Sprünge (0 = kein Platz) */
    public int generate(org.bukkit.command.CommandSender sender, String id, Location start, float yaw, int jumps, ParkourGenerator.Difficulty diff) {
        if (courses.containsKey(id)) {
            plugin.configs().send(sender, "parkour_exists", "course", id);
            return 0;
        }
        Path undo = undoFile(id);
        ParkourGenerator.Result r = new ParkourGenerator(plugin).generate(start.getBlock().getLocation(), yaw, jumps,
                diff, Math.max(4, jumps / 5), undo);
        if (r.jumps() < 6) {
            try {
                ParkourGenerator.undo(undo);
            } catch (Exception ignored) {
            }
            plugin.configs().send(sender, "parkour_no_space");
            return 0;
        }
        Course c = new Course();
        c.display = "<gradient:#a1c4fd:#c2e9fb><b>ᴡɪɴᴛᴇʀ-ᴘᴀʀᴋᴏᴜʀ</b></gradient> <dark_gray>(" + switch (diff) {
            case EASY -> "<green>leicht";
            case MEDIUM -> "<yellow>mittel";
            case HARD -> "<red>schwer";
            case EXTREME -> "<dark_red>extrem";
        } + "<dark_gray>)";
        c.start = r.start();
        c.checkpoints = new ArrayList<>(r.checkpoints());
        c.finish = r.finish();
        c.generated = true;
        c.reward = switch (diff) {
            case EASY -> 150;
            case MEDIUM -> 300;
            case HARD -> 600;
            case EXTREME -> 900;
        };
        ghosts.forget(id);
        courses.put(id, c);
        save();
        plugin.configs().send(sender, "parkour_generated", "course", id, "jumps", Integer.toString(r.jumps()),
                "checkpoints", Integer.toString(r.checkpoints().size()));
        return r.jumps();
    }

    /** Top-Zeiten: [Name, Zeit] */
    public java.util.concurrent.CompletableFuture<List<String[]>> top(String course, int limit) {
        return plugin.database().submit(con -> {
            List<String[]> out = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement("select name, best_ms from ls_parkour_times where course = ? order by best_ms asc limit " + limit)) {
                ps.setString(1, course);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.add(new String[]{rs.getString(1), format(rs.getLong(2))});
                }
            }
            return out;
        });
    }

    /** Persönliche Bestzeiten: Kurs → ms */
    public java.util.concurrent.CompletableFuture<Map<String, Long>> personal(UUID id) {
        return plugin.database().submit(con -> {
            Map<String, Long> out = new HashMap<>();
            try (PreparedStatement ps = con.prepareStatement("select course, best_ms from ls_parkour_times where uuid = ?")) {
                ps.setString(1, id.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.put(rs.getString(1), rs.getLong(2));
                }
            }
            return out;
        });
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        List<String> subs = new ArrayList<>(List.of("list", "top", "leave", "tp"));
        if (plugin.configs().has(sender, "parkour_admin")) subs.addAll(List.of("create", "setstart", "addcp", "removecp", "setfinish", "setreward", "setname", "setcorridor", "delete", "generate", "levels", "undo"));
        if (args.length == 1) return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args[0].equalsIgnoreCase("generate")) {
            if (args.length == 2) return List.of("winter");
            if (args.length == 3) return List.of("20", "30", "45");
            if (args.length == 4) return List.of("leicht", "mittel", "schwer");
            return List.of();
        }
        if (args.length == 2 && !args[0].equalsIgnoreCase("create") && !args[0].equalsIgnoreCase("leave"))
            return courses.keySet().stream().filter(s -> s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }
}
