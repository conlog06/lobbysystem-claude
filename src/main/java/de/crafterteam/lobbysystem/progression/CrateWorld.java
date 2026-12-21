package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.gui.CrateMenu;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.SLoc;
import de.crafterteam.lobbysystem.util.Text;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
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

/** Kisten-Station in der Lobby (/setcrate): schwebende Truhe, Klick öffnet die Kisten-Auswahl. */
public final class CrateWorld implements Listener {

    private final LobbySystem plugin;
    private final NamespacedKey key;
    private ItemDisplay chest;
    private Interaction hitbox;
    private TextDisplay holo;
    private float rotation;

    public CrateWorld(LobbySystem plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "crate");
    }

    public void set(Location loc) {
        plugin.configs().locations().crate = loc == null ? null : SLoc.of(loc);
        plugin.configs().saveLocations();
        despawn();
        spawn();
    }

    private void spawn() {
        SLoc s = plugin.configs().locations().crate;
        Location base = s == null ? null : s.toLocation();
        if (base == null || !plugin.configs().cfg().crates.enabled) return;
        // Performance: Chunk nicht laden, nur spawnen, wenn er ohnehin geladen ist (sonst jeden Tick Chunk-Laden + Neuspawn)
        if (base.getWorld() == null || !base.getWorld().isChunkLoaded(base.getBlockX() >> 4, base.getBlockZ() >> 4)) return;
        World w = base.getWorld();
        if (!w.isChunkLoaded(base.getBlockX() >> 4, base.getBlockZ() >> 4)) return;
        Location center = base.clone().add(0, 1.1, 0);
        chest = w.spawn(center, ItemDisplay.class, d -> {
            d.setItemStack(new ItemBuilder(Material.ENDER_CHEST).build());
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1.4f), new Quaternionf()));
            d.setInterpolationDuration(3);
            d.setBrightness(new Display.Brightness(15, 15));
            tag(d);
        });
        hitbox = w.spawn(center.clone().subtract(0, 0.75, 0), Interaction.class, i -> {
            i.setInteractionWidth(1.4f);
            i.setInteractionHeight(1.5f);
            i.setResponsive(true);
            tag(i);
        });
        holo = w.spawn(center.clone().add(0, 1.3, 0), TextDisplay.class, t -> {
            t.text(Text.parse("<gradient:#b06ab3:#4568dc><b>ᴋɪꜱᴛᴇɴ</b></gradient>\n<gray>Cosmetics nach Seltenheit\n<yellow>Klicke zum Öffnen"));
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(100, 0, 0, 0));
            t.setShadowed(true);
            tag(t);
        });
    }

    private void tag(Entity e) {
        e.setPersistent(false);
        e.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
    }

    public void despawn() {
        for (Entity e : new Entity[]{chest, hitbox, holo}) if (e != null) e.remove();
        chest = null;
        hitbox = null;
        holo = null;
    }

    public void tick() {
        if (plugin.configs().locations().crate == null) return;
        if (chest == null || !chest.isValid()) {
            // höchstens jede Sekunde neu versuchen
            if (plugin.getServer().getCurrentTick() % 20 != 0) return;
            despawn();
            spawn();
            return;
        }
        int tick = plugin.getServer().getCurrentTick();
        if (tick % 10 != 0) return; // Performance: Client interpoliert zwischen den Updates
        boolean near = false;
        for (Player p : chest.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(chest.getLocation()) < 48 * 48) {
                near = true;
                break;
            }
        }
        if (!near) return;
        rotation = (rotation + 30f) % 360f;
        {
            chest.setInterpolationDelay(0);
            chest.setInterpolationDuration(10);
            chest.setTransformation(new Transformation(new Vector3f(0, (float) Math.sin(Math.toRadians(rotation * 2)) * 0.08f, 0),
                    new Quaternionf(new AxisAngle4f((float) Math.toRadians(rotation), 0, 1, 0)), new Vector3f(1.4f), new Quaternionf()));
        }
        chest.getWorld().spawnParticle(Particle.PORTAL, chest.getLocation(), 6, 0.4, 0.4, 0.4, 0.3);
    }

    /**
     * Gewinn für alle sichtbar machen: Item + Name schweben 4 s über der Kisten-Station, Partikel je Seltenheit.
     * Nur wenn der Spieler in der Nähe der Station ist (sonst sieht es eh keiner).
     */
    public void showWin(Player p, org.bukkit.inventory.ItemStack icon, CrateManager.Rarity r, String itemName) {
        if (chest == null || !chest.isValid() || !p.getWorld().equals(chest.getWorld())) return;
        if (p.getLocation().distanceSquared(chest.getLocation()) > 32 * 32) return;
        Location top = chest.getLocation().clone().add(0, 1.3, 0);
        World w = top.getWorld();
        ItemDisplay item = w.spawn(top, ItemDisplay.class, d -> {
            d.setItemStack(icon);
            d.setBillboard(Display.Billboard.CENTER);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.8f), new Quaternionf()));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setPersistent(false);
            d.setTeleportDuration(3);
        });
        TextDisplay text = w.spawn(top.clone().add(0, 0.75, 0), TextDisplay.class, t -> {
            t.text(Text.parse("<white>" + Text.escape(p.getName()) + "</white> <gray>gewinnt<newline>" + itemName + "<newline>" + r.label));
            t.setBillboard(Display.Billboard.CENTER);
            t.setPersistent(false);
            t.setShadowed(true);
            t.setTeleportDuration(3);
        });
        Particle part = switch (r) {
            case LEGENDARY -> Particle.TOTEM_OF_UNDYING;
            case EPIC -> Particle.WITCH;
            case RARE -> Particle.GLOW;
            default -> Particle.HAPPY_VILLAGER;
        };
        w.spawnParticle(part, top, r == CrateManager.Rarity.LEGENDARY ? 60 : 25, 0.5, 0.5, 0.5, 0.15);
        if (r == CrateManager.Rarity.LEGENDARY || r == CrateManager.Rarity.EPIC)
            w.playSound(top, r == CrateManager.Rarity.LEGENDARY ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
        int[] t = {0};
        org.bukkit.scheduler.BukkitTask[] task = new org.bukkit.scheduler.BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            t[0] += 2;
            if (t[0] > 80 || !item.isValid()) {
                item.remove();
                text.remove();
                task[0].cancel();
                return;
            }
            double rise = Math.min(0.6, t[0] * 0.012);
            item.teleport(top.clone().add(0, rise, 0));
            text.teleport(top.clone().add(0, 0.75 + rise, 0));
        }, 2L, 2L);
    }

    private boolean handle(Player p, Entity e) {
        if (e == null || !e.getPersistentDataContainer().has(key, PersistentDataType.BYTE)) return false;
        new CrateMenu(plugin, p).open();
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

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        for (Entity e : event.getEntities()) {
            if (e.getPersistentDataContainer().has(key, PersistentDataType.BYTE) && e != chest && e != hitbox && e != holo) e.remove();
        }
    }
}
