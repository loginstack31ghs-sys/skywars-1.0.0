package me.skywars;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class LobbyManager {
    private final SkyWarsPlugin plugin;
    private final File file;
    private final YamlConfiguration yml;

    public LobbyManager(SkyWarsPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "locations.yml");
        this.yml = YamlConfiguration.loadConfiguration(file);
    }

    private void save() {
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("locations.yml kaydedilemedi: " + e.getMessage());
        }
    }

    public boolean hasLobby() {
        return Util.readLoc(yml.getString("lobby")) != null;
    }

    public Location getLobby() {
        Location l = Util.readLoc(yml.getString("lobby"));
        if (l != null) return l;
        World w = Bukkit.getWorlds().get(0);
        return w.getSpawnLocation().add(0.5, 0, 0.5);
    }

    public void setLobby(Location l) {
        yml.set("lobby", Util.writeLoc(l));
        save();
    }

    public Location getNpcLoc() {
        return Util.readLoc(yml.getString("npc"));
    }

    public void setNpcLoc(Location l) {
        yml.set("npc", l == null ? null : Util.writeLoc(l));
        save();
    }

    public void sendToLobby(Player p) {
        Util.reset(p, GameMode.ADVENTURE);
        p.teleport(getLobby());
        giveLobbyItems(p);
        showBoard(p);
    }

    public void giveLobbyItems(Player p) {
        p.getInventory().setItem(0, Util.item(Material.COMPASS, "&a&lOyna &7(Sağ Tık)",
                List.of("&7Arena listesini aç"), plugin.keyItem, "menu"));
        p.getInventory().setItem(1, Util.item(Material.CHEST, "&e&lKit Seç &7(Sağ Tık)",
                List.of("&7Başlangıç kitini seç"), plugin.keyItem, "kits"));
        p.getInventory().setItem(7, Util.item(Material.PAPER, "&b&lİstatistiklerim &7(Sağ Tık)",
                List.of("&7İstatistiklerini göster"), plugin.keyItem, "stats"));
        p.getInventory().setHeldItemSlot(0);
    }

    public void showBoard(Player p) {
        StatsManager.PlayerStats s = plugin.stats.get(p);
        KitManager.Kit k = plugin.kits.selected(p);
        List<String> l = new ArrayList<>();
        l.add("&7" + Util.date());
        l.add("");
        l.add("&fGalibiyet: &a" + s.wins);
        l.add("&fÖldürme: &a" + s.kills);
        l.add("&fOynanan: &a" + s.games);
        l.add("");
        l.add("&fKit: &a" + (k == null ? "-" : Util.c(k.name)));
        l.add("&fÇevrimiçi: &a" + Bukkit.getOnlinePlayers().size());
        l.add("");
        l.add(plugin.getConfig().getString("scoreboard.footer", ""));
        plugin.boards.set(p, l);
    }

    public void refreshBoards() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.arenas.of(p) != null) continue;
            if (p.getWorld().getName().startsWith("swedit_")) continue;
            showBoard(p);
        }
    }
}
