package me.skywars;

import org.bukkit.NamespacedKey;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.logging.Logger;

/** "MADDE miktar ağırlık ench=... effect=... name=... slot=..." satırını eşyaya çevirir. */
public final class ItemSpec {
    public Material material;
    public int min = 1, max = 1, weight = 1;
    public String name;
    public String slot;
    public final Map<Enchantment, Integer> enchants = new LinkedHashMap<>();
    public PotionEffect effect;

    public static ItemSpec parse(String line, boolean weighted, Logger log) {
        try {
            String[] t = line.trim().split("\\s+");
            ItemSpec s = new ItemSpec();
            s.material = Material.matchMaterial(t[0]);
            if (s.material == null) throw new IllegalArgumentException("Bilinmeyen madde: " + t[0]);
            int idx = 1;
            if (t.length > idx && !t[idx].contains("=")) {
                String a = t[idx++];
                if (a.contains("-")) {
                    String[] r = a.split("-");
                    s.min = Integer.parseInt(r[0]);
                    s.max = Integer.parseInt(r[1]);
                } else {
                    s.min = s.max = Integer.parseInt(a);
                }
            }
            if (s.max < s.min) s.max = s.min;
            if (weighted && t.length > idx && !t[idx].contains("=")) s.weight = Math.max(1, Integer.parseInt(t[idx++]));
            for (; idx < t.length; idx++) {
                String[] kv = t[idx].split("=", 2);
                if (kv.length < 2) continue;
                switch (kv[0].toLowerCase()) {
                    case "ench" -> {
                        for (String e : kv[1].split(",")) {
                            String[] p = e.split(":");
                            Enchantment en = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(p[0].toLowerCase()));
                            if (en != null) s.enchants.put(en, p.length > 1 ? Integer.parseInt(p[1]) : 1);
                            else log.warning("Bilinmeyen büyü: " + p[0]);
                        }
                    }
                    case "effect" -> {
                        String[] p = kv[1].split(":");
                        PotionEffectType type = Registry.EFFECT.get(NamespacedKey.minecraft(p[0].toLowerCase()));
                        if (type != null) {
                            int sec = p.length > 1 ? Integer.parseInt(p[1]) : 30;
                            int amp = p.length > 2 ? Integer.parseInt(p[2]) : 0;
                            s.effect = new PotionEffect(type, sec * 20, amp);
                        } else log.warning("Bilinmeyen efekt: " + p[0]);
                    }
                    case "name" -> s.name = kv[1].replace('_', ' ');
                    case "slot" -> s.slot = kv[1].toLowerCase();
                    default -> { }
                }
            }
            return s;
        } catch (Exception ex) {
            log.warning("Geçersiz eşya satırı '" + line + "': " + ex.getMessage());
            return null;
        }
    }

    public ItemStack create(Random r) {
        int amt = min == max ? min : min + r.nextInt(max - min + 1);
        ItemStack it = new ItemStack(material, Math.max(1, Math.min(amt, material.getMaxStackSize())));
        for (Map.Entry<Enchantment, Integer> e : enchants.entrySet()) it.addUnsafeEnchantment(e.getKey(), e.getValue());
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            if (name != null) meta.setDisplayName(Util.c(name));
            if (effect != null && meta instanceof PotionMeta pm) pm.addCustomEffect(effect, true);
            it.setItemMeta(meta);
        }
        return it;
    }
}
