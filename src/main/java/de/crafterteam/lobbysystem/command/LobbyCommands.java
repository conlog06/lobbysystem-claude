package de.crafterteam.lobbysystem.command;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.ConfigManager;
import de.crafterteam.lobbysystem.npc.NpcManager;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.SLoc;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** /build, /lobbycoins, /setreward, /setsettings, /setspawn, /setwarp, /warp, /spawn, /tpcoord, /lobbysystem */
public final class LobbyCommands implements TabExecutor {

    private final LobbySystem plugin;

    public LobbyCommands(LobbySystem plugin) {
        this.plugin = plugin;
    }

    private ConfigManager c() {
        return plugin.configs();
    }

    private boolean check(CommandSender sender, String perm) {
        if (c().has(sender, perm)) return true;
        c().send(sender, "no_permission");
        return false;
    }

    private Player player(CommandSender sender) {
        if (sender instanceof Player p) return p;
        c().send(sender, "only_players");
        return null;
    }

    private void usage(CommandSender sender, String usage) {
        c().send(sender, "usage", "usage", usage);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "build" -> build(sender, args);
            case "lobbycoins" -> coins(sender, args);
            case "setreward" -> npc(sender, args, NpcManager.Type.REWARD, "setreward", "reward_set", "reward_removed");
            case "setsettings" -> npc(sender, args, NpcManager.Type.SETTINGS, "setsettings", "settings_set", "settings_removed");
            case "setspawn" -> setSpawn(sender);
            case "setwarp" -> setWarp(sender, args);
            case "warp" -> warp(sender, args);
            case "spawn" -> {
                Player p = player(sender);
                if (p != null) plugin.lobby().teleportSpawn(p, true);
            }
            case "tpcoord" -> tpCoord(sender, args);
            case "pay" -> pay(sender, args);
            case "cookie" -> {
                if (args.length >= 1 && args[0].equalsIgnoreCase("info")) {
                    if (!check(sender, "cookie")) break;
                    cookieInfo(sender, args.length >= 2 ? args[1] : null);
                    break;
                }
                Player p = player(sender);
                if (p == null || !check(sender, "cookie")) break;
                if (!c().cfg().cookieClicker.enabled) break;
                new de.crafterteam.lobbysystem.gui.CookieMenu(plugin, p).open();
            }
            case "givecookies" -> giveCookies(sender, args);
            case "geschenke" -> presents(sender, args);
            case "quests" -> {
                if (sender instanceof Player qp) de.crafterteam.lobbysystem.gui.WeeklyMenu.open(plugin, qp, args.length == 0 || !args[0].toLowerCase().startsWith("w"));
            }
            case "advent" -> {
                Player p = player(sender);
                if (p != null) plugin.advent().open(p);
            }
            case "level" -> level(sender, args);
            case "setleaderboard" -> setLeaderboard(sender, args);
            case "minigames" -> {
                Player p = player(sender);
                if (p != null) new de.crafterteam.lobbysystem.gui.FunMenu(plugin, p).open();
            }
            case "season" -> {
                Player p = player(sender);
                if (p != null && c().cfg().season.enabled) new de.crafterteam.lobbysystem.gui.SeasonMenu(plugin, p).open();
            }
            case "crates" -> {
                Player p = player(sender);
                if (p != null && c().cfg().crates.enabled) new de.crafterteam.lobbysystem.gui.CrateMenu(plugin, p).open();
            }
            case "setcrate" -> {
                Player p = player(sender);
                if (p == null || !check(sender, "setcrate")) break;
                boolean remove = args.length >= 1 && args[0].equalsIgnoreCase("remove");
                plugin.crateWorld().set(remove ? null : p.getLocation().getBlock().getLocation().add(0.5, 0, 0.5));
                c().send(p, remove ? "crate_removed" : "crate_set");
            }
            case "setgamenpc" -> setGameNpc(sender, args);
            case "duel" -> duel(sender, args);
            case "setduel" -> setDuel(sender, args);
            case "tictactoe" -> board(sender, args, de.crafterteam.lobbysystem.gui.BoardGameMenu.Game.TICTACTOE);
            case "viergewinnt" -> board(sender, args, de.crafterteam.lobbysystem.gui.BoardGameMenu.Game.CONNECT4);
            case "booster" -> booster(sender, args);
            case "vote" -> {
                var links = new StringBuilder();
                for (String l : c().cfg().votes.links) {
                    links.append("<newline><dark_gray> » </dark_gray><aqua><click:open_url:'").append(l).append("'><hover:show_text:'Öffnen'>")
                            .append(Text.escape(l)).append("</hover></click>");
                }
                c().send(sender, "vote_links", "links", links.toString());
            }
            case "setcookie" -> {
                Player p = player(sender);
                if (p == null || !check(sender, "setcookie")) break;
                boolean remove = args.length >= 1 && args[0].equalsIgnoreCase("remove");
                Location loc = p.getLocation().getBlock().getLocation().add(0.5, 0, 0.5);
                plugin.cookieWorld().set(remove ? null : loc);
                c().send(p, remove ? "cookie_removed" : "cookie_set");
            }
            case "lobbyswitcher" -> {
                Player p = player(sender);
                if (p != null) de.crafterteam.lobbysystem.gui.LobbySwitcherMenu.open(plugin, p);
            }
            case "lobbysystem" -> admin(sender, args);
            case "rankshop" -> {
                Player p = player(sender);
                if (p == null) return true;
                if (!c().cfg().rankShop.enabled) c().send(p, "rankshop_disabled");
                else new de.crafterteam.lobbysystem.gui.RankShopMenu(plugin, p).open();
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- /build

    private void build(CommandSender sender, String[] args) {
        if (args.length >= 1) {
            if (!check(sender, "build_others")) return;
            Player target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                c().send(sender, "player_not_found", "name", args[0]);
                return;
            }
            boolean on = plugin.lobby().toggleBuild(target);
            c().send(target, on ? "build_on" : "build_off");
            c().send(sender, "build_other", "name", target.getName(), "state", c().raw(on ? "state_on" : "state_off"));
            return;
        }
        Player p = player(sender);
        if (p == null || !check(sender, "build")) return;
        boolean on = plugin.lobby().toggleBuild(p);
        c().send(p, on ? "build_on" : "build_off");
    }

    // ---------------------------------------------------------------- /lobbycoins

    private void coins(CommandSender sender, String[] args) {
        String u = "/lobbycoins <add|remove|set|get> <Spieler> [Coins]";
        if (args.length == 0 || (args.length == 1 && args[0].equalsIgnoreCase("get"))) {
            Player p = player(sender);
            if (p == null) return;
            c().send(p, "coins_get_self", "amount", Text.formatNumber(plugin.data().get(p).coins()));
            return;
        }
        String mode = args[0].toLowerCase(Locale.ROOT);
        if (mode.equals("get")) {
            if (!check(sender, "coins_get_others")) return;
            String name = args[1];
            Player online = Bukkit.getPlayerExact(name);
            if (online != null) {
                c().send(sender, "coins_get", "name", online.getName(), "amount", Text.formatNumber(plugin.data().get(online).coins()));
                return;
            }
            plugin.data().offlineCoins(name).whenComplete((res, err) -> sync(() -> {
                if (err != null || res == null || res.isEmpty()) c().send(sender, "player_not_found", "name", name);
                else c().send(sender, "coins_get", "name", res.get().name(), "amount", Text.formatNumber(res.get().coins()));
            }));
            return;
        }
        if (!mode.equals("add") && !mode.equals("remove") && !mode.equals("set")) {
            usage(sender, u);
            return;
        }
        if (!check(sender, "coins")) return;
        if (args.length < 3) {
            usage(sender, u);
            return;
        }
        long amount;
        try {
            amount = Long.parseLong(args[2]);
            if (amount < 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            c().send(sender, "invalid_number");
            return;
        }
        String name = args[1];
        String key = "coins_" + mode;
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            PlayerData d = plugin.data().get(online);
            switch (mode) {
                case "add" -> plugin.coins().addCoins(online.getUniqueId(), amount, "command");
                case "remove" -> plugin.coins().change(online.getUniqueId(), -amount, "command");
                default -> plugin.coins().setCoins(online.getUniqueId(), amount, "command");
            }
            plugin.data().save(d);
            c().send(sender, key, "name", online.getName(), "amount", Text.formatNumber(amount));
            return;
        }
        long finalAmount = amount;
        plugin.data().offlineModify(name, mode, amount).whenComplete((res, err) -> sync(() -> {
            Optional<?> r = res;
            if (err != null || r == null || r.isEmpty()) c().send(sender, "player_not_found", "name", name);
            else c().send(sender, key, "name", res.get().name(), "amount", Text.formatNumber(finalAmount));
        }));
    }

    // ---------------------------------------------------------------- Geschenkesuche

    private void presents(CommandSender sender, String[] args) {
        var ph = plugin.presents();
        if (ph == null) return;
        if (args.length == 0 || !c().has(sender, "presents_admin")) {
            Player p = player(sender);
            if (p != null) ph.status(p);
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "add" -> {
                Player p = player(sender);
                if (p == null) return;
                if (ph.add(p.getLocation())) c().send(p, "present_added", "index", Integer.toString(ph.spots().size()));
            }
            case "remove" -> {
                Player p = player(sender);
                if (p == null) return;
                c().send(p, ph.removeNear(p.getLocation()) ? "present_removed" : "present_none_near");
            }
            case "clear" -> {
                ph.clear();
                c().send(sender, "present_cleared");
            }
            case "list" -> c().send(sender, "present_list", "list", String.join(", ", ph.list()));
            default -> c().send(sender, "present_admin_help");
        }
    }

    // ---------------------------------------------------------------- Kekse

    private void cookieInfo(CommandSender sender, String name) {
        if (name == null) {
            Player p = player(sender);
            if (p == null) return;
            name = p.getName();
        }
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            PlayerData d = plugin.data().get(online);
            String[] v = plugin.cookies().info(d::cookie, d.cookies());
            String n = online.getName();
            double cookies = d.cookies();
            plugin.database().submit(con -> de.crafterteam.lobbysystem.storage.PlayerDataManager.cookiePlace(con, cookies))
                    .whenComplete((place, err) -> sync(() -> sendCookieInfo(sender, n, v, err == null ? place : 0)));
            return;
        }
        String finalName = name;
        plugin.data().cookieInfo(name).whenComplete((res, err) -> sync(() -> {
            if (err != null || res == null || res.isEmpty()) {
                c().send(sender, "player_not_found", "name", finalName);
                return;
            }
            var info = res.get();
            java.util.Map<String, Long> data = new java.util.HashMap<>();
            for (String part : info.data().split(";")) {
                int i = part.indexOf('=');
                if (i <= 0) continue;
                try {
                    data.put(part.substring(0, i), Long.parseLong(part.substring(i + 1)));
                } catch (NumberFormatException ignored) {
                }
            }
            sendCookieInfo(sender, info.name(), plugin.cookies().info(k -> data.getOrDefault(k, 0L), info.cookies()), info.place());
        }));
    }

