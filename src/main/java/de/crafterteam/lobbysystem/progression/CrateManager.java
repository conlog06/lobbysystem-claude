package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.cosmetics.Cosmetic;
import de.crafterteam.lobbysystem.storage.PlayerData;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Kisten: zufällige Cosmetics nach Seltenheit, doppelte werden in Coins umgewandelt. Schlüssel in extra "key.<id>". */
public final class CrateManager {

    public enum Rarity {
        COMMON("<gray>ɢᴇᴡöʜɴʟɪᴄʜ", Material.LIGHT_GRAY_STAINED_GLASS_PANE),
        RARE("<aqua>ꜱᴇʟᴛᴇɴ", Material.LIGHT_BLUE_STAINED_GLASS_PANE),
        EPIC("<light_purple>ᴇᴘɪꜱᴄʜ", Material.MAGENTA_STAINED_GLASS_PANE),
        LEGENDARY("<gold><b>ʟᴇɢᴇɴᴅäʀ</b>", Material.ORANGE_STAINED_GLASS_PANE);

        public final String label;
        public final Material pane;

        Rarity(String label, Material pane) {
            this.label = label;
            this.pane = pane;
        }
    }

    /** Ergebnis einer Öffnung */
    public record Drop(Cosmetic cosmetic, Rarity rarity, boolean duplicate, long refund, PluginConfig.GameReward game) {
        public String name() {
            return game != null ? game.name : cosmetic.name();
        }
    }

    /** Ein Feld der Animation: Cosmetic oder Spielmodus-Belohnung */
    public record Prize(Cosmetic cosmetic, PluginConfig.GameReward game, Rarity rarity) {
    }

    public static Rarity rarityOf(PluginConfig.GameReward g) {
        try {
            return Rarity.valueOf(g.rarity.toUpperCase(java.util.Locale.ROOT));
        } catch (Exception e) {
            return Rarity.COMMON;
        }
    }

    /** Zufällige Spielmodus-Belohnung in (oder nahe) der Seltenheit */
    public PluginConfig.GameReward randomGame(Rarity rarity) {
        List<PluginConfig.GameReward> all = cfg().gameRewards == null ? List.of() : cfg().gameRewards;
        if (all.isEmpty()) return null;
        List<PluginConfig.GameReward> same = all.stream().filter(g -> rarityOf(g) == rarity).toList();
        List<PluginConfig.GameReward> list = same.isEmpty() ? all : same;
        return list.get(ThreadLocalRandom.current().nextInt(list.size()));
    }

    /** Feld für die Walze (Animation) */
    public Prize randomPrize(Map<Rarity, List<Cosmetic>> pool, PluginConfig.CrateType t) {
        Rarity r = rollRarity(t);
        if (ThreadLocalRandom.current().nextInt(100) < cfg().gameRewardChance) {
            PluginConfig.GameReward g = randomGame(r);
            if (g != null) return new Prize(null, g, rarityOf(g));
        }
        Cosmetic c = random(pool, r);
        return new Prize(c, null, c == null ? r : rarity(c));
    }

    private final LobbySystem plugin;

    public CrateManager(LobbySystem plugin) {
        this.plugin = plugin;
    }

    public PluginConfig.Crates cfg() {
        return plugin.configs().cfg().crates;
    }

    public PluginConfig.CrateType type(String id) {
        for (PluginConfig.CrateType t : cfg().types) if (t.id.equalsIgnoreCase(id)) return t;
        return null;
    }

    public long keys(Player p, String crate) {
        return plugin.data().get(p).extra("key." + crate.toLowerCase());
    }

    public Rarity rarity(Cosmetic c) {
        if (c.price() >= cfg().legendaryFrom) return Rarity.LEGENDARY;
        if (c.price() >= cfg().epicFrom) return Rarity.EPIC;
        if (c.price() >= cfg().rareFrom) return Rarity.RARE;
        return Rarity.COMMON;
    }

