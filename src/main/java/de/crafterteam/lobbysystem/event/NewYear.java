package de.crafterteam.lobbysystem.event;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.progression.Rewards;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.Text;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.concurrent.ThreadLocalRandom;

/** Silvester: Countdown ab 23:50 Uhr, Feuerwerk um Mitternacht, Neujahrs-Belohnung am 1. Januar (einmal pro Spieler). */
public final class NewYear {

    private final LobbySystem plugin;
    private final EventManager events;
    /** Zielzeit in ms, 0 = kein Countdown */
    private long target;
    private int year;
    private boolean test;
    private long lastShown = -1;
    private BossBar bar;
    private BukkitTask fireworks;

    NewYear(LobbySystem plugin, EventManager events) {
        this.plugin = plugin;
        this.events = events;
    }

    private PluginConfig.NewYearCfg cfg() {
        return plugin.configs().cfg().events.newYear;
    }

    public boolean active() {
        return target != 0 || fireworks != null;
    }

    /** Probelauf: 20 Sekunden, ohne Belohnung */
    boolean test() {
        if (active()) return false;
        begin(System.currentTimeMillis() + 20_000, LocalDate.now(EventManager.ZONE).getYear() + 1, true);
        return true;
    }

    private void begin(long at, int newYear, boolean isTest) {
        target = at;
        year = newYear;
        test = isTest;
        lastShown = -1;
        bar = BossBar.bossBar(Text.parse(""), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
    }

    /** jede Sekunde */
    void second() {
        if (target == 0) {
            if (!cfg().enabled) return;
            ZonedDateTime now = ZonedDateTime.now(EventManager.ZONE);
            if (now.getMonthValue() != 12 || now.getDayOfMonth() != 31) return;
            ZonedDateTime midnight = now.toLocalDate().plusDays(1).atStartOfDay(EventManager.ZONE);
            if (midnight.toEpochSecond() - now.toEpochSecond() > Math.max(1, cfg().countdownMinutes) * 60L) return;
            begin(midnight.toInstant().toEpochMilli(), midnight.getYear(), false);
        }
        long left = (target - System.currentTimeMillis() + 500) / 1000;
        if (left <= 0) {
            target = 0;
            hideBar();
            party();
            return;
        }
        if (left == lastShown) return;
        lastShown = left;
        float total = test ? 20f : Math.max(1, cfg().countdownMinutes) * 60f;
        bar.name(Text.parse("<gradient:#ffd200:#f7971e><b>" + year + "</b></gradient> <gray>in <white>" + String.format("%d:%02d", left / 60, left % 60)));
        bar.progress(Math.max(0f, Math.min(1f, left / total)));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showBossBar(bar);
            if (left <= 10) {
                if (events.free(p)) EventManager.title(p, "<gold><b>" + left + "</b>", "", 900);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.8f + (10 - left) * 0.1f);
            }
        }
    }

    private void party() {
        boolean real = !test;
        plugin.configs().broadcast("event_newyear", "year", Integer.toString(year));
        for (Player p : Bukkit.getOnlinePlayers()) {
            EventManager.title(p, "<gradient:#ffd200:#f7971e><b>" + year + "</b></gradient>", "<white>Frohes neues Jahr!", 5000);
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            if (real) reward(p);
        }
        int[] t = {0};
        int length = (test ? 15 : Math.max(10, cfg().fireworkSeconds)) * 20;
        fireworks = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            t[0] += 10;
            if (t[0] > length) {
                stopFireworks();
                return;
            }
            Location s = events.spawn();
            if (s == null) return;
            var r = ThreadLocalRandom.current();
            for (int i = 0; i < 2; i++) {
                Location l = s.clone().add(r.nextDouble(-22, 22), r.nextDouble(8, 16), r.nextDouble(-22, 22));
                if (l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) plugin.lobby().spawnFirework(l, false);
            }
        }, 0L, 10L);
    }

    /** Belohnung am 1. Januar – auch für Spieler, die später am Tag joinen */
    void reward(Player p) {
        LocalDate d = LocalDate.now(EventManager.ZONE);
        if (!cfg().enabled || d.getDayOfYear() != 1) return;
        PlayerData data = plugin.data().get(p);
        String key = "newyear." + d.getYear();
        if (data == null || data.extra(key) != 0) return;
        data.extra(key, 1);
        Rewards.give(plugin, p, cfg().reward, "new_year", false);
        plugin.configs().send(p, "event_newyear_reward", "reward", Rewards.inline(plugin, cfg().reward));
    }

    private void stopFireworks() {
        if (fireworks != null) fireworks.cancel();
        fireworks = null;
    }

    private void hideBar() {
        if (bar != null) for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(bar);
        bar = null;
    }

    void stop() {
        target = 0;
        hideBar();
        stopFireworks();
    }
}
