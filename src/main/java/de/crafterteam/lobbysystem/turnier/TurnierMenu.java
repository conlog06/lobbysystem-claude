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

/** Turnier-Übersicht in der Lobby: anmelden, verbinden, Rangliste, ewige Bestenliste. */
public final class TurnierMenu extends Menu {

    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16};
    private static final int[] CENTERED = {13, 12, 14, 11, 15, 10, 16};

    private final TurnierService service;
    private final TurnierService.Records records;
    private BukkitTask refresher;

    private TurnierMenu(LobbySystem plugin, Player player, TurnierService service, TurnierService.Records records) {
        super(plugin, player);
        this.service = service;
        this.records = records;
        create(4, "<dark_gray>↪</dark_gray> <gradient:#f7971e:#ffd200><b>ᴛᴜʀɴɪᴇʀᴇ</b></gradient>");
    }

    public static void open(LobbySystem plugin, Player player) {
        TurnierService service = plugin.turnier();
        if (service == null || !service.available()) {
            plugin.configs().send(player, "turnier_none");
            return;
        }
        service.records(player.getUniqueId(), 5).exceptionally(e -> new TurnierService.Records(null, List.of()))
                .thenAccept(r -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) new TurnierMenu(plugin, player, service, r).open();
                }));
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
        List<TurnierInfo> list = new ArrayList<>();
        for (TurnierInfo t : service.all()) if (t.open()) list.add(t);
        for (TurnierInfo t : service.all()) if (t.running()) list.add(t);
        long week = System.currentTimeMillis() - 7L * 24 * 3600_000L;
        for (TurnierInfo t : service.all()) if (t.finished() && t.winner != null && t.updated > week) list.add(t);
        if (list.isEmpty()) {
            set(13, new ItemBuilder(Material.BARRIER).name("<gray>Gerade kein Turnier")
                    .lore("<dark_gray>↪</dark_gray> <gray>Neue Turniere werden hier und im Chat angesagt").build());
        }
        int[] slots = list.size() < SLOTS.length ? CENTERED : SLOTS;
        for (int i = 0; i < list.size() && i < SLOTS.length; i++) entry(slots[i], list.get(i));

        TurnierService.AllTime own = records.own();
        List<String> lore = new ArrayList<>();
        if (own == null) lore.add("<dark_gray>↪</dark_gray> <gray>Noch kein Turnier gespielt");
        else {
            lore.add("<dark_gray>↪</dark_gray> <gray>Siege: <gold>" + own.wins());
            lore.add("<dark_gray>↪</dark_gray> <gray>Podestplätze: <white>" + own.podiums());
            lore.add("<dark_gray>↪</dark_gray> <gray>Punkte: <yellow>" + Text.formatNumber(own.points()));
            lore.add("<dark_gray>↪</dark_gray> <gray>Turniere: <white>" + own.tournaments());
        }
        set(29, new ItemBuilder(Material.PLAYER_HEAD).skull(player).name("<green>Deine Turnier-Bilanz").lore(lore).build());
        set(31, new ItemBuilder(Material.ENDER_PEARL).name("<dark_gray>»</dark_gray> <aqua>Zum Turnier-Server")
                .lore("<dark_gray>↪</dark_gray> <gray>Zuschauen und mitspielen", "", "<dark_gray>»</dark_gray> <yellow>Klicke zum Verbinden").build(), e -> {
            click();
            player.closeInventory();
            service.connect(player, null);
        });
        List<String> top = new ArrayList<>();
        int place = 1;
        for (TurnierService.AllTime a : records.top())
            top.add("<gold>" + place++ + ".</gold> <white>" + Text.escape(a.name()) + " <dark_gray>·</dark_gray> <gray>" + a.wins() + (a.wins() == 1 ? " Sieg" : " Siege"));
        if (top.isEmpty()) top.add("<dark_gray>↪</dark_gray> <gray>Noch keine Einträge");
        set(33, new ItemBuilder(Material.GOLD_BLOCK).name("<gold>Ewige Bestenliste").lore(top).icon(player, "tn_podium").build());
        border(Material.BLACK_STAINED_GLASS_PANE);
    }

    private boolean tip(TurnierInfo t) {
        return plugin.configs().cfg().turnier.tips && t.tippable() && !t.member(player.getUniqueId().toString());
    }

    private void entry(int slot, TurnierInfo t) {
        String uuid = player.getUniqueId().toString();
        boolean mine = t.member(uuid);
        List<String> lore = new ArrayList<>();
        lore.add("<dark_gray>↪</dark_gray> <gray>" + t.formatName() + " <dark_gray>·</dark_gray> " + (t.team ? "Teams zu " + t.teamSize : "Einzel"));
        lore.add("<dark_gray>↪</dark_gray> <gray>Spielmodi: <white>" + service.modes(t));
        if (t.open()) {
            lore.add("<dark_gray>↪</dark_gray> <gray>Angemeldet: <white>" + t.players + "<dark_gray>/</dark_gray>" + t.capacity());
            if (t.startAt > 0) lore.add("<dark_gray>↪</dark_gray> <gray>Start: <yellow>" + TurnierService.clock(t.startAt) + " Uhr");
            lore.add("<dark_gray>↪</dark_gray> " + (mine ? "<green>✔ Du bist dabei" : t.full() ? "<red>● Voll" : "<green>● Anmeldung offen"));
            lore.add("");
            if (mine) {
                lore.add("<dark_gray>»</dark_gray> <yellow>Linksklick: " + (t.team ? "Team wählen" : "zum Turnier-Server"));
                lore.add("<dark_gray>»</dark_gray> <red>Rechtsklick: abmelden");
            } else if (!t.full()) lore.add("<dark_gray>»</dark_gray> <yellow>Klicke zum Anmelden");
        } else {
            boolean league = "LEAGUE".equals(t.format);
            if (t.winner != null) lore.add("<dark_gray>↪</dark_gray> <gray>Sieger: <gold>" + Text.escape(t.winner));
            else lore.add("<dark_gray>↪</dark_gray> <gold>● Läuft gerade <gray>(" + t.players + " Spieler)");
            if (league && !t.entries.isEmpty()) {
                lore.add("");
                for (int i = 0; i < Math.min(5, t.entries.size()); i++) {
                    TurnierInfo.Entry e = t.entries.get(i);
                    lore.add("<gold>" + (i + 1) + ".</gold> <white>" + Text.escape(e.name()) + " <dark_gray>·</dark_gray> <yellow>" + e.points() + " Punkte");
                }
            }
            if (t.running()) {
                lore.add("");
                if (tip(t)) {
                    lore.add("<dark_gray>»</dark_gray> <yellow>Linksklick: auf den Sieger tippen");
                    lore.add("<dark_gray>»</dark_gray> <yellow>Rechtsklick: zuschauen");
                } else lore.add("<dark_gray>»</dark_gray> <yellow>" + (t.stillIn(uuid) ? "Klicke zum Weiterspielen" : "Klicke zum Zuschauen"));
            }
        }
        Material mat = t.open() ? (t.full() && !mine ? Material.RED_CONCRETE : Material.LIME_CONCRETE) : t.running() ? Material.ORANGE_CONCRETE : Material.GRAY_CONCRETE;
        set(slot, new ItemBuilder(mat).name("<dark_gray>»</dark_gray> <gold><b>" + Text.escape(t.name) + "</b>").lore(lore).glow(mine).hideFlags()
                .icon(player, t.open() ? (t.full() && !mine ? "" : "tn_open") : t.running() ? "mode_turnier" : "tn_gold").build(), e -> {
            if (t.finished()) {
                deny();
                return;
            }
            click();
            if (t.running() && tip(t) && !e.getClick().isRightClick()) {
                TurnierTips.Menu.open(plugin, player, t);
                return;
            }
            if (t.open() && t.team && !(mine && e.getClick().isRightClick())) {
                new TurnierTeamMenu(plugin, player, t.id).open();
                return;
            }
            player.closeInventory();
            if (t.running()) service.connect(player, t);
            else if (!mine) service.signup(player, t);
            else if (e.getClick().isRightClick()) service.leave(player, t);
            else service.connect(player, t);
        });
    }
}
