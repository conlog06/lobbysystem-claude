package de.crafterteam.lobbysystem.event;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.progression.Rewards;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Geschenke-Regen: Geschenke fallen neben den Spielern vom Himmel, Einsammeln durch Drüberlaufen. */
public final class PresentRain {

    private static final Material[] BOXES = {Material.RED_SHULKER_BOX, Material.LIME_SHULKER_BOX, Material.LIGHT_BLUE_SHULKER_BOX,
            Material.YELLOW_SHULKER_BOX, Material.MAGENTA_SHULKER_BOX, Material.WHITE_SHULKER_BOX};
    private static final int MAX_ACTIVE = 80;

    private static final class Drop {
        final ItemDisplay display;
        final double groundY;
        int age;

        Drop(ItemDisplay display, double groundY) {
            this.display = display;
            this.groundY = groundY;
        }
    }

    private final LobbySystem plugin;
    private final EventManager events;
    private final List<Drop> drops = new ArrayList<>();
    private final Map<UUID, Integer> caught = new HashMap<>();
    private BukkitTask task;
    private BossBar bar;
    private int ticks, length;

    PresentRain(LobbySystem plugin, EventManager events) {
        this.plugin = plugin;
        this.events = events;
    }

    private PluginConfig.PresentRainCfg cfg() {
        return plugin.configs().cfg().events.presentRain;
    }

    public boolean active() {
        return task != null;
    }

    boolean start() {
        if (active()) return false;
        length = Math.max(20, cfg().seconds) * 20;
        ticks = 0;
        caught.clear();
        bar = BossBar.bossBar(Text.parse("<red><b>Geschenke-Regen</b>"), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
        plugin.configs().broadcast("event_rain_start");
        for (Player p : Bukkit.getOnlinePlayers()) {
            EventManager.title(p, "<red><b>Geschenke-Regen!</b>", "<white>Lauf über die Geschenke, um sie einzusammeln", 3000);
            p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 1.4f);
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 2L);
        return true;
    }

    private void tick() {
        ticks += 2;
        boolean raining = ticks < length;
        if (ticks % 20 == 0) {
            int left = Math.max(0, (length - ticks) / 20);
            bar.name(Text.parse("<red><b>Geschenke-Regen</b></red> <gray>– noch <white>" + left + "s"));
            bar.progress(Math.max(0f, Math.min(1f, (length - ticks) / (float) length)));
            for (Player p : Bukkit.getOnlinePlayers()) p.showBossBar(bar);
        }
        if (raining && ticks % 16 == 0) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (drops.size() >= MAX_ACTIVE) break;
                if (events.free(p) && caught.getOrDefault(p.getUniqueId(), 0) < cfg().maxPerPlayer) drop(p);
            }
        }
        Iterator<Drop> it = drops.iterator();
        while (it.hasNext()) {
            Drop d = it.next();
            if (!d.display.isValid() || (d.age += 2) > 500) {
                d.display.remove();
                it.remove();
                continue;
            }
            Location l = d.display.getLocation();
            if (l.getY() > d.groundY) {
                l.setY(Math.max(d.groundY, l.getY() - 0.5));
                d.display.teleport(l);
                if (d.age % 6 == 0) l.getWorld().spawnParticle(Particle.SNOWFLAKE, l, 2, 0.1, 0.1, 0.1, 0.01);
            }
            if (l.getY() - d.groundY > 1.5) continue;
            for (Player p : l.getWorld().getPlayers()) {
                if (!events.free(p) || caught.getOrDefault(p.getUniqueId(), 0) >= cfg().maxPerPlayer) continue;
                Location pl = p.getLocation();
                double dx = pl.getX() - l.getX(), dz = pl.getZ() - l.getZ();
                if (dx * dx + dz * dz > 1.7 || Math.abs(pl.getY() - l.getY()) > 2) continue;
                collect(p, l);
                d.display.remove();
                it.remove();
                break;
            }
        }
        if (!raining && drops.isEmpty()) finish();
    }

    /** Geschenk 2–7 Blöcke neben dem Spieler auf begehbarem Boden landen lassen */
    private void drop(Player p) {
        var r = ThreadLocalRandom.current();
        World w = p.getWorld();
        for (int attempt = 0; attempt < 6; attempt++) {
            double ang = r.nextDouble(Math.PI * 2), dist = 2 + r.nextDouble(5);
            int x = (int) Math.floor(p.getLocation().getX() + Math.cos(ang) * dist);
            int z = (int) Math.floor(p.getLocation().getZ() + Math.sin(ang) * dist);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            int py = p.getLocation().getBlockY();
            for (int y = py + 2; y >= py - 4; y--) {
                Block feet = w.getBlockAt(x, y, z);
                if (!feet.isPassable() || feet.isLiquid() || !feet.getRelative(0, 1, 0).isPassable()) continue;
                Block floor = feet.getRelative(0, -1, 0);
                if (floor.isPassable() || !floor.getType().isSolid()) continue;
                Location from = new Location(w, x + 0.5, y + 12, z + 0.5);
                Material box = BOXES[r.nextInt(BOXES.length)];
                float yaw = r.nextFloat() * 6.28f;
                ItemDisplay d = w.spawn(from, ItemDisplay.class, e -> {
                    e.setItemStack(new ItemBuilder(box).build());
                    e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(new AxisAngle4f(yaw, 0, 1, 0)), new Vector3f(0.6f), new Quaternionf()));
                    e.setBrightness(new Display.Brightness(15, 15));
                    e.setTeleportDuration(2);
                    e.setPersistent(false);
                });
                drops.add(new Drop(d, y + 0.3));
                return;
            }
        }
    }

    private void collect(Player p, Location l) {
        caught.merge(p.getUniqueId(), 1, Integer::sum);
        String reward = pick();
        Rewards.give(plugin, p, reward, "present_rain", false);
        p.sendActionBar(Text.parse("<red>Geschenk: </red>" + Rewards.inline(plugin, reward)));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.5f);
        l.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, l, 12, 0.2, 0.2, 0.2, 0.2);
    }

    private String pick() {
        int total = 0;
        for (int w : cfg().rewards.values()) total += Math.max(0, w);
        if (total <= 0) return "coins:50";
        int r = ThreadLocalRandom.current().nextInt(total);
        for (var e : cfg().rewards.entrySet()) {
            r -= Math.max(0, e.getValue());
            if (r < 0) return e.getKey();
        }
        return "coins:50";
    }

    private void finish() {
        for (var e : caught.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) plugin.configs().send(p, "event_rain_end", "count", Integer.toString(e.getValue()));
        }
        stop();
    }

    void stop() {
        if (task != null) task.cancel();
        task = null;
        for (Drop d : drops) d.display.remove();
        drops.clear();
        if (bar != null) for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(bar);
        bar = null;
    }
}
