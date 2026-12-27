package de.crafterteam.lobbysystem.storage;

import de.crafterteam.lobbysystem.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.io.File;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;

/** Spielt Serverwechsel, Ausfälle und Doppel-Logins mit zwei "Servern" auf einer Datenbank durch. */
class PlayerDataSyncTest {

    private final UUID id = UUID.randomUUID();
    private final List<Runnable> later = new ArrayList<>();
    private boolean online = true;

    @TempDir
    Path dir;

    private static final class Srv {
        final Database d;
        final PlayerDataManager m;

        Srv(File folder) throws Exception {
            JavaPlugin plugin = Mockito.mock(JavaPlugin.class);
            Mockito.when(plugin.getLogger()).thenReturn(Logger.getLogger("test"));
            Mockito.when(plugin.getDataFolder()).thenReturn(folder);
            PluginConfig.MySql settings = new PluginConfig.MySql();
            settings.enabled = false;
            d = new Database(plugin, settings);
            d.connect();
            m = new PlayerDataManager(plugin, d);
        }

        void flush() throws Exception {
            d.submit(c -> null).get();
        }
    }

    private static void ok(String name, boolean value) {
        assertTrue(value, name);
        System.out.println("ok  " + name);
    }

    private static String q(Srv s, String sql) throws Exception {
        return s.d.submit(c -> {
            try (Statement st = c.createStatement(); ResultSet r = st.executeQuery(sql)) {
                return r.next() ? r.getString(1) : null;
            }
        }).get();
    }

    private static void x(Srv s, String sql) throws Exception {
        s.d.submit(c -> {
            try (Statement st = c.createStatement()) {
                return st.executeUpdate(sql);
            }
        }).get();
    }

    private void later() {
        List<Runnable> l = new ArrayList<>(later);
        later.clear();
        l.forEach(Runnable::run);
    }

    @Test
    void nichtsGehtVerloren() throws Exception {
        Player p = Mockito.mock(Player.class);
        Mockito.when(p.getUniqueId()).thenReturn(id);
        Mockito.when(p.getName()).thenReturn("Con");
        Mockito.when(p.isOnline()).thenAnswer(i -> online);
        BukkitScheduler scheduler = Mockito.mock(BukkitScheduler.class);
        Mockito.when(scheduler.runTaskLater(any(), any(Runnable.class), anyLong())).thenAnswer(i -> {
            later.add(i.getArgument(1));
            return null;
        });
        try (MockedStatic<Bukkit> bukkit = Mockito.mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            run(p);
        }
    }

