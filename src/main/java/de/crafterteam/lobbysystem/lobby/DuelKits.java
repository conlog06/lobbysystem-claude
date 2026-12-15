package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.gui.Menu;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.SLoc;
import de.crafterteam.lobbysystem.util.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentOffer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Duell-Kits: feste Kits aus der Config + mehrere eigene Kits pro Spieler (Anzahl je nach Rang).
 * Eigene Kits werden in der <b>Kit-Schmiede</b> (Zone auf der Lobby-Map, /setduel kitzone) gebaut:
 * Items aus Kategorien holen, per GUI oder am Zaubertisch/Amboss verzaubern (nur erlaubte Verzauberungen bis zur Maximalstufe),
 * Kits benennen, Vorlagen laden, ein Kit als „aktiv“ markieren.
 */
public final class DuelKits implements Listener {

    public static final String CUSTOM = "custom";

    /** gespeichertes eigenes Kit */
    public record Saved(String name, ItemStack[] items) {
    }

    private record Edit(Location back, int slot) {
    }

    private final LobbySystem plugin;
    /** Spieler → Slot → Kit */
    private final Map<UUID, Map<Integer, Saved>> custom = new ConcurrentHashMap<>();
    private final Map<UUID, Edit> editing = new ConcurrentHashMap<>();
    /** wartet auf Kit-Namen im Chat → Slot */
    private final Map<UUID, Integer> renaming = new ConcurrentHashMap<>();
    /** wartet auf einen Kit-Code im Chat */
    private final java.util.Set<UUID> redeeming = ConcurrentHashMap.newKeySet();

