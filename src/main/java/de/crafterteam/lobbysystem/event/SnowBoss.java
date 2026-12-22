package de.crafterteam.lobbysystem.event;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.progression.Rewards;
import de.crafterteam.lobbysystem.util.SLoc;
import de.crafterteam.lobbysystem.util.Text;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Schneemann-Boss: alle in der Lobby schlagen gemeinsam auf ihn ein (eigene Lebensleiste, kein echter Schaden).
 * Er stößt Spieler weg, verletzt aber niemanden. Belohnung für alle, die genug getroffen haben, Extra für die Top 3.
 */
public final class SnowBoss implements Listener {

    private final LobbySystem plugin;
    private final EventManager events;
    private final Map<UUID, Integer> damage = new HashMap<>();
    private final Map<UUID, Long> lastHit = new HashMap<>();
    private LivingEntity boss;
    private BukkitTask task;
    private BossBar bar;
    private int hp, maxHp, seconds;

    SnowBoss(LobbySystem plugin, EventManager events) {
        this.plugin = plugin;
        this.events = events;
    }

    private PluginConfig.SnowBossCfg cfg() {
        return plugin.configs().cfg().events.snowBoss;
    }

    public boolean active() {
        return task != null;
    }

    /** gesetzter Platz oder eine freie Fläche in Spawn-Nähe */
    private Location place() {
        SLoc s = plugin.configs().locations().snowBoss;
        Location set = s == null ? null : s.toLocation();
        if (set != null) return set;
        Location spawn = events.spawn();
        if (spawn == null) return null;
        World w = spawn.getWorld();
        for (int r = 8; r <= 16; r += 2) {
            for (int a = 0; a < 16; a++) {
                double ang = Math.toRadians(spawn.getYaw() + 90) + (a % 2 == 0 ? 1 : -1) * (a / 2) * Math.PI / 8;
                int x = (int) Math.floor(spawn.getX() + Math.cos(ang) * r), z = (int) Math.floor(spawn.getZ() + Math.sin(ang) * r);
                for (int y = spawn.getBlockY() + 3; y >= spawn.getBlockY() - 3; y--) if (room(w, x, y, z)) return new Location(w, x + 0.5, y, z + 0.5);
            }
        }
        return spawn;
    }

