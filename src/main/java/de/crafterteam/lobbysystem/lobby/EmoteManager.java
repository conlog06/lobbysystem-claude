package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.gui.Menu;
import de.crafterteam.lobbysystem.gui.PlayerProfileMenu;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Emotes (/emote): kurze Animationen mit Sprechblase, Partikeln und Sounds.
 * Normale Emotes für alle, Premium-Emotes ab Rang (Permission lobbysystem.emote.premium).
 * Außerdem: Rechtsklick auf einen Spieler öffnet sein Profil.
 */
public final class EmoteManager implements Listener, TabExecutor {

    /** Emote-Definition */
    public record Emote(String id, String name, Material icon, String bubble, boolean premium, int ticks) {
    }

    private static final List<Emote> EMOTES = List.of(
            new Emote("wave", "<yellow>Winken", Material.FEATHER, "<yellow>Hey! ✋", false, 30),
            new Emote("heart", "<red>Herz", Material.RED_DYE, "<red>❤ ❤ ❤", false, 40),
            new Emote("gg", "<gold>GG", Material.GOLD_INGOT, "<gold><b>GG!</b>", false, 40),
            new Emote("laugh", "<yellow>Lachen", Material.SLIME_BALL, "<yellow>HAHAHA ☺", false, 40),
            new Emote("clap", "<white>Klatschen", Material.LEATHER, "<white>*klatsch klatsch*", false, 40),
            new Emote("angry", "<red>Wütend", Material.BLAZE_POWDER, "<red><b>GRRR!</b>", false, 40),
            new Emote("cry", "<aqua>Weinen", Material.WATER_BUCKET, "<aqua>☹ *schnief*", false, 50),
            new Emote("cheer", "<green>Jubeln", Material.FIREWORK_ROCKET, "<green><b>LET'S GO!</b>", false, 40),
            new Emote("sleep", "<gray>Müde", Material.WHITE_BED, "<gray>Zzz…", false, 60),
            // Premium
            new Emote("dance", "<light_purple>Tanzen", Material.MUSIC_DISC_CAT, "<light_purple>♪ ♫ ♪", true, 80),
            new Emote("flex", "<gold>Flexen", Material.IRON_INGOT, "<gold><b>Ez.</b> ✦", true, 40),
            new Emote("rainbow", "<gradient:#ff0000:#ffff00:#00ff00:#00ffff:#ff00ff>Regenbogen</gradient>", Material.PRISMARINE_CRYSTALS,
                    "<gradient:#ff0000:#ffff00:#00ff00:#00ffff:#ff00ff><b>★ Regenbogen ★</b></gradient>", true, 60),
            new Emote("thunder", "<yellow>Donner", Material.LIGHTNING_ROD, "<yellow><b>⚡ BÄM ⚡</b>", true, 30),
            new Emote("love", "<#ff6b9d>Verliebt", Material.POPPY, "<#ff6b9d>♥ ♥ ♥", true, 60),
            new Emote("king", "<gold>König", Material.GOLDEN_HELMET, "<gold><b>♛ Verneigt euch!</b>", true, 50));

    private final LobbySystem plugin;
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private final Map<UUID, Running> running = new HashMap<>();

    private record Running(BukkitTask task, TextDisplay bubble) {
    }

