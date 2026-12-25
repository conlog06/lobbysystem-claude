package de.crafterteam.lobbysystem.turnier;

import com.google.gson.Gson;
import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Siegerpodest: Top 3 des letzten Turniers als NPCs mit ihrem Skin (/setgamenpc podest1|podest2|podest3). */
public final class TurnierPodium {

    /** Wird in ls_network gespeichert, damit das Podest auch nach dem Löschen des Turniers bleibt */
    private static final class Data {
        String tournament = "", id = "";
        long at;
        List<String> names = new ArrayList<>(), skins = new ArrayList<>();
    }

    private static final Gson GSON = new Gson();
    private static final String[] MEDALS = {"<gold><b>① ", "<#c0c8d4><b>② ", "<#cd7f32><b>③ "};

    private final LobbySystem plugin;
    private Data data = new Data();
    private boolean loading, loaded;

    TurnierPodium(LobbySystem plugin) {
        this.plugin = plugin;
    }

    void update(Collection<TurnierInfo> all) {
        if (!loaded) {
            if (loading) return;
            loading = true;
            plugin.networkStore().get("turnier_podium").whenComplete((json, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
                loading = false;
                if (error != null) return;
                loaded = true;
                try {
                    Data d = json == null ? null : GSON.fromJson(json, Data.class);
                    if (d != null && d.names != null && d.skins != null && d.names.size() == d.skins.size()) data = d;
                } catch (RuntimeException ignored) {
                    // unlesbar → beim nächsten Turnier neu
                }
            }));
            return;
        }
        TurnierInfo last = null;
        for (TurnierInfo t : all) if (t.finished() && !t.ranking.isEmpty() && (last == null || t.updated > last.updated)) last = t;
        if (last == null || last.updated <= data.at) return;
        Data d = new Data();
        d.tournament = last.name;
        d.id = last.id;
        d.at = last.updated;
        for (int i = 0; i < 3 && i < last.ranking.size(); i++) {
            TurnierInfo.Entry e = last.ranking.get(i);
            d.names.add(e.name());
            // Teams: der Kapitän steht auf dem Podest
            String skin = e.members().getOrDefault(e.leader(), e.members().values().stream().findFirst().orElse(""));
            d.skins.add(skin);
        }
        data = d;
        plugin.networkStore().put("turnier_podium", GSON.toJson(d));
    }

    /** NPC-Beschreibung für Platz 1–3 (id podest1 … podest3), null = keine Podest-ID */
    public PluginConfig.GameNpc npc(String id) {
        if (id == null || !id.matches("(?i)podest[1-3]")) return null;
        int i = id.charAt(6) - '1';
        boolean known = i < data.names.size();
        PluginConfig.GameNpc npc = new PluginConfig.GameNpc("podest" + (i + 1), MEDALS[i] + (known ? Text.escape(data.names.get(i)) : "Platz frei") + "</b>",
                known && !data.skins.get(i).isBlank() ? data.skins.get(i) : "MHF_Question", "turnier:", "");
        npc.subtitle = known ? "<gray>" + Text.escape(data.tournament) : "<gray>Gewinne ein Turnier!";
        return npc;
    }
}
