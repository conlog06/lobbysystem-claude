package de.crafterteam.lobbysystem.npc;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.util.SLoc;
import de.crafterteam.lobbysystem.util.Text;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Spielmodus-NPCs am Spawn: Spieler-Figur (Mannequin, ab 1.21.9) mit Skin, darüber ein Hologramm mit
 * Live-Spielerzahl & Status. Klick (links oder rechts) schickt auf den Spielmodus – wie der Navigator.
 */
public final class GameNpcManager implements Listener {

    private final LobbySystem plugin;
    private final NamespacedKey key;
    private final Map<String, Mannequin> npcs = new HashMap<>();
    private final Map<String, TextDisplay> holos = new HashMap<>();
    private final Map<String, String> skins = new HashMap<>();

    public GameNpcManager(LobbySystem plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "gamenpc");
    }

    private PluginConfig.GameNpcs cfg() {
        return plugin.configs().cfg().gameNpcs;
    }

    public PluginConfig.GameNpc find(String id) {
        for (PluginConfig.GameNpc n : cfg().list) if (n.id.equalsIgnoreCase(id)) return n;
        return plugin.turnier() == null ? null : plugin.turnier().podium().npc(id);
    }

    /** Spielmodi + Siegerpodest (podest1–3) */
    private java.util.List<PluginConfig.GameNpc> all() {
        java.util.List<PluginConfig.GameNpc> out = new java.util.ArrayList<>(cfg().list);
        if (plugin.turnier() != null) for (int i = 1; i <= 3; i++) out.add(plugin.turnier().podium().npc("podest" + i));
        return out;
    }

    public void set(PluginConfig.GameNpc npc, Location loc) {
        if (loc == null) plugin.configs().locations().gameNpcs.remove(npc.id);
        else plugin.configs().locations().gameNpcs.put(npc.id, SLoc.of(loc));
        plugin.configs().saveLocations();
        despawn(npc.id);
        spawn(npc);
    }

    private ResolvableProfile profile(String skin) {
        if (skin != null && skin.startsWith("texture:")) {
            PlayerProfile p = Bukkit.createProfile(UUID.nameUUIDFromBytes(skin.getBytes()), "npc");
            p.setProperty(new ProfileProperty("textures", skin.substring(8)));
            return ResolvableProfile.resolvableProfile(p);
        }
        return ResolvableProfile.resolvableProfile().name(skin == null || skin.isBlank() ? "MHF_Steve" : skin).build();
    }

    private void spawn(PluginConfig.GameNpc npc) {
        if (!cfg().enabled) return;
        SLoc s = plugin.configs().locations().gameNpcs.get(npc.id);
        Location loc = s == null ? null : s.toLocation();
        if (loc == null || !loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;  // Performance: nie Chunks zum Spawnen laden
        World w = loc.getWorld();
        if (!w.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;
        Mannequin m = w.spawn(loc, Mannequin.class, e -> {
            e.setProfile(profile(npc.skin));
            e.setImmovable(true);
            e.setInvulnerable(true);
            e.setGravity(false);
            e.setSilent(true);
            e.setPersistent(false);
            e.setDescription(Component.empty());
            e.setCustomNameVisible(false);
            e.getPersistentDataContainer().set(key, PersistentDataType.STRING, npc.id);
        });
        npcs.put(npc.id, m);
        skins.put(npc.id, String.valueOf(npc.skin));
        TextDisplay t = w.spawn(loc.clone().add(0, 2.35, 0), TextDisplay.class, d -> {
            d.text(Text.parse(text(npc)));
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            d.setShadowed(true);
            d.setPersistent(false);
            d.getPersistentDataContainer().set(key, PersistentDataType.STRING, npc.id);
        });
        holos.put(npc.id, t);
    }

    private String text(PluginConfig.GameNpc npc) {
        if ("turnier".equals(npc.id) && plugin.turnier() != null)
            return npc.name + "\n" + plugin.turnier().status() + "\n<yellow>» Klicke für die Übersicht «";
        if (npc.id.startsWith("podest")) return npc.name + "\n" + npc.subtitle;
        if (npc.servers == null || npc.servers.isBlank()) {
            String sub = npc.subtitle == null ? "" : npc.subtitle;
            // Parkour: echte Belohnung anzeigen ("Belohnung: 500 Coins" statt nur "Coins")
            if ("parkour".equals(npc.id) && plugin.parkour() != null && sub.contains("<yellow>Coins")) {
                long reward = 0;
                for (var c : plugin.parkour().courses().values()) reward = Math.max(reward, c.reward);
                if (reward > 0) sub = sub.replace("<yellow>Coins", "<yellow>" + de.crafterteam.lobbysystem.util.Text.formatNumber(reward) + " Coins");
            }
            return npc.name + (sub.isBlank() ? "" : "\n" + sub) + "\n<yellow>» Klicke zum Starten «";
        }
        int players = plugin.servers().players(npc.servers);
        return npc.name + "\n<gray>" + players + (players == 1 ? " Spieler" : " Spieler") + " online\n"
                + plugin.servers().stateText(npc.servers) + "\n<yellow>» Klicke zum Spielen «";
    }

    public void despawn(String id) {
        Entity e = npcs.remove(id);
        if (e != null) e.remove();
        Entity t = holos.remove(id);
        if (t != null) t.remove();
    }

    public void despawnAll() {
        for (String id : new java.util.ArrayList<>(npcs.keySet())) despawn(id);
        for (Entity t : holos.values()) t.remove();
        holos.clear();
    }

    /** Alle 2 Sekunden: Hologramme aktualisieren, fehlende NPCs spawnen. */
    public void update() {
        for (PluginConfig.GameNpc npc : all()) {
            if (!plugin.configs().locations().gameNpcs.containsKey(npc.id)) continue;
            Mannequin m = npcs.get(npc.id);
            // neuer Turniersieger → Figur mit dem neuen Skin
            if (m == null || !m.isValid() || !String.valueOf(npc.skin).equals(skins.get(npc.id))) {
                despawn(npc.id);
                spawn(npc);
                continue;
            }
            TextDisplay t = holos.get(npc.id);
            if (t != null && t.isValid()) t.text(Text.parse(text(npc)));
        }
    }

    /** Alle 5 Ticks: zum nächsten Spieler schauen. */
    public void look() {
        double radius = cfg().lookRadius;
        if (radius <= 0) return;
        for (Mannequin m : npcs.values()) {
            if (!m.isValid()) continue;
            Player nearest = null;
            double best = radius * radius;
            for (Player p : m.getWorld().getPlayers()) {
                double d = p.getLocation().distanceSquared(m.getLocation());
                if (d < best) {
                    best = d;
                    nearest = p;
                }
            }
            Location target;
            if (nearest != null) {
                target = m.getLocation().clone().setDirection(nearest.getEyeLocation().toVector().subtract(m.getEyeLocation().toVector()));
            } else {
                SLoc home = plugin.configs().locations().gameNpcs.get(m.getPersistentDataContainer().get(key, PersistentDataType.STRING));
                if (home == null) continue;
                target = home.toLocation();
                if (target == null) continue;
            }
            m.setRotation(target.getYaw(), target.getPitch());
        }
    }

    private boolean handle(Player p, Entity e) {
        if (e == null) return false;
        String id = e.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (id == null) return false;
        PluginConfig.GameNpc npc = find(id);
        if (npc == null) return true;
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
        plugin.lobby().runTarget(p, npc.target);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRight(PlayerInteractEntityEvent event) {
        if (event.getHand() == EquipmentSlot.HAND && handle(event.getPlayer(), event.getRightClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onLeft(PrePlayerAttackEntityEvent event) {
        if (handle(event.getPlayer(), event.getAttacked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(key, PersistentDataType.STRING)) event.setCancelled(true);
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        for (Entity e : event.getEntities()) {
            if (e.getPersistentDataContainer().has(key, PersistentDataType.STRING) && !npcs.containsValue(e) && !holos.containsValue(e)) e.remove();
        }
    }
}
