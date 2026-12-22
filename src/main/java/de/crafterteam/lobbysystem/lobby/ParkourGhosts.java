package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Parkour-Geist: die eigene Bestzeit (oder der Strecken-Rekord, solange man selbst keine hat) läuft als Kopf mit.
 * Nur der Läufer sieht seinen Geist. Aufgezeichnet werden 5 Positionen pro Sekunde.
 */
public final class ParkourGhosts {

    private static final String OFF = "parkour.ghostoff";
    private static final int MAX_SAMPLES = 10_000;
    private static final int BYTES = 16;

    /** Aufnahme: Zeit in ms + Position je Messpunkt */
    static final class Track {
        int[] time = new int[256];
        float[] pos = new float[256 * 3];
        int size;

        void add(int t, Location l) {
            if (size >= MAX_SAMPLES) return;
            if (size == time.length) {
                time = java.util.Arrays.copyOf(time, size * 2);
                pos = java.util.Arrays.copyOf(pos, size * 6);
            }
            time[size] = t;
            pos[size * 3] = (float) l.getX();
            pos[size * 3 + 1] = (float) l.getY();
            pos[size * 3 + 2] = (float) l.getZ();
            size++;
        }

        String encode() {
            ByteBuffer b = ByteBuffer.allocate(size * BYTES);
            for (int i = 0; i < size; i++) b.putInt(time[i]).putFloat(pos[i * 3]).putFloat(pos[i * 3 + 1]).putFloat(pos[i * 3 + 2]);
            Deflater d = new Deflater();
            d.setInput(b.array());
            d.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            while (!d.finished()) out.write(buf, 0, d.deflate(buf));
            d.end();
            return Base64.getEncoder().encodeToString(out.toByteArray());
        }

        static Track decode(String s) throws DataFormatException {
            Inflater inf = new Inflater();
            inf.setInput(Base64.getDecoder().decode(s));
            byte[] raw = new byte[MAX_SAMPLES * BYTES];
            int n = 0;
            while (!inf.finished() && n < raw.length) {
                int r = inf.inflate(raw, n, raw.length - n);
                if (r == 0) break;
                n += r;
            }
            inf.end();
            Track t = new Track();
            t.size = n / BYTES;
            t.time = new int[Math.max(1, t.size)];
            t.pos = new float[Math.max(1, t.size) * 3];
            ByteBuffer b = ByteBuffer.wrap(raw, 0, t.size * BYTES);
            for (int i = 0; i < t.size; i++) {
                t.time[i] = b.getInt();
                for (int k = 0; k < 3; k++) t.pos[i * 3 + k] = b.getFloat();
            }
            return t;
        }
    }

    private static final class State {
        final Object run;
        final Track recording = new Track();
        int calls;
        Track ghost;
        int index;
        ItemDisplay head;
        TextDisplay label;

        State(Object run) {
            this.run = run;
        }

        void remove() {
            if (head != null) head.remove();
            if (label != null) label.remove();
            head = null;
            label = null;
        }
    }

    private record Loaded(String uuid, String name, long time, String data) {
    }

    private final LobbySystem plugin;
    private final Map<UUID, State> states = new HashMap<>();

    ParkourGhosts(LobbySystem plugin) {
        this.plugin = plugin;
    }

    boolean enabled() {
        return plugin.configs().cfg().parkour.ghosts;
    }

    boolean on(Player p) {
        return plugin.data().get(p).extra(OFF) == 0;
    }

    void toggle(Player p) {
        boolean now = !on(p);
        plugin.data().get(p).extra(OFF, now ? 0 : 1);
        State s = states.get(p.getUniqueId());
        if (!now && s != null) s.remove();
        plugin.configs().send(p, now ? "parkour_ghost_on" : "parkour_ghost_off");
    }

    /** alle 2 Ticks je laufendem Parkour; run = Identität des Laufs (Neustart → neuer Geist) */
    void tick(Player p, String course, Object run, long elapsed) {
        if (!enabled()) return;
        State s = states.get(p.getUniqueId());
        if (s == null || s.run != run) {
            if (s != null) s.remove();
            s = new State(run);
            states.put(p.getUniqueId(), s);
            load(p, course, s);
        }
        if (s.calls++ % 2 != 0) return;
        Location l = p.getLocation();
        s.recording.add((int) elapsed, l);
        show(p, s, elapsed, l);
    }

