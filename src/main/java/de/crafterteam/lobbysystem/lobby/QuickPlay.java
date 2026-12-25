package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.social.ServerRegistry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** „Schnell spielen“: verbindet mit dem Modus, in dem gerade am meisten los ist. */
public final class QuickPlay implements TabExecutor {

    private final LobbySystem plugin;
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public QuickPlay(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private record Pick(String mode, ServerRegistry.ServerInfo server) {
    }

    /** wartende Runde mit Spielern > andere Server mit Spielern > leere wartende Runde > irgendein Server */
    private static int score(ServerRegistry.ServerInfo s) {
        boolean ingame = "INGAME".equalsIgnoreCase(s.state());
        return (s.online() > 0 ? (ingame ? 2000 : 3000) : (ingame ? 0 : 1000)) + Math.min(999, s.online());
    }

    private Pick best() {
        PluginConfig.QuickPlay cfg = plugin.configs().cfg().quickPlay;
        Pick best = null;
        int bestScore = -1, ties = 0;
        for (String mode : cfg.servers) {
            for (ServerRegistry.ServerInfo s : plugin.servers().match(mode.endsWith("*") ? mode : mode + "*")) {
                if (s.full() || s.current()) continue;
                int score = score(s);
                // Gleichstand: zufällig, damit nicht immer derselbe Modus kommt
                if (score > bestScore) ties = 1;
                else if (score < bestScore || Math.random() * ++ties >= 1) continue;
                bestScore = score;
                best = new Pick(mode.replace("*", ""), s);
            }
        }
        return best;
    }

    public void play(Player p) {
        if (!plugin.configs().cfg().quickPlay.enabled) return;
        long now = System.currentTimeMillis();
        if (now - cooldown.getOrDefault(p.getUniqueId(), 0L) < 3000L) return;
        cooldown.put(p.getUniqueId(), now);
        Pick pick = best();
        if (pick == null) {
            plugin.configs().send(p, "quickplay_none");
            return;
        }
        String title = plugin.configs().cfg().integrations.games.getOrDefault(pick.mode().toLowerCase(java.util.Locale.ROOT), "<gold>" + pick.mode());
        plugin.configs().send(p, "quickplay_connect", "game", title, "count", Integer.toString(pick.server().online()));
        plugin.lobby().connect(p, pick.server().name());
    }

    public void quit(UUID uuid) {
        cooldown.remove(uuid);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (sender instanceof Player p) play(p);
        else plugin.configs().send(sender, "only_players");
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        return List.of();
    }
}
