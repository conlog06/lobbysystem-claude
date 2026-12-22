package de.crafterteam.lobbysystem.minigame;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Lobby-Minispiele mit selbst gebauten Arenen in der Duell-Welt:
 * Spleef, TNT-Run, Sumo und Schneeballschlacht (Teams, 3 Leben).
 * Warteschlange pro Spiel, Countdown ab Mindestspielerzahl, Sieger bekommt Coins & XP.
 */
public final class MiniGameManager implements Listener, TabExecutor {

    public enum Game {
        SPLEEF("spleef", "<aqua>Spleef", Material.DIAMOND_SHOVEL, "Grab den anderen den Schnee unter den Füßen weg!"),
        TNTRUN("tntrun", "<red>TNT-Run", Material.TNT, "Der Boden verschwindet hinter dir – bleib in Bewegung!"),
        SUMO("sumo", "<gold>Sumo", Material.SLIME_BALL, "Schubs alle anderen von der Plattform!"),
        SNOWBALL("snowball", "<white>Schneeballschlacht", Material.SNOWBALL, "Team gegen Team – 3 Treffer und du bist raus!");

        public final String id, title, hint;
        public final Material icon;

        Game(String id, String title, Material icon, String hint) {
            this.id = id;
            this.title = title;
            this.icon = icon;
            this.hint = hint;
        }

        public static Game of(String s) {
            for (Game g : values()) if (g.id.equalsIgnoreCase(s) || g.name().equalsIgnoreCase(s)) return g;
            return null;
        }
    }

    public enum State {WAITING, COUNTDOWN, RUNNING, ENDING}

    /** Eine Runde eines Spiels */
    public final class Round {
        final Game game;
        State state = State.WAITING;
        final Set<UUID> waiting = new LinkedHashSet<>();
        final List<UUID> players = new ArrayList<>();
        final Set<UUID> alive = new HashSet<>();
        final Map<UUID, Integer> team = new HashMap<>();
        final Map<UUID, Integer> lives = new HashMap<>();
        /** TNT-Run: Blöcke, die gleich verschwinden */
        final Map<Block, Integer> crumbling = new HashMap<>();
        int countdown, ticks;

        Round(Game game) {
            this.game = game;
        }

        public State state() {
            return state;
        }

        public int waitingCount() {
            return waiting.size();
        }

        public int aliveCount() {
            return alive.size();
        }
    }

    private static final int Y = 64;
    /** TNT-Run: Anzahl Ebenen und Abstand */
    private static final int TNT_LAYERS = 5, TNT_GAP = 6;
    private static final Material[][] TNT_COLORS = {
            {Material.SAND, Material.RED_SAND}, {Material.YELLOW_CONCRETE_POWDER, Material.ORANGE_CONCRETE_POWDER},
            {Material.LIME_CONCRETE_POWDER, Material.GREEN_CONCRETE_POWDER}, {Material.LIGHT_BLUE_CONCRETE_POWDER, Material.CYAN_CONCRETE_POWDER},
            {Material.PINK_CONCRETE_POWDER, Material.MAGENTA_CONCRETE_POWDER}};
    private final LobbySystem plugin;
    private final Map<Game, Round> rounds = new EnumMap<>(Game.class);
    /** Spieler → Spiel (wartend oder spielend) */
    private final Map<UUID, Game> of = new HashMap<>();

