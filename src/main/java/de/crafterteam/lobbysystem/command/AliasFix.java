package de.crafterteam.lobbysystem.command;

import de.crafterteam.lobbysystem.LobbySystem;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.List;
import java.util.Locale;

/**
 * Kurzbefehle der Minispiele (/mg, /spleef …) zuverlässig machen: Gehört der Alias auf diesem Server einem anderen Plugin
 * oder fehlt er in der Befehlsliste, wird er auf /lobbysystem:minigame umgeleitet.
 */
public final class AliasFix implements Listener {

    private static final List<String> ALIASES = List.of("mg", "minispiele", "spleef", "tntrun", "sumo");
    private final LobbySystem plugin;

    public AliasFix(LobbySystem plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String msg = event.getMessage();
        if (msg.length() < 3 || plugin.minigames() == null) return;
        int sp = msg.indexOf(' ');
        String label = (sp < 0 ? msg.substring(1) : msg.substring(1, sp)).toLowerCase(Locale.ROOT);
        if (!ALIASES.contains(label)) return;
        if (Bukkit.getCommandMap().getCommand(label) instanceof PluginCommand pc && pc.getPlugin() == plugin) return;
        String rest = sp < 0 ? "" : msg.substring(sp);
        boolean game = !label.equals("mg") && !label.equals("minispiele");
        event.setMessage("/lobbysystem:minigame" + (game && rest.isBlank() ? " " + label : rest));
    }
}
