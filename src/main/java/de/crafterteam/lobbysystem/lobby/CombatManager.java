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
import java.util.ArrayList;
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

    /** Laufendes Duell: zwei Teams (1v1, 2v2, Party gegen Party), optional Ranked oder Turnier. */
    public static final class Duel {
        final List<UUID> teamA, teamB;
        final Set<UUID> alive = new HashSet<>();
        final Set<UUID> spectators = new HashSet<>();
        final String arena;
        String world, kit;
        boolean started, ranked;
        int eloA, eloB;
        /** Ergebnis: 0 = Team A, 1 = Team B, -1 = abgebrochen */
        java.util.function.IntConsumer onEnd;

        Duel(List<UUID> teamA, List<UUID> teamB, String arena) {
            this.teamA = teamA;
            this.teamB = teamB;
            this.arena = arena;
            alive.addAll(teamA);
            alive.addAll(teamB);
        }

        int team(UUID id) {
            return teamA.contains(id) ? 0 : teamB.contains(id) ? 1 : -1;
        }

        List<UUID> members(int team) {
            return team == 0 ? teamA : teamB;
        }

        List<UUID> all() {
            List<UUID> l = new ArrayList<>(teamA);
            l.addAll(teamB);
            return l;
        }

        /** Gegner (1v1) */
        UUID other(UUID id) {
            List<UUID> o = team(id) == 0 ? teamB : teamA;
            return o.isEmpty() ? id : o.getFirst();
        }

        boolean teamDead(int team) {
            for (UUID id : members(team)) if (alive.contains(id)) return false;
            return true;
        }

        public String arena() {
            return arena;
        }

        public List<UUID> teamA() {
            return teamA;
        }

        public List<UUID> teamB() {
            return teamB;
        }

        public boolean ranked() {
            return ranked;
        }
    }

    /** Zuschauer → Duell */
    private final Map<UUID, Duel> watching = new HashMap<>();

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
        if (fighting(to) || plugin.lobby().isBuilding(to) || kits.editing(to) || inMinigame(to) || inMinigame(from)) {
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
        if (fighting(from) || fighting(p) || kits.editing(from) || kits.editing(p) || inMinigame(from) || inMinigame(p)) {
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
        if (!startMatch(List.of(from), List.of(p), kit, false, 0, 0, null)) {
            c().send(p, "duel_no_arena");
            c().send(from, "duel_no_arena");
        }
    }

    public boolean inMinigame(Player p) {
        return plugin.minigames() != null && plugin.minigames().playing(p);
    }

    public boolean arenaFree() {
        return freeArena() != null;
    }

    /** Alle laufenden Duelle (ohne Doppelte) */
    public List<Duel> running() {
        List<Duel> out = new ArrayList<>();
        for (Duel d : duels.values()) if (!out.contains(d)) out.add(d);
        return out;
    }

    public Duel duelOf(Player p) {
        return duels.get(p.getUniqueId());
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

    private static String names(List<Player> team) {
        List<String> n = new ArrayList<>();
        for (Player p : team) n.add(p.getName());
        return String.join(" & ", n);
    }

    /** Spawnpunkte für ein Team: nebeneinander, quer zur Blickrichtung */
    private static Location slot(Location base, int i, int n) {
        if (n <= 1) return base;
        org.bukkit.util.Vector dir = base.getDirection().setY(0);
        if (dir.lengthSquared() < 1.0E-4) dir = new org.bukkit.util.Vector(1, 0, 0);
        org.bukkit.util.Vector side = new org.bukkit.util.Vector(-dir.getZ(), 0, dir.getX()).normalize();
        return base.clone().add(side.multiply((i - (n - 1) / 2.0) * 1.6));
    }

    /**
     * Duell starten (1v1, Teams, Ranked, Turnier). false = keine freie Arena.
     * onEnd bekommt 0 (Team A gewinnt), 1 (Team B) oder -1 (abgebrochen).
     */
    public boolean startMatch(List<Player> a, List<Player> b, String kit, boolean ranked, int eloA, int eloB, java.util.function.IntConsumer onEnd) {
        String arena = freeArena();
        if (arena == null) return false;
        if (plugin.duelArenas() != null) plugin.duelArenas().repair(arena);
        List<SLoc> spawns = c().locations().duelArenas.get(arena);
        Location la = spawns.get(0).toLocation(), lb = spawns.get(1).toLocation();
        if (la == null || lb == null || la.getWorld() != lb.getWorld()) return false;
        ensurePvp(la.getWorld());
        List<UUID> ia = new ArrayList<>(), ib = new ArrayList<>();
        for (Player p : a) ia.add(p.getUniqueId());
        for (Player p : b) ib.add(p.getUniqueId());
        Duel duel = new Duel(ia, ib, arena);
        duel.world = la.getWorld().getName();
        duel.kit = kit;
        duel.ranked = ranked;
        duel.eloA = eloA;
        duel.eloB = eloB;
        duel.onEnd = onEnd;
        List<Player> everyone = new ArrayList<>(a);
        everyone.addAll(b);
        if (plugin.duelQueue() != null) for (Player p : everyone) plugin.duelQueue().remove(p, false);
        for (Player p : everyone) {
            stopWatching(p, false);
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
        List<java.util.concurrent.CompletableFuture<Boolean>> tps = new ArrayList<>();
        for (int i = 0; i < a.size(); i++) tps.add(a.get(i).teleportAsync(slot(la, i, a.size()), org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN));
        for (int i = 0; i < b.size(); i++) tps.add(b.get(i).teleportAsync(slot(lb, i, b.size()), org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN));
        java.util.concurrent.CompletableFuture.allOf(tps.toArray(new java.util.concurrent.CompletableFuture[0])).whenComplete((v, ex) -> Bukkit.getScheduler().runTask(plugin, () -> {
            boolean ok = ex == null && tps.stream().allMatch(f -> Boolean.TRUE.equals(f.getNow(false)));
            if (ok || !duels.containsValue(duel)) return;
            plugin.getLogger().warning("Duell-Teleport fehlgeschlagen (Arena " + arena + ")" + (ex != null ? ": " + ex.getMessage() : ""));
            for (Player p : everyone) if (p.isOnline()) c().send(p, "duel_teleport_failed");
            endDuel(duel, -1);
        }));
        for (Player x : everyone) for (Player y : everyone) if (x != y) x.showPlayer(plugin, y);
        String nameA = names(a), nameB = names(b);
        for (Player p : a) c().send(p, ranked ? "duel_start_ranked" : "duel_start", "name", nameB, "elo", Integer.toString(eloB));
        for (Player p : b) c().send(p, ranked ? "duel_start_ranked" : "duel_start", "name", nameA, "elo", Integer.toString(eloA));
        int countdown = Math.max(0, c().cfg().duels.countdown);
        for (int i = countdown; i >= 0; i--) {
            int sec = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!duels.containsValue(duel)) return;
                for (Player p : everyone) {
                    if (!p.isOnline()) continue;
                    p.showTitle(Title.title(Text.parse(sec == 0 ? "<red><b>ᴋᴀᴍᴘꜰ!</b>" : "<yellow><b>" + sec + "</b>"),
                            Text.parse(ranked && sec > 0 ? "<gradient:#c471ed:#f64f59>Ranked</gradient>" : ""),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(200))));
                    p.playSound(p.getLocation(), sec == 0 ? Sound.ENTITY_ENDER_DRAGON_GROWL : Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, sec == 0 ? 1.4f : 1f);
                }
                if (sec == 0) duel.started = true;
            }, (long) (countdown - i) * 20L);
        }
        return true;
    }

    /** Spieler ist raus (Tod/Verlassen): Team leer → Duell vorbei, sonst zuschauen */
    private void eliminate(Duel duel, Player victim, boolean quit) {
        duel.alive.remove(victim.getUniqueId());
        int team = duel.team(victim.getUniqueId());
        if (duel.teamDead(team)) {
            endDuel(duel, 1 - team);
            return;
        }
        for (UUID id : duel.all()) {
            Player o = Bukkit.getPlayer(id);
            if (o != null) c().send(o, "duel_eliminated", "name", victim.getName());
        }
        if (quit) return;
        heal(victim);
        victim.getInventory().clear();
        victim.setGameMode(GameMode.SPECTATOR);
        c().send(victim, "duel_spectate_dead");
    }

    /** Duell beenden: winnerTeam 0/1, -1 = abgebrochen (z. B. Server-Stop). */
    private void endDuel(Duel duel, int winnerTeam) {
        if (!duels.containsValue(duel)) return;
        for (UUID id : duel.all()) duels.remove(id, duel);
        PluginConfig.Duels cfg = c().cfg().duels;
        // Elo (nur 1v1 Ranked)
        int deltaA = 0;
        if (duel.ranked && winnerTeam >= 0 && duel.teamA.size() == 1 && duel.teamB.size() == 1) {
            double expA = 1.0 / (1.0 + Math.pow(10, (duel.eloB - duel.eloA) / 400.0));
            deltaA = (int) Math.round(Math.max(8, cfg.ranked.kFactor) * ((winnerTeam == 0 ? 1 : 0) - expA));
            if (deltaA == 0) deltaA = winnerTeam == 0 ? 1 : -1;
        }
        String winners = winnerTeam < 0 ? "" : namesOf(duel.members(winnerTeam));
        String losers = winnerTeam < 0 ? "" : namesOf(duel.members(1 - winnerTeam));
        for (UUID id : duel.all()) {
            Player p = Bukkit.getPlayer(id);
            boolean won = winnerTeam >= 0 && duel.team(id) == winnerTeam;
            String name = p != null ? p.getName() : "?";
            plugin.gameStats().addStatsFor("duels", id, name, won ? 1 : 0, won ? 1 : 0, won || winnerTeam < 0 ? 0 : 1, 1);
            if (duel.ranked && winnerTeam >= 0 && duel.teamA.size() == 1 && duel.teamB.size() == 1) {
                int before = duel.team(id) == 0 ? duel.eloA : duel.eloB;
                int delta = duel.team(id) == 0 ? deltaA : -deltaA;
                int after = Math.max(0, before + delta);
                plugin.gameStats().setElo("duels", id, name, after);
                if (p != null) c().send(p, "duel_elo", "elo", Integer.toString(after), "delta", (delta >= 0 ? "<green>+" : "<red>") + delta,
                        "tier", de.crafterteam.lobbysystem.gui.EloTopMenu.tier(after));
            }
            if (p == null) continue;
            p.getInventory().clear();
            p.setGameMode(plugin.lobby().gameMode());
            restore(p);
            plugin.lobby().teleportSpawn(p, false);
            if (won) {
                long coins = duel.ranked ? cfg.winCoins * 2 : cfg.winCoins;
                plugin.coins().change(id, coins, "duel");
                plugin.levels().addXp(p, cfg.winXp);
                c().send(p, "duel_win", "name", losers, "coins", Long.toString(coins));
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
            } else if (winnerTeam >= 0) {
                c().send(p, "duel_lose", "name", winners);
            }
        }
        for (UUID id : new ArrayList<>(duel.spectators)) {
            Player s = Bukkit.getPlayer(id);
            if (s != null) {
                if (winnerTeam >= 0) c().send(s, "duel_spectate_end", "name", winners);
                stopWatching(s, true);
            }
        }
        plugin.lobby().updateVisibility();
        if (duel.onEnd != null) duel.onEnd.accept(winnerTeam);
    }

    private static String namesOf(List<UUID> ids) {
        List<String> n = new ArrayList<>();
        for (UUID id : ids) {
            Player p = Bukkit.getPlayer(id);
            n.add(p != null ? p.getName() : Bukkit.getOfflinePlayer(id).getName() == null ? "?" : Bukkit.getOfflinePlayer(id).getName());
        }
        return String.join(" & ", n);
    }

    public void leaveDuel(Player p) {
        if (watching.containsKey(p.getUniqueId())) {
            stopWatching(p, true);
            return;
        }
        Duel d = duels.get(p.getUniqueId());
        if (d == null) {
            if (plugin.duelQueue() != null && plugin.duelQueue().remove(p, true)) return;
            c().send(p, "duel_not_in");
            return;
        }
        if (!d.alive.contains(p.getUniqueId())) {
            // schon ausgeschieden → nur raus aus dem Zuschauen
            duels.remove(p.getUniqueId());
            p.setGameMode(plugin.lobby().gameMode());
            restore(p);
            plugin.lobby().teleportSpawn(p, false);
            return;
        }
        eliminate(d, p, false);
        if (duels.get(p.getUniqueId()) == d) {
            duels.remove(p.getUniqueId());
            p.setGameMode(plugin.lobby().gameMode());
            restore(p);
            plugin.lobby().teleportSpawn(p, false);
        }
    }

    // ---------------------------------------------------------------- Zuschauen

    public void watch(Player viewer, Player target) {
        Duel d = duels.get(target.getUniqueId());
        if (d == null) {
            c().send(viewer, "duel_spectate_none", "name", target.getName());
            return;
        }
        if (fighting(viewer) || kits.editing(viewer) || plugin.lobby().isBuilding(viewer) || inMinigame(viewer)) return;
        stopWatching(viewer, false);
        if (plugin.parkour() != null) plugin.parkour().stop(viewer, false);
        plugin.cosmetics().clear(viewer);
        if (viewer.isInsideVehicle()) viewer.leaveVehicle();
        watching.put(viewer.getUniqueId(), d);
        d.spectators.add(viewer.getUniqueId());
        viewer.getInventory().clear();
        viewer.setGameMode(GameMode.SPECTATOR);
        viewer.teleportAsync(target.getLocation().add(0, 3, 0), org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
        c().send(viewer, "duel_spectate_start", "name", Text.trusted(Text.escape(namesOf(d.teamA)) + " <gray>vs</gray> " + Text.escape(namesOf(d.teamB))));
    }

    public boolean watching(Player p) {
        return watching.containsKey(p.getUniqueId());
    }

    public void stopWatching(Player p, boolean teleport) {
        Duel d = watching.remove(p.getUniqueId());
        if (d == null) return;
        d.spectators.remove(p.getUniqueId());
        p.setGameMode(plugin.lobby().gameMode());
        restore(p);
        if (teleport) plugin.lobby().teleportSpawn(p, false);
    }

    public void shutdown() {
        for (Duel d : running()) endDuel(d, -1);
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
            if (!duel.started || !duel.alive.contains(victim.getUniqueId())) return false;
            if (event instanceof EntityDamageByEntityEvent by) {
                Player att = attacker(by.getDamager());
                return att != null && duel.alive.contains(att.getUniqueId()) && duel.team(att.getUniqueId()) == 1 - duel.team(victim.getUniqueId());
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
            eliminate(duel, victim, false);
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
        if (d != null) {
            if (d.alive.contains(p.getUniqueId())) eliminate(d, p, true);
            duels.remove(p.getUniqueId(), d);
        }
        Duel w = watching.remove(p.getUniqueId());
        if (w != null) w.spectators.remove(p.getUniqueId());
        if (plugin.duelQueue() != null) plugin.duelQueue().remove(p, false);
        if (plugin.tournament() != null) plugin.tournament().quit(p);
        pvp.remove(p.getUniqueId());
        leaving.remove(p.getUniqueId());
        requests.remove(p.getUniqueId());
    }

    /**
     * Lobby-Welten haben PvP meist aus (Gamerule/Server-Einstellung) – dann feuert gar kein Spieler-Schaden.
     * Für PvP-Modus & Duelle einschalten; Schaden außerhalb davon blockt weiterhin der Lobby-Schutz.
     */
    @SuppressWarnings({"deprecation", "removal"})
    public void ensurePvp(org.bukkit.World w) {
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
        if (!d.alive.contains(p.getUniqueId())) return;
        List<SLoc> sp = c().locations().duelArenas.get(d.arena);
        if (sp != null && !sp.isEmpty() && sp.get(0) != null) p.teleport(sp.get(0).toLocation().add(0, 3, 0));
        eliminate(d, p, false);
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
