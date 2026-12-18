package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.EventExecutor;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Vote-Belohnungen über NuVotifier – ohne feste Abhängigkeit (per Reflection registriert).
 * Ist der Spieler offline, wird die Belohnung in ls_pending gespeichert und beim nächsten Join ausgezahlt.
 */
public final class VoteListener implements Listener {

    private final LobbySystem plugin;

    public VoteListener(LobbySystem plugin) {
        this.plugin = plugin;
    }

    @SuppressWarnings("unchecked")
    public boolean register() {
        try {
            Class<? extends Event> type = (Class<? extends Event>) Class.forName("com.vexsoftware.votifier.model.VotifierEvent");
            EventExecutor exec = (listener, event) -> {
                if (!type.isInstance(event)) return;
                try {
                    Object vote = event.getClass().getMethod("getVote").invoke(event);
                    String name = (String) vote.getClass().getMethod("getUsername").invoke(vote);
                    String service = (String) vote.getClass().getMethod("getServiceName").invoke(vote);
                    Bukkit.getScheduler().runTask(plugin, () -> vote(name, service));
                } catch (ReflectiveOperationException e) {
                    plugin.getLogger().warning("Vote konnte nicht gelesen werden: " + e.getMessage());
                }
            };
            Bukkit.getPluginManager().registerEvent(type, this, EventPriority.NORMAL, exec, plugin);
            plugin.getLogger().info("NuVotifier gefunden – Vote-Belohnungen aktiv.");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private void vote(String name, String service) {
        if (!plugin.configs().cfg().votes.enabled || name == null || name.isBlank()) return;
        String rewards = plugin.configs().cfg().votes.rewards;
        Player p = Bukkit.getPlayerExact(name);
        if (p != null) {
            give(p, rewards);
        } else {
            plugin.database().submit(con -> {
                try (PreparedStatement ps = con.prepareStatement("insert into ls_pending (id, name, reward, created) values (?, ?, ?, ?)")) {
                    ps.setString(1, UUID.randomUUID().toString());
                    ps.setString(2, name.length() > 16 ? name.substring(0, 16) : name);
                    ps.setString(3, "vote:" + rewards);
                    ps.setLong(4, System.currentTimeMillis());
                    ps.executeUpdate();
                }
                return null;
            });
        }
        if (plugin.configs().cfg().votes.broadcast) plugin.configs().broadcast("vote_broadcast", "name", name);
        if (plugin.proxy() != null) plugin.proxy().vote(name, service);
        plugin.getLogger().info("Vote von " + name + " (" + service + ")");
    }

    private void give(Player p, String rewards) {
        Rewards.give(plugin, p, rewards, "vote");
        var data = plugin.data().get(p);
        data.addExtra("votes", 1);
        // Vote-Serie: an aufeinanderfolgenden Tagen voten → alle X Tage Bonus
        long today = java.time.LocalDate.now().toEpochDay(), last = data.extra("vote.day");
        if (last != today) {
            long streak = last == today - 1 ? data.extra("vote.streak") + 1 : 1;
            data.extra("vote.day", today);
            data.extra("vote.streak", streak);
            var v = plugin.configs().cfg().votes;
            if (v.streakDays > 0 && streak % v.streakDays == 0 && v.streakBonus != null && !v.streakBonus.isBlank()) {
                Rewards.give(plugin, p, v.streakBonus, "vote-streak");
                plugin.configs().send(p, "vote_streak_bonus", "days", Long.toString(streak), "reward", Rewards.inline(plugin, v.streakBonus));
            } else {
                plugin.configs().send(p, "vote_streak", "days", Long.toString(streak), "next", Long.toString(v.streakDays <= 0 ? 0 : v.streakDays - streak % v.streakDays));
            }
        }
        if (plugin.achievements() != null) plugin.achievements().check(p);
        if (plugin.season() != null) plugin.season().addPoints(p, plugin.configs().cfg().season.pointsPerVote);
        plugin.configs().send(p, "vote_thanks", "reward", Rewards.inline(plugin, rewards));
    }

    /** Beim Join: offene Belohnungen auszahlen. */
    public void join(Player p) {
        String name = p.getName();
        plugin.database().submit(con -> {
            List<String> rewards = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement("select reward from ls_pending where " + de.crafterteam.lobbysystem.storage.Database.nameEq("name"))) {
                ps.setString(1, name);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) rewards.add(rs.getString(1));
                }
            }
            if (!rewards.isEmpty()) {
                try (PreparedStatement ps = con.prepareStatement("delete from ls_pending where " + de.crafterteam.lobbysystem.storage.Database.nameEq("name"))) {
                    ps.setString(1, name);
                    ps.executeUpdate();
                }
            }
            return rewards;
        }).thenAccept(list -> Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            for (String r : list) {
                if (r.startsWith("vote:")) give(p, r.substring(5));
                else Rewards.give(plugin, p, r, "pending");
            }
        }, 60L));
    }
}
