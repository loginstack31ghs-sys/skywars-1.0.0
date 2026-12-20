package me.skywars;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class StatsManager {
    public static class PlayerStats {
        public String name = "?";
        public int wins, kills, deaths, games;
        public String kit = "varsayilan";
    }

    private final SkyWarsPlugin plugin;
    private final File file;
    private final Map<UUID, PlayerStats> map = new ConcurrentHashMap<>();

    public StatsManager(SkyWarsPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                PlayerStats s = new PlayerStats();
                s.name = y.getString(k + ".name", "?");
                s.wins = y.getInt(k + ".wins");
                s.kills = y.getInt(k + ".kills");
                s.deaths = y.getInt(k + ".deaths");
                s.games = y.getInt(k + ".games");
                s.kit = y.getString(k + ".kit", "varsayilan");
                map.put(id, s);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public PlayerStats get(UUID id) {
        return map.computeIfAbsent(id, k -> new PlayerStats());
    }

    public PlayerStats get(Player p) {
        PlayerStats s = get(p.getUniqueId());
        s.name = p.getName();
        return s;
    }

    public synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerStats> e : map.entrySet()) {
            String k = e.getKey().toString();
            PlayerStats s = e.getValue();
            y.set(k + ".name", s.name);
            y.set(k + ".wins", s.wins);
            y.set(k + ".kills", s.kills);
            y.set(k + ".deaths", s.deaths);
            y.set(k + ".games", s.games);
            y.set(k + ".kit", s.kit);
        }
        try {
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("stats.yml kaydedilemedi: " + ex.getMessage());
        }
    }

    public List<PlayerStats> top(int n) {
        List<PlayerStats> l = new ArrayList<>(map.values());
        l.sort((a, b) -> b.wins != a.wins ? b.wins - a.wins : b.kills - a.kills);
        return l.subList(0, Math.min(n, l.size()));
    }
}
