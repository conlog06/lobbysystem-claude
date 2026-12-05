package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.storage.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Cookie Clicker zum Leveln: Kekse klicken, Upgrades kaufen (passive Produktion),
 * gebackene Kekse geben Lobby-XP, Kekse lassen sich (begrenzt) in Coins tauschen.
 */
public final class CookieManager {

    public enum Upgrade {
        CURSOR("Cursor", Material.ARROW, 15, 0, 1, "+1 Keks pro Klick"),
        GRANDMA("Oma", Material.CAKE, 100, 1, 0, "+1 Keks/Sekunde"),
        FARM("Keksfarm", Material.WHEAT, 1_100, 8, 0, "+8 Kekse/Sekunde"),
        MINE("Keksmine", Material.IRON_PICKAXE, 12_000, 47, 0, "+47 Kekse/Sekunde"),
        FACTORY("Fabrik", Material.FURNACE, 130_000, 260, 0, "+260 Kekse/Sekunde"),
        BANK("Bank", Material.GOLD_BLOCK, 1_400_000, 1_400, 0, "+1.400 Kekse/Sekunde"),
        TEMPLE("Tempel", Material.ENCHANTING_TABLE, 20_000_000, 7_800, 0, "+7.800 Kekse/Sekunde"),
        MOLD("Goldene Backform", Material.GOLDEN_CARROT, 5_000, 0, 0, "×2 Kekse pro Klick (max. 10)");

        public final String label;
        public final Material icon;
        public final long baseCost;
        public final long perSecond;
        public final long perClick;
        public final String description;

        Upgrade(String label, Material icon, long baseCost, long perSecond, long perClick, String description) {
            this.label = label;
            this.icon = icon;
            this.baseCost = baseCost;
            this.perSecond = perSecond;
            this.perClick = perClick;
            this.description = description;
        }

        public String key() {
            return name().toLowerCase();
        }

        public int max() {
            return this == MOLD ? 10 : 1000;
        }
    }

    private final LobbySystem plugin;
    private final Map<UUID, long[]> clickWindow = new HashMap<>();

