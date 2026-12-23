package de.crafterteam.lobbysystem.event;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.minigame.MiniGameManager;
import de.crafterteam.lobbysystem.util.SLoc;
import de.crafterteam.lobbysystem.util.Text;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Lobby-Events nach Zeitplan (events.schedule in der config.json) oder per /event start.
 * Format: "&lt;Wann&gt; &lt;Uhrzeit&gt; &lt;Event&gt;" – Wann: DAILY, Wochentage (SA oder FR,SA) oder MM-dd; Uhrzeit: HH:mm oder *:mm (stündlich);
 * Event: presents, boss, tournament[:kit], minigame[:spleef|tntrun|sumo|snowball].
 */
public final class EventManager implements TabExecutor {

    public static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final Map<String, DayOfWeek> DAYS = Map.of("MO", DayOfWeek.MONDAY, "DI", DayOfWeek.TUESDAY, "MI", DayOfWeek.WEDNESDAY,
            "DO", DayOfWeek.THURSDAY, "FR", DayOfWeek.FRIDAY, "SA", DayOfWeek.SATURDAY, "SO", DayOfWeek.SUNDAY);
    private static final List<String> TYPES = List.of("presents", "boss", "tournament", "minigame", "silvester");

    /** geparste Zeile des Zeitplans; hour -1 = jede Stunde */
    private record Entry(boolean daily, Set<DayOfWeek> days, int month, int day, int hour, int minute, String event) {
        boolean onDay(LocalDate d) {
            return daily || days.contains(d.getDayOfWeek()) || (month == d.getMonthValue() && day == d.getDayOfMonth());
        }

        boolean at(LocalDateTime t) {
            return onDay(t.toLocalDate()) && minute == t.getMinute() && (hour < 0 || hour == t.getHour());
        }
    }

    private final LobbySystem plugin;
    private final PresentRain rain;
    private final SnowBoss boss;
    private final NewYear newYear;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final Set<String> badLines = new HashSet<>();
    private LocalDateTime lastMinute;
    private MiniGameManager.Game bonusGame;
    private long bonusUntil;

    public EventManager(LobbySystem plugin) {
        this.plugin = plugin;
        this.rain = new PresentRain(plugin, this);
        this.boss = new SnowBoss(plugin, this);
        this.newYear = new NewYear(plugin, this);
        Bukkit.getPluginManager().registerEvents(boss, plugin);
    }

    private PluginConfig.Events cfg() {
        return plugin.configs().cfg().events;
    }

    // ---------------------------------------------------------------- Helfer

    Location spawn() {
        SLoc s = plugin.configs().locations().spawn;
        return s == null ? null : s.toLocation();
    }

    /** Spieler steht frei in der Lobby (kein Duell, Parkour, Minispiel, Tutorial …) */
    boolean free(Player p) {
        Location s = spawn();
        if (s == null || p.getWorld() != s.getWorld() || p.getGameMode() == GameMode.SPECTATOR || p.isDead()) return false;
        var c = plugin.combat();
        if (c != null && (c.fighting(p) || c.watching(p) || c.kits().editing(p))) return false;
        if (plugin.parkour() != null && plugin.parkour().running(p)) return false;
        if (plugin.minigames() != null && plugin.minigames().playing(p)) return false;
        return plugin.tutorial() == null || !plugin.tutorial().active(p);
    }

