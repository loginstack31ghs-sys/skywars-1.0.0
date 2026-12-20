package me.skywars;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.Inventory;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class LootManager {
    private static class Tier {
        int min, max, total;
        final List<ItemSpec> items = new ArrayList<>();
    }

    private final SkyWarsPlugin plugin;
    private final Map<String, Tier> tiers = new HashMap<>();
    private final Random rnd = new Random();

    public LootManager(SkyWarsPlugin plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        tiers.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "loot.yml"));
        for (String key : y.getKeys(false)) {
            ConfigurationSection s = y.getConfigurationSection(key);
            if (s == null) continue;
            Tier t = new Tier();
            t.min = s.getInt("min-items", 6);
            t.max = Math.max(t.min, s.getInt("max-items", 9));
            for (String line : s.getStringList("items")) {
                ItemSpec sp = ItemSpec.parse(line, true, plugin.getLogger());
                if (sp != null) {
                    t.items.add(sp);
                    t.total += sp.weight;
                }
            }
            tiers.put(key.toLowerCase(), t);
        }
    }

    public void fill(Inventory inv, String tier) {
        Tier t = tiers.get(tier);
        if (t == null || t.items.isEmpty()) return;
        inv.clear();
        int count = Math.min(inv.getSize(), t.min + rnd.nextInt(t.max - t.min + 1));
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < inv.getSize(); i++) slots.add(i);
        Collections.shuffle(slots, rnd);
        for (int i = 0; i < count; i++) inv.setItem(slots.get(i), pick(t).create(rnd));
    }

    private ItemSpec pick(Tier t) {
        int r = rnd.nextInt(t.total);
        for (ItemSpec sp : t.items) {
            r -= sp.weight;
            if (r < 0) return sp;
        }
        return t.items.get(0);
    }
}