    private void sendCookieInfo(CommandSender sender, String name, String[] v, long place) {
        c().send(sender, "cookie_info", "name", name, "cookies", v[0], "per_click", v[1], "per_second", v[2],
                "baked", v[3], "upgrades", v[4], "kek", v[5], "place", place <= 0 ? "?" : Long.toString(place));
    }

    private void giveCookies(CommandSender sender, String[] args) {
        if (!check(sender, "cookies_give")) return;
        if (args.length < 2) {
            usage(sender, "/givecookies <Spieler> <Anzahl>");
            return;
        }
        double amount;
        try {
            String raw = args[1].toLowerCase(Locale.ROOT).replace("_", "");
            double mult = 1;
            if (raw.endsWith("k")) mult = 1e3;
            else if (raw.endsWith("m")) mult = 1e6;
            else if (raw.endsWith("b")) mult = 1e9;
            if (mult > 1) raw = raw.substring(0, raw.length() - 1);
            amount = Double.parseDouble(raw) * mult;
            if (!Double.isFinite(amount) || amount == 0 || Math.abs(amount) > 1e15) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            c().send(sender, "invalid_number");
            return;
        }
        String amountText = de.crafterteam.lobbysystem.progression.CookieManager.format(amount);
        Player online = Bukkit.getPlayerExact(args[0]);
        if (online != null) {
            PlayerData d = plugin.data().get(online);
            d.addCookies(amount);
            plugin.data().save(d);
            c().send(sender, "cookies_given", "name", online.getName(), "amount", amountText,
                    "total", de.crafterteam.lobbysystem.progression.CookieManager.format(d.cookies()));
            if (amount > 0 && online != sender) c().send(online, "cookies_received", "amount", amountText);
            return;
        }
        String name = args[0];
        plugin.data().offlineAddCookies(name, amount).whenComplete((res, err) -> sync(() -> {
            if (err != null || res == null || res.isEmpty()) c().send(sender, "player_not_found", "name", name);
            else c().send(sender, "cookies_given", "name", res.get().name(), "amount", amountText,
                    "total", de.crafterteam.lobbysystem.progression.CookieManager.format(res.get().cookies()));
        }));
    }