    private static boolean room(World w, int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                Block floor = w.getBlockAt(x + dx, y - 1, z + dz);
                if (floor.isPassable() || !floor.getType().isSolid()) return false;
                for (int dy = 0; dy < 6; dy++) if (!w.getBlockAt(x + dx, y + dy, z + dz).isPassable()) return false;
            }
        return true;
    }

    boolean start() {
        if (active()) return false;
        Location l = place();
        if (l == null) return false;
        damage.clear();
        lastHit.clear();
        Entity e = l.getWorld().spawnEntity(l, EntityType.SNOW_GOLEM, CreatureSpawnEvent.SpawnReason.CUSTOM, en -> {
            en.setPersistent(false);
            en.setSilent(true);
            if (en instanceof LivingEntity le) {
                le.setAI(false);
                le.setCollidable(false);
                le.setRemoveWhenFarAway(false);
                var scale = le.getAttribute(Attribute.SCALE);
                if (scale != null) scale.setBaseValue(Math.max(1, Math.min(8, cfg().size)));
            }
        });
        if (!(e instanceof LivingEntity le) || !e.isValid()) {
            e.remove();
            plugin.getLogger().warning("Schneemann-Boss konnte nicht spawnen (blockiert ein anderes Plugin das Spawnen?)");
            return false;
        }
        boss = le;
        maxHp = hp = Math.max(20, cfg().baseHits + cfg().hitsPerPlayer * Bukkit.getOnlinePlayers().size());
        seconds = 0;
        bar = BossBar.bossBar(Text.parse(""), 1f, BossBar.Color.BLUE, BossBar.Overlay.NOTCHED_10);
        plugin.configs().broadcast("event_boss_start");
        for (Player p : Bukkit.getOnlinePlayers()) {
            EventManager.title(p, "<aqua><b>Frostbart ist da!</b>", "<white>Besiegt den Schneemann gemeinsam", 3000);
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.4f, 1.5f);
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        return true;
    }

    private void second() {
        seconds++;
        if (boss == null || !boss.isValid()) {
            stop();
            return;
        }
        int left = Math.max(30, cfg().maxSeconds) - seconds;
        if (left <= 0) {
            plugin.configs().broadcast("event_boss_escaped");
            stop();
            return;
        }
        updateBar(left);
        Location l = boss.getLocation();
        Player near = null;
        double best = 20 * 20;
        for (Player p : l.getWorld().getPlayers()) {
            if (!events.free(p)) continue;
            double d = p.getLocation().distanceSquared(l);
            if (d < best) {
                best = d;
                near = p;
            }
        }
        if (near != null) {
            Vector v = near.getLocation().toVector().subtract(l.toVector());
            boss.setRotation((float) Math.toDegrees(Math.atan2(-v.getX(), v.getZ())), 0);
        }
        l.getWorld().spawnParticle(Particle.SNOWFLAKE, l.clone().add(0, 3, 0), 30, 1.5, 2, 1.5, 0.03);
        // Schneesturm: Spieler in der Nähe wegstoßen
        if (seconds % (hp < maxHp / 2 ? 5 : 8) == 0) {
            l.getWorld().spawnParticle(Particle.CLOUD, l.clone().add(0, 1, 0), 60, 2.5, 0.5, 2.5, 0.15);
            l.getWorld().playSound(l, Sound.ENTITY_PLAYER_HURT_FREEZE, 1f, 0.6f);
            for (Player p : l.getWorld().getPlayers()) {
                if (!events.free(p) || p.getLocation().distanceSquared(l) > 36) continue;
                Vector v = p.getLocation().toVector().subtract(l.toVector()).setY(0);
                if (v.lengthSquared() < 0.01) v = new Vector(1, 0, 0);
                p.setVelocity(v.normalize().multiply(0.9).setY(0.45));
            }
        }
    }

    private void updateBar(int left) {
        bar.name(Text.parse("<aqua><b>Frostbart</b></aqua> <gray>– <white>" + hp + "</white>/" + maxHp + " <dark_gray>·</dark_gray> noch " + left + "s"));
        bar.progress(Math.max(0f, Math.min(1f, hp / (float) maxHp)));
        for (Player p : Bukkit.getOnlinePlayers()) p.showBossBar(bar);
    }

    private void hit(Player p) {
        if (!active() || !events.free(p)) return;
        long now = System.currentTimeMillis();
        if (now - lastHit.getOrDefault(p.getUniqueId(), 0L) < 450) return;   // kein Vorteil durch Schnellklicken
        lastHit.put(p.getUniqueId(), now);
        boolean crit = p.getFallDistance() > 0 && !((Entity) p).isOnGround();
        int dmg = Math.min(hp, crit ? 2 : 1);
        hp -= dmg;
        damage.merge(p.getUniqueId(), dmg, Integer::sum);
        Location l = boss.getLocation().add(0, 2.5, 0);
        boss.playHurtAnimation(0);
        l.getWorld().spawnParticle(crit ? Particle.CRIT : Particle.ITEM_SNOWBALL, l, 10, 0.8, 1, 0.8, 0.1);
        l.getWorld().playSound(l, Sound.BLOCK_SNOW_BREAK, 1f, crit ? 1.5f : 1f);
        p.sendActionBar(Text.parse("<aqua>Deine Treffer: <white>" + damage.get(p.getUniqueId())));
        if (hp <= 0) win();
    }

    private void win() {
        Location l = boss.getLocation().add(0, 2, 0);
        l.getWorld().spawnParticle(Particle.EXPLOSION, l, 6, 1, 1, 1, 0);
        l.getWorld().spawnParticle(Particle.ITEM_SNOWBALL, l, 200, 1.5, 2, 1.5, 0.3);
        l.getWorld().playSound(l, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.2f);
        List<Map.Entry<UUID, Integer>> top = new ArrayList<>(damage.entrySet());
        top.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        plugin.configs().broadcast("event_boss_win");
        int place = 0;
        for (var e : top) {
            Player p = Bukkit.getPlayer(e.getKey());
            place++;
            if (p == null) continue;
            if (place <= 3) plugin.configs().broadcast("event_boss_top", "place", Integer.toString(place), "name", p.getName(), "hits", Integer.toString(e.getValue()));
            if (e.getValue() < cfg().minHits) {
                plugin.configs().send(p, "event_boss_few", "min", Integer.toString(cfg().minHits));
                continue;
            }
            Rewards.give(plugin, p, cfg().reward, "snow_boss", false);
            plugin.configs().send(p, "event_reward", "reward", Rewards.inline(plugin, cfg().reward));
            if (place <= 3) {
                Rewards.give(plugin, p, cfg().topReward, "snow_boss", false);
                plugin.configs().send(p, "event_reward", "reward", Rewards.inline(plugin, cfg().topReward));
            }
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
        }
        stop();
    }

    void stop() {
        if (task != null) task.cancel();
        task = null;
        if (boss != null) boss.remove();
        boss = null;
        if (bar != null) for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(bar);
        bar = null;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onAttack(PrePlayerAttackEntityEvent event) {
        if (boss == null || !event.getAttacked().equals(boss)) return;
        event.setCancelled(true);
        hit(event.getPlayer());
    }

    @EventHandler
    public void onProjectile(ProjectileHitEvent event) {
        if (boss != null && boss.equals(event.getHitEntity()) && event.getEntity().getShooter() instanceof Player p) hit(p);
    }

    /** kein Schmelzen, kein echter Schaden */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent event) {
        if (boss != null && event.getEntity().equals(boss)) event.setCancelled(true);
    }

    /** keine Schneespur auf der Map */
    @EventHandler(ignoreCancelled = true)
    public void onSnow(EntityBlockFormEvent event) {
        if (boss != null && event.getEntity().equals(boss)) event.setCancelled(true);
    }
}