    public DuelKits(LobbySystem plugin) {
        this.plugin = plugin;
        // Hinweis in der Actionbar, solange man in der Kit-Schmiede ist
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID id : editing.keySet()) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && p.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING)
                    p.sendActionBar(Text.parse("<yellow>F</yellow> <gray>/ <gold>Truhe</gold> <gray>= Items <dark_gray>·</dark_gray> "
                            + "<light_purple>Endertruhe</light_purple> <gray>= Verzaubern <dark_gray>·</dark_gray> <green>/duel kit save"));
            }
        }, 40L, 40L);
    }

    /** Deutsche Namen der Verzauberungen */
    private static final Map<String, String> ENCH_NAMES = Map.ofEntries(
            Map.entry("sharpness", "Schärfe"), Map.entry("smite", "Bann"), Map.entry("bane_of_arthropods", "Nemesis der Gliederfüßer"),
            Map.entry("knockback", "Rückstoß"), Map.entry("fire_aspect", "Verbrennung"), Map.entry("sweeping_edge", "Schwungkraft"),
            Map.entry("protection", "Schutz"), Map.entry("projectile_protection", "Schusssicher"), Map.entry("fire_protection", "Feuerschutz"),
            Map.entry("blast_protection", "Explosionsschutz"), Map.entry("feather_falling", "Federfall"), Map.entry("thorns", "Dornen"),
            Map.entry("unbreaking", "Haltbarkeit"), Map.entry("power", "Stärke"), Map.entry("punch", "Schlag"), Map.entry("flame", "Flamme"),
            Map.entry("infinity", "Unendlichkeit"), Map.entry("quick_charge", "Schnellladen"), Map.entry("piercing", "Durchschuss"),
            Map.entry("multishot", "Mehrfachschuss"), Map.entry("impaling", "Harpune"), Map.entry("loyalty", "Treue"),
            Map.entry("channeling", "Entladung"), Map.entry("riptide", "Sog"), Map.entry("density", "Dichte"), Map.entry("breach", "Bresche"),
            Map.entry("wind_burst", "Windstoß"), Map.entry("swift_sneak", "Huschen"), Map.entry("depth_strider", "Wasserläufer"),
            Map.entry("lunge", "Ausfall"), Map.entry("mending", "Reparatur"));

    private static String enchName(String key) {
        String n = ENCH_NAMES.get(key);
        if (n != null) return n;
        n = key.replace('_', ' ');
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    private PluginConfig.Duels cfg() {
        return plugin.configs().cfg().duels;
    }

    private PluginConfig.KitEditor ed() {
        return cfg().editor;
    }

    public boolean editing(Player p) {
        return editing.containsKey(p.getUniqueId());
    }

    public List<PluginConfig.DuelKit> kits() {
        return cfg().kits;
    }

    public PluginConfig.DuelKit kit(String id) {
        for (PluginConfig.DuelKit k : kits()) if (k.id.equalsIgnoreCase(id)) return k;
        return null;
    }

    public String kitName(String id) {
        if (CUSTOM.equals(id)) return "<gradient:#f7971e:#ffd200>Eigenes Kit</gradient>";
        PluginConfig.DuelKit k = kit(id);
        return k == null ? id : k.name;
    }

    public String defaultKit() {
        return kits().isEmpty() ? CUSTOM : kits().getFirst().id;
    }

    /** Anzahl eigener Kits je nach Rang (höchster Wert zählt) */
    public int maxSlots(Player p) {
        int max = 1;
        for (var e : ed().slots.entrySet()) {
            if (e.getKey().isEmpty() || EmoteManager.atLeast(plugin, p, e.getKey())) max = Math.max(max, e.getValue());
        }
        return Math.min(max, 9);
    }

    private int active(Player p) {
        int a = (int) plugin.data().get(p).extra("duelkit.active");
        return a <= 0 ? 1 : a;
    }

    private void active(Player p, int slot) {
        plugin.data().get(p).extra("duelkit.active", slot);
    }

    // ---------------------------------------------------------------- Items aus Text

    private static Enchantment ench(String name) {
        return Registry.ENCHANTMENT.get(NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT).trim()));
    }

    private static PotionType potion(String name) {
        try {
            return PotionType.valueOf(name.toUpperCase(Locale.ROOT).trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** "MATERIAL[#trank][:Anzahl][:ench=Stufe,ench=Stufe]" */
    public static ItemStack parse(String spec) {
        String[] parts = spec.split(":");
        String[] mp = parts[0].split("#");
        Material m = ItemBuilder.material(mp[0].trim(), null);
        if (m == null) return null;
        int amount = 1;
        if (parts.length > 1 && !parts[1].isBlank()) {
            try {
                amount = Integer.parseInt(parts[1].trim());
            } catch (NumberFormatException ignored) {
            }
        }
        ItemStack it = new ItemStack(m, Math.max(1, Math.min(m.getMaxStackSize(), amount)));
        if (mp.length > 1 && it.getItemMeta() instanceof PotionMeta pm) {
            PotionType t = potion(mp[1]);
            if (t != null) {
                pm.setBasePotionType(t);
                it.setItemMeta(pm);
            }
        }
        if (parts.length > 2) {
            for (String e : parts[2].split(",")) {
                String[] kv = e.split("=");
                Enchantment en = ench(kv[0]);
                if (en == null) continue;
                int lvl = 1;
                try {
                    if (kv.length > 1) lvl = Integer.parseInt(kv[1].trim());
                } catch (NumberFormatException ignored) {
                }
                it.addUnsafeEnchantment(en, Math.max(1, lvl));
            }
        }
        return it;
    }

    /** Schlüssel eines Items für die Erlaubt-Liste: MATERIAL oder MATERIAL#trank */
    private static String key(ItemStack it) {
        String k = it.getType().name();
        if (it.getItemMeta() instanceof PotionMeta pm && pm.getBasePotionType() != null)
            k += "#" + pm.getBasePotionType().name();
        return k;
    }

    /** Erlaubte Items: Schlüssel → Max-Anzahl (Reihenfolge wie in der Config) */
    private Map<String, Integer> allowed() {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (String s : ed().allowedItems) {
            String[] p = s.split(":");
            String[] mp = p[0].trim().split("#");
            Material mat = ItemBuilder.material(mp[0], null);
            if (mat == null) continue;
            String k = mat.name() + (mp.length > 1 && potion(mp[1]) != null ? "#" + potion(mp[1]).name() : "");
            int max = mat.getMaxStackSize();
            if (p.length > 1) {
                try {
                    max = Integer.parseInt(p[1].trim());
                } catch (NumberFormatException ignored) {
                }
            }
            m.merge(k, max, Math::max);
        }
        return m;
    }

    private static ItemStack fromKey(String key, int amount) {
        String[] mp = key.split("#");
        return parse(mp[0] + (mp.length > 1 ? "#" + mp[1] : "") + ":" + amount);
    }

    public int maxLevel(Enchantment e) {
        Integer v = ed().maxEnchant.get(e.getKey().getKey());
        return v == null ? 0 : v;
    }

    /** Nur erlaubte Items/Mengen/Verzauberungen. null = Item fliegt raus. */
    private ItemStack sanitize(ItemStack it, Map<String, Integer> allowed, Map<String, Integer> counted) {
        if (it == null || it.getType().isAir()) return null;
        String k = key(it);
        Integer max = allowed.get(k);
        if (max == null) return null;
        int used = counted.getOrDefault(k, 0);
        int amount = Math.min(it.getAmount(), max - used);
        if (amount <= 0) return null;
        counted.put(k, used + amount);
        ItemStack out = fromKey(k, amount);
        if (out == null) return null;
        List<Enchantment> added = new ArrayList<>();
        for (var e : it.getEnchantments().entrySet()) {
            int lvl = Math.min(e.getValue(), maxLevel(e.getKey()));
            if (lvl <= 0 || !e.getKey().canEnchantItem(out)) continue;
            if (added.stream().anyMatch(a -> a.conflictsWith(e.getKey()))) continue;
            out.addUnsafeEnchantment(e.getKey(), lvl);
            added.add(e.getKey());
        }
        ItemMeta srcMeta = it.getItemMeta();
        if (srcMeta != null && srcMeta.hasDisplayName()) {
            ItemMeta meta = out.getItemMeta();
            meta.displayName(srcMeta.displayName());
            out.setItemMeta(meta);
        }
        return out;
    }

    private ItemStack[] sanitizeAll(ItemStack[] contents) {
        Map<String, Integer> allowed = allowed(), counted = new java.util.HashMap<>();
        ItemStack[] out = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) out[i] = sanitize(contents[i], allowed, counted);
        return out;
    }

    // ---------------------------------------------------------------- Kit geben

    private void givePreset(Player p, String kitId) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        PluginConfig.DuelKit k = kit(kitId);
        List<String> items = k != null ? k.items : cfg().kit;
        for (String entry : items) {
            ItemStack it = parse(entry);
            if (it == null) continue;
            String n = it.getType().name();
            if (n.endsWith("_HELMET")) inv.setHelmet(it);
            else if (n.endsWith("_CHESTPLATE")) inv.setChestplate(it);
            else if (n.endsWith("_LEGGINGS")) inv.setLeggings(it);
            else if (n.endsWith("_BOOTS")) inv.setBoots(it);
            else if (it.getType() == Material.SHIELD) inv.setItemInOffHand(it);
            else inv.addItem(it);
        }
    }

    /** Duell-Kit geben: „custom“ = aktives eigenes Kit des Spielers. */
    public void give(Player p, String kitId) {
        if (CUSTOM.equals(kitId)) {
            Saved s = slots(p.getUniqueId()).get(active(p));
            if (s == null) s = slots(p.getUniqueId()).values().stream().findFirst().orElse(null);
            if (s != null) {
                p.getInventory().clear();
                p.getInventory().setContents(sanitizeAll(s.items()));
                return;
            }
            plugin.configs().send(p, "duel_kit_no_custom");
            kitId = defaultKit();
        }
        givePreset(p, kitId);
    }

    // ---------------------------------------------------------------- Speichern / Laden

    public Map<Integer, Saved> slots(UUID uuid) {
        return custom.getOrDefault(uuid, Map.of());
    }

    public CompletableFuture<Void> load(UUID uuid) {
        if (custom.containsKey(uuid)) return CompletableFuture.completedFuture(null);
        return plugin.database().submit(con -> {
            Map<Integer, Saved> map = new TreeMap<>();
            try (PreparedStatement ps = con.prepareStatement("select slot, name, data from ls_duel_kit_slots where uuid = ?")) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        try {
                            map.put(rs.getInt(1), new Saved(rs.getString(2), ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(rs.getString(3)))));
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
            // altes Einzel-Kit (2.23) → Slot 1
            if (map.isEmpty()) {
                try (PreparedStatement ps = con.prepareStatement("select data from ls_duel_kits where uuid = ?")) {
                    ps.setString(1, uuid.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) map.put(1, new Saved("Kit 1", ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(rs.getString(1)))));
                    }
                } catch (Exception ignored) {
                }
            }
            custom.put(uuid, new ConcurrentHashMap<>(map));
            return null;
        }).thenApply(v -> null);
    }

    private void store(UUID uuid, int slot, Saved kit) {
        custom.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).put(slot, kit);
        String data = Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(kit.items()));
        plugin.database().submit(con -> {
            try (PreparedStatement del = con.prepareStatement("delete from ls_duel_kit_slots where uuid = ? and slot = ?")) {
                del.setString(1, uuid.toString());
                del.setInt(2, slot);
                del.executeUpdate();
            }
            try (PreparedStatement ins = con.prepareStatement("insert into ls_duel_kit_slots (uuid, slot, name, data, updated) values (?, ?, ?, ?, ?)")) {
                ins.setString(1, uuid.toString());
                ins.setInt(2, slot);
                ins.setString(3, kit.name());
                ins.setString(4, data);
                ins.setLong(5, System.currentTimeMillis());
                ins.executeUpdate();
            }
            return null;
        });
    }

    private void delete(UUID uuid, int slot) {
        Map<Integer, Saved> m = custom.get(uuid);
        if (m != null) m.remove(slot);
        plugin.database().submit(con -> {
            try (PreparedStatement del = con.prepareStatement("delete from ls_duel_kit_slots where uuid = ? and slot = ?")) {
                del.setString(1, uuid.toString());
                del.setInt(2, slot);
                del.executeUpdate();
            }
            try (PreparedStatement del = con.prepareStatement("delete from ls_duel_kits where uuid = ?")) {
                del.setString(1, uuid.toString());
                del.executeUpdate();
            }
            return null;
        });
    }

    // ---------------------------------------------------------------- Anzeige-Helfer

    private static String pretty(String spec) {
        String[] p = spec.split(":");
        String n = p[0].toLowerCase(Locale.ROOT).replace('_', ' ').replace("#", " – ");
        StringBuilder sb = new StringBuilder(n);
        if (p.length > 1 && !p[1].isBlank() && !p[1].equals("1")) sb.insert(0, p[1] + "× ");
        if (p.length > 2) sb.append(" <dark_purple>(").append(p[2].replace("_", " ").replace(",", ", ")).append(")");
        return sb.toString();
    }

    private static List<String> describe(ItemStack[] items) {
        List<String> out = new ArrayList<>();
        int n = 0;
        for (ItemStack it : items) {
            if (it == null || it.getType().isAir()) continue;
            if (++n > 10) {
                out.add("<dark_gray>  …");
                break;
            }
            String name = it.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
            StringBuilder ench = new StringBuilder();
            for (var e : it.getEnchantments().entrySet())
                ench.append(ench.isEmpty() ? " <dark_purple>(" : ", ").append(e.getKey().getKey().getKey().replace('_', ' ')).append(" ").append(e.getValue());
            if (!ench.isEmpty()) ench.append(")");
            out.add("<dark_gray>• <gray>" + (it.getAmount() > 1 ? it.getAmount() + "× " : "") + name + ench);
        }
        if (out.isEmpty()) out.add("<dark_gray>• leer");
        return out;
    }

    private static Material icon(ItemStack[] items) {
        for (ItemStack it : items) if (it != null && it.getType().name().endsWith("_SWORD")) return it.getType();
        for (ItemStack it : items) if (it != null && !it.getType().isAir()) return it.getType();
        return Material.CHEST;
    }

    // ---------------------------------------------------------------- Kit-Auswahl beim Herausfordern

    public void openSelect(Player from, Player target) {
        load(from.getUniqueId()).whenComplete((v, e) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (from.isOnline()) new SelectMenu(from, target).open();
        }));
    }

    private final class SelectMenu extends Menu {
        private final Player target;

        SelectMenu(Player player, Player target) {
            super(DuelKits.this.plugin, player);
            this.target = target;
            create(3, "<dark_gray>»</dark_gray> <red>ᴅᴜᴇʟʟ</red> <dark_gray>·</dark_gray> <gray>Kit wählen");
        }

        @Override
        protected void build() {
            int slot = 10;
            for (PluginConfig.DuelKit k : kits()) {
                if (slot > 15) break;
                List<String> lore = new ArrayList<>();
                for (String s : k.items) lore.add("<dark_gray>• <gray>" + pretty(s));
                lore.add("");
                lore.add("<dark_gray>»</dark_gray> <yellow>Klicke, um <white>" + target.getName() + "</white> herauszufordern");
                set(slot++, new ItemBuilder(ItemBuilder.material(k.icon, Material.IRON_SWORD)).name(k.name).lore(lore).hideFlags().build(), e -> {
                    click();
                    player.closeInventory();
                    plugin.combat().request(player, target, k.id);
                });
            }
            Saved act = slots(player.getUniqueId()).get(active(player));
            List<String> lore = new ArrayList<>();
            if (act != null) {
                lore.add("<dark_gray>↪</dark_gray> <gray>Dein aktives Kit: <white>" + Text.escape(act.name()));
                lore.addAll(describe(act.items()));
            } else lore.add("<dark_gray>↪</dark_gray> <red>Noch kein eigenes Kit");
            lore.add("<dark_gray>↪</dark_gray> <gray>Jeder kämpft mit seinem aktiven Kit");
            lore.add("");
            lore.add("<dark_gray>»</dark_gray> <yellow>Linksklick: Herausfordern");
            lore.add("<dark_gray>»</dark_gray> <aqua>Rechtsklick: Meine Kits");
            set(16, new ItemBuilder(Material.ANVIL).name(kitName(CUSTOM)).lore(lore).glow(act != null).build(), e -> {
                click();
                if (e.getClick().isRightClick()) new SlotsMenu(player).open();
                else {
                    player.closeInventory();
                    plugin.combat().request(player, target, CUSTOM);
                }
            });
            fill(Material.GRAY_STAINED_GLASS_PANE);
        }
    }

    // ---------------------------------------------------------------- Meine Kits (Slots)

    public void openSlots(Player p) {
        load(p.getUniqueId()).whenComplete((v, e) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) new SlotsMenu(p).open();
        }));
    }

    private final class SlotsMenu extends Menu {
        SlotsMenu(Player player) {
            super(DuelKits.this.plugin, player);
            create(4, "<dark_gray>»</dark_gray> <gold>ᴍᴇɪɴᴇ ᴋɪᴛꜱ</gold>");
        }

        @Override
        protected void build() {
            int max = maxSlots(player);
            int act = active(player);
            Map<Integer, Saved> mine = slots(player.getUniqueId());
            int[] pos = {10, 11, 12, 13, 14, 15, 16, 21, 23};
            for (int i = 1; i <= 9; i++) {
                int slot = i;
                int at = pos[i - 1];
                if (i > max) {
                    set(at, new ItemBuilder(Material.GRAY_DYE).name("<dark_gray>Kit-Platz " + i + " <red>🔒")
                            .lore("<dark_gray>↪</dark_gray> <gray>Mehr Kit-Plätze mit höherem Rang", "<dark_gray>↪</dark_gray> <gray>(Premium, Premium+, Elite …)").build());
                    continue;
                }
                Saved s = mine.get(i);
                if (s == null) {
                    set(at, new ItemBuilder(Material.LIME_STAINED_GLASS_PANE).name("<green>Kit-Platz " + i + " <gray>(leer)")
                            .lore("", "<dark_gray>»</dark_gray> <yellow>Klicke zum Erstellen").build(), e -> {
                        click();
                        enter(player, slot);
                    });
                    continue;
                }
                List<String> lore = new ArrayList<>(describe(s.items()));
                lore.add("");
                lore.add(slot == act ? "<dark_gray>↪</dark_gray> <green>✔ Aktiv (wird im Duell benutzt)" : "<dark_gray>»</dark_gray> <aqua>Rechtsklick: Als aktiv wählen");
                lore.add("<dark_gray>»</dark_gray> <yellow>Linksklick: Bearbeiten");
                lore.add("<dark_gray>»</dark_gray> <gold>Shift-Linksklick: Umbenennen");
                lore.add("<dark_gray>»</dark_gray> <red>Shift-Rechtsklick: Löschen");
                lore.add("<dark_gray>»</dark_gray> <gray>Taste Q: In freien Platz kopieren");
                lore.add("<dark_gray>»</dark_gray> <gray>Taste F: Als Code teilen");
                set(at, new ItemBuilder(icon(s.items())).name("<white>" + Text.escape(s.name()) + " <dark_gray>#" + slot).lore(lore)
                        .glow(slot == act).hideFlags().build(), e -> {
                    click();
                    if (e.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND) {
                        player.closeInventory();
                        share(player, slot);
                        return;
                    }
                    if (e.getClick() == org.bukkit.event.inventory.ClickType.DROP || e.getClick() == org.bukkit.event.inventory.ClickType.CONTROL_DROP) {
                        int free = -1;
                        for (int k = 1; k <= maxSlots(player); k++) if (!slots(player.getUniqueId()).containsKey(k)) { free = k; break; }
                        if (free < 0) {
                            deny();
                            return;
                        }
                        store(player.getUniqueId(), free, new Saved(s.name() + " (Kopie)", s.items().clone()));
                        refresh();
                        return;
                    }
                    if (e.getClick().isShiftClick() && e.getClick().isRightClick()) {
                        delete(player.getUniqueId(), slot);
                        plugin.configs().send(player, "duel_kit_deleted", "name", Text.escape(s.name()));
                        refresh();
                    } else if (e.getClick().isShiftClick()) {
                        player.closeInventory();
                        renaming.put(player.getUniqueId(), slot);
                        plugin.configs().send(player, "duel_kit_rename");
                    } else if (e.getClick().isRightClick()) {
                        active(player, slot);
                        plugin.configs().send(player, "duel_kit_active", "name", Text.escape(s.name()));
                        refresh();
                    } else enter(player, slot);
                });
            }
            set(30, new ItemBuilder(Material.NAME_TAG).name("<aqua>Kit-Code einlösen")
                    .lore("<dark_gray>↪</dark_gray> <gray>Kit eines Freundes übernehmen", "", "<dark_gray>»</dark_gray> <yellow>Klicke und schreib den Code in den Chat").build(), e -> {
                click();
                player.closeInventory();
                redeeming.add(player.getUniqueId());
                plugin.configs().send(player, "duel_kit_code_prompt");
            });
            set(31, new ItemBuilder(Material.BOOK).name("<gray>Info")
                    .lore("<dark_gray>↪</dark_gray> <gray>Kit-Plätze: <white>" + max,
                            "<dark_gray>↪</dark_gray> <gray>Beim Herausfordern „Eigenes Kit“ wählen –",
                            "<dark_gray>↪</dark_gray> <gray>jeder kämpft mit seinem <green>aktiven</green> <gray>Kit.").build());
            fill(Material.GRAY_STAINED_GLASS_PANE);
        }
    }

    // ---------------------------------------------------------------- Kit-Codes (teilen)

    /** Kit als Code teilen: andere können es mit /duel kit code <CODE> übernehmen */
    public void share(Player p, int slot) {
        Saved s = slots(p.getUniqueId()).get(slot);
        if (s == null) return;
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        java.security.SecureRandom r = new java.security.SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        String code = sb.toString();
        String data = Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(sanitizeAll(s.items())));
        plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("insert into ls_kit_codes (code, owner, name, data, created) values (?, ?, ?, ?, ?)")) {
                ps.setString(1, code);
                ps.setString(2, p.getUniqueId().toString());
                ps.setString(3, s.name());
                ps.setString(4, data);
                ps.setLong(5, System.currentTimeMillis());
                ps.executeUpdate();
            }
            return null;
        }).whenComplete((v, e) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            if (e != null) {
                plugin.getLogger().warning("Kit-Code speichern fehlgeschlagen: " + e.getMessage());
                return;
            }
            plugin.configs().send(p, "duel_kit_code", "code", code, "name", Text.escape(s.name()));
        }));
    }

    public void redeem(Player p, String code) {
        String c = code.trim().toUpperCase(Locale.ROOT);
        load(p.getUniqueId()).thenCompose(v -> plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("select name, data from ls_kit_codes where code = ?")) {
                ps.setString(1, c);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? new String[]{rs.getString(1), rs.getString(2)} : null;
                }
            }
        })).whenComplete((row, e) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            if (row == null) {
                plugin.configs().send(p, "duel_kit_code_invalid");
                return;
            }
            int free = -1;
            for (int k = 1; k <= maxSlots(p); k++) if (!slots(p.getUniqueId()).containsKey(k)) { free = k; break; }
            if (free < 0) {
                plugin.configs().send(p, "duel_kit_code_full");
                return;
            }
            try {
                ItemStack[] items = sanitizeAll(ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(row[1])));
                store(p.getUniqueId(), free, new Saved(row[0], items));
                plugin.configs().send(p, "duel_kit_code_redeemed", "name", Text.escape(row[0]), "slot", Integer.toString(free));
            } catch (Exception ex) {
                plugin.configs().send(p, "duel_kit_code_invalid");
            }
        }));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player p = event.getPlayer();
        if (redeeming.remove(p.getUniqueId())) {
            event.setCancelled(true);
            String code = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
            Bukkit.getScheduler().runTask(plugin, () -> redeem(p, code));
            return;
        }
        Integer slot = renaming.remove(p.getUniqueId());
        if (slot == null) return;
        event.setCancelled(true);
        String name = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        if (name.length() > 24) name = name.substring(0, 24);
        String fin = name.replaceAll("[<>]", "");
        Bukkit.getScheduler().runTask(plugin, () -> {
            Saved s = slots(p.getUniqueId()).get(slot);
            if (s == null || fin.isBlank()) return;
            store(p.getUniqueId(), slot, new Saved(fin, s.items()));
            plugin.configs().send(p, "duel_kit_renamed", "name", Text.escape(fin));
        });
    }

    // ---------------------------------------------------------------- Kit-Schmiede

    public Location zone() {
        SLoc s = plugin.configs().locations().kitEditor;
        return s == null ? null : s.toLocation();
    }

    /** /setduel kitzone – Zone setzen, Amboss & Zaubertisch daneben stellen (nur in Luft). */
    public void setZone(Player p) {
        Location l = p.getLocation().getBlock().getLocation().add(0.5, 0, 0.5);
        l.setYaw(p.getLocation().getYaw());
        plugin.configs().locations().kitEditor = SLoc.of(l);
        plugin.configs().saveLocations();
        var dir = l.getDirection().setY(0).normalize();
        var right = new org.bukkit.util.Vector(-dir.getZ(), 0, dir.getX());
        place(l.clone().add(dir.clone().multiply(2)).add(right.clone().multiply(-1.5)), Material.ANVIL);
        place(l.clone().add(dir.clone().multiply(2)).add(right.clone().multiply(1.5)), Material.ENCHANTING_TABLE);
    }

    private static void place(Location l, Material m) {
        Block b = l.getBlock();
        if (b.getType().isAir() || b.isPassable()) b.setType(m);
    }

    /** /duel kit – Kit-Übersicht */
    public void enter(Player p) {
        openSlots(p);
    }

    public void enter(Player p, int slot) {
        if (!ed().enabled) return;
        if (slot > maxSlots(p)) return;
        Location z = zone();
        if (z == null) {
            plugin.configs().send(p, "duel_kitzone_missing");
            return;
        }
        if (plugin.combat().fighting(p) || plugin.lobby().isBuilding(p)) return;
        load(p.getUniqueId()).whenComplete((v, e) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            Edit cur = editing.get(p.getUniqueId());
            Location back = cur != null ? cur.back() : p.getLocation();
            if (cur == null && plugin.parkour() != null) plugin.parkour().stop(p, false);
            editing.put(p.getUniqueId(), new Edit(back, slot));
            plugin.cosmetics().clear(p);
            p.closeInventory();
            p.getInventory().clear();
            Saved own = slots(p.getUniqueId()).get(slot);
            if (own != null) p.getInventory().setContents(sanitizeAll(own.items()));
            else givePreset(p, defaultKit());
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(false);
            p.setFlying(false);
            p.setLevel(Math.max(1, ed().xpLevels));
            if (cur == null) p.teleportAsync(z);
            plugin.configs().send(p, "duel_kit_editor", "slot", Integer.toString(slot));
        }));
    }

    public void save(Player p) {
        Edit ed = editing.get(p.getUniqueId());
        if (ed == null) return;
        ItemStack[] contents = sanitizeAll(p.getInventory().getContents());
        p.getInventory().setContents(contents);
        Saved old = slots(p.getUniqueId()).get(ed.slot());
        store(p.getUniqueId(), ed.slot(), new Saved(old != null ? old.name() : "Kit " + ed.slot(), contents));
        if (slots(p.getUniqueId()).size() == 1 || old == null && active(p) > maxSlots(p)) active(p, ed.slot());
        plugin.configs().send(p, "duel_kit_saved");
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.6f, 1.4f);
    }

    public void reset(Player p) {
        if (!editing(p)) return;
        givePreset(p, defaultKit());
        plugin.configs().send(p, "duel_kit_reset");
    }

    public void leave(Player p, boolean teleport) {
        Edit e = editing.remove(p.getUniqueId());
        if (e == null) return;
        p.closeInventory();
        p.getInventory().clear();
        p.setLevel(0);
        p.setExp(0);
        p.setGameMode(plugin.lobby().gameMode());
        if (teleport) plugin.lobby().teleportSpawn(p, false);
        plugin.lobby().giveHotbar(p);
    }

    public void openItems(Player p) {
        if (editing(p)) new ItemsMenu(p, Category.WEAPONS).open();
    }

    public void openEnchant(Player p) {
        if (editing(p)) new EnchantPickMenu(p).open();
    }

    // ---------------------------------------------------------------- Item-Auswahl mit Kategorien

    enum Category {
        WEAPONS("Waffen", Material.IRON_SWORD), ARMOR("Rüstung", Material.IRON_CHESTPLATE), RANGED("Fernkampf", Material.BOW),
        FOOD("Essen & Heilung", Material.GOLDEN_APPLE), POTIONS("Tränke", Material.SPLASH_POTION), OTHER("Sonstiges", Material.ENDER_PEARL);

        final String title;
        final Material icon;

        Category(String title, Material icon) {
            this.title = title;
            this.icon = icon;
        }

        static Category of(Material m) {
            String n = m.name();
            if (n.endsWith("_SWORD") || n.endsWith("_AXE") || n.endsWith("_SPEAR") || m == Material.TRIDENT || m == Material.MACE) return WEAPONS;
            if (n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS") || m == Material.SHIELD) return ARMOR;
            if (m == Material.BOW || m == Material.CROSSBOW || n.contains("ARROW") || m == Material.SNOWBALL || m == Material.EGG
                    || m == Material.FISHING_ROD || m == Material.WIND_CHARGE) return RANGED;
            if (n.contains("POTION")) return POTIONS;
            if (m.isEdible()) return FOOD;
            return OTHER;
        }
    }

    /** Sortierung innerhalb einer Kategorie: Material-Stufe (Holz → Netherite), dann Name */
    private static int tier(Material m) {
        String n = m.name();
        if (n.startsWith("WOODEN") || n.startsWith("LEATHER")) return 0;
        if (n.startsWith("STONE") || n.startsWith("CHAINMAIL")) return 1;
        if (n.startsWith("COPPER")) return 2;
        if (n.startsWith("GOLDEN") && !n.contains("APPLE") && !n.contains("CARROT")) return 2;
        if (n.startsWith("IRON")) return 3;
        if (n.startsWith("DIAMOND")) return 4;
        if (n.startsWith("NETHERITE")) return 5;
        return 6;
    }

    private static int slotOrder(Material m) {
        String n = m.name();
        if (n.endsWith("_HELMET")) return 0;
        if (n.endsWith("_CHESTPLATE")) return 1;
        if (n.endsWith("_LEGGINGS")) return 2;
        if (n.endsWith("_BOOTS")) return 3;
        return 4;
    }

    private final class ItemsMenu extends Menu {
        private Category cat;

        ItemsMenu(Player player, Category cat) {
            super(DuelKits.this.plugin, player);
            this.cat = cat;
            create(6, "<dark_gray>»</dark_gray> <gold>ᴋɪᴛ-ꜱᴄʜᴍɪᴇᴅᴇ</gold> <dark_gray>·</dark_gray> <gray>Items");
        }

        @Override
        protected void build() {
            // Kategorie-Reiter
            int t = 1;
            for (Category c : Category.values()) {
                Category cc = c;
                set(t++, new ItemBuilder(c.icon).name((c == cat ? "<green>▶ " : "<gray>") + c.title).glow(c == cat).hideFlags().build(), e -> {
                    click();
                    cat = cc;
                    refresh();
                });
            }
            List<Map.Entry<String, Integer>> list = new ArrayList<>();
            for (var e : allowed().entrySet()) {
                Material m = Material.matchMaterial(e.getKey().split("#")[0]);
                if (m != null && Category.of(m) == cat) list.add(e);
            }
            list.sort((a, b) -> {
                Material ma = Material.matchMaterial(a.getKey().split("#")[0]), mb = Material.matchMaterial(b.getKey().split("#")[0]);
                int c = Integer.compare(tier(ma), tier(mb));
                if (c == 0) c = Integer.compare(slotOrder(ma), slotOrder(mb));
                return c != 0 ? c : a.getKey().compareTo(b.getKey());
            });
            int slot = 18;
            for (var e : list) {
                if (slot >= 45) break;
                String k = e.getKey();
                int max = e.getValue();
                ItemStack shown = fromKey(k, 1);
                if (shown == null) continue;
                set(slot++, new ItemBuilder(shown).lore("<dark_gray>↪</dark_gray> <gray>Max. im Kit: <white>" + max,
                        "", "<dark_gray>»</dark_gray> <yellow>Klick: 1 · Shift-Klick: Maximum").build(), ev -> {
                    int amount = ev.getClick().isShiftClick() ? Math.min(max, shown.getMaxStackSize()) : 1;
                    ItemStack give = fromKey(k, amount);
                    var left = player.getInventory().addItem(give);
                    if (left.isEmpty()) click();
                    else deny();
                });
            }
            set(45, new ItemBuilder(Material.LIME_DYE).name("<green>Kit speichern").build(), e -> {
                player.closeInventory();
                save(player);
            });
            set(46, new ItemBuilder(Material.ENCHANTED_BOOK).name("<light_purple>Verzaubern").lore("<dark_gray>↪</dark_gray> <gray>Item wählen & Verzauberung anklicken").build(), e -> {
                click();
                new EnchantPickMenu(player).open();
            });
            set(47, new ItemBuilder(Material.HOPPER).name("<yellow>Inventar leeren").build(), e -> {
                click();
                player.getInventory().clear();
            });
            set(48, new ItemBuilder(Material.IRON_SWORD).name("<gold>Vorlage laden")
                    .lore("<dark_gray>↪</dark_gray> <gray>Ein festes Kit als Startpunkt").hideFlags().build(), e -> {
                click();
                new PresetMenu(player).open();
            });
            set(49, new ItemBuilder(Material.COMPARATOR).name("<aqua>Inventar sortieren")
                    .lore("<dark_gray>↪</dark_gray> <gray>Rüstung anziehen, Waffen nach vorne").build(), e -> {
                click();
                sort(player);
            });
            set(50, new ItemBuilder(Material.CHEST).name("<aqua>Meine Kits").build(), e -> {
                click();
                new SlotsMenu(player).open();
            });
            set(53, new ItemBuilder(Material.BARRIER).name("<red>Kit-Schmiede verlassen").lore("<dark_gray>(ohne Speichern)").build(), e -> {
                player.closeInventory();
                leave(player, true);
            });
            fill(Material.GRAY_STAINED_GLASS_PANE);
        }
    }

    private final class PresetMenu extends Menu {
        PresetMenu(Player player) {
            super(DuelKits.this.plugin, player);
            create(3, "<dark_gray>»</dark_gray> <gold>Vorlage laden");
        }

        @Override
        protected void build() {
            int slot = 10;
            for (PluginConfig.DuelKit k : kits()) {
                if (slot > 16) break;
                List<String> lore = new ArrayList<>();
                for (String s : k.items) lore.add("<dark_gray>• <gray>" + pretty(s));
                lore.add("");
                lore.add("<dark_gray>»</dark_gray> <yellow>Klicke zum Laden (ersetzt dein Inventar)");
                set(slot++, new ItemBuilder(ItemBuilder.material(k.icon, Material.IRON_SWORD)).name(k.name).lore(lore).hideFlags().build(), e -> {
                    click();
                    givePreset(player, k.id);
                    player.getInventory().setContents(sanitizeAll(player.getInventory().getContents()));
                    player.closeInventory();
                });
            }
            fill(Material.GRAY_STAINED_GLASS_PANE);
        }
    }

    // ---------------------------------------------------------------- Verzaubern per GUI

    private final class EnchantPickMenu extends Menu {
        EnchantPickMenu(Player player) {
            super(DuelKits.this.plugin, player);
            create(6, "<dark_gray>»</dark_gray> <light_purple>Verzaubern</light_purple> <dark_gray>·</dark_gray> <gray>Item wählen");
        }

        @Override
        protected void build() {
            ItemStack[] inv = player.getInventory().getContents();
            int at = 0;
            for (int i = 0; i < inv.length && at < 45; i++) {
                ItemStack it = inv[i];
                if (it == null || it.getType().isAir()) continue;
                boolean any = false;
                for (String key : ed().maxEnchant.keySet()) {
                    Enchantment e = ench(key);
                    if (e != null && maxLevel(e) > 0 && e.canEnchantItem(new ItemStack(it.getType()))) {
                        any = true;
                        break;
                    }
                }
                if (!any) continue;
                int invSlot = i;
                set(at++, new ItemBuilder(it.clone()).lore("", "<dark_gray>»</dark_gray> <light_purple>Klicke zum Verzaubern").build(), e -> {
                    click();
                    new EnchantMenu(player, invSlot).open();
                });
            }
            if (at == 0) set(22, new ItemBuilder(Material.BARRIER).name("<red>Keine verzauberbaren Items im Kit").build());
            set(49, new ItemBuilder(Material.ARROW).name("<gray>Zurück zu den Items").build(), e -> {
                click();
                openItems(player);
            });
            fill(Material.GRAY_STAINED_GLASS_PANE);
        }
    }

    private final class EnchantMenu extends Menu {
        private final int invSlot;
        private int page;

        EnchantMenu(Player player, int invSlot) {
            super(DuelKits.this.plugin, player);
            this.invSlot = invSlot;
            create(6, "<dark_gray>»</dark_gray> <light_purple>Verzaubern");
        }

        @Override
        protected void build() {
            ItemStack it = player.getInventory().getItem(invSlot);
            if (it == null || it.getType().isAir()) {
                new EnchantPickMenu(player).open();
                return;
            }
            set(4, new ItemBuilder(it.clone()).build());
            List<Enchantment> list = new ArrayList<>();
            for (String key : ed().maxEnchant.keySet()) {
                Enchantment e = ench(key);
                if (e != null && maxLevel(e) > 0 && e.canEnchantItem(new ItemStack(it.getType()))) list.add(e);
            }
            int pages = Math.max(1, (list.size() + 3) / 4);
            page = Math.max(0, Math.min(page, pages - 1));
            for (int i = 0; i < 4; i++) {
                int idx = page * 4 + i;
                if (idx >= list.size()) break;
                Enchantment e = list.get(idx);
                int row = i + 1;
                int cur = it.getEnchantmentLevel(e);
                String name = enchName(e.getKey().getKey());
                List<String> conflicts = new ArrayList<>();
                for (Enchantment other : it.getEnchantments().keySet())
                    if (!other.equals(e) && other.conflictsWith(e)) conflicts.add(enchName(other.getKey().getKey()));
                List<String> lore = new ArrayList<>();
                lore.add("<dark_gray>↪</dark_gray> <gray>Aktuell: " + (cur > 0 ? "<white>" + roman(cur) : "<dark_gray>—"));
                lore.add("<dark_gray>↪</dark_gray> <gray>Maximal: <white>" + roman(maxLevel(e)));
                if (!conflicts.isEmpty()) lore.add("<dark_gray>↪</dark_gray> <red>Ersetzt: " + String.join(", ", conflicts));
                set(row * 9 + 1, new ItemBuilder(Material.ENCHANTED_BOOK).name("<light_purple>" + name).lore(lore).build());
                for (int lvl = 1; lvl <= Math.min(6, maxLevel(e)); lvl++) {
                    int l = lvl;
                    boolean on = cur == lvl;
                    set(row * 9 + 1 + lvl, new ItemBuilder(on ? Material.LIME_STAINED_GLASS_PANE : Material.PURPLE_STAINED_GLASS_PANE)
                            .name((on ? "<green>✔ " : "<light_purple>") + name + " " + roman(lvl)).build(), ev -> apply(e, l));
                }
                set(row * 9 + 8, new ItemBuilder(Material.RED_STAINED_GLASS_PANE).name("<red>" + name + " entfernen").build(), ev -> apply(e, 0));
            }
            if (list.isEmpty()) set(22, new ItemBuilder(Material.BARRIER).name("<red>Keine Verzauberungen für dieses Item").build());
            if (page > 0) set(45, new ItemBuilder(Material.ARROW).name("<yellow>« Vorherige Seite").build(), e -> {
                click();
                page--;
                refresh();
            });
            if (page < pages - 1) set(53, new ItemBuilder(Material.ARROW).name("<yellow>Nächste Seite »").build(), e -> {
                click();
                page++;
                refresh();
            });
            set(48, new ItemBuilder(Material.EXPERIENCE_BOTTLE).name("<gold>Alles auf Maximum")
                    .lore("<dark_gray>↪</dark_gray> <gray>Jede passende Verzauberung auf die höchste Stufe", "<dark_gray>↪</dark_gray> <gray>(bei Konflikten gewinnt die erste)").build(), e -> {
                for (Enchantment en : list) {
                    ItemStack cur = player.getInventory().getItem(invSlot);
                    if (cur == null) break;
                    boolean conflict = cur.getEnchantments().keySet().stream().anyMatch(o -> !o.equals(en) && o.conflictsWith(en));
                    if (!conflict) {
                        ItemStack copy = cur.clone();
                        copy.addUnsafeEnchantment(en, maxLevel(en));
                        player.getInventory().setItem(invSlot, copy);
                    }
                }
                player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.6f, 1.2f);
                refresh();
            });
            set(49, new ItemBuilder(Material.BOOK).name("<gray>Anderes Item").build(), e -> {
                click();
                new EnchantPickMenu(player).open();
            });
            set(50, new ItemBuilder(Material.GRINDSTONE).name("<red>Alle Verzauberungen entfernen").build(), e -> {
                ItemStack cur = player.getInventory().getItem(invSlot);
                if (cur == null) return;
                ItemStack copy = cur.clone();
                for (Enchantment en : new ArrayList<>(copy.getEnchantments().keySet())) copy.removeEnchantment(en);
                player.getInventory().setItem(invSlot, copy);
                player.playSound(player.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 0.6f, 1.2f);
                refresh();
            });
            fill(Material.GRAY_STAINED_GLASS_PANE);
        }

        private void apply(Enchantment e, int level) {
            ItemStack it = player.getInventory().getItem(invSlot);
            if (it == null || it.getType().isAir()) return;
            ItemStack copy = it.clone();
            copy.removeEnchantment(e);
            if (level > 0) {
                for (Enchantment other : new ArrayList<>(copy.getEnchantments().keySet()))
                    if (other.conflictsWith(e)) copy.removeEnchantment(other);   // z. B. Schärfe ↔ Bann
                copy.addUnsafeEnchantment(e, Math.min(level, maxLevel(e)));
            }
            player.getInventory().setItem(invSlot, copy);
            player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.6f, 1.2f);
            refresh();
        }
    }

    private static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            default -> Integer.toString(n);
        };
    }

    // ---------------------------------------------------------------- Regeln in der Schmiede

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        if (!editing(p)) return;
        if (event.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND) {
            event.setCancelled(true);
            return;
        }
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            Material t = event.getClickedBlock().getType();
            if (t == Material.CHEST || t == Material.ENDER_CHEST) {
                event.setCancelled(true);
                if (t == Material.CHEST) openItems(p);
                else openEnchant(p);
                return;
            }
            if (t == Material.ANVIL || t == Material.CHIPPED_ANVIL || t == Material.DAMAGED_ANVIL || t == Material.ENCHANTING_TABLE) {
                event.setUseInteractedBlock(org.bukkit.event.Event.Result.ALLOW);
                return;
            }
        }
        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            if (p.isSneaking() || p.getInventory().getItemInMainHand().getType().isAir()) {
                event.setCancelled(true);
                Bukkit.getScheduler().runTask(plugin, () -> openItems(p));
            }
        }
    }

    /** Taste F (Hände tauschen) öffnet ebenfalls die Item-Auswahl */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSwap(org.bukkit.event.player.PlayerSwapHandItemsEvent event) {
        if (!editing(event.getPlayer())) return;
        event.setCancelled(true);
        openItems(event.getPlayer());
    }

    /** Inventar sortieren: Rüstung anziehen, dann Waffen → Fernkampf → Essen → Tränke → Rest */
    public void sort(Player p) {
        PlayerInventory inv = p.getInventory();
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && !it.getType().isAir()) items.add(it);
            inv.setItem(i, null);
        }
        List<ItemStack> rest = new ArrayList<>();
        for (ItemStack it : items) {
            String n = it.getType().name();
            if (n.endsWith("_HELMET") && inv.getHelmet() == null) inv.setHelmet(it);
            else if (n.endsWith("_CHESTPLATE") && inv.getChestplate() == null) inv.setChestplate(it);
            else if (n.endsWith("_LEGGINGS") && inv.getLeggings() == null) inv.setLeggings(it);
            else if (n.endsWith("_BOOTS") && inv.getBoots() == null) inv.setBoots(it);
            else if (it.getType() == Material.SHIELD && inv.getItemInOffHand().getType().isAir()) inv.setItemInOffHand(it);
            else rest.add(it);
        }
        rest.sort((a, b) -> {
            int c = Integer.compare(Category.of(a.getType()).ordinal(), Category.of(b.getType()).ordinal());
            if (c == 0) c = Integer.compare(tier(b.getType()), tier(a.getType()));
            return c != 0 ? c : a.getType().name().compareTo(b.getType().name());
        });
        for (ItemStack it : rest) inv.addItem(it);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 0.6f, 1.2f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (editing(event.getPlayer())) event.getItemDrop().remove();
    }

    @EventHandler
    public void onPrepareEnchant(PrepareItemEnchantEvent event) {
        if (!editing(event.getEnchanter())) return;
        ItemStack item = event.getItem();
        EnchantmentOffer[] offers = event.getOffers();
        List<Enchantment> fitting = new ArrayList<>();
        for (String key : ed().maxEnchant.keySet()) {
            Enchantment e = ench(key);
            if (e != null && maxLevel(e) > 0 && e.canEnchantItem(item) && item.getEnchantmentLevel(e) < maxLevel(e)) fitting.add(e);
        }
        for (int i = 0; i < offers.length; i++) {
            if (i < fitting.size()) {
                Enchantment e = fitting.get(i);
                int lvl = Math.min(maxLevel(e), item.getEnchantmentLevel(e) + 1);
                offers[i] = new EnchantmentOffer(e, lvl, i + 1);
            } else offers[i] = null;
        }
    }

    @EventHandler
    public void onEnchant(EnchantItemEvent event) {
        Player p = event.getEnchanter();
        if (!editing(p)) return;
        Enchantment hint = event.getEnchantmentHint();
        int lvl = hint == null ? 0 : Math.min(maxLevel(hint), Math.max(1, event.getLevelHint()));
        event.getEnchantsToAdd().clear();
        if (hint != null && lvl > 0) event.getEnchantsToAdd().put(hint, lvl);
        else event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> p.setLevel(Math.max(1, ed().xpLevels)));
    }

    @EventHandler
    public void onAnvil(PrepareAnvilEvent event) {
        if (!(event.getView().getPlayer() instanceof Player p) || !editing(p)) return;
        ItemStack result = event.getResult();
        if (result == null || result.getType().isAir()) return;
        event.setResult(sanitize(result, allowed(), new java.util.HashMap<>()));
        try {
            event.getView().setRepairCost(1);
        } catch (Throwable ignored) {
        }
    }

    @EventHandler
    public void onOpen(InventoryOpenEvent event) {
        if (event.getInventory().getType() != InventoryType.ENCHANTING || !(event.getPlayer() instanceof Player p) || !editing(p)) return;
        event.getInventory().setItem(1, new ItemStack(Material.LAPIS_LAZULI, 64));
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getType() != InventoryType.ENCHANTING || !(event.getPlayer() instanceof Player p) || !editing(p)) return;
        event.getInventory().setItem(1, null);
        Bukkit.getScheduler().runTask(plugin, () -> p.getInventory().remove(Material.LAPIS_LAZULI));
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedBlock() || !editing(event.getPlayer())) return;
        Location z = zone();
        if (z == null || z.getWorld() != event.getTo().getWorld()) return;
        if (event.getTo().distanceSquared(z) > (double) ed().radius * ed().radius) {
            event.getPlayer().teleport(z);
            plugin.configs().send(event.getPlayer(), "duel_kit_zone_border");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        if (editing(p)) leave(p, false);
        custom.remove(p.getUniqueId());
        renaming.remove(p.getUniqueId());
        redeeming.remove(p.getUniqueId());
    }
}
