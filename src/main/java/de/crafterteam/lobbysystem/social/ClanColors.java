package de.crafterteam.lobbysystem.social;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Clan-Farben – gespeichert in ls_clans.color als MiniMessage-Farbe ("yellow", "#00c6ff").
 * Gleiche Liste im BungeeSystem und in WorldEvolution.
 */
public final class ClanColors {

    /** Anzeigename → MiniMessage-Farbe (Reihenfolge = Durchklicken im Menü) */
    public static final Map<String, String> COLORS = new LinkedHashMap<>();

    static {
        COLORS.put("gelb", "yellow");
        COLORS.put("gold", "gold");
        COLORS.put("rot", "red");
        COLORS.put("dunkelrot", "dark_red");
        COLORS.put("pink", "light_purple");
        COLORS.put("lila", "dark_purple");
        COLORS.put("blau", "blue");
        COLORS.put("dunkelblau", "dark_blue");
        COLORS.put("türkis", "aqua");
        COLORS.put("dunkeltürkis", "dark_aqua");
        COLORS.put("grün", "green");
        COLORS.put("dunkelgrün", "dark_green");
        COLORS.put("weiß", "white");
        COLORS.put("grau", "gray");
    }

    private ClanColors() {
    }

    public static final String DEFAULT = "yellow";

    /** Eingabe ("rot", "red", "#ff0000") → gespeicherte Farbe oder null. Hex nur mit hex=true. */
    public static String parse(String input, boolean hex) {
        if (input == null) return null;
        String s = input.trim().toLowerCase(Locale.ROOT).replace("ue", "ü").replace("ss", "ß");
        if (COLORS.containsKey(s)) return COLORS.get(s);
        String raw = input.trim().toLowerCase(Locale.ROOT);
        if (COLORS.containsValue(raw)) return raw;
        if (hex && raw.matches("#?[0-9a-f]{6}")) return raw.startsWith("#") ? raw : "#" + raw;
        return null;
    }

    public static String safe(String color) {
        if (color == null || color.isBlank()) return DEFAULT;
        String c = color.trim().toLowerCase(Locale.ROOT);
        return COLORS.containsValue(c) || c.matches("#[0-9a-f]{6}") ? c : DEFAULT;
    }

    /** Anzeigename einer gespeicherten Farbe */
    public static String name(String color) {
        String c = safe(color);
        for (Map.Entry<String, String> e : COLORS.entrySet()) if (e.getValue().equals(c)) return e.getKey();
        return c;
    }

    /** Nächste Farbe in der Liste (Menü) */
    public static String next(String color) {
        String c = safe(color);
        var list = new java.util.ArrayList<>(COLORS.values());
        int i = list.indexOf(c);
        return list.get((i + 1) % list.size());
    }

    /** Tag in Clan-Farbe als MiniMessage */
    public static String colored(String tag, String color) {
        return "<" + safe(color) + ">" + tag + "</" + safe(color) + ">";
    }
}
