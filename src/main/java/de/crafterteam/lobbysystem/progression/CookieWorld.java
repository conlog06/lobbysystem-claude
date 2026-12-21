package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.gui.CookieMenu;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.SLoc;
import de.crafterteam.lobbysystem.util.Text;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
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
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Der Riesen-Keks in der Lobby (/setcookie): ein drehender Cookie-Kopf, den man direkt anklickt –
 * Links- oder Rechtsklick backt Kekse, Sneak + Klick öffnet die Upgrades.
 * Goldene Kekse erscheinen zufällig rund um den Riesen-Keks; wer zuerst klickt, bekommt den Bonus.
 */
public final class CookieWorld implements Listener {

    private final LobbySystem plugin;
    private final NamespacedKey key;
    private ItemDisplay head;
    private Interaction hitbox;
    private TextDisplay holo;
    private ItemDisplay golden;
    private Interaction goldenHitbox;
    private int goldenTicks;
    private float rotation;
    private int pulse;
    private final List<Entity> popups = new ArrayList<>();

    public CookieWorld(LobbySystem plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "cookie");
    }

    private PluginConfig.CookieClicker cfg() {
        return plugin.configs().cfg().cookieClicker;
    }

    private Location location() {
        SLoc s = plugin.configs().locations().cookie;
        return s == null ? null : s.toLocation();
    }

    public void set(Location loc) {
        plugin.configs().locations().cookie = loc == null ? null : SLoc.of(loc);
        plugin.configs().saveLocations();
        despawn();
        spawn();
    }

    // ---------------------------------------------------------------- Spawnen

    private ItemStack headItem() {
        return new ItemBuilder(Material.PLAYER_HEAD).skull(cfg().head).build();
    }

    private void spawn() {
        Location base = location();
        if (base == null || !cfg().enabled) return;
        World w = base.getWorld();
        if (!w.isChunkLoaded(base.getBlockX() >> 4, base.getBlockZ() >> 4)) return;
        float scale = (float) Math.max(0.5, cfg().headScale);
        Location center = base.clone().add(0, scale * 0.5 + 0.3, 0);
        head = w.spawn(center, ItemDisplay.class, d -> {
            d.setItemStack(headItem());
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
            d.setInterpolationDuration(3);
            d.setTeleportDuration(2);
            d.setBrightness(new Display.Brightness(15, 15));
            tag(d);
        });
        hitbox = w.spawn(center.clone().subtract(0, scale * 0.5, 0), Interaction.class, i -> {
            i.setInteractionWidth(scale);
            i.setInteractionHeight(scale);
            i.setResponsive(true);
            tag(i);
        });
        holo = w.spawn(center.clone().add(0, scale * 0.5 + 0.7, 0), TextDisplay.class, t -> {
            t.text(Text.parse("<gradient:#c79081:#ffd27f><b>ᴄᴏᴏᴋɪᴇ ᴄʟɪᴄᴋᴇʀ</b></gradient>\n"
                    + "<gray>Klick den Keks zum Backen!\n<dark_gray>Sneak + Klick: <yellow>Upgrades & Kek-Rang"));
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

    private boolean isOurs(Entity e) {
        return e.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    public void despawn() {
        for (Entity e : new Entity[]{head, hitbox, holo, golden, goldenHitbox}) if (e != null) e.remove();
        popups.forEach(Entity::remove);
        popups.clear();
        head = null;
        hitbox = null;
        holo = null;
        golden = null;
        goldenHitbox = null;
    }

    // ---------------------------------------------------------------- Tick (jeden Tick)

    public void tick() {
        if (location() == null || !cfg().enabled) return;
        if (head == null || !head.isValid()) {
            if (plugin.getServer().getCurrentTick() % 20 != 0) return;   // nicht jeden Tick neu versuchen
            despawn();
            spawn();
            return;
        }
        int tick = plugin.getServer().getCurrentTick();
        // goldener Keks
        if (golden != null) {
            if (--goldenTicks <= 0 || !golden.isValid()) removeGolden();
            else if (tick % 5 == 0) golden.setRotation(golden.getLocation().getYaw() + 60, 0);
        }
        // Performance: Drehung nur alle 10 Ticks senden – der Client interpoliert flüssig dazwischen.
        // Niemand in der Nähe → gar keine Updates.
        boolean pulsing = pulse > 0;
        if (pulsing) pulse--;
        if (!pulsing && !pulseEnd && tick % 10 != 0) return;
        if (!pulsing && !pulseEnd && !anyoneNear(head.getLocation(), 48)) return;
        if (!pulsing && !pulseEnd) rotation = (rotation + 30f) % 360f;
        pulseEnd = pulsing && pulse == 0;
        float scale = (float) Math.max(0.5, cfg().headScale);
        float s = pulsing ? scale * 0.88f : scale;
        double bob = Math.sin(Math.toRadians(rotation * 2)) * 0.06;
        head.setInterpolationDelay(0);
        head.setInterpolationDuration(pulsing ? 2 : 10);
        head.setTransformation(new Transformation(new Vector3f(0, (float) bob, 0),
                new Quaternionf(new AxisAngle4f((float) Math.toRadians(rotation), 0, 1, 0)), new Vector3f(s), new Quaternionf()));
    }

    private boolean pulseEnd;

    private static boolean anyoneNear(Location loc, double radius) {
        double r2 = radius * radius;
        for (Player p : loc.getWorld().getPlayers()) if (p.getLocation().distanceSquared(loc) < r2) return true;
        return false;
    }

    /** Jede Sekunde: goldene Kekse würfeln. */
    public void second() {
        if (head == null || golden != null) return;
        if (head.getWorld().getPlayers().stream().noneMatch(p -> p.getLocation().distanceSquared(head.getLocation()) < 400)) return;
        if (ThreadLocalRandom.current().nextDouble() * 100 >= cfg().goldenChance) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double angle = r.nextDouble() * Math.PI * 2;
        double dist = 2.2 + r.nextDouble() * 1.5;
        Location at = head.getLocation().clone().add(Math.cos(angle) * dist, r.nextDouble() * 1.2, Math.sin(angle) * dist);
        golden = at.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(new ItemBuilder(Material.PLAYER_HEAD).skull(cfg().head).build());
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.7f), new Quaternionf()));
            d.setGlowing(true);
            d.setGlowColorOverride(Color.fromRGB(255, 200, 40));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(1);
            tag(d);
        });
        goldenHitbox = at.getWorld().spawn(at.clone().subtract(0, 0.35, 0), Interaction.class, i -> {
            i.setInteractionWidth(0.8f);
            i.setInteractionHeight(0.8f);
            i.setResponsive(true);
            tag(i);
        });
        goldenTicks = 160; // 8 Sekunden
        at.getWorld().playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.6f);
        at.getWorld().spawnParticle(Particle.WAX_ON, at, 20, 0.3, 0.3, 0.3, 0.5);
    }

    private void removeGolden() {
        if (golden != null) golden.remove();
        if (goldenHitbox != null) goldenHitbox.remove();
        golden = null;
        goldenHitbox = null;
    }

    // ---------------------------------------------------------------- Klicks

    private boolean handle(Player p, Entity clicked) {
        if (clicked == null || !isOurs(clicked)) return false;
        if (clicked.equals(goldenHitbox) || clicked.equals(golden)) {
            PlayerData d = plugin.data().get(p);
            long bonus = Math.max(100, plugin.cookies().perSecond(d) * 60 + plugin.cookies().perClick(d) * 20);
            plugin.cookies().bake(p, d, bonus);
            Location at = golden.getLocation();
            removeGolden();
            at.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, at, 40, 0.3, 0.3, 0.3, 0.3);
            p.playSound(at, Sound.ENTITY_PLAYER_LEVELUP, 1f, 2f);
            plugin.configs().send(p, "cookie_golden", "cookies", CookieManager.format(bonus));
            plugin.cookies().goldenXp(p);
            return true;
        }
        if (!clicked.equals(hitbox) && !clicked.equals(head)) return true;
        if (p.isSneaking()) {
            new CookieMenu(plugin, p).open();
            return true;
        }
        long baked = plugin.cookies().click(p);
        if (baked == 0) return true;
        boolean crit = baked < 0;
        long amount = Math.abs(baked);
        pulse = 2;
        Location hl = head.getLocation();
        p.playSound(hl, crit ? Sound.ENTITY_PLAYER_ATTACK_CRIT : Sound.BLOCK_WOOL_BREAK, 0.8f, crit ? 1.4f : 1.7f);
        p.spawnParticle(Particle.ITEM, hl, crit ? 25 : 8, 0.4, 0.4, 0.4, 0.08, new ItemStack(Material.COOKIE));
        popup(p, (crit ? "<gold><b>ᴋʀɪᴛ!</b> +" : "<yellow>+") + CookieManager.format(amount));
        PlayerData d = plugin.data().get(p);
        p.sendActionBar(plugin.configs().msg("cookie_actionbar", "cookies", CookieManager.format(d.cookies()),
                "per_second", CookieManager.format(plugin.cookies().perSecond(d))));
        return true;
    }

    /** "+123" schwebt nach oben – nur für den Klickenden sichtbar. */
    private void popup(Player p, String text) {
        Location base = head.getLocation().clone();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Location at = base.add(r.nextDouble(-0.8, 0.8), 0.6 + r.nextDouble(0.4), r.nextDouble(-0.8, 0.8));
        TextDisplay t = at.getWorld().spawn(at, TextDisplay.class, d -> {
            d.text(Text.parse(text));
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(true);
            d.setVisibleByDefault(false);
            d.setTeleportDuration(10);
            tag(d);
        });
        p.showEntity(plugin, t);
        popups.add(t);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (t.isValid()) t.teleport(t.getLocation().add(0, 0.8, 0));
        }, 1L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            t.remove();
            popups.remove(t);
        }, 14L);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRightClick(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (handle(event.getPlayer(), event.getRightClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onLeftClick(PrePlayerAttackEntityEvent event) {
        if (handle(event.getPlayer(), event.getAttacked())) event.setCancelled(true);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity e : event.getEntities()) {
            if (isOurs(e) && e != head && e != hitbox && e != holo && e != golden && e != goldenHitbox && !popups.contains(e)) e.remove();
        }
    }
}
