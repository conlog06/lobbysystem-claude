package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.storage.PlayerData;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Saison-Pass: Saison-Punkte aus Lobby-XP, Wochen-Challenges und Votes → Stufen mit Belohnungen
 * auf einer kostenlosen und einer Premium-Spur. Neue Saison = neue id in der Config.
 * Gespeichert in PlayerData.extra: s.<id>.sp (Punkte), s.<id>.f / s.<id>.p (abgeholte Stufen als Bitmaske), s.<id>.prem
 */
public final class SeasonManager {

    private final LobbySystem plugin;

    public SeasonManager(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.Season cfg() {
        return plugin.configs().cfg().season;
    }

    private String k(String suffix) {
        return "s." + cfg().id + "." + suffix;
    }

    public boolean running() {
        if (!cfg().enabled) return false;
        try {
            return !LocalDate.now(ZoneId.of("Europe/Berlin")).isAfter(LocalDate.parse(cfg().end));
        } catch (Exception e) {
            return true;
        }
    }

    public long daysLeft() {
        try {
            return Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(ZoneId.of("Europe/Berlin")), LocalDate.parse(cfg().end)));
        } catch (Exception e) {
            return 0;
        }
    }

    public int maxTier() {
        return Math.max(1, Math.min(60, cfg().tiers));
    }

    public long points(PlayerData d) {
        return d.extra(k("sp"));
    }

    public int tier(PlayerData d) {
        return (int) Math.min(maxTier(), points(d) / Math.max(1, cfg().pointsPerTier));
    }

    public boolean premium(Player p) {
        PlayerData d = plugin.data().get(p);
        return d.extra(k("prem")) == 1 || (plugin.configs().perm("season_premium") != null && plugin.configs().has(p, "season_premium"));
    }

    public void addPoints(Player p, long amount) {
        if (!running() || amount <= 0) return;
        PlayerData d = plugin.data().get(p);
        int before = tier(d);
        d.addExtra(k("sp"), amount);
        int after = tier(d);
        if (after > before) {
            plugin.configs().send(p, "season_tier", "tier", Integer.toString(after));
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.8f);
        }
    }

    public boolean claimed(PlayerData d, int tier, boolean premiumTrack) {
        return (d.extra(k(premiumTrack ? "p" : "f")) & (1L << (tier - 1))) != 0;
    }

    public String reward(int tier, boolean premiumTrack) {
        return (premiumTrack ? cfg().premium : cfg().free).getOrDefault(Integer.toString(tier), "");
    }

    /** @return true = abgeholt */
    public boolean claim(Player p, int tier, boolean premiumTrack) {
        PlayerData d = plugin.data().get(p);
        if (tier < 1 || tier > maxTier() || tier > tier(d) || claimed(d, tier, premiumTrack)) return false;
        if (premiumTrack && !premium(p)) return false;
        String reward = reward(tier, premiumTrack);
        String key = k(premiumTrack ? "p" : "f");
        d.extra(key, d.extra(key) | (1L << (tier - 1)));
        Rewards.give(plugin, p, reward, "season");
        plugin.configs().send(p, "season_claimed", "reward", Rewards.inline(plugin, reward));
        return true;
    }

    /** Alle verfügbaren Belohnungen abholen. @return Anzahl */
    public int claimAll(Player p) {
        int count = 0;
        int reached = tier(plugin.data().get(p));
        boolean prem = premium(p);
        for (int t = 1; t <= reached; t++) {
            if (claim(p, t, false)) count++;
            if (prem && claim(p, t, true)) count++;
        }
        return count;
    }

    public boolean buyPremium(Player p) {
        PlayerData d = plugin.data().get(p);
        long cost = cfg().premiumCost;
        if (cost <= 0 || premium(p)) return false;
        Boolean ok = null;
        try {
            ok = plugin.coins().removeCoins(p.getUniqueId(), cost, "season_premium").get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }
        if (ok == null || !ok) return false;
        d.extra(k("prem"), 1);
        plugin.data().save(d);
        return true;
    }
}
