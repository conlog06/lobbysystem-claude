package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.util.Text;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Duell-Turnier (K.-o.-System): Anmeldephase mit Bossbar, dann Runde für Runde,
 * ungerade Anzahl → Freilos. Sieger bekommt Coins + Ankündigung.
 */
public final class DuelTournament {

    private final LobbySystem plugin;
    private final Set<UUID> signups = new LinkedHashSet<>();
    private List<UUID> remaining = new ArrayList<>();
    private final List<UUID[]> pending = new ArrayList<>();
    private final List<UUID> advancing = new ArrayList<>();
    private int running;
    private int round;
    private String kit;
    private boolean signupPhase, active;
    private BukkitTask task;
    private BossBar bar;

    public DuelTournament(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.Tournament cfg() {
        return plugin.configs().cfg().duels.tournament;
    }

    public boolean signupOpen() {
        return signupPhase;
    }

    public boolean active() {
        return active || signupPhase;
    }

    public boolean joined(Player p) {
        return signups.contains(p.getUniqueId());
    }

    public int signups() {
        return signups.size();
    }

    // ---------------------------------------------------------------- Anmeldung

    public void open(Player starter, String kitId) {
        if (active()) {
            if (starter != null) plugin.configs().send(starter, "tournament_running");
            return;
        }
        var kits = plugin.combat().kits();
        kit = kitId != null && kits.kit(kitId) != null ? kitId : kits.kit(cfg().kit) != null ? cfg().kit : kits.defaultKit();
        signups.clear();
        signupPhase = true;
        round = 0;
        int seconds = Math.max(15, cfg().signupSeconds);
        bar = BossBar.bossBar(Text.parse(""), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showBossBar(bar);
            p.sendMessage(plugin.configs().msg("tournament_open", "kit", kits.kitName(kit), "seconds", Integer.toString(seconds),
                    "prize", Long.toString(cfg().prizeCoins)));
            p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 0.4f, 1.4f);
        }
        int[] left = {seconds};
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            left[0]--;
            bar.name(Text.parse("<gold><b>Duell-Turnier</b></gold> <gray>– Anmeldung noch <white>" + left[0] + "s</white> <dark_gray>·</dark_gray> <yellow>"
                    + signups.size() + " Spieler <dark_gray>·</dark_gray> <gray>/duel turnier join"));
            bar.progress(Math.max(0f, Math.min(1f, left[0] / (float) seconds)));
            if (left[0] == 30 || left[0] == 10)
                for (Player p : Bukkit.getOnlinePlayers())
                    if (!signups.contains(p.getUniqueId())) p.sendMessage(plugin.configs().msg("tournament_reminder", "seconds", Integer.toString(left[0])));
            if (left[0] <= 0) begin();
        }, 20L, 20L);
    }

    public void join(Player p) {
        if (!signupPhase) {
            plugin.configs().send(p, "tournament_closed");
            return;
        }
        if (signups.add(p.getUniqueId())) plugin.configs().send(p, "tournament_joined", "count", Integer.toString(signups.size()));
        else {
            signups.remove(p.getUniqueId());
            plugin.configs().send(p, "tournament_left");
        }
    }

    public void cancel(String reasonKey) {
        if (task != null) task.cancel();
        task = null;
        hideBar();
        for (Player p : Bukkit.getOnlinePlayers()) if (signups.contains(p.getUniqueId()) || reasonKey.equals("tournament_cancelled_admin")) plugin.configs().send(p, reasonKey);
        signups.clear();
        remaining.clear();
        pending.clear();
        advancing.clear();
        signupPhase = false;
        active = false;
    }

    private void hideBar() {
        if (bar == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(bar);
        bar = null;
    }

    // ---------------------------------------------------------------- Ablauf

    private void begin() {
        if (task != null) task.cancel();
        task = null;
        hideBar();
        signupPhase = false;
        signups.removeIf(id -> Bukkit.getPlayer(id) == null);
        if (signups.size() < Math.max(2, cfg().minPlayers)) {
            for (UUID id : signups) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) plugin.configs().send(p, "tournament_too_few", "min", Integer.toString(cfg().minPlayers));
            }
            signups.clear();
            return;
        }
        active = true;
        remaining = new ArrayList<>(signups);
        Collections.shuffle(remaining);
        signups.clear();
        nextRound();
    }

    private void nextRound() {
        remaining.removeIf(id -> Bukkit.getPlayer(id) == null);
        if (remaining.size() <= 1) {
            finish(remaining.isEmpty() ? null : remaining.getFirst());
            return;
        }
        round++;
        advancing.clear();
        pending.clear();
        List<UUID> list = new ArrayList<>(remaining);
        if (list.size() % 2 == 1) {
            UUID bye = list.removeLast();
            advancing.add(bye);
            Player p = Bukkit.getPlayer(bye);
            if (p != null) plugin.configs().send(p, "tournament_bye");
        }
        for (int i = 0; i + 1 < list.size(); i += 2) pending.add(new UUID[]{list.get(i), list.get(i + 1)});
        String label = remaining.size() == 2 ? "Finale" : remaining.size() <= 4 ? "Halbfinale" : "Runde " + round;
        for (UUID id : remaining) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) plugin.configs().send(p, "tournament_round", "round", label, "left", Integer.toString(remaining.size()));
        }
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::startPending, 40L, 20L);
    }

    /** Wartende Paarungen starten, sobald Arenen frei sind */
    private void startPending() {
        while (!pending.isEmpty() && plugin.combat().arenaFree()) {
            UUID[] m = pending.removeFirst();
            Player a = Bukkit.getPlayer(m[0]), b = Bukkit.getPlayer(m[1]);
            if (a == null || b == null) {
                // Kampflos weiter
                if (a != null) advancing.add(m[0]);
                if (b != null) advancing.add(m[1]);
                continue;
            }
            // laufende Sachen (Parkour, Kit-Schmiede, Zuschauen) sauber beenden
            plugin.combat().stopWatching(a, false);
            plugin.combat().stopWatching(b, false);
            if (plugin.combat().kits().editing(a)) plugin.combat().kits().leave(a, false);
            if (plugin.combat().kits().editing(b)) plugin.combat().kits().leave(b, false);
            if (plugin.combat().inPvp(a) || plugin.combat().inPvp(b) || plugin.combat().inDuel(a) || plugin.combat().inDuel(b)
                    || plugin.combat().inMinigame(a) || plugin.combat().inMinigame(b)) {
                pending.add(m);   // später nochmal
                break;
            }
            running++;
            boolean ok = plugin.combat().startMatch(List.of(a), List.of(b), kit, false, 0, 0, winner -> {
                running--;
                if (winner == 0) advancing.add(m[0]);
                else if (winner == 1) advancing.add(m[1]);
                checkRoundDone();
            });
            if (!ok) {
                running--;
                pending.addFirst(m);
                break;
            }
        }
        checkRoundDone();
    }

    private void checkRoundDone() {
        if (!active || !pending.isEmpty() || running > 0) return;
        if (task != null) task.cancel();
        task = null;
        remaining = new ArrayList<>(advancing);
        Bukkit.getScheduler().runTaskLater(plugin, this::nextRound, 60L);
    }

    private void finish(UUID winner) {
        active = false;
        if (task != null) task.cancel();
        task = null;
        if (winner == null) return;
        Player w = Bukkit.getPlayer(winner);
        String name = w != null ? w.getName() : "?";
        plugin.coins().change(winner, cfg().prizeCoins, "tournament");
        plugin.gameStats().addStatsFor("duels_tournament", winner, name, 1, 0, 0, 1);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(plugin.configs().msg("tournament_winner", "name", name, "prize", Long.toString(cfg().prizeCoins)));
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1f);
        }
    }

    public void quit(Player p) {
        signups.remove(p.getUniqueId());
        remaining.remove(p.getUniqueId());
        advancing.remove(p.getUniqueId());
    }
}
