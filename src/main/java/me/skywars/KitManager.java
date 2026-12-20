package me.skywars;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class KitManager {
    public static class Kit {
        public String id, name, permission;
        public Material icon;
        public List<String> desc = new ArrayList<>();
        public List<ItemSpec> items = new ArrayList<>();
    }

    private final SkyWarsPlugin plugin;
    private final Map<String, Kit> kits = new LinkedHashMap<>();
    private final Random rnd = new Random();

    public KitManager(SkyWarsPlugin plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        kits.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "kits.yml"));
        ConfigurationSection root = y.getConfigurationSection("kits");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            Kit k = new Kit();
            k.id = id.toLowerCase();
            k.name = s.getString("name", id);
            k.permission = s.getString("permission", "");
            k.icon = Material.matchMaterial(s.getString("icon", "STONE_SWORD"));
            if (k.icon == null) k.icon = Material.STONE_SWORD;
            k.desc = s.getStringList("description");
            for (String line : s.getStringList("items")) {
                ItemSpec sp = ItemSpec.parse(line, false, plugin.getLogger());
                if (sp != null) k.items.add(sp);
            }
            kits.put(k.id, k);
        }
    }

    public Collection<Kit> all() {
        return kits.values();
    }

    public Kit get(String id) {
        return id == null ? null : kits.get(id.toLowerCase());
    }

    public Kit defaultKit() {
        return kits.isEmpty() ? null : kits.values().iterator().next();
    }

    public Kit selected(Player p) {
        Kit k = get(plugin.stats.get(p).kit);
        return k != null ? k : defaultKit();
    }

    public boolean canUse(Player p, Kit k) {
        return k.permission == null || k.permission.isEmpty() || p.hasPermission(k.permission) || p.hasPermission("skywars.admin");
    }

    public void apply(Player p) {
        Kit k = selected(p);
        if (k == null) return;
        if (!canUse(p, k)) k = defaultKit();
        for (ItemSpec sp : k.items) {
            ItemStack it = sp.create(rnd);
            String slot = sp.slot == null ? "" : sp.slot;
            switch (slot) {
                case "head", "helmet" -> p.getInventory().setHelmet(it);
                case "chest", "chestplate" -> p.getInventory().setChestplate(it);
                case "legs", "leggings" -> p.getInventory().setLeggings(it);
                case "feet", "boots" -> p.getInventory().setBoots(it);
                case "offhand" -> p.getInventory().setItemInOffHand(it);
                default -> p.getInventory().addItem(it);
            }
        }
    }
}
