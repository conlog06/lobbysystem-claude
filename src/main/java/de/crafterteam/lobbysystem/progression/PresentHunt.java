package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.SLoc;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Geschenkesuche: in der Lobby versteckte Geschenke (max. 63). Jedes gibt eine kleine Belohnung,
 * alle zusammen eine große. Unentdeckte Geschenke glitzern nur für Spieler in der Nähe, die sie noch nicht haben.
 * Admin: /geschenke add|remove|clear|list · Spieler: /geschenke
 */
public final class PresentHunt implements Listener {

    private static final Material[] BOXES = {Material.RED_SHULKER_BOX, Material.LIME_SHULKER_BOX, Material.LIGHT_BLUE_SHULKER_BOX,
            Material.YELLOW_SHULKER_BOX, Material.MAGENTA_SHULKER_BOX, Material.WHITE_SHULKER_BOX};

    private final LobbySystem plugin;
    private final NamespacedKey key;
    private final Map<Integer, Entity[]> spawned = new HashMap<>();

    public PresentHunt(LobbySystem plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "present");
    }

    private PluginConfig.Presents cfg() {
        return plugin.configs().cfg().presents;
    }

    public List<SLoc> spots() {
        return plugin.configs().locations().presents;
    }

    private String dataKey() {
        return "presents." + cfg().round;
    }

    public int found(PlayerData d) {
        return Long.bitCount(d.extra(dataKey()));
    }

    public boolean has(PlayerData d, int i) {
        return (d.extra(dataKey()) & (1L << i)) != 0;
    }

    // ---------------------------------------------------------------- Verwaltung

    public boolean add(Location loc) {
        if (spots().size() >= 63) return false;
        spots().add(SLoc.of(loc));
        plugin.configs().saveLocations();
        respawnAll();
        return true;
    }

    /** Entfernt das nächste Geschenk im Umkreis von 4 Blöcken. */
    public boolean removeNear(Location loc) {
        for (int i = 0; i < spots().size(); i++) {
            Location l = spots().get(i).toLocation();
            if (l != null && l.getWorld() == loc.getWorld() && l.distanceSquared(loc) < 16) {
                spots().remove(i);
                plugin.configs().saveLocations();
                respawnAll();
                return true;
            }
        }
        return false;
    }

    public void clear() {
        spots().clear();
        plugin.configs().saveLocations();
        respawnAll();
    }

    public void respawnAll() {
        despawnAll();
        for (int i = 0; i < spots().size(); i++) spawn(i);
    }

    public void despawnAll() {
        for (Entity[] es : spawned.values()) for (Entity e : es) if (e != null) e.remove();
        spawned.clear();
    }

    private void spawn(int i) {
        if (!cfg().enabled) return;
        Location base = spots().get(i).toLocation();
        if (base == null || base.getWorld() == null || !base.getWorld().isChunkLoaded(base.getBlockX() >> 4, base.getBlockZ() >> 4)) return;
        World w = base.getWorld();
        if (!w.isChunkLoaded(base.getBlockX() >> 4, base.getBlockZ() >> 4)) return;
        Location c = new Location(w, base.getBlockX() + 0.5, base.getY(), base.getBlockZ() + 0.5);
        float yaw = (i * 37) % 90;
        ItemDisplay box = w.spawn(c.clone().add(0, 0.28, 0), ItemDisplay.class, d -> {
            d.setItemStack(new ItemBuilder(BOXES[i % BOXES.length]).build());
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(new AxisAngle4f((float) Math.toRadians(yaw), 0, 1, 0)),
                    new Vector3f(0.55f), new Quaternionf()));
            d.setBrightness(new Display.Brightness(15, 15));
            tag(d, i);
        });
        // Schleife oben drauf
        ItemDisplay bow = w.spawn(c.clone().add(0, 0.62, 0), ItemDisplay.class, d -> {
            d.setItemStack(new ItemBuilder(i % 2 == 0 ? Material.GOLD_BLOCK : Material.RED_WOOL).build());
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(new AxisAngle4f((float) Math.toRadians(yaw + 45), 0, 1, 0)),
                    new Vector3f(0.18f, 0.12f, 0.18f), new Quaternionf()));
            d.setBrightness(new Display.Brightness(15, 15));
            tag(d, i);
        });
        Interaction hit = w.spawn(c, Interaction.class, it -> {
            it.setInteractionWidth(0.7f);
            it.setInteractionHeight(0.8f);
            it.setResponsive(true);
            tag(it, i);
        });
        spawned.put(i, new Entity[]{box, bow, hit});
    }

    private void tag(Entity e, int i) {
        e.setPersistent(false);
        e.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, i);
    }

    // ---------------------------------------------------------------- Ablauf

    /** Jede Sekunde: fehlende Geschenke nachspawnen, Glitzern für Spieler in der Nähe. */
    public void second() {
        if (!cfg().enabled || spots().isEmpty()) return;
        for (int i = 0; i < spots().size(); i++) {
            Entity[] es = spawned.get(i);
            if (es == null || es[0] == null || !es[0].isValid()) {
                if (es != null) for (Entity e : es) if (e != null) e.remove();
                spawned.remove(i);
                spawn(i);
            }
        }
        if (!cfg().sparkle) return;
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            PlayerData d = plugin.data().get(p);
            Location pl = p.getLocation();
            for (int i = 0; i < spots().size(); i++) {
                if (has(d, i)) continue;
                Location l = spots().get(i).toLocation();
                if (l == null || l.getWorld() != pl.getWorld() || l.distanceSquared(pl) > 14 * 14) continue;
                p.spawnParticle(Particle.END_ROD, l.getBlock().getLocation().add(0.5, 0.9, 0.5), 2, 0.25, 0.2, 0.25, 0.01);
            }
        }
    }

    private boolean handle(Player p, Entity e) {
        if (e == null) return false;
        Integer i = e.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (i == null) return false;
        PlayerData d = plugin.data().get(p);
        int total = spots().size();
        if (has(d, i)) {
            plugin.configs().send(p, "present_already", "found", Integer.toString(found(d)), "total", Integer.toString(total));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
            return true;
        }
        d.extra(dataKey(), d.extra(dataKey()) | (1L << i));
        int f = found(d);
        Rewards.give(plugin, p, cfg().rewardEach, "presents");
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.6f);
        p.spawnParticle(Particle.TOTEM_OF_UNDYING, e.getLocation().add(0, 0.5, 0), 25, 0.3, 0.3, 0.3, 0.25);
        plugin.configs().send(p, "present_found", "found", Integer.toString(f), "total", Integer.toString(total),
                "reward", Rewards.inline(plugin, cfg().rewardEach));
        if (f >= total && total > 0) {
            Rewards.give(plugin, p, cfg().rewardAll, "presents_all");
            plugin.configs().send(p, "present_all", "reward", Rewards.inline(plugin, cfg().rewardAll));
            if (cfg().broadcastAll) plugin.getServer().getOnlinePlayers().forEach(o -> plugin.configs().send(o, "present_all_broadcast", "name", p.getName()));
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
        return true;
    }

    public void status(Player p) {
        PlayerData d = plugin.data().get(p);
        plugin.configs().send(p, "present_status", "found", Integer.toString(found(d)), "total", Integer.toString(spots().size()),
                "reward", Rewards.inline(plugin, cfg().rewardAll));
    }

    public List<String> list() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < spots().size(); i++) {
            SLoc s = spots().get(i);
            Location l = s.toLocation();
            out.add("#" + (i + 1) + (l == null ? " ?" : " " + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ()));
        }
        return out;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRight(PlayerInteractEntityEvent event) {
        if (event.getHand() == EquipmentSlot.HAND && handle(event.getPlayer(), event.getRightClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onLeft(PrePlayerAttackEntityEvent event) {
        if (handle(event.getPlayer(), event.getAttacked())) event.setCancelled(true);
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        for (Entity e : event.getEntities()) {
            if (!e.getPersistentDataContainer().has(key, PersistentDataType.INTEGER)) continue;
            Integer i = e.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
            Entity[] es = i == null ? null : spawned.get(i);
            boolean ours = false;
            if (es != null) for (Entity x : es) if (x == e) ours = true;
            if (!ours) e.remove();
        }
    }
}
