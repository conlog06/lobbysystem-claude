package de.crafterteam.lobbysystem.turnier;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.progression.Rewards;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tippspiel: Zuschauer tippen kostenlos auf den Sieger (ls_turnier_tips), richtige Tipps bekommen eine Belohnung. */
public final class TurnierTips {

    private final LobbySystem plugin;
    private final TurnierService service;

    TurnierTips(LobbySystem plugin, TurnierService service) {
        this.plugin = plugin;
        this.service = service;
    }

    private void save(Player p, String tournament, String pick) {
        TurnierInfo t = service.find(tournament);
        String uuid = p.getUniqueId().toString(), name = p.getName();
        TurnierInfo.Entry entry = t == null ? null : t.entry(pick);
        if (entry == null || !t.tippable() || t.member(uuid)) {
            plugin.configs().send(p, "turnier_tip_closed");
            return;
        }
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("update ls_turnier_tips set pick = ? where tournament_id = ? and uuid = ? and settled = 0")) {
                ps.setString(1, pick);
                ps.setString(2, tournament);
                ps.setString(3, uuid);
                if (ps.executeUpdate() > 0) return true;
            }
            // gleicher Tipp noch einmal: MySQL meldet dann 0 geänderte Zeilen
            try (PreparedStatement ps = con.prepareStatement("select 1 from ls_turnier_tips where tournament_id = ? and uuid = ?")) {
                ps.setString(1, tournament);
                ps.setString(2, uuid);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return true;
                }
            }
            try (PreparedStatement ps = con.prepareStatement("insert into ls_turnier_tips (tournament_id, uuid, name, pick, created) values (?, ?, ?, ?, ?)")) {
                ps.setString(1, tournament);
                ps.setString(2, uuid);
                ps.setString(3, name);
                ps.setString(4, pick);
                ps.setLong(5, System.currentTimeMillis());
                ps.executeUpdate();
            }
            return true;
        }).thenAccept(ok -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            plugin.configs().send(p, "turnier_tip_saved", "name", entry.name(), "reward", Rewards.inline(plugin, plugin.configs().cfg().turnier.tipReward));
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.4f);
        }));
    }

    /** Beendete Turniere des Spielers auswerten (jeder Tipp genau einmal). */
    void settle(Player p) {
        Map<String, String> winners = new HashMap<>(), names = new HashMap<>();
        for (TurnierInfo t : service.all()) {
            if (!t.finished()) continue;
            winners.put(t.id, t.winnerId == null ? "" : t.winnerId);
            names.put(t.id, t.name);
        }
        if (winners.isEmpty()) return;
        String uuid = p.getUniqueId().toString();
        plugin.database().submit(con -> {
            Map<String, String> open = new HashMap<>();
            try (PreparedStatement ps = con.prepareStatement("select tournament_id, pick from ls_turnier_tips where uuid = ? and settled = 0")) {
                ps.setString(1, uuid);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) if (winners.containsKey(rs.getString(1))) open.put(rs.getString(1), rs.getString(2));
                }
            }
            Map<String, Boolean> out = new HashMap<>();
            for (Map.Entry<String, String> e : open.entrySet()) {
                boolean right = e.getValue().equals(winners.get(e.getKey()));
                try (PreparedStatement ps = con.prepareStatement("update ls_turnier_tips set settled = 1, correct = ? where tournament_id = ? and uuid = ? and settled = 0")) {
                    ps.setInt(1, right ? 1 : 0);
                    ps.setString(2, e.getKey());
                    ps.setString(3, uuid);
                    // ohne Sieger (abgebrochen) still abschließen
                    if (ps.executeUpdate() == 1 && !winners.get(e.getKey()).isEmpty()) out.put(e.getKey(), right);
                }
            }
            return out;
        }).thenAccept(result -> {
            if (result.isEmpty()) return;
            Bukkit.getScheduler().runTask(plugin, () -> result.forEach((id, right) -> {
                if (!p.isOnline()) {
                    reopen(id, uuid);
                    return;
                }
                String reward = plugin.configs().cfg().turnier.tipReward;
                plugin.configs().send(p, right ? "turnier_tip_right" : "turnier_tip_wrong", "name", names.get(id), "reward", Rewards.inline(plugin, reward));
                if (!right) return;
                Rewards.give(plugin, p, reward, "turnier_tipp", false);
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
            }));
        });
    }

    /** Spieler war beim Auswerten schon weg → beim nächsten Join erneut */
    private void reopen(String tournament, String uuid) {
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("update ls_turnier_tips set settled = 0 where tournament_id = ? and uuid = ?")) {
                ps.setString(1, tournament);
                ps.setString(2, uuid);
                return ps.executeUpdate();
            }
        });
    }

    /** Auswahl des Siegers */
    public static final class Menu extends de.crafterteam.lobbysystem.gui.Menu {
        private final TurnierInfo t;
        private final Map<String, Integer> counts;
        private final String own;
        private final int page;

        private Menu(LobbySystem plugin, Player player, TurnierInfo t, Map<String, Integer> counts, String own, int page) {
            super(plugin, player);
            this.t = t;
            this.counts = counts;
            this.own = own;
            this.page = page;
            create(6, "<dark_gray>↪</dark_gray> <gradient:#f7971e:#ffd200><b>ᴡᴇʀ ɢᴇᴡɪɴɴᴛ?</b></gradient>");
        }

        public static void open(LobbySystem plugin, Player player, TurnierInfo t) {
            String uuid = player.getUniqueId().toString();
            Map<String, Integer> counts = new HashMap<>();
            plugin.database().submit(con -> {
                try (PreparedStatement ps = con.prepareStatement("select pick, count(*) from ls_turnier_tips where tournament_id = ? group by pick")) {
                    ps.setString(1, t.id);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) counts.put(rs.getString(1), rs.getInt(2));
                    }
                }
                try (PreparedStatement ps = con.prepareStatement("select pick from ls_turnier_tips where tournament_id = ? and uuid = ?")) {
                    ps.setString(1, t.id);
                    ps.setString(2, uuid);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getString(1) : "";
                    }
                }
            }).thenAccept(own -> Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) new Menu(plugin, player, t, counts, own, 0).open();
            }));
        }

        @Override
        protected void build() {
            int total = counts.values().stream().mapToInt(Integer::intValue).sum(), from = page * 28;
            for (int i = 0; i < 28 && from + i < t.entries.size(); i++) {
                TurnierInfo.Entry e = t.entries.get(from + i);
                int n = counts.getOrDefault(e.id(), 0);
                boolean mine = e.id().equals(own);
                List<String> lore = new ArrayList<>();
                if (t.team) for (String m : e.members().values()) lore.add("<dark_gray>↪</dark_gray> <white>" + Text.escape(m));
                lore.add("<dark_gray>↪</dark_gray> <gray>Tipps: <white>" + n + (total == 0 ? "" : " <dark_gray>(" + Math.round(100f * n / total) + " %)"));
                lore.add("");
                lore.add(mine ? "<green>✔ Dein Tipp" : "<dark_gray>»</dark_gray> <yellow>Klicke zum Tippen");
                set(10 + (i / 7) * 9 + i % 7, new ItemBuilder(TurnierTeamMenu.wool(e.color())).name("<dark_gray>»</dark_gray> <white><b>" + Text.escape(e.name()) + "</b>")
                        .lore(lore).glow(mine).build(), ev -> {
                    if (mine) return;
                    click();
                    player.closeInventory();
                    plugin.turnier().tips().save(player, t.id, e.id());
                });
            }
            if (page > 0) set(48, new ItemBuilder(Material.ARROW).name("<gray>« Vorherige Seite").build(), ev -> {
                click();
                new Menu(plugin, player, t, counts, own, page - 1).open();
            });
            if (from + 28 < t.entries.size()) set(50, new ItemBuilder(Material.ARROW).name("<gray>Nächste Seite »").build(), ev -> {
                click();
                new Menu(plugin, player, t, counts, own, page + 1).open();
            });
            set(49, new ItemBuilder(Material.WRITABLE_BOOK).name("<gold>Tippspiel")
                    .lore("<dark_gray>↪</dark_gray> <gray>Kostenlos, ein Tipp pro Turnier", "<dark_gray>↪</dark_gray> <gray>Änderbar bis zum ersten Ergebnis",
                            "<dark_gray>↪</dark_gray> <gray>Richtig: " + Rewards.inline(plugin, plugin.configs().cfg().turnier.tipReward)).build());
            border(Material.BLACK_STAINED_GLASS_PANE);
        }
    }
}