    public MiniGameManager(LobbySystem plugin) {
        this.plugin = plugin;
        for (Game g : Game.values()) rounds.put(g, new Round(g));
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2L, 2L);
    }

    private PluginConfig.Minigames cfg() {
        return plugin.configs().cfg().minigames;
    }

    /** Coins für einen Sieg – während eines Minispiel-Events mehr */
    private long winCoins(Game g) {
        return cfg().winCoins * (plugin.events() == null ? 1 : plugin.events().coinFactor(g));
    }

    public Round round(Game g) {
        return rounds.get(g);
    }

    /** Spielt gerade (in der Arena, nicht nur wartend) */
    public boolean playing(Player p) {
        Game g = of.get(p.getUniqueId());
        return g != null && rounds.get(g).players.contains(p.getUniqueId());
    }

    public Game gameOf(Player p) {
        return of.get(p.getUniqueId());
    }

    // ---------------------------------------------------------------- Arena

    private World world() {
        return plugin.duelArenas() != null ? plugin.duelArenas().world() : null;
    }

    private Location center(Game g) {
        World w = world();
        return w == null ? null : new Location(w, 0.5, Y + 1, 600 + g.ordinal() * 150 + 0.5);
    }

    private int radius(Game g) {
        return switch (g) {
            case SUMO -> 6;
            case SNOWBALL -> 14;
            default -> 13;
        };
    }

    private void build(Game g) {
        Location c = center(g);
        if (c == null) return;
        World w = c.getWorld();
        int cx = c.getBlockX(), cz = c.getBlockZ(), r = radius(g);
        for (int x = (cx - r - 2) >> 4; x <= (cx + r + 2) >> 4; x++)
            for (int z = (cz - r - 2) >> 4; z <= (cz + r + 2) >> 4; z++) w.getChunkAt(x, z).load(true);
        // alles leeren
        for (int x = -r - 2; x <= r + 2; x++)
            for (int z = -r - 2; z <= r + 2; z++)
                for (int y = Y - TNT_LAYERS * TNT_GAP - 2; y <= Y + 6; y++) w.getBlockAt(cx + x, y, cz + z).setType(Material.AIR, false);
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double d = Math.sqrt(x * x + z * z);
                switch (g) {
                    case SPLEEF -> {
                        if (d <= r) w.getBlockAt(cx + x, Y, cz + z).setType(Material.SNOW_BLOCK, false);
                    }
                    case TNTRUN -> {
                        if (d <= r) {
                            // mehrere Ebenen übereinander, jede in eigener Farbe
                            for (int layer = 0; layer < TNT_LAYERS; layer++) {
                                Material[] pair = TNT_COLORS[layer % TNT_COLORS.length];
                                w.getBlockAt(cx + x, Y - layer * TNT_GAP, cz + z).setType(pair[(x + z) & 1], false);
                            }
                        }
                    }
                    case SUMO -> {
                        if (d <= r) w.getBlockAt(cx + x, Y, cz + z).setType(d > r - 1 ? Material.RED_TERRACOTTA : d < 1.5 ? Material.WHITE_TERRACOTTA : Material.SMOOTH_STONE, false);
                    }
                    case SNOWBALL -> {
                        w.getBlockAt(cx + x, Y, cz + z).setType(z == 0 ? Material.PACKED_ICE : Material.SNOW_BLOCK, false);
                        boolean edge = Math.abs(x) == r || Math.abs(z) == r;
                        if (edge) for (int y = 1; y <= 4; y++) w.getBlockAt(cx + x, Y + y, cz + z).setType(y == 1 ? Material.SNOW_BLOCK : Material.BARRIER, false);
                    }
                }
            }
        }
        if (g == Game.SNOWBALL) {
            // Deckung: Schneewälle auf beiden Seiten
            int[][] covers = {{-8, -6}, {0, -8}, {8, -6}, {-5, -3}, {5, -3}, {-8, 6}, {0, 8}, {8, 6}, {-5, 3}, {5, 3}};
            for (int[] cv : covers)
                for (int dx = -1; dx <= 1; dx++) {
                    w.getBlockAt(cx + cv[0] + dx, Y + 1, cz + cv[1]).setType(Material.SNOW_BLOCK, false);
                    if (dx == 0) w.getBlockAt(cx + cv[0], Y + 2, cz + cv[1]).setType(Material.SNOW_BLOCK, false);
                }
        }
        // Spleef/TNT-Run: Glasrand gegen versehentliches Runterfallen beim Spawn ist nicht nötig – Spawn ist innen
    }

    private Location spawn(Game g, int i, int n, int teamIdx) {
        Location c = center(g);
        if (g == Game.SNOWBALL) {
            int side = teamIdx == 0 ? -1 : 1;
            int perTeam = Math.max(1, (n + 1) / 2);
            double x = -8 + 16.0 * (perTeam == 1 ? 0.5 : (double) (i / 2) / (perTeam - 1));
            Location l = c.clone().add(x, 0, side * 11);
            l.setYaw(side < 0 ? 0 : 180);
            return l;
        }
        double rr = Math.max(2, radius(g) - (g == Game.SUMO ? 3 : 4));
        double ang = 2 * Math.PI * i / Math.max(1, n);
        Location l = c.clone().add(Math.cos(ang) * rr, 0, Math.sin(ang) * rr);
        l.setDirection(c.toVector().subtract(l.toVector()).setY(0));
        return l;
    }

    // ---------------------------------------------------------------- Beitreten / Verlassen

    public void join(Player p, Game g) {
        if (!cfg().enabled) return;
        if (busy(p)) {
            plugin.configs().send(p, "mg_busy");
            return;
        }
        Game cur = of.get(p.getUniqueId());
        if (cur == g && !playing(p)) {
            leave(p);
            return;
        }
        if (cur != null) leave(p);
        Round r = rounds.get(g);
        if (r.waiting.size() >= cfg().maxPlayers) {
            plugin.configs().send(p, "mg_full");
            return;
        }
        r.waiting.add(p.getUniqueId());
        of.put(p.getUniqueId(), g);
        plugin.configs().send(p, r.state == State.RUNNING || r.state == State.ENDING ? "mg_join_next" : "mg_join",
                "game", g.title, "count", Integer.toString(r.waiting.size()), "min", Integer.toString(cfg().minPlayers));
    }

    private boolean busy(Player p) {
        var c = plugin.combat();
        if (c != null && (c.fighting(p) || c.kits().editing(p) || c.watching(p))) return true;
        if (plugin.tutorial() != null && plugin.tutorial().active(p)) return true;
        return plugin.lobby().isBuilding(p);
    }

    public void leave(Player p) {
        Game g = of.remove(p.getUniqueId());
        if (g == null) {
            plugin.configs().send(p, "mg_not_in");
            return;
        }
        Round r = rounds.get(g);
        r.waiting.remove(p.getUniqueId());
        if (r.players.remove(p.getUniqueId())) {
            boolean wasAlive = r.alive.remove(p.getUniqueId());
            backToLobby(p);
            if (wasAlive) {
                broadcast(r, "mg_out", "name", p.getName(), "left", Integer.toString(r.alive.size()));
                checkEnd(r);
            }
        }
        plugin.configs().send(p, "mg_left", "game", g.title);
    }

    private void backToLobby(Player p) {
        p.getInventory().clear();
        p.setGameMode(plugin.lobby().gameMode());
        p.setFireTicks(0);
        p.setFallDistance(0);
        var max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        p.setHealth(max != null ? max.getValue() : 20);
        plugin.lobby().teleportSpawn(p, false);
        plugin.lobby().giveHotbar(p);
        plugin.cosmetics().apply(p);
        plugin.lobby().applyDoubleJump(p, plugin.data().get(p));
    }

    // ---------------------------------------------------------------- Ablauf

    private void second() {
        for (Round r : rounds.values()) {
            r.waiting.removeIf(id -> Bukkit.getPlayer(id) == null);
            switch (r.state) {
                case WAITING -> {
                    if (r.waiting.size() >= Math.max(2, cfg().minPlayers)) {
                        r.state = State.COUNTDOWN;
                        r.countdown = Math.max(5, cfg().countdown);
                        announce(r);
                    }
                    for (UUID id : r.waiting) {
                        Player p = Bukkit.getPlayer(id);
                        if (p != null) p.sendActionBar(Text.parse(r.game.title + " <dark_gray>·</dark_gray> <gray>Warte auf Spieler <white>"
                                + r.waiting.size() + "/" + Math.max(2, cfg().minPlayers) + " <dark_gray>·</dark_gray> <red>/mg leave"));
                    }
                }
                case COUNTDOWN -> {
                    if (r.waiting.size() < Math.max(2, cfg().minPlayers)) {
                        r.state = State.WAITING;
                        break;
                    }
                    if (r.waiting.size() >= cfg().maxPlayers && r.countdown > 5) r.countdown = 5;
                    for (UUID id : r.waiting) {
                        Player p = Bukkit.getPlayer(id);
                        if (p == null) continue;
                        p.sendActionBar(Text.parse(r.game.title + " <dark_gray>·</dark_gray> <gray>Start in <white>" + r.countdown + "s <dark_gray>·</dark_gray> <gray>"
                                + r.waiting.size() + " Spieler"));
                        if (r.countdown <= 5) {
                            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1f);
                            p.showTitle(Title.title(Text.parse("<yellow><b>" + r.countdown + "</b>"), Text.parse(r.game.title + " <gray>startet gleich!"),
                                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1000), Duration.ofMillis(200))));
                        }
                        if (r.countdown == 10 && cfg().announce)
                            for (Player o : Bukkit.getOnlinePlayers())
                                if (!of.containsKey(o.getUniqueId())) plugin.configs().send(o, "mg_announce_soon", "game", r.game.title, "id", r.game.id);
                    }
                    if (--r.countdown <= 0) start(r);
                }
                case RUNNING -> {
                    r.ticks++;
                    if (r.game == Game.SNOWBALL && r.ticks % 2 == 0) refillSnowballs(r);
                    if (r.ticks >= cfg().timeLimitSeconds) end(r, null);
                }
                default -> {
                }
            }
        }
    }

    private void start(Round r) {
        if (world() == null) {
            r.state = State.WAITING;
            return;
        }
        build(r.game);
        if (plugin.combat() != null) plugin.combat().ensurePvp(world());
        r.players.clear();
        r.alive.clear();
        r.team.clear();
        r.lives.clear();
        r.crumbling.clear();
        r.ticks = 0;
        List<Player> ps = new ArrayList<>();
        for (UUID id : new ArrayList<>(r.waiting)) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || busy(p)) {
                r.waiting.remove(id);
                of.remove(id);
                continue;
            }
            if (ps.size() >= cfg().maxPlayers) break;
            ps.add(p);
        }
        if (ps.size() < 2) {
            r.state = State.WAITING;
            return;
        }
        for (Player p : ps) r.waiting.remove(p.getUniqueId());
        r.state = State.RUNNING;
        java.util.Collections.shuffle(ps);
        for (int i = 0; i < ps.size(); i++) {
            Player p = ps.get(i);
            UUID id = p.getUniqueId();
            r.players.add(id);
            r.alive.add(id);
            int teamIdx = i % 2;
            if (r.game == Game.SNOWBALL) {
                r.team.put(id, teamIdx);
                r.lives.put(id, Math.max(1, cfg().snowballLives));
            }
            if (plugin.parkour() != null) plugin.parkour().stop(p, false);
            if (plugin.duelQueue() != null) plugin.duelQueue().remove(p, false);
            if (p.isInsideVehicle()) p.leaveVehicle();
            p.eject();
            plugin.cosmetics().clear(p);
            p.closeInventory();
            p.getInventory().clear();
            p.setAllowFlight(false);
            p.setFlying(false);
            p.setGameMode(r.game == Game.SPLEEF ? GameMode.SURVIVAL : GameMode.ADVENTURE);
            var max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            p.setHealth(max != null ? max.getValue() : 20);
            p.setFoodLevel(20);
            p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
            giveItems(r, p);
            p.teleportAsync(spawn(r.game, i, ps.size(), teamIdx));
            p.showTitle(Title.title(Text.parse(r.game.title), Text.parse("<gray>" + r.game.hint),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2500), Duration.ofMillis(400))));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.4f, 1.6f);
        }
        // Schutzzeit: in den ersten 3 s bricht nichts (Spleef/TNT-Run) bzw. kein Schubsen
        r.ticks = -3;
    }

    /** Countdown beginnt: Wartende bekommen Titel + Ton, alle anderen eine klickbare Einladung */
    private void announce(Round r) {
        for (UUID id : r.waiting) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            p.showTitle(Title.title(Text.parse(r.game.title), Text.parse("<gray>startet in <white>" + r.countdown + "s</white><gray>!"),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2000), Duration.ofMillis(400))));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
            plugin.configs().send(p, "mg_starting", "game", r.game.title, "seconds", Integer.toString(r.countdown));
        }
        if (!cfg().announce) return;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (of.containsKey(o.getUniqueId())) continue;
            plugin.configs().send(o, "mg_announce", "game", r.game.title, "seconds", Integer.toString(r.countdown),
                    "count", Integer.toString(r.waiting.size()), "id", r.game.id);
        }
    }

    private void giveItems(Round r, Player p) {
        var inv = p.getInventory();
        switch (r.game) {
            case SPLEEF -> inv.setItem(0, new ItemBuilder(Material.DIAMOND_SHOVEL).name("<aqua>Spleef-Schaufel").glow(true).build());
            case SNOWBALL -> {
                int team = r.team.getOrDefault(p.getUniqueId(), 0);
                Color col = team == 0 ? Color.fromRGB(220, 40, 40) : Color.fromRGB(40, 90, 230);
                for (Material m : new Material[]{Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS}) {
                    ItemStack it = new ItemStack(m);
                    if (it.getItemMeta() instanceof LeatherArmorMeta lm) {
                        lm.setColor(col);
                        it.setItemMeta(lm);
                    }
                    switch (m) {
                        case LEATHER_HELMET -> inv.setHelmet(it);
                        case LEATHER_CHESTPLATE -> inv.setChestplate(it);
                        case LEATHER_LEGGINGS -> inv.setLeggings(it);
                        default -> inv.setBoots(it);
                    }
                }
                inv.setItem(0, new ItemStack(Material.SNOWBALL, 16));
                plugin.configs().send(p, "mg_team", "team", team == 0 ? "<red>Rot" : "<blue>Blau");
            }
            case SUMO -> {
                ItemStack stick = new ItemBuilder(Material.STICK).name("<gold>Sumo-Stock").build();
                stick.addUnsafeEnchantment(Enchantment.KNOCKBACK, 1);
                inv.setItem(0, stick);
            }
            default -> {
            }
        }
    }

    private void refillSnowballs(Round r) {
        for (UUID id : r.alive) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            int have = 0;
            for (ItemStack it : p.getInventory().getContents()) if (it != null && it.getType() == Material.SNOWBALL) have += it.getAmount();
            if (have < 16) p.getInventory().addItem(new ItemStack(Material.SNOWBALL, Math.min(2, 16 - have)));
            p.sendActionBar(Text.parse("<gray>Leben: " + "<red>❤</red>".repeat(r.lives.getOrDefault(id, 0))
                    + " <dark_gray>·</dark_gray> " + teamStatus(r)));
        }
    }

    private String teamStatus(Round r) {
        int red = 0, blue = 0;
        for (UUID id : r.alive) if (r.team.getOrDefault(id, 0) == 0) red++; else blue++;
        return "<red>Rot " + red + "</red> <dark_gray>vs</dark_gray> <blue>Blau " + blue + "</blue>";
    }

    /** alle 2 Ticks: Rausfallen prüfen, TNT-Run-Boden zerbröseln lassen */
    private void tick() {
        for (Round r : rounds.values()) {
            if (r.state != State.RUNNING) continue;
            Location c = center(r.game);
            if (c == null) continue;
            int outY = switch (r.game) {
                case TNTRUN -> Y - (TNT_LAYERS - 1) * TNT_GAP - 5;
                case SUMO -> Y - 2;
                default -> Y - 3;
            };
            for (UUID id : new ArrayList<>(r.alive)) {
                Player p = Bukkit.getPlayer(id);
                if (p == null) continue;
                if (!p.getWorld().equals(c.getWorld())) continue;
                if (p.getLocation().getY() < outY) {
                    eliminate(r, p);
                    continue;
                }
                if (r.game == Game.TNTRUN && r.ticks >= 0) {
                    // Block unter den Füßen (auch an Kanten) markieren
                    Location l = p.getLocation();
                    for (double dx : new double[]{-0.3, 0.3})
                        for (double dz : new double[]{-0.3, 0.3}) {
                            Block b = l.clone().add(dx, -0.2, dz).getBlock();
                            if (!b.getType().isAir() && b.getY() < Y + 1) r.crumbling.putIfAbsent(b, 0);
                        }
                }
            }
            if (r.game == Game.TNTRUN && !r.crumbling.isEmpty()) {
                var it = r.crumbling.entrySet().iterator();
                while (it.hasNext()) {
                    var e = it.next();
                    int t = e.getValue() + 1;
                    if (t >= 4) {
                        Block b = e.getKey();
                        b.getWorld().spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 6, 0.3, 0.3, 0.3, b.getBlockData());
                        b.setType(Material.AIR, false);
                        it.remove();
                    } else e.setValue(t);
                }
            }
        }
    }

    private void eliminate(Round r, Player p) {
        if (!r.alive.remove(p.getUniqueId())) return;
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        Location c = center(r.game);
        if (c != null) p.teleport(c.clone().add(0, 10, 0));
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1f);
        broadcast(r, "mg_out", "name", p.getName(), "left", Integer.toString(r.alive.size()));
        plugin.gameStats().addStatsFor(r.game.id, p.getUniqueId(), p.getName(), 0, 0, 1, 1);
        checkEnd(r);
    }

    private void checkEnd(Round r) {
        if (r.state != State.RUNNING) return;
        if (r.game == Game.SNOWBALL) {
            Set<Integer> teams = new HashSet<>();
            for (UUID id : r.alive) teams.add(r.team.getOrDefault(id, 0));
            if (teams.size() <= 1) end(r, teams.isEmpty() ? null : teams.iterator().next());
        } else if (r.alive.size() <= 1) end(r, null);
    }

    /** Runde beenden; winnerTeam nur bei Schneeballschlacht */
    private void end(Round r, Integer winnerTeam) {
        if (r.state != State.RUNNING) return;
        r.state = State.ENDING;
        List<UUID> winners = new ArrayList<>();
        if (r.game == Game.SNOWBALL && winnerTeam != null) {
            for (UUID id : r.players) if (r.team.getOrDefault(id, -1).equals(winnerTeam)) winners.add(id);
        } else if (r.alive.size() == 1) winners.addAll(r.alive);
        List<String> names = new ArrayList<>();
        for (UUID id : winners) {
            Player w = Bukkit.getPlayer(id);
            if (w == null) continue;
            names.add(w.getName());
            plugin.coins().change(id, winCoins(r.game), "minigame");
            plugin.levels().addXp(w, cfg().winXp);
            // Gewinner der Schneeballschlacht, die noch leben: Runde zählen (Ausgeschiedene sind schon gezählt)
            plugin.gameStats().addStatsFor(r.game.id, id, w.getName(), 1, 0, 0, r.alive.contains(id) ? 1 : 0);
        }
        for (UUID id : r.alive) {
            if (winners.contains(id)) continue;
            Player p = Bukkit.getPlayer(id);
            if (p != null) plugin.gameStats().addStatsFor(r.game.id, id, p.getName(), 0, 0, 0, 1);
        }
        String winText = names.isEmpty() ? "<gray>Unentschieden" : "<green>" + String.join(", ", names);
        for (UUID id : r.players) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            boolean won = winners.contains(id);
            p.showTitle(Title.title(Text.parse(won ? "<gold><b>ɢᴇᴡᴏɴɴᴇɴ!</b>" : "<gray>Runde vorbei"), Text.parse("<gray>Sieger: " + winText),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2500), Duration.ofMillis(400))));
            if (won) {
                plugin.configs().send(p, "mg_win", "game", r.game.title, "coins", Long.toString(winCoins(r.game)));
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
            }
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (UUID id : new ArrayList<>(r.players)) {
                Player p = Bukkit.getPlayer(id);
                // wer nicht wieder in der Warteschlange ist, verlässt das Spiel
                if (of.get(id) == r.game && !r.waiting.contains(id)) of.remove(id);
                if (p != null) backToLobby(p);
            }
            r.players.clear();
            r.alive.clear();
            r.crumbling.clear();
            r.state = State.WAITING;
        }, 60L);
    }

    private void broadcast(Round r, String key, String... ph) {
        for (UUID id : r.players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) plugin.configs().send(p, key, ph);
        }
    }

    public void shutdown() {
        for (Round r : rounds.values()) {
            for (UUID id : r.players) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) backToLobby(p);
            }
            r.players.clear();
            r.alive.clear();
            r.waiting.clear();
        }
        of.clear();
    }

    // ---------------------------------------------------------------- Events

    /** Vom Lobby-Schutz gefragt: Sumo-Schubsen & Schneebälle erlaubt (ohne echten Schaden) */
    public boolean allows(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return false;
        Game g = of.get(victim.getUniqueId());
        if (g == null) return false;
        Round r = rounds.get(g);
        if (r.state != State.RUNNING || r.ticks < 0 || !r.alive.contains(victim.getUniqueId())) return false;
        if (!(event instanceof EntityDamageByEntityEvent by)) return false;
        Player att = by.getDamager() instanceof Player p ? p
                : by.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player p ? p : null;
        if (att == null || !r.alive.contains(att.getUniqueId())) return false;
        if (g == Game.SUMO || g == Game.SNOWBALL) {
            if (g == Game.SNOWBALL && r.team.get(att.getUniqueId()).equals(r.team.get(victim.getUniqueId()))) return false;
            event.setDamage(0);   // nur Rückstoß
            return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSnowball(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball sb) || !(sb.getShooter() instanceof Player shooter)) return;
        if (!(event.getHitEntity() instanceof Player victim)) return;
        if (of.get(shooter.getUniqueId()) != Game.SNOWBALL || of.get(victim.getUniqueId()) != Game.SNOWBALL) return;
        Round r = rounds.get(Game.SNOWBALL);
        if (r.state != State.RUNNING || r.ticks < 0 || !r.alive.contains(victim.getUniqueId()) || !r.alive.contains(shooter.getUniqueId())) return;
        if (r.team.get(shooter.getUniqueId()).equals(r.team.get(victim.getUniqueId()))) return;
        int left = r.lives.merge(victim.getUniqueId(), -1, Integer::sum);
        victim.getWorld().spawnParticle(Particle.ITEM_SNOWBALL, victim.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.1);
        shooter.playSound(shooter.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.6f, 1.4f);
        if (left <= 0) {
            plugin.gameStats().addStatsFor(Game.SNOWBALL.id, shooter.getUniqueId(), shooter.getName(), 0, 1, 0, 0);
            eliminate(r, victim);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBlockDamage(BlockDamageEvent event) {
        Player p = event.getPlayer();
        if (of.get(p.getUniqueId()) != Game.SPLEEF) return;
        Round r = rounds.get(Game.SPLEEF);
        if (r.state == State.RUNNING && r.ticks >= 0 && r.alive.contains(p.getUniqueId()) && event.getBlock().getType() == Material.SNOW_BLOCK)
            event.setInstaBreak(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent event) {
        Player p = event.getPlayer();
        Game g = of.get(p.getUniqueId());
        if (g == null || !playing(p)) return;
        Round r = rounds.get(g);
        boolean ok = g == Game.SPLEEF && r.state == State.RUNNING && r.ticks >= 0 && r.alive.contains(p.getUniqueId())
                && event.getBlock().getType() == Material.SNOW_BLOCK && event.getBlock().getY() == Y;
        if (!ok) {
            event.setCancelled(true);
            return;
        }
        event.setDropItems(false);
        event.setExpToDrop(0);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent event) {
        if (playing(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrop(PlayerDropItemEvent event) {
        if (playing(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        Game g = of.remove(p.getUniqueId());
        if (g == null) return;
        Round r = rounds.get(g);
        r.waiting.remove(p.getUniqueId());
        if (r.players.remove(p.getUniqueId())) {
            p.getInventory().clear();
            p.setGameMode(plugin.lobby().gameMode());
            if (r.alive.remove(p.getUniqueId())) {
                broadcast(r, "mg_out", "name", p.getName(), "left", Integer.toString(r.alive.size()));
                checkEnd(r);
            }
        }
    }

    // ---------------------------------------------------------------- Befehl /minigame

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        if (args.length == 0) {
            Game direct = Game.of(label);   // /spleef, /tntrun, /sumo
            if (direct != null) join(p, direct);
            else new MiniGameMenu(plugin, p).open();
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("leave") || sub.equals("verlassen")) {
            leave(p);
            return true;
        }
        Game g = Game.of(sub.equals("join") && args.length > 1 ? args[1] : sub);
        if (g == null) new MiniGameMenu(plugin, p).open();
        else join(p, g);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.add("leave");
            for (Game g : Game.values()) out.add(g.id);
            out.removeIf(s -> !s.startsWith(args[0].toLowerCase(Locale.ROOT)));
        }
        return out;
    }
}
