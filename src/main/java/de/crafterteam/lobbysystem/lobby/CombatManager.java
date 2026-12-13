package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.ConfigManager;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.SLoc;
import de.crafterteam.lobbysystem.util.Text;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Lobby-Kämpfe ohne Itemverlust:
 * <ul>
 *   <li><b>PvP-Schwert</b> in der Hotbar – nur Spieler, die PvP aktiviert haben, können sich gegenseitig treffen</li>
 *   <li><b>Duelle</b> (/duel) – 1v1 in einer Arena mit eigenem Kit, Sieger bekommt Coins & XP</li>
 * </ul>
 * Tödlicher Schaden wird abgefangen: Der Verlierer wird geheilt und zum Spawn gesetzt.
 */
public final class CombatManager implements Listener {

    private final LobbySystem plugin;
    private final Set<UUID> pvp = new HashSet<>();
    private final Map<UUID, Long> leaving = new HashMap<>();
    private final Map<String, Long> killCooldown = new HashMap<>();
    /** Duell-Anfragen: Ziel → (Herausforderer → Anfrage) */
    private final Map<UUID, Map<UUID, Req>> requests = new HashMap<>();
    private record Req(long until, String kit) {
    }
    private final DuelKits kits;
    private final Map<UUID, Duel> duels = new HashMap<>();

    private static final class Duel {
        final UUID a, b;
        final String arena;
        String world, kit;
        boolean started;

        Duel(UUID a, UUID b, String arena) {
            this.a = a;
            this.b = b;
            this.arena = arena;
        }

        UUID other(UUID id) {
            return id.equals(a) ? b : a;
        }
    }

    public CombatManager(LobbySystem plugin) {
        this.plugin = plugin;
        this.kits = new DuelKits(plugin);
        plugin.getServer().getPluginManager().registerEvents(kits, plugin);
    }

    public DuelKits kits() {
        return kits;
    }

    private ConfigManager c() {
        return plugin.configs();
    }

    public boolean inPvp(Player p) {
        return pvp.contains(p.getUniqueId());
    }

    public boolean inDuel(Player p) {
        return duels.containsKey(p.getUniqueId());
    }

    /** Kämpft gerade (PvP oder Duell) → kein Doppelsprung/Fliegen, keine Menüs nötig. */
    public boolean fighting(Player p) {
        return inPvp(p) || inDuel(p);
    }

    // ---------------------------------------------------------------- PvP-Schwert

