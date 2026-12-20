package me.skywars;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class SkyWarsCommand implements TabExecutor {
    private final SkyWarsPlugin pl;

    public SkyWarsCommand(SkyWarsPlugin pl) {
        this.pl = pl;
    }

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        pl.send(s, "&cBu komut sadece oyuncular içindir.");
        return null;
    }

    private boolean admin(CommandSender s) {
        if (s.hasPermission("skywars.admin")) return true;
        pl.send(s, "&cBunun için yetkin yok.");
        return false;
    }

    private void help(CommandSender s) {
        s.sendMessage(Util.c("&8&m-------&r &e&lSkyWars &8&m-------"));
        s.sendMessage(Util.c("&e/sw join <arena> &7- Arenaya katıl"));
        s.sendMessage(Util.c("&e/sw quickjoin &7- Hızlı katıl"));
        s.sendMessage(Util.c("&e/sw spectate <arena> &7- Oyunu izle"));
        s.sendMessage(Util.c("&e/sw leave &7- Oyundan çık"));
        s.sendMessage(Util.c("&e/sw arenas &7- Arena listesi"));
        s.sendMessage(Util.c("&e/sw stats [oyuncu] &7- İstatistik"));
        s.sendMessage(Util.c("&e/sw top &7- En iyi 10 oyuncu"));
        if (s.hasPermission("skywars.admin")) {
            s.sendMessage(Util.c("&6/sw kurulum &7- Lobi + NPC + varsayılan arenalar (tek komut)"));
            s.sendMessage(Util.c("&6/sw setlobby &7- Lobiyi bulunduğun yere ayarla"));
            s.sendMessage(Util.c("&6/sw npc &7- NPC'yi önünde oluştur  &6/sw npcsil"));
            s.sendMessage(Util.c("&6/sw forcestart|forcestop <arena>  /sw reload"));
            s.sendMessage(Util.c("&6/sw arena <create|delete|list|info|setspawn|clearspawns|setcenter|set|setmap|edit|save|cancel|enable|disable>"));
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 0) {
            help(s);
            return true;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "help", "yardim" -> help(s);
            case "join", "katil" -> {
                Player p = player(s);
                if (p == null) return true;
                if (a.length < 2) {
                    Menus.openArenas(pl, p);
                    return true;
                }
                Arena ar = pl.arenas.get(a[1]);
                if (ar == null) pl.send(p, "&cArena bulunamadı.");
                else ar.join(p);
            }
            case "quickjoin", "oyna" -> {
                Player p = player(s);
                if (p != null) pl.arenas.quickJoin(p);
            }
            case "spectate", "izle" -> {
                Player p = player(s);
                if (p == null) return true;
                Arena ar = a.length > 1 ? pl.arenas.get(a[1]) : null;
                if (ar == null) pl.send(p, "&cKullanım: /sw spectate <arena>");
                else ar.spectate(p);
            }
            case "leave", "ayril", "lobby", "hub" -> {
                Player p = player(s);
                if (p == null) return true;
                Arena ar = pl.arenas.of(p);
                if (ar != null) ar.leave(p, false);
                else pl.lobby.sendToLobby(p);
            }
            case "arenas", "arenalar" -> {
                pl.send(s, "&7Arenalar:");
                for (Arena ar : pl.arenas.all()) {
                    s.sendMessage(Util.c(" &e" + ar.name + " &8- " + ar.getState().label + " &8- &f" + ar.alivePlayers() + "/" + ar.effectiveMax()));
                }
            }
            case "stats", "istatistik" -> {
                Player target = a.length > 1 ? Bukkit.getPlayer(a[1]) : (s instanceof Player pp ? pp : null);
                if (target == null) {
                    pl.send(s, "&cOyuncu bulunamadı.");
                    return true;
                }
                StatsManager.PlayerStats st = pl.stats.get(target);
                pl.send(s, "&e" + target.getName() + " &7- &aGalibiyet " + st.wins + " &8| &aÖldürme " + st.kills + " &8| &cÖlüm " + st.deaths + " &8| &fOyun " + st.games);
            }
            case "top" -> {
                pl.send(s, "&6En iyi oyuncular (galibiyet):");
                int i = 1;
                for (StatsManager.PlayerStats st : pl.stats.top(10)) {
                    s.sendMessage(Util.c(" &e" + (i++) + ". &f" + st.name + " &8- &a" + st.wins + " galibiyet &7(" + st.kills + " öldürme)"));
                }
            }
            case "kurulum", "setup" -> {
                if (!admin(s)) return true;
                Player p = player(s);
                if (p != null) setup(p);
            }
            case "setlobby" -> {
                if (!admin(s)) return true;
                Player p = player(s);
                if (p == null) return true;
                pl.lobby.setLobby(p.getLocation());
                pl.send(p, "&aLobi konumu ayarlandı.");
            }
            case "npc" -> {
                if (!admin(s)) return true;
                Player p = player(s);
                if (p == null) return true;
                pl.npc.spawn(npcSpot(p.getLocation()));
                pl.send(p, "&aSkyWars NPC'si oluşturuldu.");
            }
            case "npcsil" -> {
                if (!admin(s)) return true;
                pl.npc.removeAll();
                pl.lobby.setNpcLoc(null);
                pl.send(s, "&aNPC silindi.");
            }
            case "reload" -> {
                if (!admin(s)) return true;
                pl.reloadAll();
                pl.send(s, "&aAyarlar, loot ve kitler yeniden yüklendi.");
            }
            case "forcestart" -> {
                if (!admin(s)) return true;
                Arena ar = a.length > 1 ? pl.arenas.get(a[1]) : null;
                if (ar == null) pl.send(s, "&cKullanım: /sw forcestart <arena>");
                else {
                    ar.forceStart();
                    pl.send(s, "&aZorla başlatıldı.");
                }
            }
            case "forcestop" -> {
                if (!admin(s)) return true;
                Arena ar = a.length > 1 ? pl.arenas.get(a[1]) : null;
                if (ar == null) pl.send(s, "&cKullanım: /sw forcestop <arena>");
                else {
                    ar.forceStop();
                    pl.send(s, "&aDurduruldu.");
                }
            }
            case "arena" -> {
                if (!admin(s)) return true;
                arenaCmd(s, Arrays.copyOfRange(a, 1, a.length));
            }
            default -> help(s);
        }
        return true;
    }

    private Location npcSpot(Location base) {
        double yaw = Math.toRadians(base.getYaw());
        Location l = base.clone().add(-Math.sin(yaw) * 3, 0, Math.cos(yaw) * 3);
        l.setYaw(base.getYaw() + 180f);
        l.setPitch(0f);
        return l;
    }

    private void setup(Player p) {
        pl.send(p, "&eKurulum başlıyor...");
        pl.lobby.setLobby(p.getLocation());
        String[] names = {"Aether", "Nimbus"};
        int delay = 0;
        for (String n : names) {
            if (pl.arenas.get(n) != null) continue;
            Arena ar = pl.arenas.create(n);
            TempMap.applyDefaults(ar);
            Bukkit.getScheduler().runTaskLater(pl, ar::prepare, 40L + 60L * (delay++));
        }
        pl.arenas.save();
        pl.npc.spawn(npcSpot(p.getLocation()));
        pl.send(p, "&a✔ Lobi ayarlandı (bulunduğun konum)");
        pl.send(p, "&a✔ SkyWars NPC'si önünde oluşturuldu (sağ tık / vur ile menü açılır)");
        pl.send(p, "&a✔ Arenalar oluşturuldu: &fAether, Nimbus &7(geçici harita, hazırlanıyor...)");
        pl.send(p, "&7Kendi haritan için: &e/sw arena setmap <arena> <klasör>&7 veya &e/sw arena edit <arena>");
    }

    private void arenaCmd(CommandSender s, String[] a) {
        if (a.length == 0) {
            pl.send(s, "&e/sw arena <create|delete|list|info|setspawn|clearspawns|setcenter|set|setmap|edit|save|cancel|enable|disable>");
            return;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("list")) {
            for (Arena ar : pl.arenas.all()) {
                s.sendMessage(Util.c(" &e" + ar.name + " &8- " + ar.getState().label + " &8- harita: &f" + ar.map + (ar.temp ? " &7(geçici)" : "")));
            }
            return;
        }
        if (a.length < 2) {
            pl.send(s, "&cArena adı gerekli.");
            return;
        }
        if (sub.equals("create")) {
            String n = a[1];
            if (!n.matches("[A-Za-z0-9_-]{1,24}")) {
                pl.send(s, "&cGeçersiz isim (harf, rakam, _ ve - kullan).");
                return;
            }
            if (pl.arenas.get(n) != null) {
                pl.send(s, "&cBu isimde arena zaten var.");
                return;
            }
            Arena ar = pl.arenas.create(n);
            if (a.length > 2 && a[2].equalsIgnoreCase("temp")) {
                TempMap.applyDefaults(ar);
                pl.arenas.save();
                ar.prepare();
                pl.send(s, "&aArena oluşturuldu (geçici harita ile).");
            } else {
                pl.arenas.save();
                pl.send(s, "&aArena oluşturuldu. Harita klasörünü maps/" + ar.map + " altına koy, sonra &e/sw arena edit " + n + " &ave spawnları ayarla.");
            }
            return;
        }
        Arena ar = pl.arenas.get(a[1]);
        if (ar == null) {
            pl.send(s, "&cArena bulunamadı.");
            return;
        }
        Player p = s instanceof Player pp ? pp : null;
        switch (sub) {
            case "delete" -> {
                pl.arenas.delete(ar.name);
                pl.send(s, "&aArena silindi.");
            }
            case "info" -> {
                pl.send(s, "&e" + ar.name + " &7durum: " + ar.getState().label + " &7harita: &f" + ar.map + " &7geçici: &f" + ar.temp);
                pl.send(s, "&7min/max: &f" + ar.min + "/" + ar.max + " &7spawn: &f" + ar.spawns.size() + " &7orta yarıçap: &f" + ar.midRadius
                        + " &7border: &f" + ar.borderSize + " &7void-y: &f" + ar.voidY);
            }
            case "setspawn" -> {
                if (p == null) return;
                Location l = p.getLocation();
                ar.spawns.add(new Arena.Pos(Math.floor(l.getX()) + 0.5, l.getY(), Math.floor(l.getZ()) + 0.5, l.getYaw(), 0f));
                pl.arenas.save();
                pl.send(p, "&aSpawn #" + ar.spawns.size() + " eklendi. &7(Önce /sw arena edit ile harita dünyasında olmalısın)");
            }
            case "clearspawns" -> {
                ar.spawns.clear();
                pl.arenas.save();
                pl.send(s, "&aSpawnlar temizlendi.");
            }
            case "setcenter" -> {
                if (p == null) return;
                Location l = p.getLocation();
                ar.centerX = l.getX();
                ar.centerY = l.getY();
                ar.centerZ = l.getZ();
                pl.arenas.save();
                pl.send(p, "&aMerkez ayarlandı (sandık sınıflandırması ve border merkezi).");
            }
            case "set" -> {
                if (a.length < 4) {
                    pl.send(s, "&cKullanım: /sw arena set <arena> <min|max|mid-radius|border|scan-radius|void-y> <değer>");
                    return;
                }
                try {
                    int v = Integer.parseInt(a[3]);
                    switch (a[2].toLowerCase(Locale.ROOT)) {
                        case "min" -> ar.min = Math.max(1, v);
                        case "max" -> ar.max = Math.max(2, v);
                        case "mid-radius" -> ar.midRadius = v;
                        case "border" -> ar.borderSize = v;
                        case "scan-radius" -> ar.scanRadius = v;
                        case "void-y" -> ar.voidY = v;
                        default -> {
                            pl.send(s, "&cBilinmeyen ayar.");
                            return;
                        }
                    }
                    pl.arenas.save();
                    pl.send(s, "&aAyar kaydedildi. &7(/sw arena disable + enable ile uygula)");
                } catch (NumberFormatException e) {
                    pl.send(s, "&cSayı gir.");
                }
            }
            case "setmap" -> {
                if (a.length < 3) {
                    pl.send(s, "&cKullanım: /sw arena setmap <arena> <maps/ altındaki klasör>");
                    return;
                }
                ar.map = a[2];
                ar.temp = false;
                pl.arenas.save();
                pl.send(s, "&aHarita klasörü: &fplugins/SkyWars/maps/" + ar.map + " &7(/sw arena enable ile yenile)");
            }
            case "edit" -> {
                if (p == null) return;
                if (pl.arenas.startEdit(p, ar)) {
                    pl.send(p, "&aDüzenleme dünyasındasın. Spawnları &e/sw arena setspawn " + ar.name + " &ave merkezi &e/sw arena setcenter " + ar.name + " &aile ayarla.");
                    pl.send(p, "&aBitince: &e/sw arena save " + ar.name + " &7(haritayı kaydeder) veya &e/sw arena cancel " + ar.name);
                } else pl.send(p, "&cDüzenleme başlatılamadı (konsola bak).");
            }
            case "save" -> pl.send(s, pl.arenas.saveEdit(ar) ? "&aHarita kaydedildi ve arena yeniden başlatıldı." : "&cKaydedilemedi (edit modunda değil?).");
            case "cancel" -> {
                pl.arenas.cancelEdit(ar);
                pl.send(s, "&eDüzenleme iptal edildi.");
            }
            case "enable" -> {
                ar.enabled = true;
                pl.arenas.save();
                ar.prepare();
                pl.send(s, "&aArena (yeniden) etkinleştirildi.");
            }
            case "disable" -> {
                ar.enabled = false;
                pl.arenas.save();
                ar.shutdown();
                pl.send(s, "&eArena kapatıldı.");
            }
            default -> pl.send(s, "&cBilinmeyen alt komut.");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            out.addAll(List.of("join", "quickjoin", "spectate", "leave", "arenas", "stats", "top"));
            if (s.hasPermission("skywars.admin")) out.addAll(List.of("kurulum", "setlobby", "npc", "npcsil", "reload", "forcestart", "forcestop", "arena"));
        } else if (a.length == 2 && List.of("join", "spectate", "forcestart", "forcestop").contains(a[0].toLowerCase())) {
            for (Arena ar : pl.arenas.all()) out.add(ar.name);
        } else if (a[0].equalsIgnoreCase("arena") && s.hasPermission("skywars.admin")) {
            if (a.length == 2) out.addAll(List.of("create", "delete", "list", "info", "setspawn", "clearspawns", "setcenter", "set", "setmap", "edit", "save", "cancel", "enable", "disable"));
            else if (a.length == 3 && !a[1].equalsIgnoreCase("create")) for (Arena ar : pl.arenas.all()) out.add(ar.name);
            else if (a.length == 4 && a[1].equalsIgnoreCase("set")) out.addAll(List.of("min", "max", "mid-radius", "border", "scan-radius", "void-y"));
            else if (a.length == 4 && a[1].equalsIgnoreCase("create")) out.add("temp");
        }
        String last = a[a.length - 1].toLowerCase();
        out.removeIf(x -> !x.toLowerCase().startsWith(last));
        return out;
    }
}
