package me.skywars;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ArenaManager {
    private final SkyWarsPlugin plugin;
    private final Map<String, Arena> arenas = new LinkedHashMap<>();
    private final Map<UUID, Arena> byPlayer = new ConcurrentHashMap<>();
    private final File file;

    public ArenaManager(SkyWarsPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "arenas.yml");
    }

    // ---------------------------------------------------------- yükle / kaydet
    public void load() {
        arenas.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("arenas");
        if (root == null) return;
        for (String n : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(n);
            if (s == null) continue;
            Arena a = new Arena(plugin, n);
            a.map = s.getString("map", n.toLowerCase(Locale.ROOT));
            a.temp = s.getBoolean("temp", false);
            a.enabled = s.getBoolean("enabled", true);
            a.min = s.getInt("min", 2);
            a.max = s.getInt("max", 12);
            a.midRadius = s.getInt("mid-radius", 28);
            a.borderSize = s.getInt("border-size", 150);
            a.scanRadius = s.getInt("scan-radius", 80);
            a.voidY = s.getInt("void-y", 0);
            String c = s.getString("center");
            if (c != null) {
                String[] x = c.split(";");
                a.centerX = Double.parseDouble(x[0]);
                a.centerY = Double.parseDouble(x[1]);
                a.centerZ = Double.parseDouble(x[2]);
            }
            for (String sp : s.getStringList("spawns")) {
                try {
                    a.spawns.add(Arena.Pos.parse(sp));
                } catch (Exception e) {
                    plugin.getLogger().warning("Geçersiz spawn: " + sp);
                }
            }
            arenas.put(n.toLowerCase(Locale.ROOT), a);
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Arena a : arenas.values()) {
            String p = "arenas." + a.name + ".";
            y.set(p + "map", a.map);
            y.set(p + "temp", a.temp);
            y.set(p + "enabled", a.enabled);
            y.set(p + "min", a.min);
            y.set(p + "max", a.max);
            y.set(p + "mid-radius", a.midRadius);
            y.set(p + "border-size", a.borderSize);
            y.set(p + "scan-radius", a.scanRadius);
            y.set(p + "void-y", a.voidY);
            y.set(p + "center", a.centerX + ";" + a.centerY + ";" + a.centerZ);
            List<String> sp = new ArrayList<>();
            for (Arena.Pos pos : a.spawns) sp.add(pos.ser());
            y.set(p + "spawns", sp);
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("arenas.yml kaydedilemedi: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------- erişim
    public Collection<Arena> all() {
        return arenas.values();
    }

    public Arena get(String name) {
        return name == null ? null : arenas.get(name.toLowerCase(Locale.ROOT));
    }

    public Arena create(String name) {
        Arena a = new Arena(plugin, name);
        arenas.put(name.toLowerCase(Locale.ROOT), a);
        return a;
    }

    public void delete(String name) {
        Arena a = arenas.remove(name.toLowerCase(Locale.ROOT));
        if (a != null) a.shutdown();
        save();
    }

    public Arena of(Player p) {
        return byPlayer.get(p.getUniqueId());
    }

    public void bind(Player p, Arena a) {
        byPlayer.put(p.getUniqueId(), a);
    }

    public void unbind(Player p) {
        byPlayer.remove(p.getUniqueId());
    }

    public Arena byWorld(World w) {
        if (w == null) return null;
        for (Arena a : arenas.values()) if (a.getWorld() != null && a.getWorld().equals(w)) return a;
        return null;
    }

    public int totalPlaying() {
        int n = 0;
        for (Arena a : arenas.values()) n += a.alivePlayers();
        return n;
    }

    public Arena best() {
        Arena best = null;
        for (Arena a : arenas.values()) {
            if (a.getState() != Arena.State.WAITING && a.getState() != Arena.State.STARTING) continue;
            if (a.alivePlayers() >= a.effectiveMax()) continue;
            if (best == null || a.alivePlayers() > best.alivePlayers()) best = a;
        }
        return best;
    }

    public void quickJoin(Player p) {
        Arena cur = of(p);
        if (cur != null) cur.leave(p, false);
        Arena a = best();
        if (a == null) {
            plugin.send(p, "&cŞu an katılabileceğin açık arena yok.");
            return;
        }
        a.join(p);
    }

    public void prepareAll() {
        int i = 0;
        for (Arena a : arenas.values()) {
            Bukkit.getScheduler().runTaskLater(plugin, a::prepare, 10L * (i++));
        }
    }

    public void shutdownAll() {
        for (Arena a : arenas.values()) {
            try {
                a.shutdown();
            } catch (Exception e) {
                plugin.getLogger().warning("Arena kapatılamadı " + a.name + ": " + e.getMessage());
            }
        }
        for (World w : new ArrayList<>(Bukkit.getWorlds())) {
            if (w.getName().startsWith("swedit_")) {
                for (Player p : new ArrayList<>(w.getPlayers())) plugin.lobby.sendToLobby(p);
                Bukkit.unloadWorld(w, true);
            }
        }
    }

    // ---------------------------------------------------------- harita düzenleme
    private Path container() {
        return Bukkit.getWorldContainer().toPath();
    }

    public static String editName(Arena a) {
        return "swedit_" + a.name.toLowerCase(Locale.ROOT);
    }

    public boolean startEdit(Player p, Arena a) {
        a.editing = true;
        a.shutdown();
        String ew = editName(a);
        try {
            World w = Bukkit.getWorld(ew);
            if (w == null) {
                Path dir = container().resolve(ew);
                if (!Util.looksLikeWorld(dir)) {
                    Util.deleteDir(dir);
                    if (a.templateExists()) Util.copyDir(a.templatePath(), dir);
                }
                boolean fresh = !Util.looksLikeWorld(dir);
                w = Util.createVoidWorld(ew);
                if (w == null) throw new IllegalStateException("Edit dünyası açılamadı");
                if (fresh && a.temp) TempMap.build(w);
                Util.setupWorld(w);
                w.setAutoSave(true);
            }
            p.teleport(new Location(w, a.centerX, a.centerY + 3, a.centerZ));
            p.setGameMode(GameMode.CREATIVE);
            p.setAllowFlight(true);
            p.setFlying(true);
            return true;
        } catch (Exception ex) {
            plugin.getLogger().warning("Edit başlatılamadı: " + ex.getMessage());
            a.editing = false;
            return false;
        }
    }

    public boolean saveEdit(Arena a) {
        String ew = editName(a);
        World w = Bukkit.getWorld(ew);
        if (w == null) return false;
        try {
            for (Player p : new ArrayList<>(w.getPlayers())) plugin.lobby.sendToLobby(p);
            w.save();
            Bukkit.unloadWorld(w, true);
            Path src = container().resolve(ew);
            Path dst = a.templatePath();
            Util.deleteDir(dst);
            Util.copyDir(src, dst);
            Util.deleteDir(src);
            a.temp = false;
            a.editing = false;
            save();
            a.prepare();
            return true;
        } catch (Exception ex) {
            plugin.getLogger().warning("Edit kaydedilemedi: " + ex.getMessage());
            return false;
        }
    }

    public void cancelEdit(Arena a) {
        World w = Bukkit.getWorld(editName(a));
        if (w != null) {
            for (Player p : new ArrayList<>(w.getPlayers())) plugin.lobby.sendToLobby(p);
            Bukkit.unloadWorld(w, false);
        }
        Util.deleteDir(container().resolve(editName(a)));
        a.editing = false;
        a.prepare();
    }
}