    public void togglePvp(Player p) {
        PluginConfig.Pvp cfg = c().cfg().pvp;
        if (!cfg.enabled || inDuel(p) || !c().has(p, "pvp")) return;
        UUID id = p.getUniqueId();
        if (pvp.contains(id)) {
            if (leaving.containsKey(id)) return;
            leaving.put(id, System.currentTimeMillis());
            c().send(p, "pvp_leaving", "seconds", Integer.toString(cfg.leaveDelay));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (leaving.remove(id) == null || !p.isOnline()) return;
                pvp.remove(id);
                restore(p);
                c().send(p, "pvp_off");
            }, Math.max(0, cfg.leaveDelay) * 20L);
            return;
        }
        pvp.add(id);
        ensurePvp(p.getWorld());
        plugin.cosmetics().clear(p);
        p.setAllowFlight(false);
        p.setFlying(false);
        plugin.lobby().giveHotbar(p); // legt auch die PvP-Rüstung an
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 1f, 1f);
        c().send(p, "pvp_on");
    }

    /** PvP-Rüstung anlegen (wird nach jedem Hotbar-Neuaufbau erneut aufgerufen). */
    public void equipArmor(Player p) {
        PlayerInventory inv = p.getInventory();
        for (String a : c().cfg().pvp.armor) {
            Material m = ItemBuilder.material(a, null);
            if (m == null) continue;
            ItemStack it = new ItemBuilder(m).hideFlags().tag("pvp_armor").build();
            String n = m.name();
            if (n.endsWith("_HELMET")) inv.setHelmet(it);
            else if (n.endsWith("_CHESTPLATE")) inv.setChestplate(it);
            else if (n.endsWith("_LEGGINGS")) inv.setLeggings(it);
            else if (n.endsWith("_BOOTS")) inv.setBoots(it);
        }
    }

    /** Lobby-Zustand wiederherstellen (Hotbar, Cosmetics, Doppelsprung). */
    private void restore(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.setChestplate(null);
        inv.setLeggings(null);
        inv.setBoots(null);
        heal(p);
        plugin.lobby().giveHotbar(p);
        plugin.cosmetics().apply(p);
        plugin.lobby().applyDoubleJump(p, plugin.data().get(p));
    }

    private static void heal(Player p) {
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max != null ? max.getValue() : 20.0);
        p.setFoodLevel(20);
        p.setFireTicks(0);
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
    }

    // ---------------------------------------------------------------- Duelle

    public void request(Player from, Player to) {
        request(from, to, kits.defaultKit());
    }

    public void request(Player from, Player to, String kit) {
        PluginConfig.Duels cfg = c().cfg().duels;
        if (!cfg.enabled || from.equals(to)) return;
        if (fighting(to) || plugin.lobby().isBuilding(to) || kits.editing(to)) {
            c().send(from, "duel_busy", "name", to.getName());
            return;
        }
        requests.computeIfAbsent(to.getUniqueId(), k -> new HashMap<>())
                .put(from.getUniqueId(), new Req(System.currentTimeMillis() + cfg.requestSeconds * 1000L, kit));
        c().send(from, "duel_request_sent", "name", to.getName());
        to.sendMessage(c().msg("duel_request", "name", from.getName(), "kit", kits.kitName(kit)));
        to.playSound(to.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.2f);
    }

    public void deny(Player p, Player from) {
        Map<UUID, Req> m = requests.get(p.getUniqueId());
        if (m != null) m.remove(from.getUniqueId());
    }

    public void accept(Player p, Player from) {
        Map<UUID, Req> m = requests.get(p.getUniqueId());
        Req req = m == null ? null : m.remove(from.getUniqueId());
        if (req == null || req.until() < System.currentTimeMillis()) {
            c().send(p, "duel_no_request", "name", from.getName());
            return;
        }
        if (fighting(from) || fighting(p) || kits.editing(from) || kits.editing(p)) {
            c().send(p, "duel_busy", "name", from.getName());
            return;
        }
        // eigene Kits beider Spieler laden, dann starten
        if (DuelKits.CUSTOM.equals(req.kit())) {
            kits.load(from.getUniqueId()).thenCompose(v -> kits.load(p.getUniqueId()))
                    .whenComplete((v, e) -> Bukkit.getScheduler().runTask(plugin, () -> begin(from, p, req.kit())));
            return;
        }
        begin(from, p, req.kit());
    }

    private void begin(Player from, Player p, String kit) {
        if (!from.isOnline() || !p.isOnline() || fighting(from) || fighting(p)) return;
        String arena = freeArena();
        if (arena == null) {
            c().send(p, "duel_no_arena");
            c().send(from, "duel_no_arena");
            return;
        }
        start(from, p, arena, kit);
    }

    private String freeArena() {
        Set<String> busy = new HashSet<>();
        for (Duel d : duels.values()) busy.add(d.arena);
        for (Map.Entry<String, List<SLoc>> e : c().locations().duelArenas.entrySet()) {
            if (busy.contains(e.getKey()) || e.getValue().size() < 2 || e.getValue().get(0) == null || e.getValue().get(1) == null) continue;
            if (!e.getKey().startsWith("auto")) {
                // eigene Arenen: beide Spawns müssen in derselben Welt liegen
                Location x = e.getValue().get(0).toLocation(), y = e.getValue().get(1).toLocation();
                if (x == null || y == null || x.getWorld() != y.getWorld()) {
                    plugin.getLogger().warning("Duell-Arena " + e.getKey() + " übersprungen: Spawn 1 und 2 liegen in verschiedenen Welten (/setduel "
                            + e.getKey() + " 1|2 neu setzen).");
                    continue;
                }
            }
            return e.getKey();
        }
        return null;
    }

    private void start(Player a, Player b, String arena, String kit) {
        if (plugin.duelArenas() != null) plugin.duelArenas().repair(arena);
        List<SLoc> spawns = c().locations().duelArenas.get(arena);
        Location la = spawns.get(0).toLocation(), lb = spawns.get(1).toLocation();
        if (la == null || lb == null || la.getWorld() != lb.getWorld()) {
            c().send(a, "duel_no_arena");
            return;
        }
        ensurePvp(la.getWorld());
        ensurePvp(lb.getWorld());
        Duel duel = new Duel(a.getUniqueId(), b.getUniqueId(), arena);
        duel.world = la.getWorld().getName();
        duel.kit = kit;
        for (Player p : new Player[]{a, b}) {
            pvp.remove(p.getUniqueId());
            leaving.remove(p.getUniqueId());
            if (plugin.parkour() != null) plugin.parkour().stop(p, false);
            // Sitzen/Reiten/Mitfahrer verhindern den Teleport
            if (p.isInsideVehicle()) p.leaveVehicle();
            p.eject();
            plugin.cosmetics().clear(p);
            duels.put(p.getUniqueId(), duel);
            p.closeInventory();
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(false);
            p.setFlying(false);
            heal(p);
            kits.give(p, kit);
        }
        // Teleport prüfen – klappt er nicht, Duell sauber abbrechen
        java.util.concurrent.CompletableFuture<Boolean> ta = a.teleportAsync(la, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
        java.util.concurrent.CompletableFuture<Boolean> tb = b.teleportAsync(lb, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
        ta.thenCombine(tb, (x, y) -> Boolean.TRUE.equals(x) && Boolean.TRUE.equals(y)).whenComplete((ok, ex) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (Boolean.TRUE.equals(ok) || duels.get(a.getUniqueId()) != duel) return;
            plugin.getLogger().warning("Duell-Teleport fehlgeschlagen (" + a.getName() + " → " + la + ", " + b.getName() + " → " + lb + ")"
                    + (ex != null ? ": " + ex.getMessage() : ""));
            for (Player p : new Player[]{a, b}) if (p.isOnline()) c().send(p, "duel_teleport_failed");
            endDuel(duel, null);
        }));
        // Kontrolle: sind beide wirklich in der Arena angekommen?
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (duels.get(a.getUniqueId()) != duel) return;
            for (Player p : new Player[]{a, b}) {
                if (p.isOnline() && !p.getWorld().getName().equals(duel.world))
                    plugin.getLogger().warning("Duell: " + p.getName() + " ist nicht in der Arena-Welt " + duel.world + " (sondern " + p.getWorld().getName() + ")");
            }
        }, 20L);
        a.showPlayer(plugin, b);
        b.showPlayer(plugin, a);
        c().send(a, "duel_start", "name", b.getName());
        c().send(b, "duel_start", "name", a.getName());
        int countdown = Math.max(0, c().cfg().duels.countdown);
        for (int i = countdown; i >= 0; i--) {
            int sec = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (duels.get(a.getUniqueId()) != duel) return;
                for (Player p : new Player[]{a, b}) {
                    if (!p.isOnline()) continue;
                    p.showTitle(Title.title(Text.parse(sec == 0 ? "<red><b>ᴋᴀᴍᴘꜰ!</b>" : "<yellow><b>" + sec + "</b>"), Text.parse(""),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(200))));
                    p.playSound(p.getLocation(), sec == 0 ? Sound.ENTITY_ENDER_DRAGON_GROWL : Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, sec == 0 ? 1.4f : 1f);
                }
                if (sec == 0) duel.started = true;
            }, (long) (countdown - i) * 20L);
        }
    }

    private void giveKit(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        for (String entry : c().cfg().duels.kit) {
            String[] parts = entry.split(":");
            Material m = ItemBuilder.material(parts[0], null);
            if (m == null) continue;
            int amount = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 1;
            ItemStack it = new ItemStack(m, Math.max(1, amount));
            String n = m.name();
            if (n.endsWith("_HELMET")) inv.setHelmet(it);
            else if (n.endsWith("_CHESTPLATE")) inv.setChestplate(it);
            else if (n.endsWith("_LEGGINGS")) inv.setLeggings(it);
            else if (n.endsWith("_BOOTS")) inv.setBoots(it);
            else if (m == Material.SHIELD) inv.setItemInOffHand(it);
            else inv.addItem(it);
        }
    }

    /** Duell beenden: winner == null → beide verlieren (z. B. Server-Stop). */
    private void endDuel(Duel duel, UUID winner) {
        duels.remove(duel.a);
        duels.remove(duel.b);
        PluginConfig.Duels cfg = c().cfg().duels;
        for (UUID id : new UUID[]{duel.a, duel.b}) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            p.getInventory().clear();
            p.setGameMode(plugin.lobby().gameMode());
            restore(p);
            plugin.lobby().teleportSpawn(p, false);
            Player other = Bukkit.getPlayer(duel.other(id));
            String otherName = other != null ? other.getName() : "?";
            if (id.equals(winner)) {
                plugin.coins().change(id, cfg.winCoins, "duel");
                plugin.levels().addXp(p, cfg.winXp);
                c().send(p, "duel_win", "name", otherName, "coins", Long.toString(cfg.winCoins));
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
            } else if (winner != null) {
                c().send(p, "duel_lose", "name", otherName);
            }
            plugin.gameStats().addStatsFor("duels", id, p.getName(), id.equals(winner) ? 1 : 0,
                    id.equals(winner) ? 1 : 0, id.equals(winner) || winner == null ? 0 : 1, 1);
        }
        plugin.lobby().updateVisibility();
    }

    public void leaveDuel(Player p) {
        Duel d = duels.get(p.getUniqueId());
        if (d == null) {
            c().send(p, "duel_not_in");
            return;
        }
        endDuel(d, d.other(p.getUniqueId()));
    }

    public void shutdown() {
        for (Duel d : new HashSet<>(duels.values())) endDuel(d, null);
        for (UUID id : new HashSet<>(pvp)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) restore(p);
        }
        pvp.clear();
    }

    // ---------------------------------------------------------------- Schaden

    private static Player attacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }

    /** Wird vom Lobby-Schutz gefragt: Darf dieser Schaden durch? */
    public boolean allows(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return false;
        Duel duel = duels.get(victim.getUniqueId());
        if (duel != null) {
            if (!duel.started) return false;
            if (event instanceof EntityDamageByEntityEvent by) {
                Player att = attacker(by.getDamager());
                return att != null && att.getUniqueId().equals(duel.other(victim.getUniqueId()));
            }
            // Fallschaden & Co. im Duell erlaubt, Void nicht
            return event.getCause() == EntityDamageEvent.DamageCause.FALL;
        }
        if (event instanceof EntityDamageByEntityEvent by) {
            Player att = attacker(by.getDamager());
            return att != null && !att.equals(victim) && inPvp(att) && inPvp(victim)
                    && !leaving.containsKey(att.getUniqueId()) && !inDuel(att);
        }
        return false;
    }

    /** Tödlichen Schaden abfangen (kein Tod, kein Itemverlust). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLethal(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        if (victim.getHealth() - event.getFinalDamage() > 0) return;
        if (!fighting(victim)) return;
        event.setCancelled(true);
        Player killer = event instanceof EntityDamageByEntityEvent by ? attacker(by.getDamager()) : null;
        victim.getWorld().spawnParticle(Particle.CLOUD, victim.getLocation().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0.05);
        Duel duel = duels.get(victim.getUniqueId());
        if (duel != null) {
            endDuel(duel, duel.other(victim.getUniqueId()));
            return;
        }
        // PvP-Modus: Opfer respawnt am Spawn, bleibt im PvP
        heal(victim);
        plugin.lobby().teleportSpawn(victim, false);
        PlayerData vd = plugin.data().get(victim);
        vd.addExtra("pvp.deaths", 1);
        if (killer != null) {
            c().send(victim, "pvp_death", "name", killer.getName());
            PluginConfig.Pvp cfg = c().cfg().pvp;
            String pair = killer.getUniqueId() + ">" + victim.getUniqueId();
            long now = System.currentTimeMillis();
            boolean reward = killCooldown.getOrDefault(pair, 0L) < now;
            killCooldown.put(pair, now + cfg.sameVictimCooldown * 1000L);
            plugin.data().get(killer).addExtra("pvp.kills", 1);
            if (reward) {
                plugin.coins().change(killer.getUniqueId(), cfg.killCoins, "pvp");
                plugin.levels().addXp(killer, cfg.killXp);
            }
            c().send(killer, "pvp_kill", "name", victim.getName(), "coins", reward ? Long.toString(cfg.killCoins) : "0");
            killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        Duel d = duels.get(p.getUniqueId());
        if (d != null) endDuel(d, d.other(p.getUniqueId()));
        pvp.remove(p.getUniqueId());
        leaving.remove(p.getUniqueId());
        requests.remove(p.getUniqueId());
    }

    /**
     * Lobby-Welten haben PvP meist aus (Gamerule/Server-Einstellung) – dann feuert gar kein Spieler-Schaden.
     * Für PvP-Modus & Duelle einschalten; Schaden außerhalb davon blockt weiterhin der Lobby-Schutz.
     */
    @SuppressWarnings({"deprecation", "removal"})
    private void ensurePvp(org.bukkit.World w) {
        if (w == null) return;
        try {
            org.bukkit.GameRule<?> rule = org.bukkit.GameRule.getByName("pvp");
            if (rule != null && rule.getType() == Boolean.class) {
                @SuppressWarnings("unchecked") org.bukkit.GameRule<Boolean> b = (org.bukkit.GameRule<Boolean>) rule;
                if (!Boolean.TRUE.equals(w.getGameRuleValue(b))) w.setGameRule(b, true);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (!w.getPVP()) w.setPVP(true);
        } catch (Throwable ignored) {
        }
    }

    /** Im Duell keine natürliche Regeneration (Duell-Welt ist friedlich) – Goldäpfel & Essen wirken weiter. */
    @EventHandler(ignoreCancelled = true)
    public void onRegain(org.bukkit.event.entity.EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof Player p) || !inDuel(p)) return;
        var r = event.getRegainReason();
        if (r == org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.REGEN
                || r == org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.SATIATED) event.setCancelled(true);
    }

    /**
     * Solange das Duell läuft, darf niemand den Spieler aus der Arena holen – egal welches Plugin/welcher Befehl
     * (/spawn, Sitz-Aufstehen, Lobby-Schutz, Multiverse …). Raus geht es nur über das Duell-Ende oder /duel leave.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(org.bukkit.event.player.PlayerTeleportEvent event) {
        Player p = event.getPlayer();
        Duel d = duels.get(p.getUniqueId());
        if (d == null || d.world == null || event.getTo() == null) return;
        boolean toArena = event.getTo().getWorld().getName().equals(d.world);
        boolean fromArena = event.getFrom().getWorld().getName().equals(d.world);
        if (fromArena && !toArena) {
            event.setCancelled(true);
            plugin.getLogger().info("Duell: Teleport von " + p.getName() + " aus der Arena blockiert (" + event.getCause() + " → "
                    + event.getTo().getWorld().getName() + " " + event.getTo().getBlockX() + " " + event.getTo().getBlockY() + " " + event.getTo().getBlockZ() + ")");
            if (event.getCause() == org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.COMMAND) c().send(p, "duel_no_teleport");
        }
    }

    /** Void-Schaden in der Arena = verloren (statt Lobby-Spawn-Teleport). */
    @EventHandler(priority = EventPriority.LOW)
    public void onVoid(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.VOID || !(event.getEntity() instanceof Player p)) return;
        Duel d = duels.get(p.getUniqueId());
        if (d == null) return;
        event.setCancelled(true);
        endDuel(d, d.other(p.getUniqueId()));
    }

    /** Keine Mobs in der Duell-Welt. */
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(org.bukkit.event.entity.CreatureSpawnEvent event) {
        if (event.getEntity().getWorld().getName().equalsIgnoreCase(c().cfg().duels.world)
                && event.getSpawnReason() != org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM) event.setCancelled(true);
    }

    // ---------------------------------------------------------------- Arenen

    public void setArena(String arena, int pos, Location loc) {
        List<SLoc> list = c().locations().duelArenas.computeIfAbsent(arena.toLowerCase(), k -> new java.util.ArrayList<>());
        while (list.size() < 2) list.add(null);
        list.set(pos - 1, SLoc.of(loc));
        c().saveLocations();
    }

    public boolean removeArena(String arena) {
        boolean removed = c().locations().duelArenas.remove(arena.toLowerCase()) != null;
        c().saveLocations();
        return removed;
    }
}