    public Map<Rarity, List<Cosmetic>> pool() {
        Map<Rarity, List<Cosmetic>> m = new EnumMap<>(Rarity.class);
        for (Rarity r : Rarity.values()) m.put(r, new ArrayList<>());
        for (Cosmetic.Category cat : Cosmetic.Category.values()) {
            for (Cosmetic c : plugin.cosmetics().list(cat)) if (c.price() > 0) m.get(rarity(c)).add(c);
        }
        return m;
    }

    public Rarity rollRarity(PluginConfig.CrateType t) {
        int[] w = {t.common, t.rare, t.epic, t.legendary};
        int total = 0;
        for (int x : w) total += Math.max(0, x);
        if (total <= 0) return Rarity.COMMON;
        int r = ThreadLocalRandom.current().nextInt(total);
        for (int i = 0; i < w.length; i++) {
            r -= Math.max(0, w[i]);
            if (r < 0) return Rarity.values()[i];
        }
        return Rarity.COMMON;
    }

    /** Zufälliges Cosmetic (für die Animation), möglichst in der Seltenheit. */
    public Cosmetic random(Map<Rarity, List<Cosmetic>> pool, Rarity rarity) {
        List<Cosmetic> list = pool.get(rarity);
        if (list == null || list.isEmpty()) {
            for (Rarity r : Rarity.values()) if (!pool.get(r).isEmpty()) list = pool.get(r);
        }
        if (list == null || list.isEmpty()) return null;
        return list.get(ThreadLocalRandom.current().nextInt(list.size()));
    }

    /** Verbraucht einen Schlüssel und vergibt sofort den Gewinn (Animation zeigt ihn nur). */
    public Drop open(Player p, PluginConfig.CrateType t) {
        PlayerData d = plugin.data().get(p);
        String key = "key." + t.id.toLowerCase();
        if (d.extra(key) <= 0) return null;
        Map<Rarity, List<Cosmetic>> pool = pool();
        Rarity rarity = rollRarity(t);
        // Spielmodus-Belohnung?
        if (ThreadLocalRandom.current().nextInt(100) < cfg().gameRewardChance) {
            PluginConfig.GameReward g = randomGame(rarity);
            if (g != null) {
                d.addExtra(key, -1);
                plugin.data().save(d);
                queueGameCommand(p.getUniqueId(), g.game, g.command);
                return new Drop(null, rarityOf(g), false, 0, g);
            }
        }
        Cosmetic c = random(pool, rarity);
        if (c == null) return null;
        rarity = rarity(c);
        d.addExtra(key, -1);
        boolean dup = plugin.cosmetics().owns(p, c);
        long refund = 0;
        if (dup) {
            refund = switch (rarity) {
                case COMMON -> cfg().refundCommon;
                case RARE -> cfg().refundRare;
                case EPIC -> cfg().refundEpic;
                case LEGENDARY -> cfg().refundLegendary;
            };
            plugin.coins().change(p.getUniqueId(), refund, "crate_refund");
        } else {
            d.addOwned(c.fullId());
        }
        plugin.data().save(d);
        return new Drop(c, rarity, dup, refund, null);
    }

    /** Befehl für einen Spielserver vormerken (wird beim nächsten Join dort ausgeführt). */
    public void queueGameCommand(java.util.UUID uuid, String game, String command) {
        plugin.database().submit(con -> {
            try (var ps = con.prepareStatement("insert into ls_game_commands (id, uuid, game, command, created) values (?, ?, ?, ?, ?)")) {
                ps.setString(1, java.util.UUID.randomUUID().toString());
                ps.setString(2, uuid.toString());
                ps.setString(3, game.toLowerCase(java.util.Locale.ROOT));
                ps.setString(4, command);
                ps.setLong(5, System.currentTimeMillis());
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Schlüssel für Coins kaufen. */
    public boolean buyKey(Player p, PluginConfig.CrateType t) {
        if (t.keyPrice <= 0) return false;
        Boolean ok = null;
        try {
            ok = plugin.coins().removeCoins(p.getUniqueId(), t.keyPrice, "crate_key").get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }
        if (ok == null || !ok) return false;
        plugin.data().get(p).addExtra("key." + t.id.toLowerCase(), 1);
        return true;
    }
}
