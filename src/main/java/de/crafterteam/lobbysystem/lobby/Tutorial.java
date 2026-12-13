package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.SLoc;
import de.crafterteam.lobbysystem.util.Text;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lobby-Tutorial (/tutorial): Kamerafahrt zu allen wichtigen Orten mit Titel & Erklärung.
 * Startet beim ersten Join automatisch, jederzeit überspringbar, einmalige Coin-Belohnung.
 */
public final class Tutorial implements Listener, TabExecutor {

    private record Step(Location target, String title, String subtitle, List<String> lines) {
    }

    private final class Run {
        final List<Step> steps;
        int index = -1;
        int tick;
        Location camera;
        BukkitTask task;

        Run(List<Step> steps) {
            this.steps = steps;
        }
    }

    private final LobbySystem plugin;
    private final Map<UUID, Run> running = new HashMap<>();

    public Tutorial(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.TutorialCfg cfg() {
        return plugin.configs().cfg().tutorial;
    }

    public boolean active(Player p) {
        return running.containsKey(p.getUniqueId());
    }

    private static Location loc(SLoc s) {
        return s == null ? null : s.toLocation();
    }

    private List<Step> build() {
        var l = plugin.configs().locations();
        Location spawn = loc(l.spawn);
        List<Step> s = new ArrayList<>();
        if (spawn != null) s.add(new Step(spawn, "<gradient:#f7971e:#ffd200><b>Willkommen!</b></gradient>", "<gray>Kurze Tour durch die Lobby",
                List.of("<gray>Deine <white>Hotbar</white><gray>:",
                        " <gold>Kompass</gold> <dark_gray>»</dark_gray> <gray>Navigator – alle Spielmodi",
                        " <gold>Feuerwerksstern</gold> <dark_gray>»</dark_gray> <gray>Minispiele, Duelle, Kisten, Saison-Pass",
                        " <dark_aqua>Totem</dark_aqua> <dark_gray>»</dark_gray> <gray>Freunde, Party & Clan",
                        " <light_purple>Stern</light_purple> <dark_gray>»</dark_gray> <gray>Extras – Hüte, Pets, Partikel, Gadgets",
                        " <green>Dein Kopf</green> <dark_gray>»</dark_gray> <gray>Profil, Einstellungen & Sichtbarkeit")));
        // Spielmodus-NPCs
        Location modes = null;
        for (var e : l.gameNpcs.entrySet()) {
            if (e.getKey().equalsIgnoreCase("parkour")) continue;
            modes = loc(e.getValue());
            if (modes != null) break;
        }
        if (modes != null) s.add(new Step(modes, "<aqua><b>Spielmodi</b>", "<gray>Klick einen NPC an",
                List.of("<gray>Hier stehen die <aqua>Spielmodus-NPCs</aqua><gray>: MissileWars, Zombies, WorldEvolution, Cookies …",
                        "<gray>Rechtsklick auf einen NPC <dark_gray>→</dark_gray> <gray>du wirst verbunden.",
                        "<gray>Alternativ: <gold>Kompass</gold> <gray>in der Hotbar.")));
        Location pk = loc(l.gameNpcs.get("parkour"));
        if (pk != null && plugin.parkour() != null) s.add(new Step(pk, "<#a1c4fd><b>Parkour</b>", "<gray>Schaffst du die Bestzeit?",
                List.of("<gray>Klick den <aqua>Parkour-NPC</aqua><gray>, um den Himmels-Parkour zu starten.",
                        "<gray>Checkpoints speichern deinen Fortschritt, Bestzeiten landen in der Bestenliste.")));
        Location reward = loc(l.reward);
        if (reward != null) s.add(new Step(reward, "<light_purple><b>Tägliche Belohnung</b>", "<gray>Jeden Tag Coins & Lose",
                List.of("<gray>Klick die <light_purple>Hexe</light_purple><gray> jeden Tag für <yellow>Coins</yellow><gray> und <yellow>Lose</yellow><gray>.",
                        "<gray>Je länger deine Login-Serie, desto mehr gibt's!")));
        Location cookie = loc(l.cookie);
        if (cookie != null) s.add(new Step(cookie, "<#dfa579><b>Cookie Clicker</b>", "<gray>Klick den Riesen-Keks",
                List.of("<gray>Backe Kekse, kaufe Upgrades und steig im Level auf.")));
        Location crate = loc(l.crate);
        if (crate != null) s.add(new Step(crate, "<gradient:#b06ab3:#4568dc><b>Kisten</b></gradient>", "<gray>Schlüssel bekommst du beim Spielen",
                List.of("<gray>Öffne hier deine <light_purple>Kisten</light_purple><gray> – Shift-Klick zeigt alle möglichen Gewinne.")));
        if (spawn != null) s.add(new Step(spawn, "<green><b>Los geht's!</b>", "<gray>Viel Spaß auf CrafterTeam",
                List.of("<gray>Noch ein paar Tipps:",
                        " <dark_gray>•</dark_gray> <gray>Rechtsklick auf einen Spieler <dark_gray>→</dark_gray> <gray>Profil, Freund, Duell",
                        " <dark_gray>•</dark_gray> <white>/duel <Spieler></white> <gray>– 1v1 mit eigenem Kit (<white>/duel kit</white><gray>)",
                        " <dark_gray>•</dark_gray> <white>/emote</white> <gray>– Winken, Tanzen, GG …",
                        " <dark_gray>•</dark_gray> <white>/tutorial</white> <gray>– diese Tour nochmal")));
        return s;
    }

    // ---------------------------------------------------------------- Ablauf

    public void start(Player p) {
        if (!cfg().enabled || active(p)) return;
        if (plugin.combat() != null && (plugin.combat().fighting(p) || plugin.combat().kits().editing(p))) return;
        List<Step> steps = build();
        if (steps.isEmpty()) {
            plugin.configs().send(p, "tutorial_unavailable");
            return;
        }
        if (plugin.parkour() != null) plugin.parkour().stop(p, false);
        plugin.cosmetics().clear(p);
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        Run run = new Run(steps);
        running.put(p.getUniqueId(), run);
        next(p, run);
        run.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!p.isOnline()) return;
            run.tick++;
            if (run.camera != null && run.tick % 2 == 0 && p.getLocation().distanceSquared(run.camera) > 0.5) p.teleport(run.camera);
            int left = (Math.max(3, cfg().secondsPerStep) * 20 - run.tick) / 20 + 1;
            p.sendActionBar(Text.parse("<gray>Schritt <white>" + (run.index + 1) + "/" + run.steps.size() + "</white> <dark_gray>·</dark_gray> <gray>weiter in "
                    + left + "s <dark_gray>·</dark_gray> <yellow>Sneak = weiter"));
            if (run.tick >= Math.max(3, cfg().secondsPerStep) * 20) next(p, run);
        }, 1L, 1L);
    }

    private void next(Player p, Run run) {
        run.index++;
        run.tick = 0;
        if (run.index >= run.steps.size()) {
            finish(p, true);
            return;
        }
        Step st = run.steps.get(run.index);
        run.camera = camera(st.target());
        p.teleport(run.camera);
        p.showTitle(Title.title(Text.parse(st.title()), Text.parse(st.subtitle()),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(Math.max(3, cfg().secondsPerStep) * 1000L - 600), Duration.ofMillis(300))));
        p.sendMessage(Text.parse(" "));
        p.sendMessage(Text.parse("<dark_gray>»</dark_gray> " + st.title() + " <dark_gray>(" + (run.index + 1) + "/" + run.steps.size() + ")"));
        for (String line : st.lines()) p.sendMessage(Text.parse(line));
        p.sendMessage(Text.parse("<dark_gray><click:run_command:'/tutorial skip'><hover:show_text:'Tutorial beenden'>[Tutorial überspringen]</hover></click>"));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.4f + run.index * 0.05f);
    }

    /** Kamera schräg über dem Ziel, Blick aufs Ziel. */
    private Location camera(Location target) {
        Location spawn = loc(plugin.configs().locations().spawn);
        Vector dir;
        if (spawn != null && spawn.getWorld() == target.getWorld() && spawn.distanceSquared(target) > 9)
            dir = spawn.toVector().subtract(target.toVector()).setY(0).normalize();
        else dir = target.getDirection().setY(0).normalize().multiply(-1);
        if (!Double.isFinite(dir.getX()) || dir.lengthSquared() < 0.01) dir = new Vector(0, 0, 1);
        Location cam = target.clone().add(dir.multiply(6)).add(0, 3.5, 0);
        Vector look = target.clone().add(0, 1, 0).toVector().subtract(cam.toVector());
        cam.setDirection(look);
        return cam;
    }

    public void skip(Player p) {
        Run run = running.get(p.getUniqueId());
        if (run != null) next(p, run);
    }

    public void finish(Player p, boolean completed) {
        Run run = running.remove(p.getUniqueId());
        if (run == null) return;
        if (run.task != null) run.task.cancel();
        if (!p.isOnline()) return;
        p.setGameMode(plugin.lobby().gameMode());
        p.clearTitle();
        plugin.lobby().teleportSpawn(p, false);
        plugin.lobby().giveHotbar(p);
        plugin.lobby().applyDoubleJump(p, plugin.data().get(p));
        plugin.cosmetics().apply(p);
        PlayerData d = plugin.data().get(p);
        if (completed && d != null && d.extra("tutorial.done") == 0) {
            d.extra("tutorial.done", 1);
            if (cfg().rewardCoins > 0) plugin.coins().change(p.getUniqueId(), cfg().rewardCoins, "tutorial");
            plugin.configs().send(p, "tutorial_done", "coins", Integer.toString(cfg().rewardCoins));
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        }
    }

    /** Beim ersten Join automatisch starten (kurz nach dem Willkommens-Titel). */
    public void firstJoin(Player p) {
        if (!cfg().enabled || !cfg().autoStartFirstJoin) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) start(p);
        }, 60L);
    }

    @EventHandler
    public void onSneak(org.bukkit.event.player.PlayerToggleSneakEvent event) {
        if (event.isSneaking() && active(event.getPlayer())) skip(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        Run run = running.remove(p.getUniqueId());
        if (run == null) return;
        if (run.task != null) run.task.cancel();
        p.setGameMode(plugin.lobby().gameMode());
    }

    public void shutdown() {
        for (UUID id : new ArrayList<>(running.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) finish(p, false);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        if (sub.equals("skip") || sub.equals("stop") || sub.equals("beenden")) {
            if (active(p)) finish(p, false);
            return true;
        }
        if (active(p)) skip(p);
        else start(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length == 1 ? List.of("skip") : List.of();
    }
}
