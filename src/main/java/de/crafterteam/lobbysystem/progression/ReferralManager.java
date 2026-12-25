package de.crafterteam.lobbysystem.progression;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Freunde werben: Neue Spieler geben mit /werben <Name> an, wer sie geholt hat. Nach einigen Stunden Spielzeit bekommen
 * beide eine Belohnung. Schutz vor Zweitaccounts: nur neue Spieler, gleicher Anschluss zählt nicht, Obergrenze pro Werber.
 */
public final class ReferralManager implements TabExecutor {

    private final LobbySystem plugin;
    /** Geworbene Spieler auf dieser Lobby, deren Belohnung noch aussteht */
    private final Map<UUID, String> waiting = new HashMap<>();
    private final Set<UUID> busy = new HashSet<>();

    public ReferralManager(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private PluginConfig.Referral cfg() {
        return plugin.configs().cfg().referral;
    }

    // ---------------------------------------------------------------- Eintragen

    private void register(Player p, String name) {
        var c = plugin.configs();
        if (plugin.data().get(p).playtime() > cfg().newPlayerHours * 3600L) {
            c.send(p, "referral_too_old", "hours", Integer.toString(cfg().newPlayerHours));
            return;
        }
        if (name.equalsIgnoreCase(p.getName())) {
            c.send(p, "referral_self");
            return;
        }
        if (!busy.add(p.getUniqueId())) return;
        String uuid = p.getUniqueId().toString(), own = p.getName();
        String address = address(p);
        plugin.data().lookup(name).thenCompose(opt -> {
            if (opt.isEmpty()) return java.util.concurrent.CompletableFuture.completedFuture(new String[]{"referral_unknown", name});
            String ref = opt.get().uuid().toString(), refName = opt.get().name();
            Player online = Bukkit.getPlayer(opt.get().uuid());
            if (online != null && !address.isEmpty() && address.equals(address(online)))
                return java.util.concurrent.CompletableFuture.completedFuture(new String[]{"referral_same_address", refName});
            return plugin.database().submit(con -> new String[]{insert(con, uuid, own, ref, refName), refName});
        }).whenComplete((r, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
            busy.remove(p.getUniqueId());
            if (error != null || !p.isOnline()) return;
            c.send(p, r[0], "name", r[1], "hours", Integer.toString(cfg().hours));
            if (!r[0].equals("referral_set")) return;
            waiting.put(p.getUniqueId(), r[1]);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.5f);
            Player ref = Bukkit.getPlayerExact(r[1]);
            if (ref != null) c.send(ref, "referral_notice", "name", p.getName(), "hours", Integer.toString(cfg().hours));
        }));
    }

    private static String address(Player p) {
        return p.getAddress() == null || p.getAddress().getAddress() == null ? "" : p.getAddress().getAddress().getHostAddress();
    }

    private String insert(Connection con, String uuid, String name, String ref, String refName) throws SQLException {
        if (uuid.equals(ref)) return "referral_self";
        try (PreparedStatement ps = con.prepareStatement("select uuid, referrer from ls_referrals where uuid = ? or (uuid = ? and referrer = ?)")) {
            ps.setString(1, uuid);
            ps.setString(2, ref);
            ps.setString(3, uuid);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString(1).equals(uuid) ? "referral_already" : "referral_circle";
            }
        }
        try (PreparedStatement ps = con.prepareStatement("select count(*) from ls_referrals where referrer = ?")) {
            ps.setString(1, ref);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && rs.getInt(1) >= cfg().maxPerPlayer) return "referral_limit";
            }
        }
        // gleicher Anschluss laut BungeeSystem (falls in derselben Datenbank)
        try (PreparedStatement ps = con.prepareStatement("select 1 from bs_players a join bs_players b on a.ip = b.ip where a.uuid = ? and b.uuid = ? and a.ip <> ''")) {
            ps.setString(1, uuid);
            ps.setString(2, ref);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return "referral_same_address";
            }
        } catch (SQLException ignored) {
            // kein BungeeSystem
        }
        try (PreparedStatement ps = con.prepareStatement("insert into ls_referrals (uuid, name, referrer, referrer_name, created) values (?, ?, ?, ?, ?)")) {
            ps.setString(1, uuid);
            ps.setString(2, name);
            ps.setString(3, ref);
            ps.setString(4, refName);
            ps.setLong(5, System.currentTimeMillis());
            ps.executeUpdate();
        }
        return "referral_set";
    }

    // ---------------------------------------------------------------- Auszahlen

    public void join(Player p) {
        if (!cfg().enabled) return;
        UUID id = p.getUniqueId();
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("select referrer_name from ls_referrals where uuid = ? and done = 0")) {
                ps.setString(1, id.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getString(1) : null;
                }
            }
        }).thenAccept(name -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            if (name != null) {
                waiting.put(id, name);
                check(p);
            }
            payReferrer(p);
        }));
    }

    public void quit(UUID uuid) {
        waiting.remove(uuid);
        busy.remove(uuid);
    }

    /** jede Minute */
    public void minute() {
        for (UUID id : List.copyOf(waiting.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) waiting.remove(id);
            else check(p);
        }
    }

    private void check(Player p) {
        if (plugin.data().get(p).playtime() < cfg().hours * 3600L) return;
        String referrer = waiting.remove(p.getUniqueId());
        if (referrer == null) return;
        String uuid = p.getUniqueId().toString();
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("update ls_referrals set done = 1 where uuid = ? and done = 0")) {
                ps.setString(1, uuid);
                return ps.executeUpdate();
            }
        }).thenAccept(n -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (n != 1) return;
            if (!p.isOnline()) {
                plugin.database().submit(con -> {
                    try (PreparedStatement ps = con.prepareStatement("update ls_referrals set done = 0 where uuid = ?")) {
                        ps.setString(1, uuid);
                        return ps.executeUpdate();
                    }
                });
                return;
            }
            give(p, cfg().rewardNew, "referral_reward_new", referrer);
            Player ref = Bukkit.getPlayerExact(referrer);
            if (ref != null) payReferrer(ref);
        }));
    }

    /** offene Belohnungen des Werbers (auch wenn der Geworbene auf einem anderen Server fertig wurde) */
    private void payReferrer(Player p) {
        String uuid = p.getUniqueId().toString();
        plugin.database().submit(con -> {
            List<String[]> done = new java.util.ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement("select uuid, name from ls_referrals where referrer = ? and done = 1 and paid = 0")) {
                ps.setString(1, uuid);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) done.add(new String[]{rs.getString(1), rs.getString(2)});
                }
            }
            List<String[]> won = new java.util.ArrayList<>();
            for (String[] row : done) {
                try (PreparedStatement ps = con.prepareStatement("update ls_referrals set paid = 1 where uuid = ? and paid = 0")) {
                    ps.setString(1, row[0]);
                    if (ps.executeUpdate() == 1) won.add(row);
                }
            }
            return won;
        }).thenAccept(list -> {
            if (list.isEmpty()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (String[] row : list) {
                    if (p.isOnline()) give(p, cfg().rewardReferrer, "referral_reward_referrer", row[1]);
                    else plugin.database().submit(con -> {
                        try (PreparedStatement ps = con.prepareStatement("update ls_referrals set paid = 0 where uuid = ?")) {
                            ps.setString(1, row[0]);
                            return ps.executeUpdate();
                        }
                    });
                }
            });
        });
    }

    private void give(Player p, String reward, String key, String name) {
        Rewards.give(plugin, p, reward, "referral");
        plugin.configs().send(p, key, "name", name, "reward", Rewards.inline(plugin, reward));
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
    }

    // ---------------------------------------------------------------- Befehl

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) {
            plugin.configs().send(sender, "only_players");
            return true;
        }
        if (!cfg().enabled) return true;
        if (args.length > 0) {
            if (args[0].matches("[A-Za-z0-9_.*]{1,17}")) register(p, args[0]);
            else plugin.configs().send(p, "referral_unknown", "name", args[0]);
            return true;
        }
        String uuid = p.getUniqueId().toString();
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("select count(*), coalesce(sum(done), 0) from ls_referrals where referrer = ?")) {
                ps.setString(1, uuid);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? new int[]{rs.getInt(1), rs.getInt(2)} : new int[2];
                }
            }
        }).thenAccept(n -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) plugin.configs().send(p, "referral_info", "count", Integer.toString(n[0]), "done", Integer.toString(n[1]), "player", p.getName(),
                    "hours", Integer.toString(cfg().hours), "reward", Rewards.inline(plugin, cfg().rewardReferrer));
        }));
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        return args.length == 1 ? null : List.of(); // null = Spielernamen
    }
}
