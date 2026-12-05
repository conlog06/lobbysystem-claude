package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Anti-AFK: Ein Spieler gilt als aktiv, wenn er sich umschaut (Kopfdrehung – Wasserströme/AFK-Pools zählen nicht),
 * schreibt, Befehle nutzt, klickt oder interagiert. Wer länger als X Minuten inaktiv ist, ist AFK:
 * keine passive Keks-Produktion und keine Spielzeit-XP.
 */
public final class AfkTracker implements Listener {

    private final LobbySystem plugin;
    private final Map<UUID, Long> lastActive = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> notified = new ConcurrentHashMap<>();

    public AfkTracker(LobbySystem plugin) {
        this.plugin = plugin;
    }

    public void active(Player p) {
        lastActive.put(p.getUniqueId(), System.currentTimeMillis());
        if (notified.remove(p.getUniqueId()) != null && plugin.configs().cfg().afk.enabled) {
            plugin.configs().send(p, "afk_back");
        }
    }

    public boolean isAfk(Player p) {
        if (!plugin.configs().cfg().afk.enabled) return false;
        long minutes = Math.max(1, plugin.configs().cfg().afk.minutes);
        return System.currentTimeMillis() - lastActive.getOrDefault(p.getUniqueId(), System.currentTimeMillis()) > minutes * 60_000L;
    }

    /** Einmalig Bescheid geben, sobald jemand AFK wird (jede Sekunde aufgerufen). */
    public void check(Player p) {
        if (isAfk(p) && notified.putIfAbsent(p.getUniqueId(), Boolean.TRUE) == null) {
            plugin.configs().send(p, "afk_now");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        lastActive.put(e.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastActive.remove(e.getPlayer().getUniqueId());
        notified.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location f = e.getFrom(), t = e.getTo();
        // nur echte Kopfbewegung zählt (AFK-Pools/Wasser schieben nur die Position)
        if (Math.abs(f.getYaw() - t.getYaw()) > 2f || Math.abs(f.getPitch() - t.getPitch()) > 2f) active(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChat(AsyncChatEvent e) {
        lastActive.put(e.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        active(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent e) {
        active(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        active(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p) active(p);
    }
}
