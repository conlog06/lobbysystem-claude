package de.crafterteam.lobbysystem.social;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.storage.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Discord-Verknüpfung (läuft über /link im BungeeSystem): einmalige Belohnung, sobald ein Spieler verknüpft ist,
 * und Status fürs Profil. Liest bs_players.discord_id aus derselben Datenbank.
 */
public final class DiscordReward {

    private final LobbySystem plugin;
    private final Set<UUID> linked = Collections.synchronizedSet(new HashSet<>());
    private volatile boolean available = true;

    public DiscordReward(LobbySystem plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::check, 200L, 20L * 60);
    }

    public boolean linked(UUID id) {
        return linked.contains(id);
    }

    public boolean available() {
        return available;
    }

    /** Alle Online-Spieler prüfen (eine Abfrage) */
    public void check() {
        if (!available || !plugin.configs().cfg().discord.enabled) return;
        List<String> ids = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) ids.add(p.getUniqueId().toString());
        if (ids.isEmpty()) return;
        plugin.database().submit(con -> {
            Set<UUID> out = new HashSet<>();
            String in = String.join(",", Collections.nCopies(ids.size(), "?"));
            try (PreparedStatement ps = con.prepareStatement("select uuid from bs_players where discord_id <> '' and uuid in (" + in + ")")) {
                for (int i = 0; i < ids.size(); i++) ps.setString(i + 1, ids.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.add(UUID.fromString(rs.getString(1)));
                }
            }
            return out;
        }).whenComplete((set, e) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (e != null) {
                available = false;   // BungeeSystem nicht in derselben Datenbank
                return;
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                UUID id = p.getUniqueId();
                if (!set.contains(id)) {
                    linked.remove(id);
                    continue;
                }
                linked.add(id);
                PlayerData d = plugin.data().get(p);
                if (d == null || d.extra("discord.rewarded") > 0) continue;
                d.extra("discord.rewarded", 1);
                long coins = plugin.configs().cfg().discord.rewardCoins;
                if (coins > 0) plugin.coins().change(id, coins, "discord");
                plugin.configs().send(p, "discord_reward", "coins", Long.toString(coins));
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
            }
        }));
    }

    /** /link über das BungeeSystem ausführen */
    public void link(Player p) {
        if (plugin.proxy() == null || !plugin.proxy().forward(p, "discordlink", "discordlink", null))
            plugin.configs().send(p, "discord_unavailable");
    }
}
