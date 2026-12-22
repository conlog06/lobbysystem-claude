package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.cosmetics.Cosmetic;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Belohnungs-Strings für Saison-Pass, Votes & Co.:
 * "coins:500,xp:100,lose:2,cookies:10000,keys:normal:1,booster:coins:1,cosmetic:balloon.slime,command:say {player}"
 */
public final class Rewards {

    private Rewards() {
    }

    public static void give(LobbySystem plugin, Player p, String rewards, String reason) {
        give(plugin, p, rewards, reason, true);
    }

    /** hotbar = false: Hotbar nicht neu aufbauen (z. B. viele kleine Belohnungen hintereinander) */
    public static void give(LobbySystem plugin, Player p, String rewards, String reason, boolean hotbar) {
        if (rewards == null || rewards.isBlank()) return;
        PlayerData d = plugin.data().get(p);
        for (String part : rewards.split(",")) {
            String[] r = part.trim().split(":");
            try {
                switch (r[0].toLowerCase()) {
                    case "coins" -> plugin.coins().change(p.getUniqueId(), Long.parseLong(r[1]), reason);
                    case "xp" -> plugin.levels().addXp(p, Long.parseLong(r[1]));
                    case "lose" -> d.addLose(Integer.parseInt(r[1]));
                    case "cookies" -> plugin.cookies().bake(p, d, Double.parseDouble(r[1]));
                    case "keys" -> d.addExtra("key." + r[1], r.length > 2 ? Long.parseLong(r[2]) : 1);
                    case "booster" -> d.addExtra("booster." + r[1], r.length > 2 ? Long.parseLong(r[2]) : 1);
                    case "cosmetic" -> d.addOwned(r[1]);
                    case "command" -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                            part.trim().substring(8).replace("{player}", p.getName()));
                    default -> plugin.getLogger().warning("Unbekannte Belohnung: " + part);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Ungültige Belohnung '" + part + "': " + e.getMessage());
            }
        }
        plugin.data().save(d);
        if (hotbar) plugin.lobby().giveHotbar(p);
    }

    /** Lesbare Beschreibung für Menüs & Nachrichten. */
    public static List<String> describe(LobbySystem plugin, String rewards) {
        List<String> out = new ArrayList<>();
        if (rewards == null || rewards.isBlank()) return out;
        for (String part : rewards.split(",")) {
            String[] r = part.trim().split(":");
            String amount = r.length > 1 ? r[r.length - 1] : "1";
            out.add(switch (r[0].toLowerCase()) {
                case "coins" -> "{i_coin} <yellow>" + fmt(r[1]) + " Coins";
                case "xp" -> "{i_rank} <gold>" + fmt(r[1]) + " XP";
                case "lose" -> "{i_ticket} <yellow>" + r[1] + " Lose";
                case "cookies" -> "{i_cookie} <gold>" + CookieManager.format(Double.parseDouble(r[1])) + " Kekse";
                case "keys" -> "<aqua>" + (r.length > 2 ? r[2] : "1") + "× " + crateName(plugin, r[1]) + "<aqua>-Schlüssel";
                case "booster" -> "<light_purple>" + amount + "× " + ("xp".equalsIgnoreCase(r[1]) ? "XP" : "Coin") + "-Booster";
                case "cosmetic" -> "<green>Cosmetic: <white>" + cosmeticName(plugin, r[1]);
                case "command" -> "<gray>Spezial-Belohnung";
                default -> "<gray>" + Text.escape(part);
            });
        }
        return out;
    }

    public static String inline(LobbySystem plugin, String rewards) {
        return String.join("<dark_gray>, </dark_gray>", describe(plugin, rewards));
    }

    private static String fmt(String n) {
        try {
            return Text.formatNumber(Long.parseLong(n));
        } catch (NumberFormatException e) {
            return n;
        }
    }

    static String crateName(LobbySystem plugin, String id) {
        for (PluginConfig.CrateType t : plugin.configs().cfg().crates.types) if (t.id.equalsIgnoreCase(id)) return t.name;
        return id;
    }

    static String cosmeticName(LobbySystem plugin, String fullId) {
        int dot = fullId.indexOf('.');
        if (dot > 0) {
            try {
                Cosmetic.Category cat = Cosmetic.Category.valueOf(fullId.substring(0, dot).toUpperCase());
                Cosmetic c = plugin.cosmetics().find(cat, fullId.substring(dot + 1));
                if (c != null) return c.name();
            } catch (IllegalArgumentException ignored) {
            }
        }
        return Text.escape(fullId);
    }
}
