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

    /** Teilnehmer (Spieler oder Team); members = UUID → Name */
    public record Entry(String id, String name, String color, String leader, java.util.Map<String, String> members, int points, int wins, int kills,
                        int eliminatedRound, int losses, boolean third) {
    }

    /** Match im Spielplan; a/b/winner sind Namen oder null */
    public record Duel(String stage, int round, int group, String a, String b, int winsA, int winsB, String winner, boolean draw, boolean done) {
    }

    public String id, name, state, format, hostServer, hostName, winner, winnerId;
    public long updated, startAt;
    public boolean team;
    public int teamSize, max, players;
    public final List<Entry> entries = new ArrayList<>();
    public final List<String> modes = new ArrayList<>();
    public final List<Duel> duels = new ArrayList<>();
    /** Endplatzierung (bester zuerst), leer solange kein Sieger feststeht */
    public final List<Entry> ranking = new ArrayList<>();
    /** true, sobald das erste Ergebnis da ist (dann ist das Tippspiel zu) */
    public boolean results;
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

    public Entry teamOf(String uuid) {
        for (Entry e : entries) if (e.members().containsKey(uuid)) return e;
        return null;
    }

    public Entry entry(String entryId) {
        for (Entry e : entries) if (e.id().equals(entryId)) return e;
        return null;
    }

    /** Auf den Sieger tippen: nach dem Start, bis das erste Ergebnis da ist */
    public boolean tippable() {
        return running() && !results && entries.size() > 1;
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
    public static TurnierInfo read(String json, long updated) {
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
                    java.util.Map<String, String> who = new java.util.LinkedHashMap<>();
                    int out = p.has("eliminatedRound") ? (int) num(p, "eliminatedRound") : -1;
                    if (p.get("members") instanceof JsonObject m) {
                        for (var x : m.entrySet()) {
                            t.members.add(x.getKey());
                            if (out >= 0) t.eliminated.add(x.getKey());
                            who.put(x.getKey(), x.getValue().getAsString());
                        }
                    }
                    names.put(e.getKey(), str(p, "name", "?"));
                    t.entries.add(new Entry(e.getKey(), str(p, "name", "?"), str(p, "color", "white"), str(p, "leader", ""), who, (int) num(p, "points"),
                            (int) num(p, "wins"), (int) num(p, "kills"), out, (int) num(p, "losses"), bool(p, "thirdPlace")));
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
            if (o.get("matches") instanceof JsonArray matches) {
                for (JsonElement m : matches) {
                    JsonObject x = m.getAsJsonObject();
                    if (bool(x, "bye")) continue;
                    t.duels.add(new Duel(str(x, "stage", "KO"), (int) num(x, "round"), (int) num(x, "group"), names.get(str(x, "a", "")), names.get(str(x, "b", "")),
                            (int) num(x, "winsA"), (int) num(x, "winsB"), names.get(str(x, "winner", "")), bool(x, "draw"), bool(x, "done")));
                }
            }
            t.results = o.get("history") instanceof JsonArray h && !h.isEmpty() || t.entries.stream().anyMatch(e -> e.points() > 0)
                    || t.duels.stream().anyMatch(d -> d.done() || d.winsA() + d.winsB() > 0);
            if (t.finished()) {
                t.winnerId = t.findWinner(o);
                Entry first = t.winnerId == null ? null : t.entry(t.winnerId);
                if (first != null) {
                    t.winner = first.name();
                    t.rank(o, first);
                }
            }
            return t;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Sieger wie im Turnier-Plugin: Liga = Rangliste, K.-o. = letztes Finale, Doppel-K.-o. = wer am längsten dabei war. */
    private void rank(JsonObject o, Entry first) {
        if (o.get("finalRanking") instanceof JsonArray list) {
            for (JsonElement e : list) {
                Entry x = entry(e.getAsString());
                if (x != null) ranking.add(x);
            }
        }
        if (!ranking.isEmpty()) return;
        // Turnier-Plugin vor 1.5: selbst ordnen (Sieger, dann wer am weitesten kam)
        ranking.addAll(entries);
        if (!"LEAGUE".equals(format)) ranking.sort(Comparator.comparingInt((Entry e) -> e == first ? 0 : 1)
                .thenComparingInt(e -> e.eliminatedRound() < 0 ? 1 : 0).thenComparingInt(e -> -e.eliminatedRound())
                .thenComparingInt(e -> e.third() ? 0 : 1).thenComparingInt(e -> -e.points()).thenComparing(Entry::name));
    }

    /** ID des Siegers oder null */
    private String findWinner(JsonObject o) {
        if ("LEAGUE".equals(format)) return entries.isEmpty() || entries.get(0).points() <= 0 ? null : entries.get(0).id();
        if ("DOUBLE_KO".equals(format)) {
            List<Entry> left = entries.stream().filter(e -> e.losses() < 2).toList();
            return left.size() == 1 ? left.get(0).id() : null;
        }
        String winner = null;
        long best = -1;
        if (o.get("matches") instanceof JsonArray matches) {
            for (JsonElement m : matches) {
                JsonObject x = m.getAsJsonObject();
                if (!"KO".equals(str(x, "stage", "")) || num(x, "round") < best) continue;
                best = num(x, "round");
                winner = bool(x, "done") ? str(x, "winner", null) : null;
            }
        }
        return winner;
    }

    private static String str(JsonObject o, String key, String def) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? def : e.getAsString();
    }

    private static boolean bool(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsBoolean();
    }

    private static long num(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? 0 : e.getAsLong();
    }
}
