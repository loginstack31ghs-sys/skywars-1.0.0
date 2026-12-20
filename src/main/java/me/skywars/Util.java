package me.skywars;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class Util {
    private Util() {}

    private static final Set<String> SKIP = Set.of("uid.dat", "session.lock", "playerdata", "advancements", "stats");

    public static String c(String s) {
        return s == null ? "" : ChatColor.translateAlternateColorCodes('&', s);
    }

    public static List<String> c(List<String> l) {
        List<String> out = new ArrayList<>();
        for (String s : l) out.add(c(s));
        return out;
    }

    public static String time(int sec) {
        return String.format("%02d:%02d", sec / 60, sec % 60);
    }

    public static String date() {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yy"));
    }

    public static void actionBar(Player p, String msg) {
        p.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(c(msg)));
    }

    // ---------- Dosya işlemleri ----------
    public static void copyDir(Path src, Path dst) throws IOException {
        Files.createDirectories(dst);
        Files.walkFileTree(src, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes a) throws IOException {
                if (!dir.equals(src) && SKIP.contains(dir.getFileName().toString())) return FileVisitResult.SKIP_SUBTREE;
                Files.createDirectories(dst.resolve(src.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException {
                if (SKIP.contains(f.getFileName().toString())) return FileVisitResult.CONTINUE;
                Files.copy(f, dst.resolve(src.relativize(f).toString()), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    public static void deleteDir(Path p) {
        if (p == null || !Files.exists(p)) return;
        try {
            Files.walkFileTree(p, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException {
                    Files.deleteIfExists(f);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
                    Files.deleteIfExists(d);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ex) {
            Bukkit.getLogger().warning("[SkyWars] Klasör silinemedi: " + p + " -> " + ex.getMessage());
        }
    }

    public static boolean looksLikeWorld(Path p) {
        return Files.exists(p.resolve("level.dat")) || Files.isDirectory(p.resolve("region"));
    }

    // ---------- Dünya işlemleri ----------
    public static World createVoidWorld(String name) {
        WorldCreator wc = new WorldCreator(name);
        wc.generator(new VoidGenerator());
        wc.generateStructures(false);
        wc.environment(World.Environment.NORMAL);
        return wc.createWorld();
    }

    /** Gamerule isimleri 1.21.11'de değişti; reflection ile hem eski hem yeni isimler denenir. */
    public static void rule(World w, String name, String value) {
        try {
            World.class.getMethod("setGameRuleValue", String.class, String.class).invoke(w, name, value);
        } catch (Throwable ignored) {
        }
    }

    public static void setupWorld(World w) {
        rule(w, "doDaylightCycle", "false");
        rule(w, "advance_time", "false");
        rule(w, "doMobSpawning", "false");
        rule(w, "spawn_mobs", "false");
        rule(w, "doWeatherCycle", "false");
        rule(w, "advance_weather", "false");
        rule(w, "announceAdvancements", "false");
        rule(w, "show_advancement_messages", "false");
        rule(w, "showDeathMessages", "false");
        rule(w, "doInsomnia", "false");
        w.setTime(6000);
        w.setStorm(false);
        w.setThundering(false);
        w.setDifficulty(org.bukkit.Difficulty.NORMAL);
        w.setPVP(true);
        w.setAutoSave(false);
        w.setSpawnLocation(0, 66, 0);
    }

    // ---------- Oyuncu ----------
    public static void reset(Player p, GameMode gm) {
        p.setGameMode(gm);
        p.getInventory().clear();
        p.getInventory().setArmorContents(new ItemStack[4]);
        p.getInventory().setItemInOffHand(null);
        p.setItemOnCursor(null);
        for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(e.getType());
        p.setAllowFlight(gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR);
        p.setFlying(gm == GameMode.SPECTATOR);
        p.setHealth(20.0);
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setFireTicks(0);
        p.setFallDistance(0f);
        p.setExp(0f);
        p.setLevel(0);
        p.setGlowing(false);
        p.setInvulnerable(false);
    }

    // ---------- Eşya ----------
    public static ItemStack item(Material m, String name, List<String> lore, NamespacedKey key, String tag) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(c(name));
            if (lore != null) meta.setLore(c(lore));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            if (key != null && tag != null) meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, tag);
            it.setItemMeta(meta);
        }
        return it;
    }

    public static String tag(ItemStack it, NamespacedKey key) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    // ---------- Konum ----------
    public static String writeLoc(Location l) {
        return l.getWorld().getName() + ";" + l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw() + ";" + l.getPitch();
    }

    public static Location readLoc(String s) {
        if (s == null) return null;
        try {
            String[] a = s.split(";");
            World w = Bukkit.getWorld(a[0]);
            if (w == null) return null;
            return new Location(w, Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]),
                    Float.parseFloat(a[4]), Float.parseFloat(a[5]));
        } catch (Exception e) {
            return null;
        }
    }
}
