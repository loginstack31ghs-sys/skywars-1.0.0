package me.skywars;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public class SkyWarsPlugin extends JavaPlugin {
    public ArenaManager arenas;
    public LobbyManager lobby;
    public NpcManager npc;
    public StatsManager stats;
    public LootManager loot;
    public KitManager kits;
    public Boards boards;
    public NamespacedKey keyItem, keyArena, keyKit, keyNpc;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("loot.yml", false);
        saveResource("kits.yml", false);
        new File(getDataFolder(), "maps").mkdirs();

        keyItem = new NamespacedKey(this, "switem");
        keyArena = new NamespacedKey(this, "swarena");
        keyKit = new NamespacedKey(this, "swkit");
        keyNpc = new NamespacedKey(this, "swnpc");

        stats = new StatsManager(this);
        loot = new LootManager(this);
        kits = new KitManager(this);
        boards = new Boards(this);
        lobby = new LobbyManager(this);
        npc = new NpcManager(this);
        arenas = new ArenaManager(this);
        arenas.load();

        getServer().getPluginManager().registerEvents(new Listeners(this), this);
        SkyWarsCommand cmd = new SkyWarsCommand(this);
        getCommand("skywars").setExecutor(cmd);
        getCommand("skywars").setTabCompleter(cmd);

        Bukkit.getScheduler().runTaskLater(this, () -> {
            npc.respawnFromConfig();
            arenas.prepareAll();
        }, 20L);
        Bukkit.getScheduler().runTaskTimer(this, () -> lobby.refreshBoards(), 60L, 40L);
        Bukkit.getScheduler().runTaskTimer(this, () -> npc.refreshText(), 100L, 100L);
        Bukkit.getScheduler().runTaskTimer(this, () -> stats.save(), 6000L, 6000L);
        getLogger().info("SkyWars etkinleştirildi.");
    }

    @Override
    public void onDisable() {
        try {
            if (arenas != null) arenas.shutdownAll();
            if (npc != null) npc.removeAll();
            if (stats != null) stats.save();
        } catch (Exception e) {
            getLogger().warning("Kapanış hatası: " + e.getMessage());
        }
    }

    public String prefix() {
        return getConfig().getString("prefix", "&8[&e&lSkyWars&8] &r");
    }

    public void send(CommandSender s, String msg) {
        s.sendMessage(Util.c(prefix() + msg));
    }

    public void reloadAll() {
        reloadConfig();
        loot.load();
        kits.load();
    }
}
