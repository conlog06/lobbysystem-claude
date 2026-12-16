package de.crafterteam.lobbysystem.gui;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.storage.PlayerData;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class SettingsMenu extends Menu {

    public SettingsMenu(LobbySystem plugin, Player player) {
        super(plugin, player);
        create(3, "<dark_gray>↪</dark_gray> <gradient:#00d2ff:#3a7bd5>ᴇɪɴꜱᴛᴇʟʟᴜɴɢᴇɴ</gradient>");
    }

    @Override
    protected void build() {
        PlayerData d = plugin.data().get(player);
        toggle(10, Material.ENDER_PEARL, "Teleport-Effekte", d::tpEffects, d::tpEffects, () -> {
        });
        toggle(12, Material.MAP, "Scoreboard", d::scoreboard, d::scoreboard, () -> plugin.sidebar().updateSidebar(player));
        toggle(14, Material.CHERRY_HANGING_SIGN, "Bossbar & Actionbar", d::bars, d::bars, () -> {
            plugin.bars().hide(player);
            plugin.bars().show(player);
            if (!d.bars()) player.sendActionBar(net.kyori.adventure.text.Component.empty());
        });
        toggle(16, Material.IRON_BOOTS, "Doppelsprung", d::doubleJump, d::doubleJump, () -> plugin.lobby().applyDoubleJump(player, d));
        if (plugin.configs().perm("fly") != null && plugin.configs().has(player, "fly")) {
            toggle(22, Material.ELYTRA, "Fliegen", d::fly, d::fly, () -> plugin.lobby().applyDoubleJump(player, d));
        }
        var bs = plugin.configs().cfg().bungeeSystem;
        // Sprache (netzwerkweit über BungeeSystem /language) – Klick wechselt Deutsch → English → Italiano → 中文
        if (plugin.proxy() != null && plugin.proxy().active("language")) {
            String cur = plugin.configs().language(player);
            java.util.List<String> order = de.crafterteam.lobbysystem.config.ConfigManager.LANGUAGES;
            String next = order.get((order.indexOf(cur) + 1) % order.size());
            java.util.Map<String, String> names = java.util.Map.of("de", "Deutsch", "en", "English", "it", "Italiano", "zh", "中文");
            java.util.List<String> lore = new java.util.ArrayList<>();
            for (String code : order) lore.add((code.equals(cur) ? "<green>» " : "<dark_gray>  ") + names.get(code));
            lore.add("");
            lore.add("<dark_gray>»</dark_gray> <gray>Klicke: <white>" + names.get(next));
            set(24, new ItemBuilder(Material.WRITABLE_BOOK).name("<dark_gray>-●</dark_gray> <aqua>Sprache / Language").lore(lore).build(), e -> {
                click();
                plugin.proxy().forward(player, "language", "language", next);
                org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> { if (player.isOnline()) new SettingsMenu(plugin, player).open(); }, 10L);
            });
        }
        if (bs.autoJoinGroup != null && !bs.autoJoinGroup.isBlank() && plugin.proxy() != null && plugin.proxy().active("routing")) {
            String group = bs.autoJoinGroup.toLowerCase(java.util.Locale.ROOT);
            toggle(20, Material.GRASS_BLOCK, "Direkt auf " + net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().stripTags(bs.autoJoinName),
                    () -> group.equals(d.autoJoin()), on -> d.autoJoin(on ? group : ""), () -> plugin.data().save(d));
        }
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }

    private void toggle(int slot, Material mat, String name, BooleanSupplier get, Consumer<Boolean> setter, Runnable after) {
        boolean on = get.getAsBoolean();
        String state = on ? "<green>" + name + " aktiviert" : "<red>" + name + " deaktiviert";
        set(slot, new ItemBuilder(mat).name("<dark_gray>-●</dark_gray> <aqua>" + name)
                .lore(slot == 20 ? List.of("<dark_gray>↪</dark_gray> " + state, "<dark_gray>↪</dark_gray> <gray>Beim Betreten des Netzwerks direkt dorthin,",
                        "<dark_gray>↪</dark_gray> <gray>ist der Server offline → Lobby", "", "<dark_gray>»</dark_gray> <gray>Klicke zum Umschalten")
                        : List.of("<dark_gray>↪</dark_gray> " + state, "", "<dark_gray>»</dark_gray> <gray>Klicke zum Umschalten"))
                .glow(on).hideFlags().build(), e -> {
            boolean now = !get.getAsBoolean();
            setter.accept(now);
            click();
            after.run();
            plugin.configs().send(player, "setting_changed", "setting", name,
                    "state", plugin.configs().raw(now ? "state_on" : "state_off"));
            refresh();
        });
    }
}