    // ---------------------------------------------------------------- /pay & Bestenlisten

    private void pay(CommandSender sender, String[] args) {
        Player p = player(sender);
        if (p == null || !check(sender, "pay")) return;
        if (args.length < 2) {
            usage(sender, "/pay <Spieler> <Coins>");
            return;
        }
        long amount;
        try {
            amount = Long.parseLong(args[1]);
            if (amount <= 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            c().send(p, "invalid_number");
            return;
        }
        if (args[0].equalsIgnoreCase(p.getName())) {
            c().send(p, "pay_self");
            return;
        }
        if (plugin.data().get(p).coins() < amount) {
            c().send(p, "pay_not_enough");
            return;
        }
        plugin.data().lookup(args[0]).thenAccept(opt -> sync(() -> {
            if (opt.isEmpty()) {
                c().send(p, "player_not_found", "name", args[0]);
                return;
            }
            var target = opt.get();
            plugin.coins().transfer(p.getUniqueId(), target.uuid(), amount, "pay").thenAccept(ok -> sync(() -> {
                if (!ok) {
                    c().send(p, "pay_not_enough");
                    return;
                }
                String amt = Text.formatNumber(amount);
                c().send(p, "pay_sent", "name", target.name(), "amount", amt);
                plugin.messenger().send(target.name(), c().msg("pay_received", "name", p.getName(), "amount", amt));
            }));
        }));
    }

    private void level(CommandSender sender, String[] args) {
        Player target = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : (sender instanceof Player p ? p : null);
        if (target == null) {
            c().send(sender, "player_not_found", "name", args.length >= 1 ? args[0] : "-");
            return;
        }
        long xp = plugin.data().get(target).xp();
        var lv = plugin.levels();
        int level = lv.level(xp);
        c().send(sender, "level_info", "name", target.getName(), "level", Integer.toString(level),
                "xp", Text.formatNumber(lv.progress(xp)), "needed", Text.formatNumber(lv.needed(level)), "bar", lv.bar(xp, 30));
    }

    // ---------------------------------------------------------------- Spielmodus-NPCs, Duelle, Brettspiele, Booster

    private void setGameNpc(CommandSender sender, String[] args) {
        Player p = player(sender);
        if (p == null || !check(sender, "setgamenpc")) return;
        String ids = String.join(", ", c().cfg().gameNpcs.list.stream().map(n -> n.id).toList()) + ", podest1, podest2, podest3";
        boolean remove = args.length >= 2 && args[0].equalsIgnoreCase("remove");
        var npc = args.length == 0 ? null : plugin.gameNpcs().find(remove ? args[1] : args[0]);
        if (npc == null) {
            usage(sender, "/setgamenpc [remove] <id>");
            c().send(p, "gamenpc_unknown", "ids", ids);
            return;
        }
        Location loc = p.getLocation().getBlock().getLocation().add(0.5, 0, 0.5);
        loc.setYaw(Math.round(p.getLocation().getYaw() / 45f) * 45f);
        plugin.gameNpcs().set(npc, remove ? null : loc);
        c().send(p, remove ? "gamenpc_removed" : "gamenpc_set", "id", npc.id);
    }

    private void duel(CommandSender sender, String[] args) {
        Player p = player(sender);
        if (p == null || !check(sender, "duel") || !c().cfg().duels.enabled) return;
        if (args.length == 0) {
            new de.crafterteam.lobbysystem.gui.DuelHubMenu(plugin, p).open();
            return;
        }
        String sub0 = args[0].toLowerCase(java.util.Locale.ROOT);
        switch (sub0) {
            case "leave", "verlassen" -> {
                plugin.combat().leaveDuel(p);
                return;
            }
            case "menu", "menü" -> {
                new de.crafterteam.lobbysystem.gui.DuelHubMenu(plugin, p).open();
                return;
            }
            case "ranked" -> {
                if (c().cfg().duels.ranked.enabled) plugin.duelQueue().join(p, de.crafterteam.lobbysystem.lobby.DuelQueue.Mode.RANKED);
                return;
            }
            case "2v2" -> {
                plugin.duelQueue().join(p, de.crafterteam.lobbysystem.lobby.DuelQueue.Mode.TWOS);
                return;
            }
            case "top", "elo" -> {
                de.crafterteam.lobbysystem.gui.EloTopMenu.open(plugin, p, "duels");
                return;
            }
            case "spectate", "zuschauen", "watch" -> {
                Player t = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
                if (t == null) new de.crafterteam.lobbysystem.gui.DuelHubMenu.Running(plugin, p).open();
                else plugin.combat().watch(p, t);
                return;
            }
            case "party" -> {
                if (args.length >= 3 && args[1].equalsIgnoreCase("accept")) {
                    Player from = Bukkit.getPlayerExact(args[2]);
                    if (from != null) plugin.duelQueue().partyAccept(p, from);
                    else c().send(p, "player_not_found", "name", args[2]);
                } else if (args.length >= 2) {
                    Player t = Bukkit.getPlayerExact(args[1]);
                    if (t == null) c().send(p, "player_not_found", "name", args[1]);
                    else plugin.duelQueue().partyChallenge(p, t, args.length >= 3 ? args[2] : null);
                } else usage(sender, "/duel party <Spieler> [Kit] | /duel party accept <Spieler>");
                return;
            }
            case "turnier", "tournament" -> {
                var t = plugin.tournament();
                String a1 = args.length > 1 ? args[1].toLowerCase(java.util.Locale.ROOT) : "join";
                switch (a1) {
                    case "start" -> {
                        if (!p.hasPermission("lobbysystem.duel.tournament")) c().send(p, "no_permission");
                        else t.open(p, args.length > 2 ? args[2] : null);
                    }
                    case "stop", "abbrechen" -> {
                        if (!p.hasPermission("lobbysystem.duel.tournament")) c().send(p, "no_permission");
                        else t.cancel("tournament_cancelled_admin");
                    }
                    default -> t.join(p);
                }
                return;
            }
            default -> {
            }
        }
        if (args[0].equalsIgnoreCase("kit")) {
            var kits = plugin.combat().kits();
            String sub = args.length > 1 ? args[1].toLowerCase(java.util.Locale.ROOT) : "";
            if (sub.equals("code") && args.length > 2 && !kits.editing(p)) kits.redeem(p, args[2]);
            else if (!kits.editing(p)) kits.enter(p);
            else switch (sub) {
                case "save", "speichern" -> kits.save(p);
                case "reset" -> kits.reset(p);
                case "leave", "verlassen" -> kits.leave(p, true);
                case "enchant", "verzaubern" -> kits.openEnchant(p);
                case "list", "kits" -> kits.openSlots(p);
                case "code" -> {
                    if (args.length > 2) kits.redeem(p, args[2]);
                }
                default -> kits.openItems(p);
            }
            return;
        }
        boolean accept = args[0].equalsIgnoreCase("accept"), deny = args[0].equalsIgnoreCase("deny");
        String name = (accept || deny) && args.length >= 2 ? args[1] : args[0];
        Player target = Bukkit.getPlayerExact(name);
        if (target == null) {
            c().send(p, "player_not_found", "name", name);
            return;
        }
        if (accept) plugin.combat().accept(p, target);
        else if (deny) plugin.combat().deny(p, target);
        else if (args.length >= 2) {
            var kits = plugin.combat().kits();
            String kit = args[1].equalsIgnoreCase("eigenes") || args[1].equalsIgnoreCase("custom") ? de.crafterteam.lobbysystem.lobby.DuelKits.CUSTOM
                    : kits.kit(args[1]) != null ? kits.kit(args[1]).id : null;
            if (kit == null) {
                usage(sender, "/duel <Spieler> <" + String.join("|", kits.kits().stream().map(k -> k.id).toList()) + "|eigenes>");
                return;
            }
            plugin.combat().request(p, target, kit);
        } else if (p.equals(target)) {
            plugin.combat().request(p, target);
        } else plugin.combat().kits().openSelect(p, target);
    }

    private void setDuel(CommandSender sender, String[] args) {
        Player p = player(sender);
        if (p == null || !check(sender, "setduel")) return;
        if (args.length >= 1 && args[0].equalsIgnoreCase("generate")) {
            int count = 1;
            try {
                if (args.length >= 2) count = Math.max(1, Math.min(20, Integer.parseInt(args[1])));
            } catch (NumberFormatException e) {
                c().send(p, "invalid_number");
                return;
            }
            int n = plugin.duelArenas().generate(count);
            c().send(p, "duel_generated", "count", Integer.toString(n), "world", c().cfg().duels.world);
            return;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("kitzone")) {
            plugin.combat().kits().setZone(p);
            c().send(p, "duel_kitzone_set");
            return;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("remove")) {
            plugin.combat().removeArena(args[1]);
            c().send(p, "duel_arena_removed", "arena", args[1]);
            return;
        }
        if (args.length < 2 || !(args[1].equals("1") || args[1].equals("2"))) {
            usage(sender, "/setduel <Arena> <1|2> | /setduel remove <Arena> | /setduel generate [Anzahl]");
            return;
        }
        plugin.combat().setArena(args[0], Integer.parseInt(args[1]), p.getLocation());
        c().send(p, "duel_arena_set", "arena", args[0], "pos", args[1]);
    }

    private void board(CommandSender sender, String[] args, de.crafterteam.lobbysystem.gui.BoardGameMenu.Game game) {
        Player p = player(sender);
        if (p == null || !c().cfg().boardGames.enabled) return;
        String cmd = de.crafterteam.lobbysystem.lobby.BoardGameInvites.command(game);
        if (args.length == 0) {
            usage(sender, "/" + cmd + " <Spieler> | /" + cmd + " accept|deny <Spieler>");
            return;
        }
        boolean accept = args[0].equalsIgnoreCase("accept"), deny = args[0].equalsIgnoreCase("deny");
        String name = (accept || deny) && args.length >= 2 ? args[1] : args[0];
        Player target = Bukkit.getPlayerExact(name);
        if (target == null) {
            c().send(p, "player_not_found", "name", name);
            return;
        }
        if (accept) plugin.boardGames().accept(p, target, game);
        else if (deny) plugin.boardGames().deny(p, target);
        else plugin.boardGames().invite(p, target, game);
    }

    private void booster(CommandSender sender, String[] args) {
        if (args.length >= 4 && args[0].equalsIgnoreCase("start")) {
            if (!check(sender, "booster_admin")) return;
            try {
                double mult = Double.parseDouble(args[2].replace(",", "."));
                int minutes = Integer.parseInt(args[3]);
                plugin.boosters().start(args[1], mult, minutes, sender.getName());
            } catch (NumberFormatException e) {
                c().send(sender, "invalid_number");
            }
            return;
        }
        if (args.length >= 4 && args[0].equalsIgnoreCase("give")) {
            if (!check(sender, "booster_admin")) return;
            Player t = Bukkit.getPlayerExact(args[1]);
            if (t == null) {
                c().send(sender, "player_not_found", "name", args[1]);
                return;
            }
            try {
                plugin.data().get(t).addExtra("booster." + (args[2].equalsIgnoreCase("xp") ? "xp" : "coins"), Long.parseLong(args[3]));
                c().send(sender, "setting_changed", "setting", "Booster", "state", "<green>+" + args[3]);
            } catch (NumberFormatException e) {
                c().send(sender, "invalid_number");
            }
            return;
        }
        var active = plugin.boosters().active();
        var events = plugin.boosters().runningEvents();
        if (active.isEmpty() && events.isEmpty()) {
            c().send(sender, "booster_none");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (var b : active) {
            sb.append("<newline><dark_gray> » </dark_gray><yellow>").append(de.crafterteam.lobbysystem.progression.BoosterManager.fmt(b.multiplier()))
                    .append("× ").append(b.type().equals("xp") ? "XP" : "Coins").append(" <gray>von <white>").append(Text.escape(b.owner()))
                    .append(" <dark_gray>(</dark_gray><gray>noch ").append(b.minutesLeft()).append(" min<dark_gray>)");
        }
        for (var e : events) {
            sb.append("<newline><dark_gray> » </dark_gray>").append(e.name).append(" <yellow>")
                    .append(de.crafterteam.lobbysystem.progression.BoosterManager.fmt(e.multiplier)).append("× ").append(e.type.equals("xp") ? "XP" : "Coins");
        }
        c().send(sender, "booster_active", "boosters", sb.toString());
        if (sender instanceof Player p && !c().has(p, "booster_admin")) return;
        sender.sendMessage(Text.parse("<dark_gray> » </dark_gray><gray>/booster start <coins|xp> <Faktor> <Minuten> · /booster give <Spieler> <coins|xp> <Anzahl>"));
    }

    private void setLeaderboard(CommandSender sender, String[] args) {
        Player p = player(sender);
        if (p == null || !check(sender, "setleaderboard")) return;
        boolean remove = args.length >= 2 && args[0].equalsIgnoreCase("remove");
        var type = args.length == 0 ? null : plugin.leaderboards().board(remove ? args[1] : args[0]);
        if (type == null) {
            usage(sender, "/setleaderboard [remove] <coins|playtime|streak|level|cookies|friends|<spiel>_<wins|kills|deaths|games|level>>");
            c().send(p, "leaderboard_types");
            return;
        }
        plugin.leaderboards().set(type, remove ? null : p.getLocation());
        c().send(p, remove ? "leaderboard_removed" : "leaderboard_set", "type", type.key());
    }

    // ---------------------------------------------------------------- NPCs, Spawn, Warps

    private void npc(CommandSender sender, String[] args, NpcManager.Type type, String perm, String setMsg, String removeMsg) {
        Player p = player(sender);
        if (p == null || !check(sender, perm)) return;
        if (args.length >= 1 && args[0].equalsIgnoreCase("remove")) {
            plugin.npcs().set(type, null);
            c().send(p, removeMsg);
            return;
        }
        Location loc = p.getLocation();
        loc.setPitch(0);
        plugin.npcs().set(type, loc);
        c().send(p, setMsg);
    }

    private void setSpawn(CommandSender sender) {
        Player p = player(sender);
        if (p == null || !check(sender, "setspawn")) return;
        c().locations().spawn = SLoc.of(p.getLocation());
        c().saveLocations();
        p.getWorld().setSpawnLocation(p.getLocation());
        c().send(p, "spawn_set");
    }

    private void setWarp(CommandSender sender, String[] args) {
        if (!check(sender, "setwarp")) return;
        String u = "/setwarp <Name> | /setwarp remove <Name> | /setwarp list";
        if (args.length == 0) {
            usage(sender, u);
            return;
        }
        if (args[0].equalsIgnoreCase("list")) {
            c().send(sender, "warp_list", "warps", c().warps().isEmpty() ? "-" : String.join(", ", c().warps().keySet()));
            return;
        }
        if (args[0].equalsIgnoreCase("remove") || args[0].equalsIgnoreCase("delete")) {
            if (args.length < 2) {
                usage(sender, u);
                return;
            }
            String name = args[1].toLowerCase(Locale.ROOT);
            if (c().warps().remove(name) == null) {
                c().send(sender, "warp_not_found", "warp", name);
                return;
            }
            c().saveWarps();
            c().send(sender, "warp_removed", "warp", name);
            return;
        }
        Player p = player(sender);
        if (p == null) return;
        String name = args[0].toLowerCase(Locale.ROOT);
        if (!name.matches("[a-z0-9_\\-]{1,32}")) {
            usage(sender, u);
            return;
        }
        c().warps().put(name, SLoc.of(p.getLocation()));
        c().saveWarps();
        c().send(p, "warp_set", "warp", name);
    }

    private void warp(CommandSender sender, String[] args) {
        Player p = player(sender);
        if (p == null || !check(sender, "warp")) return;
        if (args.length == 0) {
            c().send(p, "warp_list", "warps", c().warps().isEmpty() ? "-" : String.join(", ", c().warps().keySet()));
            return;
        }
        plugin.lobby().runTarget(p, "warp:" + args[0]);
    }

    // ---------------------------------------------------------------- /tpcoord

    private void tpCoord(CommandSender sender, String[] args) {
        Player p = player(sender);
        if (p == null || !check(sender, "tpcoord")) return;
        if (args.length < 3) {
            usage(sender, "/tpcoord <x> <y> <z> [Welt] [Yaw] [Pitch]");
            return;
        }
        Location base = p.getLocation();
        try {
            double x = coord(args[0], base.getX());
            double y = coord(args[1], base.getY());
            double z = coord(args[2], base.getZ());
            World world = base.getWorld();
            if (args.length >= 4) {
                world = Bukkit.getWorld(args[3]);
                if (world == null) {
                    c().send(p, "world_not_found", "world", args[3]);
                    return;
                }
            }
            float yaw = args.length >= 5 ? Float.parseFloat(args[4]) : base.getYaw();
            float pitch = args.length >= 6 ? Float.parseFloat(args[5]) : base.getPitch();
            Location target = new Location(world, x, y, z, yaw, pitch);
            plugin.lobby().teleport(p, target, true);
            c().send(p, "tpcoord_done", "x", fmt(x), "y", fmt(y), "z", fmt(z), "world", world.getName());
        } catch (NumberFormatException e) {
            c().send(p, "invalid_number");
        }
    }

    /** Unterstützt relative Koordinaten (~, ~5). */
    private static double coord(String s, double current) {
        if (s.startsWith("~")) return current + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0);
        return Double.parseDouble(s);
    }

    private static String fmt(double d) {
        return String.format(Locale.ROOT, "%.1f", d);
    }

    // ---------------------------------------------------------------- /lobbysystem

    private void admin(CommandSender sender, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("setupranks")) {
            if (!check(sender, "reload")) return;
            if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
                c().send(sender, "rankshop_no_luckperms");
                return;
            }
            int n = 0;
            for (String cmd : c().cfg().rankShop.setupCommands) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.startsWith("/") ? cmd.substring(1) : cmd);
                n++;
            }
            c().send(sender, "setupranks_done", "count", Integer.toString(n));
            return;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("perf")) {
            if (!sender.hasPermission("lobbysystem.admin") && !sender.isOp()) {
                c().send(sender, "no_permission");
                return;
            }
            boolean reset = args.length > 1 && args[1].equalsIgnoreCase("reset");
            sender.sendMessage(Text.parse(c().cfg().prefix + "<gold>Lobby-Performance"));
            for (String line : plugin.perfReport(reset)) sender.sendMessage(Text.parse(line));
            if (reset) sender.sendMessage(Text.parse("<gray>Messwerte zurückgesetzt."));
            return;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("update")) {
            if (!sender.hasPermission("lobbysystem.update")) {
                c().send(sender, "no_permission");
                return;
            }
            if (plugin.updater() == null) return;
            sender.sendMessage(Text.parse(c().cfg().prefix + "<gray>Suche nach Updates…"));
            plugin.updater().check(sender);
            return;
        }
        if (args.length >= 1 && (args[0].equalsIgnoreCase("versionen") || args[0].equalsIgnoreCase("versions"))) {
            Player p = player(sender);
            if (p == null) return;
            if (!sender.hasPermission("lobbysystem.update")) c().send(sender, "no_permission");
            else de.crafterteam.lobbysystem.gui.VersionsMenu.open(plugin, p);
            return;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("mapsetup")) {
            if (!check(sender, "mapsetup")) return;
            Player p = player(sender);
            if (p == null) return;
            java.util.List<String> steps = new de.crafterteam.lobbysystem.lobby.MapSetup(plugin).apply(p);
            if (steps.isEmpty()) c().send(sender, "mapsetup_wrong_map");
            else c().send(sender, "mapsetup_done", "steps", String.join(", ", steps));
            return;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
            if (!check(sender, "reload")) return;
            plugin.reload();
            c().send(sender, "reloaded");
            return;
        }
        var lic = plugin.licenses().active();
        sender.sendMessage(Text.parse(c().cfg().prefix + "<gray>LobbySystem <white>v" + plugin.getPluginMeta().getVersion()
                + "</white> <dark_gray>|</dark_gray> <gray>Paper 1.21.10 – 26.3 <dark_gray>|</dark_gray> <gray>by <gold>" + "SujucDerBreite"));
        sender.sendMessage(Text.parse(c().cfg().prefix + "<gray>Lizenz: " + (lic == null ? (plugin.licenses().ownerMode() ? "<gold>Owner" : "<red>keine")
                : "<white>" + Text.escape(lic.holder()) + " <dark_gray>(" + lic.expiresText() + ")")
                + " <dark_gray>|</dark_gray> <gray>Speicher: <white>" + (plugin.database().isMySql() ? "MySQL" : "SQLite")));
    }

    private void sync(Runnable r) {
        Bukkit.getScheduler().runTask(plugin, r);
    }

    // ---------------------------------------------------------------- Tab-Completion

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "build" -> {
                if (args.length == 1 && c().has(sender, "build_others")) return Cmds.players(args[0]);
            }
            case "lobbycoins" -> {
                if (args.length == 1) return Cmds.filter(List.of("add", "remove", "set", "get"), args[0]);
                if (args.length == 2) return Cmds.players(args[1]);
                if (args.length == 3 && !args[0].equalsIgnoreCase("get")) return Cmds.filter(List.of("100", "1000", "10000"), args[2]);
            }
            case "setreward", "setsettings" -> {
                if (args.length == 1) return Cmds.filter(List.of("remove"), args[0]);
            }
            case "setwarp" -> {
                if (args.length == 1) {
                    List<String> l = new ArrayList<>(List.of("remove", "list"));
                    return Cmds.filter(l, args[0]);
                }
                if (args.length == 2 && args[0].equalsIgnoreCase("remove")) return Cmds.filter(new ArrayList<>(c().warps().keySet()), args[1]);
            }
            case "warp" -> {
                if (args.length == 1) return Cmds.filter(new ArrayList<>(c().warps().keySet()), args[0]);
            }
            case "tpcoord" -> {
                if (args.length >= 1 && args.length <= 3) return List.of("~");
                if (args.length == 4) return Cmds.filter(Bukkit.getWorlds().stream().map(World::getName).toList(), args[3]);
            }
            case "lobbysystem" -> {
                if (args.length == 1) return Cmds.filter(List.of("reload", "info", "mapsetup", "setupranks", "update", "versionen", "perf"), args[0]);
            }
            case "cookie" -> {
                if (args.length == 1) return Cmds.filter(List.of("info"), args[0]);
                if (args.length == 2 && args[0].equalsIgnoreCase("info")) return Cmds.players(args[1]);
            }
            case "geschenke" -> {
                if (args.length == 1 && c().has(sender, "presents_admin")) return Cmds.filter(List.of("add", "remove", "clear", "list"), args[0]);
            }
            case "givecookies" -> {
                if (args.length == 1) return Cmds.players(args[0]);
                if (args.length == 2) return Cmds.filter(List.of("1000", "100k", "1m", "-1000"), args[1]);
            }
            case "pay" -> {
                if (args.length == 1) return Cmds.players(args[0]);
                if (args.length == 2) return Cmds.filter(List.of("10", "100", "1000"), args[1]);
            }
            case "duel", "tictactoe", "viergewinnt" -> {
                if (args.length == 1) {
                    List<String> l = new ArrayList<>(Cmds.players(args[0]));
                    l.addAll(Cmds.filter(name.equals("duel") ? List.of("accept", "deny", "leave", "kit", "ranked", "2v2", "party", "turnier", "zuschauen", "top")
                            : List.of("accept", "deny"), args[0]));
                    return l;
                }
                if (args.length == 2 && name.equals("duel") && args[0].equalsIgnoreCase("kit"))
                    return Cmds.filter(List.of("items", "save", "reset", "leave", "enchant", "code"), args[1]);
                if (args.length == 2 && name.equals("duel") && args[0].equalsIgnoreCase("turnier"))
                    return Cmds.filter(List.of("join", "start", "stop"), args[1]);
                if (args.length == 2 && name.equals("duel") && (args[0].equalsIgnoreCase("party") || args[0].equalsIgnoreCase("zuschauen")))
                    return Cmds.players(args[1]);
                if (args.length == 2 && name.equals("duel") && !List.of("accept", "deny", "leave", "ranked", "2v2", "party", "turnier", "zuschauen", "top", "kit").contains(args[0].toLowerCase(java.util.Locale.ROOT))) {
                    List<String> k = new ArrayList<>(plugin.combat().kits().kits().stream().map(x -> x.id).toList());
                    k.add("eigenes");
                    return Cmds.filter(k, args[1]);
                }
                if (args.length == 2) return Cmds.players(args[1]);
            }
            case "setgamenpc" -> {
                List<String> ids = new ArrayList<>(c().cfg().gameNpcs.list.stream().map(n -> n.id).toList());
                ids.addAll(List.of("podest1", "podest2", "podest3"));
                if (args.length == 1) {
                    ids.add("remove");
                    return Cmds.filter(ids, args[0]);
                }
                if (args.length == 2) return Cmds.filter(ids, args[1]);
            }
            case "setduel" -> {
                if (args.length == 1) {
                    List<String> l = new ArrayList<>(c().locations().duelArenas.keySet());
                    l.add("remove");
                    l.add("generate");
                    l.add("kitzone");
                    return Cmds.filter(l, args[0]);
                }
                if (args.length == 2 && !args[0].equalsIgnoreCase("remove")) return List.of("1", "2");
            }
            case "booster" -> {
                if (args.length == 1) return Cmds.filter(List.of("start", "give"), args[0]);
                if (args.length == 2 && args[0].equalsIgnoreCase("start")) return Cmds.filter(List.of("coins", "xp"), args[1]);
                if (args.length == 2) return Cmds.players(args[1]);
                if (args.length == 3 && args[0].equalsIgnoreCase("start")) return List.of("1.5", "2", "3");
                if (args.length == 3) return Cmds.filter(List.of("coins", "xp"), args[2]);
                if (args.length == 4 && args[0].equalsIgnoreCase("start")) return List.of("30", "60", "120");
            }
            case "setcrate" -> {
                if (args.length == 1) return Cmds.filter(List.of("remove"), args[0]);
            }
            case "setleaderboard" -> {
                List<String> types = List.of("coins", "playtime", "streak", "level", "cookies", "friends", "missilewars_wins", "missilewars_kills", "missilewars_level", "bedwars_wins", "turnier_wins", "turnier_points");
                if (args.length == 1) {
                    List<String> l = new ArrayList<>(types);
                    l.add("remove");
                    return Cmds.filter(l, args[0]);
                }
                if (args.length == 2 && args[0].equalsIgnoreCase("remove")) return Cmds.filter(types, args[1]);
            }
            default -> {
            }
        }
        return List.of();
    }
}