    static void title(Player p, String title, String sub, long stayMs) {
        p.showTitle(Title.title(Text.parse(title), Text.parse(sub),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(stayMs), Duration.ofMillis(300))));
    }

    /** Coins-Faktor für das gerade beworbene Minispiel */
    public int coinFactor(MiniGameManager.Game g) {
        return g == bonusGame && System.currentTimeMillis() < bonusUntil ? Math.max(1, cfg().minigameCoinFactor) : 1;
    }

    // ---------------------------------------------------------------- Zeitplan

    private List<Entry> schedule() {
        List<Entry> out = new ArrayList<>();
        for (String line : cfg().schedule) {
            try {
                String[] p = line.trim().split("\\s+");
                String when = p[0].toUpperCase(Locale.ROOT);
                String[] hm = p[1].split(":");
                int hour = hm[0].equals("*") ? -1 : Integer.parseInt(hm[0]), minute = Integer.parseInt(hm[1]);
                if (hour > 23 || minute < 0 || minute > 59 || !TYPES.contains(p[2].split(":")[0].toLowerCase(Locale.ROOT))) throw new IllegalArgumentException();
                boolean daily = when.equals("DAILY") || when.equals("TÄGLICH");
                Set<DayOfWeek> days = new HashSet<>();
                int month = 0, day = 0;
                if (!daily) {
                    if (when.matches("\\d{2}-\\d{2}")) {
                        month = Integer.parseInt(when.substring(0, 2));
                        day = Integer.parseInt(when.substring(3));
                    } else for (String d : when.split(",")) {
                        DayOfWeek dow = DAYS.get(d);
                        if (dow == null) throw new IllegalArgumentException();
                        days.add(dow);
                    }
                }
                out.add(new Entry(daily, days, month, day, hour, minute, p[2].toLowerCase(Locale.ROOT)));
            } catch (RuntimeException e) {
                if (badLines.add(line)) plugin.getLogger().warning("Event-Zeitplan: Zeile nicht verstanden: \"" + line + "\"");
            }
        }
        return out;
    }

    /** jede Sekunde vom Haupt-Task */
    public void second() {
        newYear.second();
        if (!cfg().enabled) return;
        LocalDateTime now = LocalDateTime.now(ZONE).withSecond(0).withNano(0);
        if (now.equals(lastMinute)) return;
        boolean first = lastMinute == null;
        lastMinute = now;
        if (first) return;   // nach einem Neustart nicht dasselbe Event in derselben Minute nochmal
        int lead = Math.max(0, cfg().leadMinutes);
        for (Entry e : schedule()) {
            if (e.at(now)) run(e.event());
            if (lead > 0 && e.hour() >= 0 && e.at(now.plusMinutes(lead))) announce(e.event(), now.plusMinutes(lead), lead);
        }
    }

    private void announce(String event, LocalDateTime at, int lead) {
        String name = name(event);
        plugin.configs().broadcast("event_soon", "event", name, "minutes", Integer.toString(lead));
        discord(event, at, lead);
    }

    private void run(String event) {
        if (Bukkit.getOnlinePlayers().isEmpty()) return;
        if (event.startsWith("tournament") && Bukkit.getOnlinePlayers().size() < Math.max(2, plugin.configs().cfg().duels.tournament.minPlayers)) {
            plugin.getLogger().info("Event-Turnier übersprungen: zu wenige Spieler online.");
            return;
        }
        if (event.startsWith("tournament") && plugin.turnier() != null && plugin.turnier().blocksDuelTournament()) {
            plugin.getLogger().info("Duell-Turnier übersprungen: Ein großes Turnier läuft oder startet gleich.");
            return;
        }
        if (!start(event)) plugin.getLogger().info("Event " + event + " konnte gerade nicht starten.");
    }

    public boolean start(String event) {
        String[] p = event.toLowerCase(Locale.ROOT).split(":");
        String arg = p.length > 1 ? p[1] : null;
        switch (p[0]) {
            case "presents" -> {
                return rain.start();
            }
            case "boss" -> {
                return boss.start();
            }
            case "silvester" -> {
                return newYear.test();
            }
            case "tournament" -> {
                if (plugin.tournament() == null || plugin.tournament().active()) return false;
                plugin.tournament().open(null, arg);
                return true;
            }
            case "minigame" -> {
                if (plugin.minigames() == null) return false;
                MiniGameManager.Game g = arg == null || arg.equals("random") ? null : MiniGameManager.Game.of(arg);
                if (g == null) g = MiniGameManager.Game.values()[ThreadLocalRandom.current().nextInt(MiniGameManager.Game.values().length)];
                bonusGame = g;
                bonusUntil = System.currentTimeMillis() + Math.max(1, cfg().minigameBonusMinutes) * 60_000L;
                plugin.configs().broadcast("event_minigame", "game", g.title, "id", g.id, "factor", Integer.toString(Math.max(1, cfg().minigameCoinFactor)),
                        "minutes", Integer.toString(Math.max(1, cfg().minigameBonusMinutes)));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static String name(String event) {
        String[] p = event.split(":");
        return switch (p[0]) {
            case "presents" -> "<red>Geschenke-Regen</red>";
            case "boss" -> "<aqua>Schneemann-Boss</aqua>";
            case "tournament" -> "<gold>Duell-Turnier</gold>";
            case "minigame" -> {
                MiniGameManager.Game g = p.length > 1 ? MiniGameManager.Game.of(p[1]) : null;
                yield g == null ? "<green>Minispiel-Runde</green>" : g.title;
            }
            default -> "Silvester";
        };
    }

    // ---------------------------------------------------------------- Discord

    /** Ankündigung per Webhook – bei mehreren Lobbys nur einmal (Sperre über die Datenbank) */
    private void discord(String event, LocalDateTime at, int lead) {
        String url = cfg().discordWebhook == null ? "" : cfg().discordWebhook.trim();
        if (url.isEmpty()) return;
        if (!url.startsWith("https://discord.com/api/webhooks/") && !url.startsWith("https://discordapp.com/api/webhooks/")) {
            if (badLines.add("webhook")) plugin.getLogger().warning("events.discordWebhook ist keine Discord-Webhook-URL.");
            return;
        }
        String id = at.format(DateTimeFormatter.ofPattern("yyyyMMddHHmm")) + ":" + event;
        String plain = Text.plain(Text.parse(name(event)));
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("select 1 from ls_event_log where id = ?")) {
                ps.setString(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return false;
                }
            }
            try (PreparedStatement ps = con.prepareStatement("delete from ls_event_log where created < ?")) {
                ps.setLong(1, System.currentTimeMillis() - 7L * 86_400_000L);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = con.prepareStatement("insert into ls_event_log (id, created) values (?, ?)")) {
                ps.setString(1, id);
                ps.setLong(2, System.currentTimeMillis());
                return ps.executeUpdate() == 1;
            } catch (java.sql.SQLException duplicate) {
                return false;   // eine andere Lobby war schneller
            }
        }).thenAccept(ok -> {
            if (!ok) return;
            JsonObject embed = new JsonObject();
            embed.addProperty("title", plain + " in " + lead + " Minuten");
            embed.addProperty("description", "Start um **" + at.format(DateTimeFormatter.ofPattern("HH:mm")) + " Uhr** in der Lobby.");
            embed.addProperty("color", 0xF7971E);
            JsonArray embeds = new JsonArray();
            embeds.add(embed);
            JsonObject none = new JsonObject();
            none.add("parse", new JsonArray());
            JsonObject body = new JsonObject();
            body.addProperty("username", "CrafterTeam Events");
            body.add("embeds", embeds);
            body.add("allowed_mentions", none);
            http.sendAsync(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.discarding()).whenComplete((r, e) -> {
                if (e != null || r.statusCode() >= 300) plugin.getLogger().warning("Discord-Ankündigung fehlgeschlagen" + (e == null ? " (HTTP " + r.statusCode() + ")" : ""));
            });
        });
    }

    // ---------------------------------------------------------------- Join & Ende

    /** Neujahrs-Belohnung beim Join */
    public void join(Player p) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) newYear.reward(p);
        }, 80L);
    }

    public void shutdown() {
        rain.stop();
        boss.stop();
        newYear.stop();
    }

    // ---------------------------------------------------------------- /event

    /** nächste Termine: [Zeit, Event] */
    private List<String> upcoming(int limit) {
        LocalDateTime now = LocalDateTime.now(ZONE);
        List<Map.Entry<LocalDateTime, String>> all = new ArrayList<>();
        for (Entry e : schedule()) {
            int found = 0;
            for (int d = 0; d <= 60 && found < limit; d++) {
                LocalDate day = now.toLocalDate().plusDays(d);
                if (!e.onDay(day)) continue;
                for (int h = e.hour() < 0 ? 0 : e.hour(); h <= (e.hour() < 0 ? 23 : e.hour()); h++) {
                    LocalDateTime t = day.atTime(h, e.minute());
                    if (t.isAfter(now)) {
                        all.add(Map.entry(t, e.event()));
                        found++;
                    }
                }
            }
        }
        all.sort(Map.Entry.comparingByKey());
        List<String> out = new ArrayList<>();
        DateTimeFormatter f = DateTimeFormatter.ofPattern("EE dd.MM. HH:mm", Locale.GERMAN);
        for (var e : all) {
            if (out.size() >= limit) break;
            out.add("<dark_gray>»</dark_gray> <white>" + e.getKey().format(f) + "</white> <gray>– " + name(e.getValue()));
        }
        return out;
    }

    private static boolean admin(CommandSender s) {
        return s.isOp() || s.hasPermission("lobbysystem.event");
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (sub.isEmpty() || !admin(sender)) {
            plugin.configs().send(sender, "event_list");
            List<String> next = cfg().enabled ? upcoming(6) : List.of();
            if (next.isEmpty()) sender.sendMessage(Text.parse("<gray>Gerade ist nichts geplant."));
            for (String s : next) sender.sendMessage(Text.parse(s));
            if (admin(sender)) sender.sendMessage(Text.parse("<dark_gray>/event start <" + String.join("|", TYPES).replace("<", "") + "> · stop · setboss"));
            return true;
        }
        switch (sub) {
            case "start" -> {
                String type = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
                if (!TYPES.contains(type.split(":")[0])) plugin.configs().send(sender, "event_usage");
                else plugin.configs().send(sender, start(type) ? "event_started" : "event_failed");
            }
            case "stop" -> {
                shutdown();
                bonusUntil = 0;
                if (plugin.tournament() != null && plugin.tournament().active()) plugin.tournament().cancel("tournament_cancelled_admin");
                plugin.configs().send(sender, "event_stopped");
            }
            case "setboss" -> {
                if (!(sender instanceof Player p)) return true;
                plugin.configs().locations().snowBoss = SLoc.of(p.getLocation());
                plugin.configs().saveLocations();
                plugin.configs().send(sender, "event_boss_set");
            }
            default -> plugin.configs().send(sender, "event_usage");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        if (!admin(sender)) return List.of();
        List<String> opts = args.length == 1 ? List.of("start", "stop", "setboss") : args.length == 2 && args[0].equalsIgnoreCase("start") ? TYPES : List.of();
        String pre = args[args.length - 1].toLowerCase(Locale.ROOT);
        return opts.stream().filter(o -> o.startsWith(pre)).toList();
    }
}
