package de.crafterteam.lobbysystem.turnier;

import de.crafterteam.lobbysystem.LobbySystem;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * /turnier in der Lobby. Wird nur angemeldet, wenn das Turnier-Plugin selbst nicht auf der Lobby liegt
 * (deshalb nicht in der plugin.yml – dort würde es dem Turnier-Plugin den Befehl wegnehmen).
 */
public final class TurnierCommand extends Command {

    private final LobbySystem plugin;

    public TurnierCommand(LobbySystem plugin) {
        super("turnier", "Turniere: anmelden, ansehen, verbinden", "/turnier", List.of("turniere", "tournament"));
        this.plugin = plugin;
    }

    @Override
    public boolean execute(@NotNull CommandSender sender, @NotNull String label, @NotNull String[] args) {
        var c = plugin.configs();
        if (!(sender instanceof Player p)) {
            c.send(sender, "only_players");
            return true;
        }
        TurnierService s = plugin.turnier();
        if (s == null || !s.available()) {
            c.send(p, "turnier_none");
            return true;
        }
        String name = args.length > 1 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : "";
        switch (args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT)) {
            case "" -> TurnierMenu.open(plugin, p);
            case "join", "beitreten" -> {
                TurnierInfo t = name.isEmpty() ? s.open() : s.find(name);
                if (t == null) c.send(p, "turnier_closed");
                else s.signup(p, t);
            }
            case "leave", "verlassen" -> {
                TurnierInfo t = s.of(p);
                if (t == null) c.send(p, "turnier_not_member");
                else if (t.running()) c.send(p, "turnier_no_leave");
                else s.leave(p, t);
            }
            case "server", "verbinden" -> s.connect(p, null);
            case "team" -> team(p, s, args);
            case "tipp", "tippen", "tip" -> {
                TurnierInfo t = null;
                for (TurnierInfo x : s.all()) if (x.tippable()) t = x;
                if (t == null || !plugin.configs().cfg().turnier.tips) c.send(p, "turnier_tip_closed");
                else TurnierTips.Menu.open(plugin, p, t);
            }
            default -> c.send(p, "turnier_only_server", "input", args[0]);
        }
        return true;
    }

    /** /turnier team [create <Name> | join <Name> | leave] */
    private void team(Player p, TurnierService s, String[] args) {
        TurnierInfo t = s.of(p);
        if (t == null || !t.open()) {
            t = null;
            for (TurnierInfo x : s.all()) if (x.open() && x.team) t = x;
        }
        if (t == null || !t.team) {
            plugin.configs().send(p, t == null ? "turnier_closed" : "turnier_no_teams");
            return;
        }
        String name = args.length > 2 ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)).trim() : "";
        switch (args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT)) {
            case "create", "erstellen" -> s.team(p, t, TurnierService.Request.TEAM_CREATE, name);
            case "join", "beitreten" -> s.team(p, t, TurnierService.Request.TEAM_JOIN, name);
            case "leave", "verlassen" -> s.team(p, t, TurnierService.Request.TEAM_LEAVE, null);
            default -> new TurnierTeamMenu(plugin, p, t.id).open();
        }
    }

    @Override
    public @NotNull List<String> tabComplete(@NotNull CommandSender sender, @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        String sub = args[0].toLowerCase(Locale.ROOT);
        java.util.Collection<TurnierInfo> all = plugin.turnier() == null ? List.of() : plugin.turnier().all();
        if (args.length == 1) {
            out.addAll(List.of("join", "leave", "team", "tipp", "server"));
        } else if (args.length == 2 && sub.equals("join")) {
            for (TurnierInfo t : all) if (t.open()) out.add(t.name);
        } else if (args.length == 2 && sub.equals("team")) {
            out.addAll(List.of("create", "join", "leave"));
        } else if (args.length == 3 && sub.equals("team") && args[1].equalsIgnoreCase("join")) {
            for (TurnierInfo t : all) if (t.open() && t.team) for (TurnierInfo.Entry e : t.entries) out.add(e.name());
        }
        String start = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(start));
        return out;
    }
}