    public EmoteManager(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.Emotes cfg() {
        return plugin.configs().cfg().emotes;
    }

    public List<Emote> emotes() {
        return EMOTES;
    }

    public Emote emote(String id) {
        for (Emote e : EMOTES) if (e.id().equalsIgnoreCase(id)) return e;
        return null;
    }

    public boolean allowed(Player p, Emote e) {
        return !e.premium() || p.hasPermission(cfg().premiumPermission) || atLeast(plugin, p, "lobbysystem.rank.premium");
    }

    /** Hat der Spieler mindestens diesen Rang? (niedrigere Priorität = höherer Rang, z. B. Premium+, Elite, Team) */
    public static boolean atLeast(LobbySystem plugin, Player p, String rankPermission) {
        if (p.hasPermission(rankPermission)) return true;
        var need = plugin.configs().ranks().stream().filter(r -> rankPermission.equalsIgnoreCase(r.permission)).findFirst().orElse(null);
        if (need == null) return false;
        var own = plugin.sidebar().rank(p);
        return own != null && own.permission != null && !own.permission.isBlank() && own.priority <= need.priority;
    }

    // ---------------------------------------------------------------- Abspielen

    public void play(Player p, String id) {
        Emote e = emote(id);
        if (e == null || !cfg().enabled) return;
        if (!allowed(p, e)) {
            plugin.configs().send(p, "emote_premium");
            return;
        }
        if (plugin.combat() != null && plugin.combat().fighting(p)) return;
        long now = System.currentTimeMillis();
        long until = cooldown.getOrDefault(p.getUniqueId(), 0L);
        if (until > now && !p.hasPermission("lobbysystem.emote.nocooldown")) {
            plugin.configs().send(p, "emote_cooldown", "seconds", Long.toString((until - now + 999) / 1000));
            return;
        }
        cooldown.put(p.getUniqueId(), now + cfg().cooldownSeconds * 1000L);
        stop(p);
        TextDisplay bubble = p.getWorld().spawn(head(p), TextDisplay.class, t -> {
            t.text(Text.parse(e.bubble()));
            t.setBillboard(Display.Billboard.CENTER);
            t.setPersistent(false);
            t.setSeeThrough(false);
            t.setShadowed(true);
            t.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            t.setTeleportDuration(2);
        });
        int[] tick = {0};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!p.isOnline() || tick[0] >= e.ticks()) {
                stop(p);
                return;
            }
            if (bubble.isValid()) bubble.teleport(head(p));
            animate(p, e.id(), tick[0]);
            tick[0]++;
        }, 0L, 1L);
        running.put(p.getUniqueId(), new Running(task, bubble));
    }

    private static Location head(Player p) {
        return p.getLocation().add(0, p.getHeight() + 0.65, 0);
    }

    private void stop(Player p) {
        Running r = running.remove(p.getUniqueId());
        if (r == null) return;
        r.task().cancel();
        if (r.bubble().isValid()) r.bubble().remove();
        if (p.isOnline()) p.setSneaking(false);
    }

    private void animate(Player p, String id, int t) {
        Location eye = p.getEyeLocation();
        Location h = p.getLocation().add(0, p.getHeight() + 0.3, 0);
        var w = p.getWorld();
        switch (id) {
            case "wave" -> {
                if (t % 5 == 0) p.swingMainHand();
                if (t == 0) w.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.6f, 1.3f);
            }
            case "heart" -> {
                if (t % 6 == 0) w.spawnParticle(Particle.HEART, h, 3, 0.4, 0.2, 0.4, 0);
                if (t == 0) w.playSound(p.getLocation(), Sound.ENTITY_CAT_PURREOW, 0.5f, 1.4f);
            }
            case "gg" -> {
                if (t == 0) w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.2f);
                if (t % 4 == 0) w.spawnParticle(Particle.TOTEM_OF_UNDYING, h, 8, 0.4, 0.3, 0.4, 0.15);
            }
            case "laugh" -> {
                if (t % 8 == 0) w.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_CELEBRATE, 0.6f, 1.4f + (t % 16 == 0 ? 0.2f : 0f));
                if (t % 10 == 0) p.swingOffHand();
            }
            case "clap" -> {
                if (t % 6 == 0) {
                    if (t % 12 == 0) p.swingMainHand(); else p.swingOffHand();
                    w.playSound(p.getLocation(), Sound.ENTITY_ITEM_FRAME_PLACE, 0.6f, 1.6f);
                    w.spawnParticle(Particle.CRIT, eye.clone().add(eye.getDirection().multiply(0.6)).add(0, -0.4, 0), 4, 0.1, 0.1, 0.1, 0.05);
                }
            }
            case "angry" -> {
                if (t % 5 == 0) w.spawnParticle(Particle.ANGRY_VILLAGER, h, 2, 0.3, 0.2, 0.3, 0);
                if (t == 0) w.playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 0.4f, 1.6f);
            }
            case "cry" -> {
                if (t % 3 == 0) {
                    Vector side = eye.getDirection().crossProduct(new Vector(0, 1, 0)).normalize().multiply(0.18);
                    Location base = eye.clone().add(eye.getDirection().multiply(0.25)).add(0, -0.1, 0);
                    w.spawnParticle(Particle.FALLING_WATER, base.clone().add(side), 1, 0, 0, 0, 0);
                    w.spawnParticle(Particle.FALLING_WATER, base.clone().subtract(side), 1, 0, 0, 0, 0);
                }
                if (t == 0) w.playSound(p.getLocation(), Sound.ENTITY_WOLF_WHINE, 0.6f, 1.2f);
            }
            case "cheer" -> {
                if (t == 0 && p.isOnGround()) p.setVelocity(new Vector(0, 0.42, 0));
                if (t % 8 == 0) {
                    p.swingMainHand();
                    w.spawnParticle(Particle.FIREWORK, h, 10, 0.4, 0.3, 0.4, 0.08);
                }
                if (t == 0) w.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.6f, 1.2f);
            }
            case "sleep" -> {
                if (t % 15 == 0) w.spawnParticle(Particle.CLOUD, h, 2, 0.2, 0.1, 0.2, 0.01);
                if (t == 0) w.playSound(p.getLocation(), Sound.ENTITY_FOX_SLEEP, 0.7f, 1f);
            }
            case "dance" -> {
                if (t % 5 == 0) p.setSneaking(!p.isSneaking());
                if (t % 10 == 0) {
                    if (t % 20 == 0) p.swingMainHand(); else p.swingOffHand();
                    w.spawnParticle(Particle.NOTE, h, 1, 0.4, 0.2, 0.4, (t / 10 % 24) / 24.0);
                    w.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 0.5f, 0.6f + (t / 10 % 8) * 0.15f);
                }
            }
            case "flex" -> {
                if (t % 10 == 0) {
                    p.swingMainHand();
                    p.swingOffHand();
                    w.spawnParticle(Particle.ENCHANTED_HIT, p.getLocation().add(0, 1.2, 0), 12, 0.4, 0.3, 0.4, 0.1);
                }
                if (t == 0) w.playSound(p.getLocation(), Sound.ENTITY_IRON_GOLEM_REPAIR, 0.6f, 1.2f);
            }
            case "rainbow" -> {
                double a = t * 0.35;
                for (int i = 0; i < 2; i++) {
                    double ang = a + i * Math.PI;
                    Location l = p.getLocation().add(Math.cos(ang) * 0.9, 0.2 + (t % 20) * 0.1, Math.sin(ang) * 0.9);
                    java.awt.Color c = java.awt.Color.getHSBColor((t % 30) / 30f, 1f, 1f);
                    w.spawnParticle(Particle.DUST, l, 2, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(c.getRed(), c.getGreen(), c.getBlue()), 1.3f));
                }
                if (t == 0) w.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.2f);
            }
            case "thunder" -> {
                if (t == 0) {
                    w.strikeLightningEffect(p.getLocation().add(p.getLocation().getDirection().setY(0).normalize().multiply(2)));
                    w.spawnParticle(Particle.ELECTRIC_SPARK, p.getLocation().add(0, 1, 0), 40, 0.6, 0.8, 0.6, 0.2);
                }
            }
            case "love" -> {
                if (t % 4 == 0) {
                    double ang = t * 0.4;
                    w.spawnParticle(Particle.HEART, p.getLocation().add(Math.cos(ang) * 1.1, 1.1, Math.sin(ang) * 1.1), 1, 0, 0, 0, 0);
                }
                if (t == 0) w.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.6f);
            }
            case "king" -> {
                if (t % 5 == 0)
                    w.spawnParticle(Particle.DUST, h.clone().add(0, 0.1, 0), 6, 0.25, 0.02, 0.25, 0, new Particle.DustOptions(Color.fromRGB(255, 200, 40), 1.1f));
                if (t == 0) w.playSound(p.getLocation(), Sound.ITEM_GOAT_HORN_SOUND_0, 0.5f, 1.2f);
            }
            default -> {
            }
        }
    }

    // ---------------------------------------------------------------- Menü

    public void open(Player p) {
        new EmoteMenu(p).open();
    }

    private final class EmoteMenu extends Menu {
        EmoteMenu(Player player) {
            super(EmoteManager.this.plugin, player);
            create(4, "<dark_gray>»</dark_gray> <gradient:#f7971e:#ffd200>ᴇᴍᴏᴛᴇꜱ</gradient>");
        }

        @Override
        protected void build() {
            int[] free = {10, 11, 12, 13, 14, 15, 16, 19, 20};
            int[] prem = {21, 22, 23, 24, 25, 26};
            int fi = 0, pi = 0;
            for (Emote e : EMOTES) {
                boolean ok = allowed(player, e);
                int slot = e.premium() ? (pi < prem.length ? prem[pi++] : -1) : (fi < free.length ? free[fi++] : -1);
                if (slot < 0) continue;
                List<String> lore = new ArrayList<>();
                lore.add("<dark_gray>↪</dark_gray> " + e.bubble());
                if (e.premium()) lore.add("<dark_gray>↪</dark_gray> <gold>✦ Premium-Emote");
                lore.add("");
                lore.add(ok ? "<dark_gray>»</dark_gray> <yellow>Klicke zum Abspielen" : "<dark_gray>»</dark_gray> <red>Ab Premium freigeschaltet");
                lore.add("<dark_gray>/emote " + e.id());
                set(slot, new ItemBuilder(ok ? e.icon() : Material.GRAY_DYE).name(e.name()).lore(lore).hideFlags().glow(ok && e.premium()).build(), ev -> {
                    if (!ok) {
                        deny();
                        return;
                    }
                    click();
                    player.closeInventory();
                    play(player, e.id());
                });
            }
            fill(Material.GRAY_STAINED_GLASS_PANE);
        }
    }

    // ---------------------------------------------------------------- Befehl

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        if (command.getName().equalsIgnoreCase("profil")) {
            Player target = args.length == 0 ? p : Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                plugin.configs().send(p, "player_not_found", "name", args[0]);
                return true;
            }
            PlayerProfileMenu.open(plugin, p, target);
            return true;
        }
        if (args.length == 0) open(p);
        else if (emote(args[0]) == null) plugin.configs().send(p, "emote_unknown");
        else play(p, args[0]);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length != 1) return out;
        String pre = args[0].toLowerCase(Locale.ROOT);
        if (command.getName().equalsIgnoreCase("profil")) {
            for (Player o : Bukkit.getOnlinePlayers()) if (o.getName().toLowerCase(Locale.ROOT).startsWith(pre)) out.add(o.getName());
        } else {
            for (Emote e : EMOTES) if (e.id().startsWith(pre) && (!(sender instanceof Player p) || allowed(p, e))) out.add(e.id());
        }
        return out;
    }

    // ---------------------------------------------------------------- Rechtsklick auf Spieler → Profil

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRightClickPlayer(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !cfg().profileOnRightClick) return;
        if (!(event.getRightClicked() instanceof Player target) || target.hasMetadata("NPC")) return;
        if (Bukkit.getPlayer(target.getUniqueId()) != target) return;   // Fake-Spieler/NPCs
        Player p = event.getPlayer();
        if (plugin.combat() != null && (plugin.combat().fighting(p) || plugin.combat().inPvp(p))) return;
        if (plugin.combat() != null && plugin.combat().kits().editing(p)) return;
        event.setCancelled(true);
        PlayerProfileMenu.open(plugin, p, target);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        stop(event.getPlayer());
        cooldown.remove(event.getPlayer().getUniqueId());
    }

    public void shutdown() {
        for (Running r : running.values()) {
            r.task().cancel();
            if (r.bubble().isValid()) r.bubble().remove();
        }
        running.clear();
    }
}