    private void run(Player p) throws Exception {
        var f=dir.toFile(); Srv A=new Srv(f),B=new Srv(f);
        A.m.preload(id,"Con"); PlayerData d=A.m.get(p); ok("erster Join",d.firstJoin()&&d.loaded()); A.m.joined(p); later(); A.flush();
        d.addCoins(500); d.addCookies(1000.5); d.cookie("cursor",3); d.extra("ach.x",77); d.addOwned("hut"); d.select("HAT","hut"); d.fly(true); d.streak(4); d.addXp(50); d.addPlaytime(60); d.friendSetting("msg",false);
        // Wechsel A -> B: B lädt VOR dem Speichern von A
        B.m.preload(id,"Con"); PlayerData e=B.m.get(p); ok("B lädt zuerst alten Stand",e.coins()==0); B.m.joined(p);
        e.addCoins(20); e.addPlaytime(60); // schon auf B verdient
        A.m.unload(id); A.flush(); later(); B.flush();
        ok("B sieht nach Abgleich alles",e.coins()==520&&Math.abs(e.cookies()-1000.5)<1e-6&&e.cookie("cursor")==3&&e.extra("ach.x")==77&&e.owns("hut")&&"hut".equals(e.selected("HAT"))&&e.fly()&&e.streak()==4&&e.xp()==50&&e.playtime()==120&&!e.friendSetting("msg")&&e.friendSetting("jump"));
        B.m.unload(id); B.flush();
        ok("Coins in DB 520",q(A,"select coins from ls_players").equals("520")); ok("Erfolg bleibt",q(A,"select extra from ls_players").contains("ach.x=77")); ok("Kekse bleiben",Math.abs(Double.parseDouble(q(A,"select cookies from ls_players"))-1000.5)<1e-6); ok("Spielzeit 120",q(A,"select playtime from ls_players").equals("120"));
        // paralleles Buchen von außen + löschen auf 0 + ausziehen
        A.m.preload(id,"Con"); d=A.m.get(p); A.m.joined(p); later(); A.flush(); d.extra("ach.x",0); d.select("HAT",null); d.addCoins(-20); x(B,"update ls_players set coins = coins + 100, extra = extra || 'neu=5;'"); A.m.save(d).get();
        ok("fremde Buchung bleibt",q(A,"select coins from ls_players").equals("600")&&d.coins()==600); String ex=q(A,"select extra from ls_players"); ok("Schlüssel gemischt "+ex,ex.contains("neu=5")&&!ex.contains("ach.x")&&d.extra("neu")==5); ok("Cosmetic abgelegt",q(A,"select selected from ls_players").isEmpty());
        // absolut setzen
        d.coins(42); A.m.save(d).get(); ok("setcoins",q(A,"select coins from ls_players").equals("42"));
        // Proxy ändert Freund-Einstellung, wir speichern anderes
        x(B,"update ls_players set friend_settings='req=0;msg=1'"); d.addCoins(1); A.m.save(d).get(); ok("Freund-Einstellung vom Proxy bleibt "+q(A,"select friend_settings from ls_players"),!d.friendSetting("req")&&d.friendSetting("msg")&&q(A,"select friend_settings from ls_players").contains("req=0"));
        // Schreibfehler: nichts verlieren
        x(B,"create trigger t before update on ls_players begin select raise(abort,'aus'); end"); d.addCoins(7); d.extra("k",9); try{A.m.save(d).get();}catch(Exception z){} ok("nach Fehler weiter ungespeichert",d.dirty()&&d.coins()==50); x(B,"drop trigger t"); A.m.save(d).get(); ok("nachgeholt",q(A,"select coins from ls_players").equals("50")&&q(A,"select extra from ls_players").contains("k=9"));
        // DB beim Login weg
        x(B,"alter table ls_players rename to weg"); A.m.unload(id); A.flush(); A.m.preload(id,"Con"); PlayerData g=A.m.get(p); ok("Login ohne DB",!g.loaded()); A.m.joined(p); g.addCoins(5); try { A.m.save(g).get(); } catch (Exception z) { } ok("Speichern ohne DB bleibt vorgemerkt", g.dirty()); x(B,"alter table weg rename to ls_players"); A.m.save(g).get(); ok("kein Überschreiben mit leer",q(A,"select coins from ls_players").equals("55")&&q(A,"select owned from ls_players").equals("hut")&&g.owns("hut"));
        // Doppel-Login
        g.addCoins(3); A.m.preload(id,"Con"); PlayerData h=A.m.get(p); A.m.unload(id); ok("Doppel-Login: neuer Stand bleibt",A.m.cached(id).orElse(null)==h&&h.coins()==58);
        // verspäteter Zugriff
        A.m.joined(p); A.m.unload(id); online=false; A.m.get(p); ok("kein Geist im Cache",A.m.cached(id).isEmpty());
        ok("Statistiken", A.d.submit(c -> {try(Statement s=c.createStatement()){s.executeUpdate("insert into ls_game_stats(uuid,game,name,wins,games,elo) values('"+id+"','zombies','C',2,5,1100),('"+id+"','duels','C',4,9,1300)");} var r=new StatRows(c,id); return r.sum("wins",null)==6&&r.sum("wins",List.of("Zombies"))==2&&r.max("elo",null)==1300&&r.count("wins",Set.of("duels"))==1&&r.count("games",Set.of())==2;}).get());
    }
}
