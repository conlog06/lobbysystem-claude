package de.crafterteam.lobbysystem.turnier;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Ausschnitt eines Turniers aus der Tabelle turnier_tournaments (JSON-Dokument des Turnier-Plugins). */
public final class TurnierInfo {

    public record Entry(String name, List<String> members, int points, int wins, int kills, int eliminatedRound, int losses) {
    }

    public String id, name, state, format, hostServer, hostName, winner;
    public long updated, startAt;
    public boolean team;
    public int teamSize, max, players;
    public final List<Entry> entries = new ArrayList<>();
    public final List<String> modes = new ArrayList<>();
    private final Set<String> members = new HashSet<>();
    private final Set<String> eliminated = new HashSet<>();

    public boolean open() {
        return "REGISTRATION".equals(state);
    }

    public boolean running() {
        return "RUNNING".equals(state);
    }

    public boolean finished() {
        return "FINISHED".equals(state);
    }

    public boolean member(String uuid) {
        return members.contains(uuid);
    }

    /** Angemeldet und noch nicht ausgeschieden */
    public boolean stillIn(String uuid) {
        return members.contains(uuid) && !eliminated.contains(uuid);
    }

    public int capacity() {
        return team ? max * Math.max(1, teamSize) : max;
    }

    public boolean full() {
        return players >= capacity();
    }

    public String formatName() {
        return switch (format) {
            case "KNOCKOUT" -> "K.-o.-Baum";
            case "GROUPS_KO" -> "Gruppenphase + K.-o.";
            case "DOUBLE_KO" -> "Doppel-K.-o.";
            default -> "Punkteliga";
        };
    }

    /** @return null, wenn das Dokument nicht lesbar ist */
    static TurnierInfo read(String json, long updated) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            TurnierInfo t = new TurnierInfo();
            t.updated = updated;
            t.id = str(o, "id", null);
            t.name = str(o, "name", "Turnier");
            if (t.id == null) return null;
            t.state = str(o, "state", "SETUP");
            t.format = str(o, "format", "LEAGUE");
            t.hostServer = str(o, "hostServer", "");
            t.hostName = str(o, "hostName", "");
            t.startAt = num(o, "startAt");
            t.team = "TEAM".equals(str(o, "teamMode", "SOLO"));
            t.teamSize = (int) num(o, "teamSize");
            t.max = (int) num(o, "maxParticipants");
            java.util.Map<String, String> names = new java.util.HashMap<>();
            if (o.get("participants") instanceof JsonObject parts) {
                for (var e : parts.entrySet()) {
                    JsonObject p = e.getValue().getAsJsonObject();
                    List<String> who = new ArrayList<>();
                    int out = p.has("eliminatedRound") ? (int) num(p, "eliminatedRound") : -1;
                    if (p.get("members") instanceof JsonObject m) {
                        for (var x : m.entrySet()) {
                            t.members.add(x.getKey());
                            if (out >= 0) t.eliminated.add(x.getKey());
                            who.add(x.getValue().getAsString());
                        }
                    }
                    names.put(e.getKey(), str(p, "name", "?"));
                    t.entries.add(new Entry(str(p, "name", "?"), who, (int) num(p, "points"), (int) num(p, "wins"), (int) num(p, "kills"),
                            out, (int) num(p, "losses")));
                }
            }
            if (o.get("pool") instanceof JsonObject pool) t.members.addAll(pool.keySet());
            t.players = t.members.size();
            if (o.get("rounds") instanceof JsonArray rounds) {
                for (JsonElement r : rounds) {
                    String mode = r.isJsonObject() ? str(r.getAsJsonObject(), "gameMode", null) : null;
                    if (mode != null) t.modes.add(mode);
                }
            }
            t.entries.sort(Comparator.comparingInt((Entry e) -> -e.points()).thenComparingInt(e -> -e.wins()).thenComparingInt(e -> -e.kills())
                    .thenComparing(Entry::name));
            t.winner = t.finished() ? t.findWinner(o, names) : null;
            return t;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Sieger wie im Turnier-Plugin: Liga = Rangliste, K.-o. = letztes Finale, Doppel-K.-o. = wer am längsten dabei war. */
    private String findWinner(JsonObject o, java.util.Map<String, String> names) {
        if ("LEAGUE".equals(format)) return entries.isEmpty() || entries.get(0).points() <= 0 ? null : entries.get(0).name();
        if ("DOUBLE_KO".equals(format)) {
            List<Entry> left = entries.stream().filter(e -> e.losses() < 2).toList();
            return left.size() == 1 ? left.get(0).name() : null;
        }
        String winner = null;
        long best = -1;
        if (o.get("matches") instanceof JsonArray matches) {
            for (JsonElement m : matches) {
                JsonObject x = m.getAsJsonObject();
                if (!"KO".equals(str(x, "stage", "")) || num(x, "round") < best) continue;
                best = num(x, "round");
                winner = x.has("done") && x.get("done").getAsBoolean() ? names.get(str(x, "winner", "")) : null;
            }
        }
        return winner;
    }

    private static String str(JsonObject o, String key, String def) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? def : e.getAsString();
    }

    private static long num(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? 0 : e.getAsLong();
    }
}
