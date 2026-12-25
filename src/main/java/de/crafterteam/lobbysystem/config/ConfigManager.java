package de.crafterteam.lobbysystem.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import de.crafterteam.lobbysystem.util.SLoc;
import de.crafterteam.lobbysystem.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

public final class ConfigManager {

    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final JavaPlugin plugin;
    private final Path folder;

    private PluginConfig config;
    private List<Rank> ranks;
    private Locations locations;
    private Map<String, SLoc> warps;

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.folder = plugin.getDataFolder().toPath();
    }

    public void loadAll() {
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Konnte Plugin-Ordner nicht erstellen", e);
        }
        config = loadMerged("config.json", new PluginConfig(), PluginConfig.class);
        ranks = loadList("ranks.json", Rank.defaults(), new TypeToken<List<Rank>>() {}.getType());
        ranks.sort((a, b) -> Integer.compare(a.priority, b.priority));
        migrate();
        locations = loadMerged("locations.json", new Locations(), Locations.class);
        warps = loadList("warps.json", new LinkedHashMap<String, SLoc>(), new TypeToken<LinkedHashMap<String, SLoc>>() {}.getType());
    }

    /** Einmalige Updates für bestehende Configs (Listen werden beim Mergen nicht ergänzt). */
    private void migrate() {
        boolean changed = false;
        if (config.migrations == null) config.migrations = new ArrayList<>();
        if (!config.migrations.contains("navigator_2_31")) {
            // Navigator: Monopoly, Minecraft Party, Duelle & Lobby-Minispiele ergänzen (nur fehlende, nur auf freie Plätze)
            List<String> nav = config.navigatorItems;
            java.util.function.Predicate<String> has = k -> nav.stream().anyMatch(l -> l.toLowerCase(java.util.Locale.ROOT).contains(k));
            java.util.function.IntPredicate free = slot -> nav.stream().noneMatch(l -> l.startsWith(slot + ";"));
            // Cookies von 31 auf 29 schieben, damit die zweite Reihe passt
            for (int i = 0; i < nav.size(); i++)
                if (nav.get(i).startsWith("31;") && nav.get(i).contains("Cookies") && free.test(29)) nav.set(i, "29" + nav.get(i).substring(2));
            if (!has.test("monopoly")) {
                for (int s : new int[]{31, 33, 29, 37, 43, 10, 12, 14, 16}) if (free.test(s)) { nav.add(PluginConfig.monopolyNavEntry(s)); break; }
            }
            if (!has.test("marioparty")) {
                for (int s : new int[]{33, 31, 29, 37, 43, 10, 12, 14, 16}) if (free.test(s)) { nav.add(PluginConfig.partyNavEntry(s)); break; }
            }
            if (!has.test("command:duel") && free.test(38)) nav.add(PluginConfig.DUELS_NAV);
            if (!has.test("command:minigame") && free.test(42)) nav.add(PluginConfig.MINIGAMES_NAV);
            if (config.navigatorRows < 6) config.navigatorRows = 6;
            config.migrations.add("navigator_2_31");
            changed = true;
        }
        if (!config.migrations.contains("turnier_2_35")) {
            // Turnier-System: Navigator-Eintrag, NPC und Auto-Update ergänzen
            List<String> nav = config.navigatorItems;
            if (nav.stream().noneMatch(l -> l.contains(";turnier:"))) {
                for (int s : new int[]{13, 22, 31, 37, 43, 10, 12, 14, 16}) {
                    if (nav.stream().anyMatch(l -> l.startsWith(s + ";")) || s >= config.navigatorRows * 9) continue;
                    nav.add(PluginConfig.turnierNavEntry(s));
                    break;
                }
            }
            if (config.gameNpcs.list.stream().noneMatch(n -> "turnier".equalsIgnoreCase(n.id))) config.gameNpcs.list.add(PluginConfig.turnierNpc());
            if (config.updater.plugins.stream().noneMatch(u -> "Turnier".equalsIgnoreCase(u.plugin))) config.updater.plugins.add(PluginConfig.turnierUpdate());
            config.migrations.add("turnier_2_35");
            changed = true;
        }
        if (!config.migrations.contains("navigator_2_36")) {
            // BlockParty ergänzen: Standard-Reihe 29/31/33 auf 28/30/32 rücken, damit 34 passt – sonst irgendein freier Platz
            List<String> nav = config.navigatorItems;
            java.util.function.IntPredicate free = s -> s < config.navigatorRows * 9 && nav.stream().noneMatch(l -> l.startsWith(s + ";"));
            if (nav.stream().noneMatch(l -> l.toLowerCase(java.util.Locale.ROOT).contains("blockparty"))) {
                String[][] row = {{"29;", "cookies"}, {"31;", "monopoly"}, {"33;", "marioparty"}};
                boolean standard = free.test(28) && free.test(30) && free.test(32) && free.test(34);
                for (String[] r : row) standard &= nav.stream().anyMatch(l -> l.startsWith(r[0]) && l.toLowerCase(java.util.Locale.ROOT).contains(r[1]));
                if (standard) {
                    for (int i = 0; i < nav.size(); i++)
                        for (String[] r : row)
                            if (nav.get(i).startsWith(r[0])) {
                                nav.set(i, (Integer.parseInt(r[0].substring(0, 2)) - 1) + nav.get(i).substring(2));
                                break;
                            }
                    nav.add(PluginConfig.blockPartyNavEntry(34));
                } else {
                    for (int s : new int[]{34, 11, 15, 37, 43, 10, 12, 14, 16}) if (free.test(s)) { nav.add(PluginConfig.blockPartyNavEntry(s)); break; }
                }
            }
            config.integrations.games.putIfAbsent("blockparty", "<light_purple>BlockParty");
            config.migrations.add("navigator_2_36");
            changed = true;
        }
        if (!config.migrations.contains("lobby_2_37")) {
            List<String> nav = config.navigatorItems;
            if (nav.stream().noneMatch(l -> l.contains(";quick:"))) {
                for (int s : new int[]{4, 11, 15, 37, 43, 10, 12, 14, 16}) {
                    if (s >= config.navigatorRows * 9 || nav.stream().anyMatch(l -> l.startsWith(s + ";"))) continue;
                    nav.add(PluginConfig.quickNavEntry(s));
                    break;
                }
            }
            for (PluginConfig.Achievement a : config.achievements.list)
                if (a.title == null && PluginConfig.ACHIEVEMENT_TITLES.containsKey(a.id)) a.title = PluginConfig.ACHIEVEMENT_TITLES.get(a.id);
            for (PluginConfig.Achievement a : PluginConfig.achievements237())
                if (config.achievements.list.stream().noneMatch(x -> a.id.equals(x.id))) config.achievements.list.add(a);
            config.migrations.add("lobby_2_37");
            changed = true;
        }
        if (!config.migrations.contains("navigator_missilewars")) {
            boolean has = config.navigatorItems.stream().anyMatch(l -> l.toLowerCase().contains("missilewars"));
            if (!has) {
                int slot = freeNavigatorSlot();
                if (slot >= 0) {
                    config.navigatorItems.add(slot + ";TNT;connect-best:MissileWars;<dark_gray>»</dark_gray> <red>ᴍɪꜱꜱɪʟᴇ ᴡᴀʀꜱ;"
                            + "<dark_gray>»</dark_gray> <gray>Spieler: <white>{players:MissileWars*}\n<dark_gray>»</dark_gray> {state:MissileWars*}"
                            + "\n\n<dark_gray>»</dark_gray> <yellow>Klicke zum Spielen");
                    plugin.getLogger().info("Navigator: MissileWars-Eintrag in Slot " + slot + " ergänzt.");
                }
            }
            config.migrations.add("navigator_missilewars");
            changed = true;
        }
        if (!config.migrations.contains("navigator_modes_2_8")) {
            // Alte Beispiel-Einträge (Skyblock, Creative …) → neue Spielmodi; eigene Navigatoren werden nur ergänzt
            boolean examples = config.navigatorItems.stream().anyMatch(l -> l.contains("warp:skyblock"))
                    && config.navigatorItems.stream().anyMatch(l -> l.contains("warp:creative"));
            if (examples) {
                config.navigatorItems = PluginConfig.defaultNavigator();
                plugin.getLogger().info("Navigator: Beispiel-Einträge durch HideAndSeek, MissileWars, Zombies & WorldEvolution ersetzt.");
            } else {
                String[][] modes = {
                        {"SPYGLASS", "mode_hideandseek", "HideAndSeek", "<aqua><b>ʜɪᴅᴇ ᴀɴᴅ ꜱᴇᴇᴋ</b>", "Verstecke dich als Block – oder suche!"},
                        {"TNT", "mode_missilewars", "MissileWars", "<red><b>ᴍɪꜱꜱɪʟᴇ ᴡᴀʀꜱ</b>", "Raketen, Schilde & Portale"},
                        {"ZOMBIE_HEAD", "mode_zombies", "Zombies", "<dark_green><b>ᴢᴏᴍʙɪᴇꜱ</b>", "Überlebe Welle um Welle im Team"},
                        {"GRASS_BLOCK", "mode_worldevolution", "WorldEvolution", "<green><b>ᴡᴏʀʟᴅ ᴇᴠᴏʟᴜᴛɪᴏɴ</b>", "Deine Welt entwickelt sich weiter"}};
                for (String[] mode : modes) {
                    String key = mode[2].toLowerCase();
                    int idx = -1;
                    for (int i = 0; i < config.navigatorItems.size(); i++) if (config.navigatorItems.get(i).toLowerCase().contains(key)) idx = i;
                    if (idx >= 0) {
                        // vorhandenen Eintrag nur um das Icon ergänzen
                        String[] parts = config.navigatorItems.get(idx).split(";", 3);
                        if (parts.length == 3 && !parts[1].contains("@")) config.navigatorItems.set(idx, parts[0] + ";" + parts[1] + "@" + mode[1] + ";" + parts[2]);
                        continue;
                    }
                    int slot = freeNavigatorSlot();
                    if (slot >= 0) config.navigatorItems.add(PluginConfig.modeEntry(slot, mode[0], mode[1], mode[2], mode[3], mode[4]));
                }
            }
            for (String g : new String[]{"hideandseek", "zombies", "worldevolution"}) {
                config.integrations.games.putIfAbsent(g, switch (g) {
                    case "hideandseek" -> "<aqua>Hide and Seek";
                    case "zombies" -> "<dark_green>Zombies";
                    default -> "<green>World Evolution";
                });
            }
            config.migrations.add("navigator_modes_2_8");
            changed = true;
        }
        if (!config.migrations.contains("navigator_mw_lobbies_2_9")) {
            // MissileWars: ein Server mit mehreren Runden → Lobby-Auswahl statt direktem Connect
            for (int i = 0; i < config.navigatorItems.size(); i++) {
                String l = config.navigatorItems.get(i);
                if (l.contains(";connect-best:MissileWars;")) {
                    config.navigatorItems.set(i, l.replace(";connect-best:MissileWars;", ";lobbies:missilewars:MissileWars;")
                            .replace("Klicke zum Spielen", "Klicke für die Lobby-Auswahl"));
                }
            }
            config.migrations.add("navigator_mw_lobbies_2_9");
            changed = true;
        }
        if (!config.migrations.contains("navigator_zombies_maps_2_12")) {
            // Zombies: Map-Auswahl statt direktem Connect
            for (int i = 0; i < config.navigatorItems.size(); i++) {
                String l = config.navigatorItems.get(i);
                if (l.contains(";connect-best:Zombies;") || l.contains(";connect-best:Zombies*;")) {
                    config.navigatorItems.set(i, l.replace(";connect-best:Zombies*;", ";connect-best:Zombies;")
                            .replace(";connect-best:Zombies;", ";" + PluginConfig.ZOMBIES_TARGET + ";")
                            .replace("Klicke zum Spielen", "Klicke für die Map-Auswahl"));
                }
            }
            config.migrations.add("navigator_zombies_maps_2_12");
            changed = true;
        }
        if (!config.migrations.contains("worldevolution_choice_2_17")) {
            // WorldEvolution: Skyblock/Citybuild-Auswahl statt direktem Connect (Navigator & Spielmodus-NPC)
            for (int i = 0; i < config.navigatorItems.size(); i++) {
                String l = config.navigatorItems.get(i);
                if (l.contains(";connect-best:WorldEvolution;") || l.contains(";connect-best:WorldEvolution*;")) {
                    config.navigatorItems.set(i, l.replace(";connect-best:WorldEvolution*;", ";connect-best:WorldEvolution;")
                            .replace(";connect-best:WorldEvolution;", ";" + PluginConfig.WORLDEVOLUTION_TARGET + ";")
                            .replace("Deine Welt entwickelt sich weiter", "Skyblock oder Citybuild – du entscheidest")
                            .replace("Klicke zum Spielen", "Klicke für Skyblock/Citybuild"));
                }
            }
            if (config.gameNpcs != null && config.gameNpcs.list != null) {
                for (PluginConfig.GameNpc npc : config.gameNpcs.list) {
                    if (npc != null && "worldevolution".equalsIgnoreCase(npc.id) && npc.target != null
                            && npc.target.toLowerCase().startsWith("connect-best:worldevolution")) {
                        npc.target = PluginConfig.WORLDEVOLUTION_TARGET;
                    }
                }
            }
            config.migrations.add("worldevolution_choice_2_17");
            changed = true;
        }
        if (!config.migrations.contains("ranks_shop_2_9")) {
            // Kaufbare Ränge (VIP, Premium, Premium+, Elite, Legende) in bestehende ranks.json übernehmen
            for (Rank r : Rank.shopRanks()) {
                Rank existing = ranks.stream().filter(x -> x.name != null && x.name.equalsIgnoreCase(r.name)).findFirst().orElse(null);
                if (existing == null) ranks.add(r);
                else if (existing.permission != null && existing.permission.equals(r.permission)) existing.priority = r.priority;
            }
            ranks.sort((a, b) -> Integer.compare(a.priority, b.priority));
            write("ranks.json", GSON.toJson(ranks));
            config.migrations.add("ranks_shop_2_9");
            changed = true;
        }
        if (!config.migrations.contains("kit_items_2_26")) {
            java.util.Set<String> have = new java.util.HashSet<>();
            for (String s : config.duels.editor.allowedItems) have.add(s.split(":")[0].toUpperCase(java.util.Locale.ROOT));
            for (String s : PluginConfig.defaultAllowedItems())
                if (have.add(s.split(":")[0].toUpperCase(java.util.Locale.ROOT))) config.duels.editor.allowedItems.add(s);
            var me = config.duels.editor.maxEnchant;
            me.putIfAbsent("density", 3);
            me.putIfAbsent("breach", 2);
            me.putIfAbsent("wind_burst", 1);
            me.putIfAbsent("channeling", 1);
            me.putIfAbsent("swift_sneak", 2);
            me.putIfAbsent("lunge", 2);
            config.migrations.add("kit_items_2_26");
            changed = true;
        }
        if (!config.migrations.contains("kit_items_2_24")) {
            // neue Items (Netherite, Dreizack, Tränke, Enderperlen …) zur Erlaubt-Liste hinzufügen, eigene Einträge bleiben
            java.util.Set<String> have = new java.util.HashSet<>();
            for (String s : config.duels.editor.allowedItems) have.add(s.split(":")[0].toUpperCase(java.util.Locale.ROOT));
            for (String s : PluginConfig.defaultAllowedItems())
                if (have.add(s.split(":")[0].toUpperCase(java.util.Locale.ROOT))) config.duels.editor.allowedItems.add(s);
            config.duels.editor.maxEnchant.putIfAbsent("impaling", 2);
            config.duels.editor.maxEnchant.putIfAbsent("loyalty", 2);
            config.migrations.add("kit_items_2_24");
            changed = true;
        }
        if (!config.migrations.contains("sit_2_23")) {
            if (config.sit.yOffset == 0.3) config.sit.yOffset = 0.55;
            config.migrations.add("sit_2_23");
            changed = true;
        }
        if (!config.migrations.contains("clan_color_2_22")) {
            if (" <dark_gray>[</dark_gray><yellow>#{tag}</yellow><dark_gray>]</dark_gray>".equals(config.social.clanSuffix))
                config.social.clanSuffix = " <dark_gray>[</dark_gray>{tag}<dark_gray>]</dark_gray>";
            config.migrations.add("clan_color_2_22");
            changed = true;
        }
        if (!config.migrations.contains("mallaga_2_22")) {
            // Mallaga-Rang direkt unter Owner einsortieren (alle darunter rutschen eins nach unten)
            if (ranks.stream().noneMatch(r -> "lobbysystem.rank.mallaga".equalsIgnoreCase(r.permission) || "mallaga".equalsIgnoreCase(r.name))) {
                int owner = ranks.stream().filter(r -> "lobbysystem.rank.owner".equalsIgnoreCase(r.permission) || "owner".equalsIgnoreCase(r.name))
                        .mapToInt(r -> r.priority).findFirst().orElse(0);
                for (Rank r : ranks) if (r.priority > owner && r.priority < 99) r.priority++;
                Rank m = Rank.mallagaRank();
                m.priority = owner + 1;
                ranks.add(m);
                ranks.sort((a, b) -> Integer.compare(a.priority, b.priority));
                write("ranks.json", GSON.toJson(ranks));
                plugin.getLogger().info("ranks.json: Rang Mallaga unter Owner ergänzt.");
            }
            for (String cmd : PluginConfig.mallagaSetupCommands())
                if (!config.rankShop.setupCommands.contains(cmd)) config.rankShop.setupCommands.add(cmd);
            config.migrations.add("mallaga_2_22");
            changed = true;
        }
        if (!config.migrations.contains("cookies_mode_2_21")) {
            // Cookies-Spielmodus: Navigator, NPC, Profil-Stats
            if (config.navigatorItems.stream().noneMatch(l -> l.toLowerCase().contains("cookies"))) {
                boolean used31 = config.navigatorItems.stream().anyMatch(l -> l.startsWith("31;"));
                int slot = used31 ? freeNavigatorSlot() : 31;
                if (slot >= 0) {
                    config.navigatorItems.add(PluginConfig.cookiesNavEntry(slot));
                    plugin.getLogger().info("Navigator: Cookies-Eintrag in Slot " + slot + " ergänzt.");
                }
            }
            if (config.gameNpcs.list.stream().noneMatch(n -> "cookies".equalsIgnoreCase(n.id))) {
                int idx = 0;
                for (int i = 0; i < config.gameNpcs.list.size(); i++) if (!"parkour".equalsIgnoreCase(config.gameNpcs.list.get(i).id)) idx = i + 1;
                config.gameNpcs.list.add(idx, PluginConfig.cookiesNpc());
            }
            config.integrations.games.putIfAbsent("cookies", "<gold>Cookies");
            if (config.weekly.challenges.stream().noneMatch(c -> "ck_wins".equals(c.id))) config.weekly.challenges.add(PluginConfig.cookiesChallenge());
            config.migrations.add("cookies_mode_2_21");
            changed = true;
        }
        if (!config.migrations.contains("parkour_npc_2_16")) {
            // Parkour-NPC (teleportiert zum Start des Winter-Parkours)
            if (config.gameNpcs.list.stream().noneMatch(n -> "parkour".equalsIgnoreCase(n.id))) config.gameNpcs.list.add(PluginConfig.parkourNpc());
            config.migrations.add("parkour_npc_2_16");
            changed = true;
        }
        if (!config.migrations.contains("ranks_all_2_11")) {
            // Alle Team-Ränge (Owner … YouTuber) + Kek-Rang ergänzen, Sortierung vereinheitlichen
            int added = 0;
            for (Rank r : Rank.allDefaults()) {
                if (r.permission == null || r.permission.isBlank()) continue;
                Rank existing = ranks.stream().filter(x -> (x.permission != null && x.permission.equalsIgnoreCase(r.permission))
                        || (x.name != null && x.name.equalsIgnoreCase(r.name))).findFirst().orElse(null);
                if (existing == null) {
                    ranks.add(r);
                    added++;
                } else if (existing.permission != null && existing.permission.equalsIgnoreCase(r.permission)) {
                    existing.priority = r.priority;
                }
            }
            ranks.sort((a, b) -> Integer.compare(a.priority, b.priority));
            write("ranks.json", GSON.toJson(ranks));
            if (added > 0) plugin.getLogger().info("ranks.json: " + added + " Ränge ergänzt (Team-Ränge & Kek).");
            // LuckPerms-Setup um Team-Ränge & Kek erweitern
            if (config.rankShop.setupCommands.stream().noneMatch(c -> c.startsWith("lp creategroup owner"))) {
                List<String> cmds = new ArrayList<>(PluginConfig.staffSetupCommands());
                cmds.addAll(config.rankShop.setupCommands);
                cmds.addAll(PluginConfig.kekSetupCommands());
                config.rankShop.setupCommands = cmds;
            }
            config.migrations.add("ranks_all_2_11");
            changed = true;
        }
        if (!config.migrations.contains("rank_features_2_30")) {
            // Neue Rang-Vorteile in die Rang-Info (Rang-Shop) eintragen – eigene Texte bleiben, nur Fehlendes kommt dazu
            Map<String, List<String>> add = Map.of(
                    "vip", List.of("VIP-Rolle auf Discord (nach /link)"),
                    "premium", List.of("Premium-Emotes (Tanzen, Flexen, Regenbogen …)", "3 eigene Duell-Kits"),
                    "premiumplus", List.of("Premium-Saison-Pass gratis", "Clan-Farbe frei wählbar (Hex)", "4 eigene Duell-Kits"),
                    "elite", List.of("Emotes ohne Abklingzeit", "5 eigene Duell-Kits"),
                    "legende", List.of("6 eigene Duell-Kits"));
            for (PluginConfig.RankOffer r : config.rankShop.ranks) {
                List<String> extra = add.get(r.key == null ? "" : r.key.toLowerCase(java.util.Locale.ROOT));
                if (extra == null) continue;
                if (r.features == null) r.features = new ArrayList<>();
                for (String f : extra) if (!r.features.contains(f)) r.features.add(f);
            }
            // passende Rechte für /lobbysystem setupranks
            for (String cmd : List.of("lp group premium permission set lobbysystem.emote.premium true",
                    "lp group premiumplus permission set lobbysystem.clan.hexcolor true",
                    "lp group elite permission set lobbysystem.emote.nocooldown true")) {
                if (!config.rankShop.setupCommands.contains(cmd)) config.rankShop.setupCommands.add(cmd);
            }
            config.migrations.add("rank_features_2_30");
            changed = true;
        }
        if (!config.migrations.contains("season_premium_2_13")) {
            // Premium-Saison-Pass für die großen Shop-Ränge & Kek
            for (String g : new String[]{"premiumplus", "elite", "legende", "kek"}) {
                String cmd = "lp group " + g + " permission set lobbysystem.season.premium true";
                if (!config.rankShop.setupCommands.contains(cmd)) config.rankShop.setupCommands.add(cmd);
            }
            config.migrations.add("season_premium_2_13");
            changed = true;
        }
        if (!config.migrations.contains("crafterteam_logo_2_9")) {
            // CrafterTeam-Logo aus dem Ressourcenpaket im Tab-Header (nur wenn der Standard-Header noch drin ist)
            if (config.tablist.header != null && config.tablist.header.contains("ᴄʀᴀꜰᴛᴇʀᴛᴇᴀᴍ.ᴅᴇ</b></gradient>\n<gray>Willkommen")) {
                config.tablist.header = config.tablist.header.replace("<gradient:#00d2ff:#3a7bd5><b>ᴄʀᴀꜰᴛᴇʀᴛᴇᴀᴍ.ᴅᴇ</b></gradient>", "{i_crafterteam}");
            }
            config.migrations.add("crafterteam_logo_2_9");
            changed = true;
        }
        if (!config.migrations.contains("hotbar_cleanup_2_7")) {
            // Hotbar aufräumen: 0 Navigator · 1 Sichtbarkeit · 4 Gadget · 6 Extras · 7 Freunde · 8 Profil
            for (String key : new String[]{"silentlobby", "lobbyswitcher", "lottery"}) {
                PluginConfig.HotbarItem h = config.hotbar.get(key);
                if (h != null) h.enabled = false;
            }
            int[][] slots = {{0}, {1}, {4}, {6}, {7}, {8}};
            String[] keys = {"navigator", "visibility", "gadget", "extras", "friends", "profile"};
            for (int i = 0; i < keys.length; i++) {
                PluginConfig.HotbarItem h = config.hotbar.get(keys[i]);
                if (h != null) h.slot = slots[i][0];
            }
            config.migrations.add("hotbar_cleanup_2_7");
            plugin.getLogger().info("Hotbar aufgeräumt (Silent-Lobby, Lobby-Switcher & Lotterie jetzt in den Menüs).");
            changed = true;
        }
        if (!config.migrations.contains("hotbar_2_26")) {
            // Hotbar luftiger: 0 Navigator · 1 Minispiele · 4 Gadget/PvP-Schwert · 6 Freunde · 7 Extras · 8 Profil
            // Sichtbarkeit → Profil-Menü, PvP an/aus → Minispiele-Menü
            String[][] layout = {{"navigator", "0"}, {"minigames", "1"}, {"gadget", "4"}, {"pvp", "4"}, {"friends", "6"}, {"extras", "7"}, {"profile", "8"}};
            for (String[] l : layout) {
                PluginConfig.HotbarItem h = config.hotbar.get(l[0]);
                if (h != null) h.slot = Integer.parseInt(l[1]);
            }
            PluginConfig.HotbarItem vis = config.hotbar.get("visibility");
            if (vis != null) vis.enabled = false;
            PluginConfig.HotbarItem fr = config.hotbar.get("friends");
            if (fr != null && "PLAYER_HEAD".equals(fr.material)) {
                fr.material = "TOTEM_OF_UNDYING";
                fr.icon = "friends";
            }
            config.migrations.add("hotbar_2_26");
            plugin.getLogger().info("Hotbar neu sortiert (Sichtbarkeit jetzt im Profil, PvP im Minispiele-Menü).");
            changed = true;
        }
        if (changed) write("config.json", GSON.toJson(config));
    }

    /** Slot 29 bevorzugt, sonst erster freier Innen-Slot im Navigator. */
    private int freeNavigatorSlot() {
        int size = Math.max(1, Math.min(6, config.navigatorRows)) * 9;
        java.util.Set<Integer> used = new java.util.HashSet<>();
        for (String l : config.navigatorItems) {
            try {
                used.add(Integer.parseInt(l.split(";", 2)[0].trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        if (29 < size && !used.contains(29)) return 29;
        for (int i = 0; i < size; i++) {
            int row = i / 9, col = i % 9;
            boolean border = size >= 27 && (row == 0 || row == size / 9 - 1 || col == 0 || col == 8);
            if (!border && !used.contains(i)) return i;
        }
        return -1;
    }

    /** Lädt eine JSON-Datei, ergänzt fehlende Schlüssel aus den Defaults und schreibt sie zurück. */
    private <T> T loadMerged(String file, T defaults, Class<T> type) {
        Path path = folder.resolve(file);
        JsonObject def = GSON.toJsonTree(defaults).getAsJsonObject();
        try {
            if (Files.exists(path)) {
                JsonElement user = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
                if (user.isJsonObject()) merge(def, user.getAsJsonObject());
            }
            Files.writeString(path, GSON.toJson(def), StandardCharsets.UTF_8);
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Fehler in " + file + " – es werden Standardwerte genutzt!", e);
            return defaults;
        }
        return GSON.fromJson(def, type);
    }

    private <T> T loadList(String file, T defaults, Type type) {
        Path path = folder.resolve(file);
        try {
            if (Files.exists(path)) {
                T value = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), type);
                if (value != null) return value;
            }
            Files.writeString(path, GSON.toJson(defaults, type), StandardCharsets.UTF_8);
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Fehler in " + file + " – es werden Standardwerte genutzt!", e);
        }
        return defaults;
    }

    /** user überschreibt base; verschachtelte Objekte werden rekursiv gemerged, Listen ersetzt. */
    private static void merge(JsonObject base, JsonObject user) {
        for (Map.Entry<String, JsonElement> e : user.entrySet()) {
            JsonElement existing = base.get(e.getKey());
            if (existing != null && existing.isJsonObject() && e.getValue().isJsonObject()) {
                merge(existing.getAsJsonObject(), e.getValue().getAsJsonObject());
            } else {
                base.add(e.getKey(), e.getValue());
            }
        }
    }

    public void saveLocations() {
        write("locations.json", GSON.toJson(locations));
    }

    public void saveWarps() {
        write("warps.json", GSON.toJson(warps));
    }

    private void write(String file, String json) {
        try {
            Files.writeString(folder.resolve(file), json, StandardCharsets.UTF_8);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Konnte " + file + " nicht speichern", e);
        }
    }

    // ------------------------------------------------------------------ Zugriff

    public PluginConfig cfg() {
        return config;
    }

    public List<Rank> ranks() {
        return ranks;
    }

    public Locations locations() {
        return locations;
    }

    public Map<String, SLoc> warps() {
        return warps;
    }

    /** Permission aus prefix + suffix. Leerer Suffix => keine Permission nötig (null). */
    public String perm(String key) {
        String suffix = config.permissions.get("suffix_" + key);
        if (suffix == null || suffix.isBlank()) return null;
        String prefix = config.permissions.getOrDefault("prefix", "lobbysystem");
        return prefix.isBlank() ? suffix : prefix + "." + suffix;
    }

    public boolean has(CommandSender sender, String key) {
        String p = perm(key);
        return p == null || sender.hasPermission(p);
    }

    public boolean hasCosmetic(CommandSender sender, String id) {
        String base = perm("cosmetic");
        if (has(sender, "cosmetics_all") && perm("cosmetics_all") != null) return true;
        return base != null && sender.hasPermission(base + id);
    }

    public void reloadEnglish() {
        translations.clear();
    }

    public String raw(String key) {
        return config.messages.getOrDefault(key, "<red>Fehlende Nachricht: " + key);
    }

    // ---------------------------------------------------------------- Sprachen (de = config, en/it/zh = messages_<code>.json)

    public static final java.util.List<String> LANGUAGES = java.util.List.of("de", "en", "it", "zh");
    private final Map<String, Map<String, String>> translations = new java.util.concurrent.ConcurrentHashMap<>();
    /** vom Proxy (BungeeSystem) gemeldete Sprache – gewählt mit /language oder erkannt; hat Vorrang */
    private final Map<java.util.UUID, String> proxyLanguage = new java.util.concurrent.ConcurrentHashMap<>();

    private Map<String, String> translation(String code) {
        return translations.computeIfAbsent(code, c -> {
            Map<String, String> m = new java.util.HashMap<>();
            String file = "messages_" + c + ".json";
            try (var in = plugin.getResource(file)) {
                if (in != null) m.putAll(GSON.fromJson(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8),
                        new com.google.gson.reflect.TypeToken<Map<String, String>>() {}.getType()));
            } catch (Exception ignored) {
            }
            // eigene Anpassungen: plugins/LobbySystem/messages_<code>.json
            java.io.File own = new java.io.File(plugin.getDataFolder(), file);
            try {
                if (own.exists()) m.putAll(GSON.fromJson(java.nio.file.Files.readString(own.toPath(), java.nio.charset.StandardCharsets.UTF_8),
                        new com.google.gson.reflect.TypeToken<Map<String, String>>() {}.getType()));
            } catch (Exception e) {
                plugin.getLogger().warning(file + " fehlerhaft: " + e.getMessage());
            }
            return m;
        });
    }

    /** Sprache vom Proxy setzen (LANG-Nachricht) */
    public void proxyLanguage(java.util.UUID id, String code) {
        if (code == null || !LANGUAGES.contains(code)) proxyLanguage.remove(id);
        else proxyLanguage.put(id, code);
    }

    public void forgetLanguage(java.util.UUID id) {
        proxyLanguage.remove(id);
    }

    /** Sprache für diesen Empfänger: Proxy-Vorgabe → Client-Sprache → Deutsch. Konsole = Deutsch. */
    public String language(CommandSender to) {
        if (!config.englishForOtherLocales || !(to instanceof org.bukkit.entity.Player p)) return "de";
        String fromProxy = proxyLanguage.get(p.getUniqueId());
        if (fromProxy != null) return fromProxy;
        java.util.Locale l = p.locale();
        if (l == null) return "de";
        String code = l.getLanguage().toLowerCase(java.util.Locale.ROOT);
        if (code.equals("de")) return "de";
        return LANGUAGES.contains(code) ? code : "en";
    }

    /** Kompatibilität: true, wenn nicht Deutsch */
    public boolean english(CommandSender to) {
        return !language(to).equals("de");
    }

    public String raw(CommandSender to, String key) {
        String lang = language(to);
        if (!lang.equals("de")) {
            String t = translation(lang).get(key);
            if (t == null && !lang.equals("en")) t = translation("en").get(key);
            if (t != null) return t;
        }
        return raw(key);
    }

    /** An alle Spieler (jeder in seiner Sprache) + Konsole */
    public void broadcast(String key, String... ph) {
        for (org.bukkit.entity.Player p : org.bukkit.Bukkit.getOnlinePlayers()) p.sendMessage(msg(p, key, ph));
        org.bukkit.Bukkit.getConsoleSender().sendMessage(msg(key, ph));
    }

    public Component msg(String key, String... ph) {
        return Text.parse(config.prefix + raw(key), map(ph));
    }

    public Component msg(CommandSender to, String key, String... ph) {
        return Text.parse(config.prefix + raw(to, key), map(ph));
    }

    public void send(CommandSender to, String key, String... ph) {
        to.sendMessage(msg(to, key, ph));
    }

    /** Nachricht mit eigenem Prefix (z. B. friend_prefix, party_prefix, clan_prefix). */
    public Component msgP(String prefixKey, String key, String... ph) {
        return Text.parse(raw(prefixKey) + raw(key), map(ph));
    }

    public void sendP(CommandSender to, String prefixKey, String key, String... ph) {
        to.sendMessage(Text.parse(raw(to, prefixKey) + raw(to, key), map(ph)));
    }

    public static Map<String, String> map(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    // ------------------------------------------------------------------ Modelle

    public static class Locations {
        public SLoc spawn;
        public SLoc reward;
        public SLoc settings;
        /** Riesen-Keks des Cookie Clickers (/setcookie) */
        public SLoc cookie;
        /** Spielmodus-NPCs: id → Position */
        public Map<String, SLoc> gameNpcs = new LinkedHashMap<>();
        /** Duell-Arenen: Name → [Spawn 1, Spawn 2] */
        public Map<String, List<SLoc>> duelArenas = new LinkedHashMap<>();
        /** Kisten-Station (/setcrate) */
        public SLoc crate;
        /** Bestenlisten: Typ (coins, playtime, streak, friends) -> Position */
        public Map<String, SLoc> leaderboards = new LinkedHashMap<>();
        /** Kit-Schmiede (Duell-Kits bearbeiten) */
        public SLoc kitEditor;
        /** Schneemann-Boss (/event setboss), leer = freie Fläche beim Spawn */
        public SLoc snowBoss;
        /** Geschenkesuche (/geschenke add) */
        public List<SLoc> presents = new ArrayList<>();
        public List<String> info = new ArrayList<>(List.of(
                "Hier werden Spawn & NPC-Positionen gespeichert. Bitte über /setspawn, /setreward, /setsettings ändern."));
    }

    public static class Rank {
        public String name;
        /** leer = Standard-Rang */
        public String permission;
        public int priority;
        /** Prefix in Tab, über dem Kopf und im Chat */
        public String prefix;
        /** Farbe des Namens (Tab/Nametag): Name wie red, dark_red, aqua … */
        public String color;
        /** Anzeige im Scoreboard */
        public String display;
        /**
         * Rang-Badge aus dem Ressourcenpaket: owner, leitung, admin, dev, mod, sup, builder, content, youtuber,
         * premiumplus, premium, vip, spieler, team – leer = automatisch nach Rangname, "none" = kein Badge.
         */
        public String badge;
        /** intern: LuckPerms-Gruppe (für automatische Badge-Zuordnung) */
        public transient String group;

        public Rank() {
        }

        Rank(String name, String permission, int priority, String prefix, String color, String display) {
            this.badge = "";
            this.name = name;
            this.permission = permission;
            this.priority = priority;
            this.prefix = prefix;
            this.color = color;
            this.display = display;
        }

        /** Kaufbare Ränge (Rang-Shop) – Reihenfolge = Wertigkeit */
        /** Team-Ränge (Reihenfolge = Sortierung im Tab) */
        static List<Rank> staffRanks() {
            List<Rank> l = new ArrayList<>();
            l.add(new Rank("Owner", "lobbysystem.rank.owner", 0, "<gradient:#ff416c:#ff4b2b>ᴏᴡɴᴇʀ</gradient> <dark_gray>•</dark_gray> ", "dark_red", "<gradient:#ff416c:#ff4b2b>Owner</gradient>"));
            l.add(mallagaRank());
            l.add(new Rank("Leitung", "lobbysystem.rank.leitung", 2, "<dark_red>ʟᴇɪᴛᴜɴɢ <dark_gray>•</dark_gray> ", "dark_red", "<dark_red>Leitung"));
            l.add(new Rank("Admin", "lobbysystem.rank.admin", 3, "<red>ᴀᴅᴍɪɴ <dark_gray>•</dark_gray> ", "red", "<red>Admin"));
            l.add(new Rank("Developer", "lobbysystem.rank.dev", 4, "<aqua>ᴅᴇᴠ <dark_gray>•</dark_gray> ", "aqua", "<aqua>Developer"));
            l.add(new Rank("SrModerator", "lobbysystem.rank.srmod", 5, "<dark_green>ꜱʀ-ᴍᴏᴅ <dark_gray>•</dark_gray> ", "dark_green", "<dark_green>Sr. Moderator"));
            l.add(new Rank("Moderator", "lobbysystem.rank.mod", 6, "<dark_green>ᴍᴏᴅ <dark_gray>•</dark_gray> ", "dark_green", "<dark_green>Moderator"));
            l.add(new Rank("Supporter", "lobbysystem.rank.sup", 7, "<green>ꜱᴜᴘ <dark_gray>•</dark_gray> ", "green", "<green>Supporter"));
            l.add(new Rank("Builder", "lobbysystem.rank.builder", 8, "<yellow>ʙᴜɪʟᴅᴇʀ <dark_gray>•</dark_gray> ", "yellow", "<yellow>Builder"));
            l.add(new Rank("Content", "lobbysystem.rank.content", 9, "<dark_purple>ᴄᴏɴᴛᴇɴᴛ <dark_gray>•</dark_gray> ", "dark_purple", "<dark_purple>Content"));
            l.add(new Rank("YouTuber", "lobbysystem.rank.youtuber", 10, "<red>ʏᴏᴜᴛᴜʙᴇʀ <dark_gray>•</dark_gray> ", "red", "<red>YouTuber"));
            return l;
        }

        /** Mallaga – direkt unter Owner, Badge mit Verlauf Türkis → Blau */
        static Rank mallagaRank() {
            Rank r = new Rank("Mallaga", "lobbysystem.rank.mallaga", 1, "<gradient:#00c6ff:#0072ff><b>ᴍᴀʟʟᴀɢᴀ</b></gradient> <dark_gray>•</dark_gray> ",
                    "aqua", "<gradient:#00c6ff:#0072ff>Mallaga</gradient>");
            r.badge = "mallaga";
            return r;
        }

        /** Der Kek-Rang – freischaltbar im Cookie Clicker */
        static Rank kekRank() {
            Rank r = new Rank("Kek", KEK_PERMISSION, 11, "<gradient:#c79081:#ffd27f><b>ᴋᴇᴋ</b></gradient> <dark_gray>•</dark_gray> ", "gold",
                    "<gradient:#c79081:#ffd27f><b>Kek</b></gradient>");
            r.badge = "kek";
            return r;
        }

        public static final String KEK_PERMISSION = "lobbysystem.rank.kek";

        public boolean isKek() {
            return KEK_PERMISSION.equalsIgnoreCase(permission) || "kek".equalsIgnoreCase(name);
        }

        static List<Rank> shopRanks() {
            List<Rank> l = new ArrayList<>();
            l.add(new Rank("Legende", "lobbysystem.rank.legende", 12, "<gradient:#f9d423:#ff4e50>ʟᴇɢᴇɴᴅᴇ</gradient> <dark_gray>•</dark_gray> ", "gold", "<gradient:#f9d423:#ff4e50>Legende</gradient>"));
            l.add(new Rank("Elite", "lobbysystem.rank.elite", 13, "<light_purple>ᴇʟɪᴛᴇ <dark_gray>•</dark_gray> ", "light_purple", "<light_purple>Elite"));
            l.add(new Rank("Premium+", "lobbysystem.rank.premiumplus", 14, "<gold>ᴘʀᴇᴍɪᴜᴍ+ <dark_gray>•</dark_gray> ", "gold", "<gold>Premium+"));
            l.add(new Rank("Premium", "lobbysystem.rank.premium", 15, "<gold>ᴘʀᴇᴍɪᴜᴍ <dark_gray>•</dark_gray> ", "gold", "<gold>Premium"));
            l.add(new Rank("VIP", "lobbysystem.rank.vip", 16, "<green>ᴠɪᴘ <dark_gray>•</dark_gray> ", "green", "<green>VIP"));
            return l;
        }

        static List<Rank> defaults() {
            List<Rank> l = new ArrayList<>(staffRanks());
            l.add(kekRank());
            l.addAll(shopRanks());
            l.add(new Rank("Spieler", "", 99, "<gray>", "gray", "<gray>Spieler"));
            return l;
        }

        /** Alle Standard-Ränge (für Migration) */
        static List<Rank> allDefaults() {
            return defaults();
        }
    }
}
