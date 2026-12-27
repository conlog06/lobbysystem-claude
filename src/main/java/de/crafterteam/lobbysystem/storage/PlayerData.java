package de.crafterteam.lobbysystem.storage;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerData {

    public enum Visibility { ALL, VIP, NONE }

    private final UUID uuid;
    private volatile String name;
    private volatile long coins;
    private volatile int lose;
    private volatile long playtime;
    private volatile long lastDaily;
    private volatile long lastPremium;

    private volatile boolean doubleJump = true;
    private volatile boolean scoreboard = true;
    private volatile boolean bars = true;
    private volatile boolean tpEffects = true;
    private volatile boolean silent = false;
    private volatile boolean fly = false;
    /** Server-Gruppe, die der Proxy beim Betreten des Netzwerks statt der Lobby wählt ("" = Lobby) */
    private volatile String autoJoin = "";
    /** true beim allerersten Join (nicht gespeichert) */
    private volatile boolean firstJoin = false;
    private volatile Visibility visibility = Visibility.ALL;

    /** Kategorie -> Cosmetic-ID */
    private final Map<String, String> selected = new ConcurrentHashMap<>();
    private final Set<String> owned = ConcurrentHashMap.newKeySet();

    private volatile int streak;
    private volatile long xp;
    private volatile double cookies;
    /** Cookie-Clicker: Upgrades & Statistik ("cursor=3;grandma=1;baked=12345;sold=20;day=20261126") */
    private final Map<String, Long> cookieData = new ConcurrentHashMap<>();

    private volatile boolean dirty;

    public PlayerData(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
    }

    // ---------------------------------------------------------------- Serialisierung

    public String settingsString() {
        return "dj=" + b(doubleJump) + ";sb=" + b(scoreboard) + ";bars=" + b(bars) + ";tp=" + b(tpEffects)
                + ";silent=" + b(silent) + ";fly=" + b(fly) + ";vis=" + visibility.name() + (autoJoin.isEmpty() ? "" : ";join=" + autoJoin);
    }

    public void loadSettings(String s) {
        Map<String, String> m = parse(s);
        doubleJump = !"0".equals(m.get("dj"));
        scoreboard = !"0".equals(m.get("sb"));
        bars = !"0".equals(m.get("bars"));
        tpEffects = !"0".equals(m.get("tp"));
        silent = "1".equals(m.get("silent"));
        fly = "1".equals(m.get("fly"));
        autoJoin = m.getOrDefault("join", "");
        try {
            visibility = Visibility.valueOf(m.getOrDefault("vis", "ALL"));
        } catch (IllegalArgumentException e) {
            visibility = Visibility.ALL;
        }
    }

    public String selectedString() {
        StringBuilder sb = new StringBuilder();
        selected.forEach((k, v) -> sb.append(k).append('=').append(v).append(';'));
        return sb.toString();
    }

    public void loadSelected(String s) {
        selected.clear();
        selected.putAll(parse(s));
    }

    public String ownedString() {
        return String.join(",", owned);
    }

    public void loadOwned(String s) {
        owned.clear();
        if (s == null || s.isBlank()) return;
        for (String id : s.split(",")) if (!id.isBlank()) owned.add(id.trim());
    }

    private static Map<String, String> parse(String s) {
        Map<String, String> m = new LinkedHashMap<>();
        if (s == null) return m;
        for (String part : s.split(";")) {
            int i = part.indexOf('=');
            if (i > 0) m.put(part.substring(0, i), part.substring(i + 1));
        }
        return m;
    }

    private static String b(boolean v) {
        return v ? "1" : "0";
    }

    // ---------------------------------------------------------------- Getter / Setter

    public UUID uuid() { return uuid; }
    public String name() { return name; }
    public void name(String name) { this.name = name; dirty = true; }

    /*
     * Coins & Lose werden als Differenz gespeichert (coins = coins + ?), damit mehrere
     * Lobby-Server mit derselben MySQL-Datenbank sich nicht gegenseitig überschreiben.
     */
    private volatile long coinsDelta;
    private volatile int loseDelta;
    private volatile boolean coinsAbsolute;

    public long coins() { return coins; }
    public synchronized void coins(long value) { coins = Math.max(0, value); coinsAbsolute = true; dirty = true; }
    public synchronized void addCoins(long amount) {
        long before = coins;
        coins = Math.max(0, coins + amount);
        coinsDelta += coins - before;
        dirty = true;
    }
    public void loadCoins(long value) { coins = value; }

    public int lose() { return lose; }
    public synchronized void addLose(int amount) {
        int before = lose;
        lose = Math.max(0, lose + amount);
        loseDelta += lose - before;
        dirty = true;
    }
    public void loadLose(int value) { lose = value; }

    /** Liefert [coinsDelta, loseDelta, absolut?] und setzt die Differenzen zurück. */
    public synchronized long[] drainDeltas() {
        long[] out = {coinsDelta, loseDelta, coinsAbsolute ? 1 : 0};
        coinsDelta = 0;
        loseDelta = 0;
        coinsAbsolute = false;
        return out;
    }

    public long playtime() { return playtime; }
    private volatile long playtimeDelta;
    public synchronized void addPlaytime(long seconds) { playtime += seconds; playtimeDelta += seconds; dirty = true; }
    public void loadPlaytime(long seconds) { playtime = seconds; }
    public synchronized long drainPlaytime() { long d = playtimeDelta; playtimeDelta = 0; return d; }

    public long lastDaily() { return lastDaily; }
    public void lastDaily(long t) { lastDaily = t; dirty = true; }
    public long lastPremium() { return lastPremium; }
    public void lastPremium(long t) { lastPremium = t; dirty = true; }

    public boolean doubleJump() { return doubleJump; }
    public void doubleJump(boolean v) { doubleJump = v; dirty = true; }
    public boolean scoreboard() { return scoreboard; }
    public void scoreboard(boolean v) { scoreboard = v; dirty = true; }
    public boolean bars() { return bars; }
    public void bars(boolean v) { bars = v; dirty = true; }
    public boolean tpEffects() { return tpEffects; }
    public void tpEffects(boolean v) { tpEffects = v; dirty = true; }
    public boolean silent() { return silent; }
    public void silent(boolean v) { silent = v; dirty = true; }
    public boolean fly() { return fly; }
    public void fly(boolean v) { fly = v; dirty = true; }
    public String autoJoin() { return autoJoin; }
    public void autoJoin(String v) { autoJoin = v == null ? "" : v; dirty = true; }
    public boolean firstJoin() { return firstJoin; }
    public void firstJoin(boolean v) { firstJoin = v; }
    public Visibility visibility() { return visibility; }
    public void visibility(Visibility v) { visibility = v; dirty = true; }

    public String selected(String category) { return selected.get(category); }
    public void select(String category, String id) {
        if (id == null) selected.remove(category); else selected.put(category, id);
        dirty = true;
    }
    public void clearSelected() { selected.clear(); dirty = true; }

    public Set<String> owned() { return Collections.unmodifiableSet(owned); }
    public boolean owns(String id) { return owned.contains(id); }
    public void addOwned(String id) { owned.add(id); dirty = true; }

    private volatile long xpDelta;
    public long xp() { return xp; }
    public void loadXp(long v) { xp = Math.max(0, v); }
    public synchronized void addXp(long v) { xp = Math.max(0, xp + v); xpDelta += v; dirty = true; }
    public synchronized long drainXp() { long d = xpDelta; xpDelta = 0; return d; }
    public double cookies() { return cookies; }
    public synchronized void cookies(double v) { cookies = Math.max(0, v); dirty = true; }
    public synchronized void addCookies(double v) { cookies = Math.max(0, cookies + v); dirty = true; }
    public long cookie(String key) { return cookieData.getOrDefault(key, 0L); }
    public void cookie(String key, long v) { cookieData.put(key, v); dirty = true; }

    public String cookieString() {
        StringBuilder sb = new StringBuilder();
        cookieData.forEach((k, v) -> sb.append(k).append('=').append(v).append(';'));
        return sb.toString();
    }

    public void loadCookies(double value, String data) {
        cookies = value;
        cookieData.clear();
        parse(data).forEach((k, v) -> {
            try {
                cookieData.put(k, Long.parseLong(v));
            } catch (NumberFormatException ignored) {
            }
        });
    }

    // ---------------------------------------------------------------- Allgemeine Werte (Saison, Kisten, Booster, PvP …)
    private final Map<String, Long> extra = new ConcurrentHashMap<>();

    public long extra(String key) { return extra.getOrDefault(key, 0L); }
    public void extra(String key, long v) { extra.put(key, v); dirty = true; }
    public synchronized long addExtra(String key, long v) {
        long n = Math.max(0, extra(key) + v);
        extra.put(key, n);
        dirty = true;
        return n;
    }

    public String extraString() {
        StringBuilder sb = new StringBuilder();
        extra.forEach((k, v) -> { if (v != 0) sb.append(k).append('=').append(v).append(';'); });
        return sb.toString();
    }

    public void loadExtra(String data) {
        extra.clear();
        parse(data).forEach((k, v) -> {
            try {
                extra.put(k, Long.parseLong(v));
            } catch (NumberFormatException ignored) {
            }
        });
    }

    public int streak() { return streak; }
    public void streak(int v) { streak = Math.max(0, v); dirty = true; }

    /**
     * Freund-Einstellungen (ls_players.friend_settings, geteilt mit dem BungeeSystem) – Standard: an.
     * req = Anfragen · party = Party-Einladungen · notify = Online-Meldungen · msg = Nachrichten von allen (aus = nur Freunde)
     * jump = Freunde dürfen nachspringen · server = Server für Freunde sichtbar · clan = Clan-Einladungen
     */
    public static final String[] FRIEND_KEYS = {"req", "party", "notify", "msg", "jump", "server", "clan"};
    private final java.util.Map<String, Boolean> friendSettings = new java.util.concurrent.ConcurrentHashMap<>();

    public boolean friendSetting(String key) { return friendSettings.getOrDefault(key, true); }
    public void friendSetting(String key, boolean v) { friendSettings.put(key, v); dirty = true; }

    public boolean friendRequests() { return friendSetting("req"); }
    public void friendRequests(boolean v) { friendSetting("req", v); }
    public boolean partyInvites() { return friendSetting("party"); }
    public void partyInvites(boolean v) { friendSetting("party", v); }
    public boolean friendNotify() { return friendSetting("notify"); }
    public void friendNotify(boolean v) { friendSetting("notify", v); }

    public String friendSettingsString() {
        StringBuilder sb = new StringBuilder();
        java.util.Set<String> keys = new java.util.LinkedHashSet<>(java.util.List.of(FRIEND_KEYS));
        keys.addAll(friendSettings.keySet());   // unbekannte Schlüssel (neuere Proxy-Version) behalten
        for (String k : keys) sb.append(sb.isEmpty() ? "" : ";").append(k).append('=').append(b(friendSetting(k)));
        return sb.toString();
    }

    public void loadFriendSettings(String s) {
        friendSettings.clear();
        parse(s).forEach((k, v) -> friendSettings.put(k, !"0".equals(v)));
    }

    public boolean dirty() { return dirty; }
    public void clean() { dirty = false; }
    public void touch() { dirty = true; }

    // ---------------------------------------------------------------- Schutz vor Datenverlust

    /**
     * true = die Datenbank war beim Laden nicht erreichbar, hier stehen nur Standardwerte. Dann dürfen NUR Differenzen
     * (Coins, XP, Spielzeit) gespeichert werden – sonst würden Cosmetics, Saison & Kekse in der Datenbank überschrieben.
     */
    private volatile boolean incomplete;
    public boolean incomplete() { return incomplete; }
    public void incomplete(boolean v) { incomplete = v; }

    /** Zuletzt gespeicherter/geladener Stand der nicht addierbaren Felder (Spalte → Wert) */
    private final Map<String, Object> savedFields = new ConcurrentHashMap<>();

    public Map<String, Object> absoluteFields() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("last_daily", lastDaily);
        m.put("last_premium", lastPremium);
        m.put("settings", settingsString());
        m.put("selected", selectedString());
        m.put("owned", ownedString());
        m.put("streak", streak);
        m.put("friend_settings", friendSettingsString());
        m.put("cookies", cookies);
        m.put("cookie_data", cookieString());
        m.put("extra", extraString());
        return m;
    }

    public void markSaved(Map<String, Object> fields) { savedFields.putAll(fields); }

    /** Nur Felder, die sich seit dem Laden/letzten Speichern geändert haben (ein anderer Server kann den Rest geändert haben). */
    public Map<String, Object> changedFields() {
        Map<String, Object> m = absoluteFields();
        m.entrySet().removeIf(e -> e.getValue().equals(savedFields.get(e.getKey())));
        return m;
    }

    /** Speichern fehlgeschlagen → Differenzen zurückgeben, damit der nächste Versuch sie mitnimmt. */
    public synchronized void restore(long[] deltas, long playtimeD, long xpD) {
        coinsDelta += deltas[0];
        loseDelta += (int) deltas[1];
        if (deltas[2] == 1) coinsAbsolute = true;
        playtimeDelta += playtimeD;
        xpDelta += xpD;
        dirty = true;
    }
}
