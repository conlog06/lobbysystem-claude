package de.crafterteam.lobbysystem.lobby;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.config.PluginConfig;
import de.crafterteam.lobbysystem.gui.Menu;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.SLoc;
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

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Duell-Kits: feste Kits aus der Config + ein eigenes Kit pro Spieler.
 * Das eigene Kit wird in der <b>Kit-Schmiede</b> (Zone auf der Lobby-Map, /setduel kitzone) gebaut:
 * Items aus einer erlaubten Liste holen, am Amboss & Zaubertisch verbessern (nur erlaubte Verzauberungen bis zur Maximalstufe).
 */
public final class DuelKits implements Listener {

    public static final String CUSTOM = "custom";

    private final LobbySystem plugin;
    private final Map<UUID, ItemStack[]> custom = new ConcurrentHashMap<>();
    /** Spieler in der Kit-Schmiede → Ort, an den sie zurück sollen */
    private final Map<UUID, Location> editing = new ConcurrentHashMap<>();

    public DuelKits(LobbySystem plugin) {
        this.plugin = plugin;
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

    // ---------------------------------------------------------------- Items aus Text

    private static Enchantment ench(String name) {
        return Registry.ENCHANTMENT.get(NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT).trim()));
    }

    /** "MATERIAL[:Anzahl][:ench=Stufe,ench=Stufe]" */
    public static ItemStack parse(String spec) {
        String[] parts = spec.split(":");
        Material m = ItemBuilder.material(parts[0].trim(), null);
        if (m == null) return null;
        int amount = 1;
        if (parts.length > 1 && !parts[1].isBlank()) {
            try {
                amount = Integer.parseInt(parts[1].trim());
            } catch (NumberFormatException ignored) {
            }
        }
        ItemStack it = new ItemStack(m, Math.max(1, Math.min(m.getMaxStackSize(), amount)));
        if (parts.length > 2) {
            for (String e : parts[2].split(",")) {
                String[] kv = e.split("=");
                Enchantment en = ench(kv[0]);
                if (en == null) continue;
                int lvl = kv.length > 1 ? Integer.parseInt(kv[1].trim()) : 1;
                it.addUnsafeEnchantment(en, Math.max(1, lvl));
            }
        }
        return it;
    }

    /** Erlaubte Items → Material → Max-Anzahl */
    private Map<Material, Integer> allowed() {
        Map<Material, Integer> m = new HashMap<>();
        for (String s : ed().allowedItems) {
            String[] p = s.split(":");
            Material mat = ItemBuilder.material(p[0].trim(), null);
            if (mat == null) continue;
            int max = mat.getMaxStackSize();
            if (p.length > 1) {
                try {
                    max = Integer.parseInt(p[1].trim());
                } catch (NumberFormatException ignored) {
                }
            }
            m.merge(mat, max, Math::max);
        }
        return m;
    }

    private int maxLevel(Enchantment e) {
        Integer v = ed().maxEnchant.get(e.getKey().getKey());
        return v == null ? 0 : v;
    }

    /** Nur erlaubte Items/Mengen/Verzauberungen. null = Item fliegt raus. */
    private ItemStack sanitize(ItemStack it, Map<Material, Integer> allowed, Map<Material, Integer> counted) {
        if (it == null || it.getType().isAir()) return null;
        Integer max = allowed.get(it.getType());
        if (max == null) return null;
        int used = counted.getOrDefault(it.getType(), 0);
        int amount = Math.min(it.getAmount(), max - used);
        if (amount <= 0) return null;
        counted.put(it.getType(), used + amount);
        ItemStack out = new ItemStack(it.getType(), amount);
        for (var e : it.getEnchantments().entrySet()) {
            int lvl = Math.min(e.getValue(), maxLevel(e.getKey()));
            if (lvl > 0 && e.getKey().canEnchantItem(out)) out.addUnsafeEnchantment(e.getKey(), lvl);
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
        Map<Material, Integer> allowed = allowed(), counted = new HashMap<>();
        ItemStack[] out = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) out[i] = sanitize(contents[i], allowed, counted);
        return out;
    }

    // ---------------------------------------------------------------- Kit geben

    public void give(Player p, String kitId) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        if (CUSTOM.equals(kitId)) {
            ItemStack[] own = custom.get(p.getUniqueId());
            if (own != null) {
                inv.setContents(sanitizeAll(own));
                return;
            }
            kitId = defaultKit();
            plugin.configs().send(p, "duel_kit_no_custom");
        }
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

    // ---------------------------------------------------------------- Speichern / Laden

    public CompletableFuture<Void> load(UUID uuid) {
        if (custom.containsKey(uuid)) return CompletableFuture.completedFuture(null);
        return plugin.database().submit(con -> {
            try (PreparedStatement ps = con.prepareStatement("select data from ls_duel_kits where uuid = ?")) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        try {
                            custom.put(uuid, ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(rs.getString(1))));
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
            return null;
        }).thenApply(v -> null);
    }

    private void store(UUID uuid, ItemStack[] contents) {
        custom.put(uuid, contents);
        String data = Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(contents));
        plugin.database().submit(con -> {
            try (PreparedStatement del = con.prepareStatement("delete from ls_duel_kits where uuid = ?")) {
                del.setString(1, uuid.toString());
                del.executeUpdate();
            }
            try (PreparedStatement ins = con.prepareStatement("insert into ls_duel_kits (uuid, data, updated) values (?, ?, ?)")) {
                ins.setString(1, uuid.toString());
                ins.setString(2, data);
                ins.setLong(3, System.currentTimeMillis());
                ins.executeUpdate();
            }
            return null;
        });
    }

    public void forget(UUID uuid) {
        custom.remove(uuid);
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
            List<PluginConfig.DuelKit> list = kits();
            int slot = 10;
            for (PluginConfig.DuelKit k : list) {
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
            boolean has = custom.containsKey(player.getUniqueId());
            set(16, new ItemBuilder(Material.ANVIL).name(kitName(CUSTOM))
                    .lore(has ? "<dark_gray>↪</dark_gray> <green>Dein Kit ist gespeichert" : "<dark_gray>↪</dark_gray> <red>Noch kein eigenes Kit",
                            "<dark_gray>↪</dark_gray> <gray>Jeder kämpft mit seinem eigenen Kit",
                            "", "<dark_gray>»</dark_gray> <yellow>Linksklick: Herausfordern",
                            "<dark_gray>»</dark_gray> <aqua>Rechtsklick: Kit bearbeiten (Kit-Schmiede)").glow(has).build(), e -> {
                click();
                player.closeInventory();
                if (e.getClick().isRightClick()) enter(player);
                else plugin.combat().request(player, target, CUSTOM);
            });
            fill(Material.GRAY_STAINED_GLASS_PANE);
        }
    }

    private static String pretty(String spec) {
        String[] p = spec.split(":");
        String n = p[0].toLowerCase(Locale.ROOT).replace('_', ' ');
        StringBuilder sb = new StringBuilder(n);
        if (p.length > 1 && !p[1].isBlank() && !p[1].equals("1")) sb.insert(0, p[1] + "× ");
        if (p.length > 2) sb.append(" <dark_purple>(").append(p[2].replace("_", " ").replace(",", ", ")).append(")");
        return sb.toString();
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

    public void enter(Player p) {
        if (!ed().enabled) return;
        Location z = zone();
        if (z == null) {
            plugin.configs().send(p, "duel_kitzone_missing");
            return;
        }
        if (plugin.combat().fighting(p) || plugin.lobby().isBuilding(p)) return;
        load(p.getUniqueId()).whenComplete((v, e) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || editing(p)) return;
            if (plugin.parkour() != null) plugin.parkour().stop(p, false);
            editing.put(p.getUniqueId(), p.getLocation());
            plugin.cosmetics().clear(p);
            p.closeInventory();
            p.getInventory().clear();
            ItemStack[] own = custom.get(p.getUniqueId());
            if (own != null) p.getInventory().setContents(sanitizeAll(own));
            else give(p, defaultKit());
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(false);
            p.setFlying(false);
            p.setLevel(Math.max(1, ed().xpLevels));
            p.teleportAsync(z);
            plugin.configs().send(p, "duel_kit_editor");
        }));
    }

    public void save(Player p) {
        if (!editing(p)) return;
        ItemStack[] contents = sanitizeAll(p.getInventory().getContents());
        p.getInventory().setContents(contents); // Spieler sieht, was wirklich gespeichert wurde
        store(p.getUniqueId(), contents);
        plugin.configs().send(p, "duel_kit_saved");
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.6f, 1.4f);
    }

    public void reset(Player p) {
        if (!editing(p)) return;
        give(p, defaultKit());
        plugin.configs().send(p, "duel_kit_reset");
    }

    public void leave(Player p, boolean teleport) {
        Location back = editing.remove(p.getUniqueId());
        if (back == null) return;
        p.closeInventory();
        p.getInventory().clear();
        p.setLevel(0);
        p.setExp(0);
        p.setGameMode(plugin.lobby().gameMode());
        if (teleport) plugin.lobby().teleportSpawn(p, false);
        plugin.lobby().giveHotbar(p);
    }

    public void openItems(Player p) {
        if (editing(p)) new ItemsMenu(p).open();
    }

    private final class ItemsMenu extends Menu {
        ItemsMenu(Player player) {
            super(DuelKits.this.plugin, player);
            create(6, "<dark_gray>»</dark_gray> <gold>ᴋɪᴛ-ꜱᴄʜᴍɪᴇᴅᴇ</gold> <dark_gray>·</dark_gray> <gray>Items");
        }

        @Override
        protected void build() {
            int slot = 0;
            for (var e : allowed().entrySet()) {
                if (slot >= 45) break;
                Material m = e.getKey();
                int max = e.getValue();
                set(slot++, new ItemBuilder(m).lore("<dark_gray>↪</dark_gray> <gray>Max. im Kit: <white>" + max,
                        "", "<dark_gray>»</dark_gray> <yellow>Klick: 1 · Shift-Klick: Stapel").build(), ev -> {
                    int amount = ev.getClick().isShiftClick() ? Math.min(max, m.getMaxStackSize()) : 1;
                    var left = player.getInventory().addItem(new ItemStack(m, amount));
                    if (left.isEmpty()) click();
                    else deny();
                });
            }
            set(45, new ItemBuilder(Material.LIME_DYE).name("<green>Kit speichern").build(), e -> {
                player.closeInventory();
                save(player);
            });
            set(47, new ItemBuilder(Material.HOPPER).name("<yellow>Inventar leeren").build(), e -> {
                click();
                player.getInventory().clear();
            });
            set(49, new ItemBuilder(Material.IRON_SWORD).name("<gold>Standard-Kit laden").hideFlags().build(), e -> {
                click();
                reset(player);
            });
            set(53, new ItemBuilder(Material.BARRIER).name("<red>Kit-Schmiede verlassen").lore("<dark_gray>(ohne Speichern)").build(), e -> {
                player.closeInventory();
                leave(player, true);
            });
            fill(Material.GRAY_STAINED_GLASS_PANE);
        }
    }

    // ---------------------------------------------------------------- Regeln in der Schmiede

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        if (!editing(p)) return;
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            Material t = event.getClickedBlock().getType();
            if (t == Material.ANVIL || t == Material.CHIPPED_ANVIL || t == Material.DAMAGED_ANVIL || t == Material.ENCHANTING_TABLE) {
                event.setUseInteractedBlock(org.bukkit.event.Event.Result.ALLOW);
                return;
            }
        }
        // Essen/Bögen etc. nicht benutzen, nur bauen
        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            if (p.isSneaking()) openItems(p);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (editing(event.getPlayer())) event.getItemDrop().remove(); // Wegwerfen = löschen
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
                int lvl = Math.min(maxLevel(e), item.getEnchantmentLevel(e) + 1 + i / 3);
                offers[i] = new EnchantmentOffer(e, lvl, i + 1);
            } else offers[i] = null;
        }
    }

    @EventHandler
    public void onEnchant(EnchantItemEvent event) {
        Player p = event.getEnchanter();
        if (!editing(p)) return;
        // Nur die angezeigte Verzauberung, gedeckelt
        Enchantment hint = event.getEnchantmentHint();
        int lvl = Math.min(maxLevel(hint), Math.max(1, event.getLevelHint()));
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
        Map<Material, Integer> allowed = allowed();
        ItemStack clean = sanitize(result, allowed, new HashMap<>());
        event.setResult(clean);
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
    }
}
