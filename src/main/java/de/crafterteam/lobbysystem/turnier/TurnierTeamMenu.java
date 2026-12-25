package de.crafterteam.lobbysystem.turnier;

import de.crafterteam.lobbysystem.LobbySystem;
import de.crafterteam.lobbysystem.gui.Menu;
import de.crafterteam.lobbysystem.util.ItemBuilder;
import de.crafterteam.lobbysystem.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/** Teams eines Turniers: beitreten, gründen, verlassen. */
public final class TurnierTeamMenu extends Menu {

    private final String tournament;
    private BukkitTask refresher;

    public TurnierTeamMenu(LobbySystem plugin, Player player, String tournament) {
        super(plugin, player);
        this.tournament = tournament;
        create(6, "<dark_gray>↪</dark_gray> <gradient:#f7971e:#ffd200><b>ᴛᴇᴀᴍꜱ</b></gradient>");
    }

    static Material wool(String color) {
        return switch (color) {
            case "red" -> Material.RED_WOOL;
            case "blue" -> Material.BLUE_WOOL;
            case "green" -> Material.LIME_WOOL;
            case "yellow" -> Material.YELLOW_WOOL;
            case "aqua" -> Material.LIGHT_BLUE_WOOL;
            case "light_purple" -> Material.PINK_WOOL;
            case "gold" -> Material.ORANGE_WOOL;
            case "dark_green" -> Material.GREEN_WOOL;
            case "dark_aqua" -> Material.CYAN_WOOL;
            case "dark_red" -> Material.BROWN_WOOL;
            case "dark_purple" -> Material.PURPLE_WOOL;
            case "gray" -> Material.LIGHT_GRAY_WOOL;
            case "dark_blue" -> Material.MAGENTA_WOOL;
            case "dark_gray" -> Material.GRAY_WOOL;
            case "black" -> Material.BLACK_WOOL;
            default -> Material.WHITE_WOOL;
        };
    }

    @Override
    public void open() {
        super.open();
        refresher = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory().getHolder(false) != this) {
                if (refresher != null) refresher.cancel();
                return;
            }
            refresh();
        }, 40L, 40L);
    }

    @Override
    public void onClose() {
        if (refresher != null) refresher.cancel();
    }

    @Override
    protected void build() {
        TurnierService service = plugin.turnier();
        TurnierInfo t = service.find(tournament);
        if (t == null || !t.open()) {
            set(22, new ItemBuilder(Material.BARRIER).name("<red>Die Anmeldung ist geschlossen").build());
            border(Material.BLACK_STAINED_GLASS_PANE);
            return;
        }
        String uuid = player.getUniqueId().toString();
        TurnierInfo.Entry own = t.teamOf(uuid);
        for (int i = 0; i < t.entries.size() && i < 28; i++) {
            TurnierInfo.Entry team = t.entries.get(i);
            boolean mine = team == own, full = team.members().size() >= t.teamSize;
            List<String> lore = new ArrayList<>();
            for (String member : team.members().values()) lore.add("<dark_gray>↪</dark_gray> <white>" + Text.escape(member));
            for (int free = team.members().size(); free < t.teamSize; free++) lore.add("<dark_gray>↪</dark_gray> <gray>frei");
            lore.add("");
            lore.add(mine ? "<green>✔ Dein Team" : full ? "<red>● Voll" : own != null ? "<gray>Verlasse erst dein Team" : "<dark_gray>»</dark_gray> <yellow>Klicke zum Beitreten");
            set(10 + (i / 7) * 9 + i % 7, new ItemBuilder(wool(team.color())).amount(Math.max(1, team.members().size()))
                    .name("<dark_gray>»</dark_gray> <white><b>" + Text.escape(team.name()) + "</b> <gray>(" + team.members().size() + "/" + t.teamSize + ")").lore(lore).glow(mine).build(), e -> {
                if (own != null || full) {
                    deny();
                    return;
                }
                click();
                service.team(player, t, TurnierService.Request.TEAM_JOIN, team.name());
            });
        }
        if (t.entries.isEmpty()) set(22, new ItemBuilder(Material.PAPER).name("<gray>Noch keine Teams – gründe das erste!").build());
        if (own != null) {
            set(47, new ItemBuilder(Material.RED_DYE).name("<red>Team verlassen").lore("<dark_gray>↪</dark_gray> <gray>Du bleibst angemeldet").build(), e -> {
                click();
                service.team(player, t, TurnierService.Request.TEAM_LEAVE, null);
            });
        } else {
            set(47, new ItemBuilder(Material.NETHER_STAR).name("<green>Team gründen")
                    .lore("<dark_gray>↪</dark_gray> <gray>/turnier team create <Name>".replace("<Name>", "\\<Name>"), "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Eingeben").build(), e -> {
                click();
                player.closeInventory();
                plugin.configs().send(player, "turnier_team_howto");
            });
        }
        if (!t.member(uuid)) {
            set(51, new ItemBuilder(Material.LIME_DYE).name("<green>Ohne Team anmelden").lore("<dark_gray>↪</dark_gray> <gray>Beim Start wirst du zugeteilt").icon(player, "tn_open").build(), e -> {
                click();
                service.signup(player, t);
            });
        } else {
            set(51, new ItemBuilder(Material.BARRIER).name("<red>Vom Turnier abmelden").build(), e -> {
                click();
                service.leave(player, t);
            });
        }
        set(49, new ItemBuilder(Material.ARROW).name("<gray>« Zurück").build(), e -> {
            click();
            TurnierMenu.open(plugin, player);
        });
        border(Material.BLACK_STAINED_GLASS_PANE);
    }
}
