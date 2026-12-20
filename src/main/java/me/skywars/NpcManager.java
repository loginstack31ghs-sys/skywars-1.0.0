package me.skywars;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.UUID;

/** Lobideki SkyWars NPC'si: hareketsiz köylü + üstünde canlı yazı (hologram). */
public class NpcManager {
    private final SkyWarsPlugin plugin;
    private UUID displayId;

    public NpcManager(SkyWarsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isNpc(Entity e) {
        return e != null && e.getPersistentDataContainer().has(plugin.keyNpc, PersistentDataType.BYTE);
    }

    private void removeTagged(World w) {
        for (Entity e : new ArrayList<>(w.getEntities())) if (isNpc(e)) e.remove();
    }

    public void removeAll() {
        for (World w : Bukkit.getWorlds()) {
            try {
                removeTagged(w);
            } catch (Exception ignored) {
            }
        }
        displayId = null;
    }

    public void respawnFromConfig() {
        Location l = plugin.lobby.getNpcLoc();
        if (l == null) return;
        spawnAt(l);
    }

    /** /sw npc veya /sw kurulum çağırır. */
    public void spawn(Location l) {
        plugin.lobby.setNpcLoc(l);
        spawnAt(l);
    }

    private void spawnAt(Location l) {
        removeAll();
        l.getChunk().load();
        World w = l.getWorld();
        w.spawn(l, Villager.class, v -> {
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setPersistent(true);
            v.setRemoveWhenFarAway(false);
            v.setCollidable(false);
            v.setGravity(false);
            v.setProfession(Villager.Profession.LIBRARIAN);
            v.setRotation(l.getYaw(), 0f);
            v.getPersistentDataContainer().set(plugin.keyNpc, PersistentDataType.BYTE, (byte) 1);
        });
        TextDisplay td = w.spawn(l.clone().add(0, 2.35, 0), TextDisplay.class, d -> {
            d.setText(text());
            d.setBillboard(Display.Billboard.CENTER);
            d.setAlignment(TextDisplay.TextAlignment.CENTER);
            d.setShadowed(true);
            d.setBackgroundColor(Color.fromARGB(70, 0, 0, 0));
            d.setPersistent(true);
            d.getPersistentDataContainer().set(plugin.keyNpc, PersistentDataType.BYTE, (byte) 1);
        });
        displayId = td.getUniqueId();
    }

    private String text() {
        return Util.c(plugin.getConfig().getString("npc.name", "&e&lSKYWARS") + "\n"
                + plugin.getConfig().getString("npc.subtitle", "&aTıkla ve Oyna!") + "\n&7"
                + plugin.arenas.totalPlaying() + " oyuncu oynuyor");
    }

    public void refreshText() {
        if (displayId == null) return;
        Entity e = Bukkit.getEntity(displayId);
        if (e instanceof TextDisplay td) td.setText(text());
    }
}
