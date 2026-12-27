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
    public synchronized void name(String name) { this.name = name; dirty = true; }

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

    public long playtime() { return playtime; }
    private volatile long playtimeDelta;
    public synchronized void addPlaytime(long seconds) { playtime += seconds; playtimeDelta += seconds; dirty = true; }
    public void loadPlaytime(long seconds) { playtime = seconds; }

    public long lastDaily() { return lastDaily; }
    public synchronized void lastDaily(long t) { lastDaily = t; dirty = true; }
    public long lastPremium() { return lastPremium; }
    public synchronized void lastPremium(long t) { lastPremium = t; dirty = true; }

    public boolean doubleJump() { return doubleJump; }
    public synchronized void doubleJump(boolean v) { doubleJump = v; dirty = true; }
    public boolean scoreboard() { return scoreboard; }
    public synchronized void scoreboard(boolean v) { scoreboard = v; dirty = true; }
    public boolean bars() { return bars; }
    public synchronized void bars(boolean v) { bars = v; dirty = true; }
    public boolean tpEffects() { return tpEffects; }
    public synchronized void tpEffects(boolean v) { tpEffects = v; dirty = true; }
    public boolean silent() { return silent; }
    public synchronized void silent(boolean v) { silent = v; dirty = true; }
    public boolean fly() { return fly; }
    public synchronized void fly(boolean v) { fly = v; dirty = true; }
    public String autoJoin() { return autoJoin; }
    public synchronized void autoJoin(String v) { autoJoin = v == null ? "" : v; dirty = true; }
    public boolean firstJoin() { return firstJoin; }
    public void firstJoin(boolean v) { firstJoin = v; }
    public Visibility visibility() { return visibility; }
    public synchronized void visibility(Visibility v) { visibility = v; dirty = true; }

    public String selected(String category) { return selected.get(category); }
    public synchronized void select(String category, String id) {
        if (id == null) selected.remove(category); else selected.put(category, id);
        dirty = true;
    }
    public synchronized void clearSelected() { selected.clear(); dirty = true; }

    public Set<String> owned() { return Collections.unmodifiableSet(owned); }
    public boolean owns(String id) { return owned.contains(id); }
    public synchronized void addOwned(String id) { owned.add(id); dirty = true; }

    private volatile long xpDelta;
    public long xp() { return xp; }
    public void loadXp(long v) { xp = Math.max(0, v); }
    public synchronized void addXp(long v) { long before = xp; xp = Math.max(0, xp + v); xpDelta += xp - before; dirty = true; }
    public double cookies() { return cookies; }
    public synchronized void cookies(double v) { cookies = Math.max(0, v); dirty = true; }
    public synchronized void addCookies(double v) { cookies = Math.max(0, cookies + v); dirty = true; }
    public long cookie(String key) { return cookieData.getOrDefault(key, 0L); }
    public synchronized void cookie(String key, long v) { cookieData.put(key, v); dirty = true; }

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
    public synchronized void extra(String key, long v) { extra.put(key, v); dirty = true; }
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
    public synchronized void streak(int v) { streak = Math.max(0, v); dirty = true; }

    /**
     * Freund-Einstellungen (ls_players.friend_settings, geteilt mit dem BungeeSystem) – Standard: an.
     * req = Anfragen · party = Party-Einladungen · notify = Online-Meldungen · msg = Nachrichten von allen (aus = nur Freunde)
     * jump = Freunde dürfen nachspringen · server = Server für Freunde sichtbar · clan = Clan-Einladungen
     */
    public static final String[] FRIEND_KEYS = {"req", "party", "notify", "msg", "jump", "server", "clan"};
    private final java.util.Map<String, Boolean> friendSettings = new java.util.concurrent.ConcurrentHashMap<>();

    public boolean friendSetting(String key) { return friendSettings.getOrDefault(key, true); }
    public synchronized void friendSetting(String key, boolean v) { friendSettings.put(key, v); dirty = true; }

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

    // ---------------------------------------------------------------- Abgleich mit der Datenbank

    /**
     * Stand einer Datenbank-Zeile. Beim Speichern wird immer erst die aktuelle Zeile gelesen und nur das übernommen, was sich
     * HIER geändert hat – so überschreibt ein Server nie neuere Werte eines anderen (Serverwechsel: der neue Server lädt,
     * bevor der alte gespeichert hat).
     */
    public record Row(long coins, int lose, long playtime, long xp, double cookies, long lastDaily, long lastPremium, int streak,
                      String settings, String selected, String owned, String friendSettings, String cookieData, String extra) {
    }

    /** zuletzt bekannter Datenbank-Stand (nur im Datenbank-Thread geändert) */
    private Row base;

    /** false = noch nie erfolgreich aus der Datenbank geladen */
    public synchronized boolean loaded() { return base != null; }

    /** true, sobald der Spieler wirklich gejoint ist (nicht nur Login) */
    private volatile boolean joined;
    private final long created = System.currentTimeMillis();
    public boolean joined() { return joined; }
    public void joined(boolean v) { joined = v; }
    public long created() { return created; }

    private synchronized Row snapshot(long coins, int lose, long playtime, long xp) {
        return new Row(coins, lose, playtime, xp, cookies, lastDaily, lastPremium, streak, settingsString(), selectedString(), ownedString(),
                friendSettingsString(), cookieString(), extraString());
    }

    /**
     * Drei-Wege-Abgleich: Datenbank-Zeile + eigene Änderungen seit dem letzten Abgleich.
     * Danach enthält dieses Objekt den gemeinsamen Stand. @return die Zeile, die in die Datenbank gehört
     */
    public synchronized Row merge(Row db) {
        Row b = base != null ? base : DEFAULTS;
        long newCoins = coinsAbsolute ? coins : Math.max(0, db.coins + coinsDelta);
        int newLose = Math.max(0, db.lose + loseDelta);
        long newPlaytime = Math.max(0, db.playtime + playtimeDelta), newXp = Math.max(0, db.xp + xpDelta);
        coins = newCoins;
        lose = newLose;
        playtime = newPlaytime;
        xp = newXp;
        coinsDelta = 0;
        loseDelta = 0;
        coinsAbsolute = false;
        playtimeDelta = 0;
        xpDelta = 0;
        cookies = Math.max(0, db.cookies + (cookies - b.cookies));
        if (lastDaily == b.lastDaily) lastDaily = db.lastDaily;
        if (lastPremium == b.lastPremium) lastPremium = db.lastPremium;
        if (streak == b.streak) streak = db.streak;
        if (settingsString().equals(b.settings)) loadSettings(db.settings);
        mergeMap(selected, parse(b.selected), parse(db.selected));
        mergeMap(cookieData, longs(b.cookieData), longs(db.cookieData));
        mergeMap(extra, longs(b.extra), longs(db.extra));
        for (String k : FRIEND_KEYS) friendSettings.putIfAbsent(k, true); // nicht gesetzt = Standard an
        mergeMap(friendSettings, flags(b.friendSettings), flags(db.friendSettings));
        // Gekauftes: beide Seiten behalten, nur hier Entferntes entfernen
        Set<String> had = ids(b.owned), now = Set.copyOf(owned);
        owned.addAll(ids(db.owned));
        for (String id : had) if (!now.contains(id)) owned.remove(id);
        base = snapshot(newCoins, newLose, newPlaytime, newXp);
        return base;
    }

    /** Schreiben fehlgeschlagen: alles seit "db" gilt wieder als eigene, ungespeicherte Änderung */
    public synchronized void rollback(Row db) {
        Row written = base;
        if (written == null) return;
        coinsDelta += written.coins - db.coins;
        loseDelta += written.lose - db.lose;
        playtimeDelta += written.playtime - db.playtime;
        xpDelta += written.xp - db.xp;
        base = normal(db);
        dirty = true;
    }

    /** Zeile in der eigenen Schreibweise (fehlende Einstellungen = Standard) – sonst gelten alte Formate als eigene Änderung */
    static Row normal(Row db) {
        PlayerData d = new PlayerData(new UUID(0, 0), "");
        d.loadSettings(db.settings);
        d.loadSelected(db.selected);
        d.loadOwned(db.owned);
        d.loadFriendSettings(db.friendSettings);
        d.loadCookies(db.cookies, db.cookieData);
        d.loadExtra(db.extra);
        d.lastDaily = db.lastDaily;
        d.lastPremium = db.lastPremium;
        d.streak = db.streak;
        return d.snapshot(db.coins, db.lose, db.playtime, db.xp);
    }

    private static final Row DEFAULTS = new PlayerData(new UUID(0, 0), "").snapshot(0, 0, 0, 0);

    private static <V> void mergeMap(Map<String, V> mine, Map<String, V> before, Map<String, V> db) {
        Set<String> keys = new java.util.HashSet<>(mine.keySet());
        keys.addAll(before.keySet());
        keys.addAll(db.keySet());
        for (String k : keys) {
            V m = mine.get(k);
            if (!java.util.Objects.equals(m, before.get(k)) && !(m instanceof Long l && l == 0 && !before.containsKey(k))) continue; // hier geändert
            V d = db.get(k);
            if (d == null) mine.remove(k);
            else mine.put(k, d);
        }
    }

    private static Map<String, Long> longs(String s) {
        Map<String, Long> out = new java.util.HashMap<>();
        parse(s).forEach((k, v) -> {
            try {
                out.put(k, Long.parseLong(v));
            } catch (NumberFormatException ignored) {
            }
        });
        return out;
    }

    private static Map<String, Boolean> flags(String s) {
        Map<String, Boolean> out = new java.util.HashMap<>();
        parse(s).forEach((k, v) -> out.put(k, !"0".equals(v)));
        return out;
    }

    private static Set<String> ids(String s) {
        Set<String> out = new java.util.HashSet<>();
        if (s != null) for (String id : s.split(",")) if (!id.isBlank()) out.add(id.trim());
        return out;
    }

    public boolean dirty() { return dirty; }
    public void clean() { dirty = false; }
    public void markDirty() { dirty = true; }
}
