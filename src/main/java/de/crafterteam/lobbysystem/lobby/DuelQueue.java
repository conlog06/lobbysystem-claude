package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Duell-Warteschlangen: Ranked 1v1 (Elo-Matchmaking) und 2v2 (zufällige Teams),
 * dazu Party-Duelle (Party gegen Party).
 */
public final class DuelQueue {

    public enum Mode {RANKED, TWOS}

    private record Entry(Mode mode, long since, int elo) {
    }

    private record PartyReq(UUID fromLeader, String kit, long until) {
    }

    private final LobbySystem plugin;
    private final Map<UUID, Entry> queue = new LinkedHashMap<>();
    /** eingeladener Party-Leader → Anfrage */
    private final Map<UUID, PartyReq> partyRequests = new HashMap<>();

    public DuelQueue(LobbySystem plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    private PluginConfig.Duels cfg() {
        return plugin.configs().cfg().duels;
    }

    public Mode mode(Player p) {
        Entry e = queue.get(p.getUniqueId());
        return e == null ? null : e.mode();
    }

    public int size(Mode m) {
        int n = 0;
        for (Entry e : queue.values()) if (e.mode() == m) n++;
        return n;
    }

    // ---------------------------------------------------------------- Beitreten / Verlassen

    public void join(Player p, Mode mode) {
        CombatManager c = plugin.combat();
        if (c.fighting(p) || c.kits().editing(p) || c.watching(p) || c.inMinigame(p)) {
            plugin.configs().send(p, "duel_busy", "name", p.getName());
            return;
        }
        if (mode(p) == mode) {
            remove(p, true);
            return;
        }
        if (mode == Mode.RANKED) {
            plugin.gameStats().elo("duels", p.getUniqueId()).whenComplete((elo, ex) -> Bukkit.getScheduler().runTask(plugin, () -> {
                if (!p.isOnline()) return;
                int e = elo == null || elo <= 0 ? cfg().ranked.startElo : elo;
                queue.put(p.getUniqueId(), new Entry(mode, System.currentTimeMillis(), e));
                plugin.configs().send(p, "duel_queue_join", "mode", title(mode), "elo", Integer.toString(e));
            }));
            return;
        }
        queue.put(p.getUniqueId(), new Entry(mode, System.currentTimeMillis(), 0));
        plugin.configs().send(p, "duel_queue_join", "mode", title(mode), "elo", "-");
    }

    /** @return true, wenn er in einer Warteschlange war */
    public boolean remove(Player p, boolean message) {
        Entry e = queue.remove(p.getUniqueId());
        if (e != null && message) plugin.configs().send(p, "duel_queue_leave", "mode", title(e.mode()));
        return e != null;
    }

    public static String title(Mode m) {
        return m == Mode.RANKED ? "<gradient:#c471ed:#f64f59>Ranked 1v1</gradient>" : "<aqua>2v2</aqua>";
    }

    // ---------------------------------------------------------------- Matchmaking

    private void tick() {
        long now = System.currentTimeMillis();
        // Aufräumen
        queue.keySet().removeIf(id -> {
            Player p = Bukkit.getPlayer(id);
            return p == null || plugin.combat().fighting(p);
        });
        partyRequests.values().removeIf(r -> r.until() < now);
        // Status in der Actionbar
        for (var en : queue.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            long sec = (now - en.getValue().since()) / 1000;
            p.sendActionBar(Text.parse("<gray>Suche " + title(en.getValue().mode()) + " <dark_gray>·</dark_gray> <white>"
                    + String.format("%d:%02d", sec / 60, sec % 60) + " <dark_gray>·</dark_gray> <gray>" + size(en.getValue().mode())
                    + " in der Schlange <dark_gray>·</dark_gray> <red>/duel leave"));
        }
        if (!plugin.combat().arenaFree()) return;
        matchRanked(now);
        if (plugin.combat().arenaFree()) matchTwos();
    }

    private void matchRanked(long now) {
        List<Map.Entry<UUID, Entry>> list = new ArrayList<>();
        for (var e : queue.entrySet()) if (e.getValue().mode() == Mode.RANKED) list.add(e);
        if (list.size() < 2) return;
        list.sort((x, y) -> Integer.compare(x.getValue().elo(), y.getValue().elo()));
        for (int i = 0; i + 1 < list.size(); i++) {
            var a = list.get(i).getValue();
            var b = list.get(i + 1).getValue();
            // Suchradius wächst mit der Wartezeit (alle 10 s +50 Elo)
            long wait = Math.min(now - a.since(), now - b.since()) / 1000;
            int range = cfg().ranked.startRange + (int) (wait / 10) * 50;
            if (Math.abs(a.elo() - b.elo()) > range) continue;
            Player pa = Bukkit.getPlayer(list.get(i).getKey()), pb = Bukkit.getPlayer(list.get(i + 1).getKey());
            if (pa == null || pb == null) continue;
            queue.remove(pa.getUniqueId());
            queue.remove(pb.getUniqueId());
            String kit = kitOr(cfg().ranked.kit);
            if (!plugin.combat().startMatch(List.of(pa), List.of(pb), kit, true, a.elo(), b.elo(), null)) {
                queue.put(pa.getUniqueId(), a);
                queue.put(pb.getUniqueId(), b);
            }
            return;   // eine Arena pro Tick
        }
    }

    private void matchTwos() {
        List<UUID> ids = new ArrayList<>();
        for (var e : queue.entrySet()) if (e.getValue().mode() == Mode.TWOS) ids.add(e.getKey());
        if (ids.size() < 4) return;
        List<UUID> four = new ArrayList<>(ids.subList(0, 4));
        Collections.shuffle(four);
        List<Player> ps = new ArrayList<>();
        for (UUID id : four) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) return;
            ps.add(p);
        }
        for (UUID id : four) queue.remove(id);
        if (!plugin.combat().startMatch(List.of(ps.get(0), ps.get(1)), List.of(ps.get(2), ps.get(3)), kitOr(cfg().ranked.twosKit), false, 0, 0, null)) {
            for (UUID id : four) queue.put(id, new Entry(Mode.TWOS, System.currentTimeMillis(), 0));
        }
    }

    private String kitOr(String id) {
        return plugin.combat().kits().kit(id) != null ? id : plugin.combat().kits().defaultKit();
    }

    // ---------------------------------------------------------------- Party gegen Party

    /** /duel party <Spieler>: eigene Party fordert die Party des Spielers heraus (beide Leader). */
    public void partyChallenge(Player leader, Player target, String kit) {
        plugin.parties().party(leader.getUniqueId()).thenCombine(plugin.parties().party(target.getUniqueId()), (a, b) -> new Object[]{a, b})
                .thenAccept(r -> Bukkit.getScheduler().runTask(plugin, () -> {
                    var own = (de.crafterteam.lobbysystem.social.PartyManager.Party) r[0];
                    var other = (de.crafterteam.lobbysystem.social.PartyManager.Party) r[1];
                    if (own == null || !own.isLeader(leader.getUniqueId())) {
                        plugin.configs().send(leader, "duel_party_need_leader");
                        return;
                    }
                    if (other == null || own.id().equals(other.id())) {
                        plugin.configs().send(leader, "duel_party_target_none", "name", target.getName());
                        return;
                    }
                    Player otherLeader = Bukkit.getPlayer(other.leader());
                    if (otherLeader == null) {
                        plugin.configs().send(leader, "duel_party_target_none", "name", target.getName());
                        return;
                    }
                    partyRequests.put(otherLeader.getUniqueId(), new PartyReq(leader.getUniqueId(), kitOr(kit), System.currentTimeMillis() + cfg().requestSeconds * 1000L));
                    plugin.configs().send(leader, "duel_party_sent", "name", otherLeader.getName());
                    otherLeader.sendMessage(plugin.configs().msg("duel_party_request", "name", leader.getName(), "size", Integer.toString(own.members().size()),
                            "kit", plugin.combat().kits().kitName(kitOr(kit))));
                    otherLeader.playSound(otherLeader.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.2f);
                }));
    }

    public void partyAccept(Player leader, Player from) {
        PartyReq req = partyRequests.remove(leader.getUniqueId());
        if (req == null || !req.fromLeader().equals(from.getUniqueId())) {
            plugin.configs().send(leader, "duel_no_request", "name", from.getName());
            return;
        }
        plugin.parties().party(from.getUniqueId()).thenCombine(plugin.parties().party(leader.getUniqueId()), (a, b) -> new Object[]{a, b})
                .thenAccept(r -> Bukkit.getScheduler().runTask(plugin, () -> {
                    List<Player> ta = here((de.crafterteam.lobbysystem.social.PartyManager.Party) r[0]);
                    List<Player> tb = here((de.crafterteam.lobbysystem.social.PartyManager.Party) r[1]);
                    if (ta.isEmpty() || tb.isEmpty()) {
                        plugin.configs().send(leader, "duel_party_target_none", "name", from.getName());
                        return;
                    }
                    if (!plugin.combat().startMatch(ta, tb, req.kit(), false, 0, 0, null)) {
                        for (Player p : ta) plugin.configs().send(p, "duel_no_arena");
                        for (Player p : tb) plugin.configs().send(p, "duel_no_arena");
                    }
                }));
    }

    /** Party-Mitglieder, die hier online und frei sind */
    private List<Player> here(de.crafterteam.lobbysystem.social.PartyManager.Party party) {
        List<Player> out = new ArrayList<>();
        if (party == null) return out;
        for (var m : party.members()) {
            Player p = Bukkit.getPlayer(m.uuid());
            if (p != null && !plugin.combat().fighting(p) && !plugin.combat().kits().editing(p)) out.add(p);
        }
        return out;
    }
}