    private void show(Player p, State s, long elapsed, Location at) {
        Track g = s.ghost;
        if (g == null || g.size == 0 || !on(p)) return;
        while (s.index < g.size - 1 && g.time[s.index + 1] <= elapsed) s.index++;
        int i = s.index;
        if (i == g.size - 1 && elapsed > g.time[i] + 1500) {   // Geist ist im Ziel
            s.remove();
            return;
        }
        World w = p.getWorld();
        Location l = new Location(w, g.pos[i * 3], g.pos[i * 3 + 1] + 1.5, g.pos[i * 3 + 2]);
        if (!w.isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) return;
        if (i < g.size - 1) {
            double dx = g.pos[i * 3 + 3] - g.pos[i * 3], dz = g.pos[i * 3 + 5] - g.pos[i * 3 + 2];
            if (dx * dx + dz * dz > 0.001) l.setYaw((float) Math.toDegrees(Math.atan2(-dx, dz)) + 180);
            else if (s.head != null) l.setYaw(s.head.getLocation().getYaw());
        }
        if (s.head == null || !s.head.isValid() || s.head.getWorld() != w) return;
        s.head.teleport(l);
        if (s.label != null) s.label.teleport(l.clone().add(0, 0.55, 0));
    }

    private void load(Player p, String course, State s) {
        String id = p.getUniqueId().toString();
        plugin.database().submit(con -> {
            Loaded own = query(con, "select uuid, name, time_ms, data from ls_parkour_ghosts where course = ? and uuid = ?", course, id);
            return own != null ? own : query(con, "select uuid, name, time_ms, data from ls_parkour_ghosts where course = ? order by time_ms asc limit 1", course);
        }).thenAccept(g -> {
            if (g == null) return;
            Track t;
            try {
                t = Track.decode(g.data());
            } catch (Exception e) {
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!p.isOnline() || states.get(p.getUniqueId()) != s || t.size == 0) return;
                s.ghost = t;
                spawn(p, s, g, g.uuid().equals(id));
            });
        });
    }

    private static Loaded query(Connection con, String sql, String... args) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setString(i + 1, args[i]);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Loaded(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getString(4)) : null;
            }
        }
    }

    private void spawn(Player p, State s, Loaded g, boolean own) {
        if (!on(p)) return;
        World w = p.getWorld();
        Location l = new Location(w, s.ghost.pos[0], s.ghost.pos[1] + 1.5, s.ghost.pos[2]);
        if (!w.isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) return;
        s.head = w.spawn(l, ItemDisplay.class, d -> {
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.setItemStack(new ItemBuilder(Material.PLAYER_HEAD).skull(UUID.fromString(g.uuid()), g.name()).build());
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1f), new Quaternionf()));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(4);
        });
        s.label = w.spawn(l.clone().add(0, 0.55, 0), TextDisplay.class, d -> {
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.text(Text.parse((own ? "<gray>Deine Bestzeit" : "<gold>Rekord: <white>" + Text.escape(g.name()) + "</white>") + " <white>" + ParkourManager.format(g.time())));
            d.setBillboard(Display.Billboard.CENTER);
            d.setTeleportDuration(4);
        });
        p.showEntity(plugin, s.head);
        p.showEntity(plugin, s.label);
    }

    /** Geister beendeter Läufe entfernen */
    void cleanup(java.util.Set<UUID> running) {
        if (states.isEmpty()) return;
        states.entrySet().removeIf(e -> {
            if (running.contains(e.getKey())) return false;
            e.getValue().remove();
            return true;
        });
    }

    /** Aufnahme eines beendeten Laufs (null, wenn keine passende da ist) */
    Track take(UUID id, Object run) {
        State s = states.remove(id);
        if (s == null) return null;
        s.remove();
        return s.run == run && s.recording.size >= 5 ? s.recording : null;
    }

    void save(UUID id, String name, String course, long time, Track track) {
        if (track == null || !enabled()) return;
        plugin.database().submit(con -> {
            String data = track.encode();
            try (PreparedStatement del = con.prepareStatement("delete from ls_parkour_ghosts where uuid = ? and course = ?")) {
                del.setString(1, id.toString());
                del.setString(2, course);
                del.executeUpdate();
            }
            try (PreparedStatement ps = con.prepareStatement("insert into ls_parkour_ghosts (uuid, course, name, time_ms, data) values (?, ?, ?, ?, ?)")) {
                ps.setString(1, id.toString());
                ps.setString(2, course);
                ps.setString(3, name);
                ps.setLong(4, time);
                ps.setString(5, data);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Strecke wurde umgebaut → alte Geister passen nicht mehr */
    void forget(String course) {
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("delete from ls_parkour_ghosts where course = ?")) {
                ps.setString(1, course);
                return ps.executeUpdate();
            }
        });
    }
}