    public CookieManager(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.CookieClicker cfg() {
        return plugin.configs().cfg().cookieClicker;
    }

    public long owned(PlayerData d, Upgrade u) {
        return d.cookie(u.key());
    }

    public double cost(PlayerData d, Upgrade u, int amount) {
        double total = 0;
        long owned = owned(d, u);
        double base = u == Upgrade.MOLD ? u.baseCost * Math.pow(10, owned) : u.baseCost * Math.pow(1.15, owned);
        for (int i = 0; i < amount; i++) {
            total += base;
            base *= u == Upgrade.MOLD ? 10 : 1.15;
        }
        return Math.ceil(total);
    }

    /** /cookie info – Werte aus Upgrade-Daten (funktioniert auch für Offline-Spieler). */
    public String[] info(java.util.function.ToLongFunction<String> data, double cookies) {
        long base = 1 + data.applyAsLong(Upgrade.CURSOR.key());
        boolean kek = data.applyAsLong("kekrank") == 1;
        double boost = kek ? 1 + Math.max(0, cfg().kekBoost) : 1;
        long click = Math.round(base * (1L << Math.min(10, data.applyAsLong(Upgrade.MOLD.key()))) * boost);
        long sec = 0, upgrades = 0;
        for (Upgrade u : Upgrade.values()) {
            sec += u.perSecond * data.applyAsLong(u.key());
            upgrades += data.applyAsLong(u.key());
        }
        return new String[]{format(cookies), format(click), format(Math.round(sec * boost)), format(data.applyAsLong("baked")),
                Long.toString(upgrades), kek ? "<gradient:#f6d365:#fda085><b>ᴋᴇᴋ</b></gradient>" : "<dark_gray>✘"};
    }

    public long perClick(PlayerData d) {
        long base = 1 + owned(d, Upgrade.CURSOR);
        return boosted(d, base * (1L << Math.min(10, owned(d, Upgrade.MOLD))));
    }

    public long perSecond(PlayerData d) {
        long sum = 0;
        for (Upgrade u : Upgrade.values()) sum += u.perSecond * owned(d, u);
        return boosted(d, sum);
    }

    /** Kek-Rang: +25 % (config kekBoost) auf alles. */
    private long boosted(PlayerData d, long value) {
        return d.cookie("kekrank") == 1 ? Math.round(value * (1 + Math.max(0, cfg().kekBoost))) : value;
    }

    // ---------------------------------------------------------------- Kek-Rang

    /** Im Cookie Clicker freigeschaltet (unabhängig von Permissions). */
    public boolean hasKekFlag(Player p) {
        PlayerData d = plugin.data().cached(p.getUniqueId()).orElse(null);
        return d != null && d.cookie("kekrank") == 1;
    }

    public boolean hasKek(Player p) {
        return hasKekFlag(p) || p.hasPermission(de.crafterteam.lobbysystem.config.ConfigManager.Rank.KEK_PERMISSION);
    }

    /** @return true = freigeschaltet, false = zu wenig Kekse oder schon Kek */
    public boolean unlockKek(Player p) {
        PlayerData d = plugin.data().get(p);
        if (d.cookie("kekrank") == 1) return false;
        long cost = cfg().kekRankCookies;
        synchronized (d) {
            if (d.cookies() < cost) return false;
            d.cookies(d.cookies() - cost);
        }
        d.cookie("kekrank", 1);
        plugin.data().save(d);
        String cmd = cfg().kekRankCommand;
        if (cmd != null && !cmd.isBlank() && Bukkit.getPluginManager().getPlugin("LuckPerms") != null) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("{player}", p.getName()));
        }
        plugin.sidebar().requestTeams();
        return true;
    }

    /** @return gebackene Kekse dieses Klicks (0 = Anti-Autoklicker hat geblockt), negativ = kritisch */
    public long click(Player p) {
        long now = System.currentTimeMillis();
        long[] w = clickWindow.computeIfAbsent(p.getUniqueId(), k -> new long[]{now, 0});
        if (now - w[0] > 1000) {
            w[0] = now;
            w[1] = 0;
        }
        if (++w[1] > 20) return 0; // max. 20 Klicks pro Sekunde
        if (blockedUntil.getOrDefault(p.getUniqueId(), 0L) > now) return 0;
        if (cfg().antiAutoclicker && autoclicker(p, now)) return 0;
        if (plugin.afk() != null) plugin.afk().active(p);
        PlayerData d = plugin.data().get(p);
        long amount = perClick(d);
        boolean crit = Math.random() * 100 < cfg().critChance;
        if (crit) amount *= Math.max(1, cfg().critMultiplier);
        bake(p, d, amount);
        clickXp(p, d);
        return crit ? -amount : amount;
    }

    /** XP NUR für selbst geklickte Kekse: 1 XP pro X Klicks (unabhängig von Upgrades). */
    private void clickXp(Player p, PlayerData d) {
        long per = Math.max(1, cfg().clicksPerXp);
        long pool = d.cookie("clickpool") + 1;
        d.cookie("clickpool", pool % per);
        if (pool >= per) plugin.levels().addXp(p, 1);
    }

    /** XP für einen selbst angeklickten goldenen Keks. */
    public void goldenXp(Player p) {
        if (cfg().goldenXp > 0) plugin.levels().addXp(p, cfg().goldenXp);
    }

    // ---------------------------------------------------------------- Anti-Autoklicker

    private final Map<UUID, long[]> intervals = new HashMap<>();
    private final Map<UUID, Long> lastClick = new HashMap<>();
    private final Map<UUID, Long> blockedUntil = new HashMap<>();

    /** Zu gleichmäßige Klick-Abstände (Makro/Autoklicker) → 60 Sekunden gesperrt. */
    private boolean autoclicker(Player p, long now) {
        UUID id = p.getUniqueId();
        Long last = lastClick.put(id, now);
        if (last == null) return false;
        long diff = now - last;
        if (diff > 1000) {
            intervals.remove(id);
            return false;
        }
        long[] buf = intervals.computeIfAbsent(id, k -> new long[31]); // [0] = Anzahl, Rest = Ring
        int n = (int) buf[0];
        buf[1 + (n % 30)] = diff;
        buf[0] = n + 1;
        if (n + 1 < 30) return false;
        double mean = 0;
        for (int i = 1; i <= 30; i++) mean += buf[i];
        mean /= 30;
        double var = 0;
        for (int i = 1; i <= 30; i++) var += (buf[i] - mean) * (buf[i] - mean);
        double sd = Math.sqrt(var / 30);
        if (mean < 250 && sd < 8) {
            blockedUntil.put(id, now + 60_000L);
            intervals.remove(id);
            plugin.configs().send(p, "cookie_autoclicker");
            plugin.getLogger().info("Cookie Clicker: Autoklicker-Verdacht bei " + p.getName()
                    + String.format(" (Ø %.0f ms, σ %.1f ms)", mean, sd));
            return true;
        }
        return false;
    }

    /** Kekse gutschreiben + Statistik (gibt KEINE XP – XP nur für eigene Klicks). */
    public void bake(Player p, PlayerData d, double amount) {
        if (amount <= 0) return;
        d.addCookies(amount);
        d.cookie("baked", d.cookie("baked") + (long) amount);
    }

    public boolean buy(Player p, Upgrade u, int amount) {
        PlayerData d = plugin.data().get(p);
        amount = (int) Math.min(amount, u.max() - owned(d, u));
        if (amount <= 0) return false;
        double cost = cost(d, u, amount);
        synchronized (d) {
            if (d.cookies() < cost) return false;
            d.cookies(d.cookies() - cost);
        }
        d.cookie(u.key(), owned(d, u) + amount);
        return true;
    }

    /** Kekse in Coins tauschen (mit Tageslimit). @return [Kekse, Coins] oder null */
    public long[] sell(Player p) {
        long rate = cfg().cookiesPerCoin;
        if (rate <= 0) return null;
        PlayerData d = plugin.data().get(p);
        long today = Long.parseLong(LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE));
        if (d.cookie("day") != today) {
            d.cookie("day", today);
            d.cookie("sold", 0);
        }
        long left = cfg().maxCoinsPerDay - d.cookie("sold");
        long coins = Math.min(left, (long) (d.cookies() / rate));
        if (coins <= 0) return new long[]{0, 0};
        long cookies = coins * rate;
        d.cookies(d.cookies() - cookies);
        d.cookie("sold", d.cookie("sold") + coins);
        plugin.coins().change(p.getUniqueId(), coins, "cookie_sell");
        return new long[]{cookies, coins};
    }

    /** Jede Sekunde: passive Produktion für alle Online-Spieler. */
    public void second() {
        if (!cfg().enabled) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerData d = plugin.data().get(p);
            long ps = perSecond(d);
            if (ps <= 0) continue;
            // Anti-AFK: keine passive Produktion für inaktive Spieler
            if (plugin.afk() != null && plugin.configs().cfg().afk.pauseCookies && plugin.afk().isAfk(p)) continue;
            bake(p, d, ps);
        }
    }

    public void quit(UUID id) {
        clickWindow.remove(id);
        intervals.remove(id);
        lastClick.remove(id);
        blockedUntil.remove(id);
    }

    public static String format(double v) {
        if (v >= 1e12) return String.format(java.util.Locale.GERMANY, "%.2f Bio.", v / 1e12);
        if (v >= 1e9) return String.format(java.util.Locale.GERMANY, "%.2f Mrd.", v / 1e9);
        if (v >= 1e6) return String.format(java.util.Locale.GERMANY, "%.2f Mio.", v / 1e6);
        return String.format(java.util.Locale.GERMANY, "%,d", (long) v);
    }
}
