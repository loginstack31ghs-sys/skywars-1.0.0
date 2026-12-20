package me.skywars;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public final class Menus {
    private Menus() {}

    public static class Holder implements InventoryHolder {
        public final String type;
        public Inventory inv;

        public Holder(String type) {
            this.type = type;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    public static void openArenas(SkyWarsPlugin pl, Player p) {
        List<Arena> list = new ArrayList<>(pl.arenas.all());
        int rows = Math.min(6, Math.max(3, (list.size() + 8) / 9 + 1));
        Holder h = new Holder("arenas");
        Inventory inv = Bukkit.createInventory(h, rows * 9, Util.c("&8SkyWars - Arena Seç"));
        h.inv = inv;
        int slot = 0;
        for (Arena a : list) {
            if (slot >= (rows - 1) * 9) break;
            inv.setItem(slot++, arenaItem(pl, a));
        }
        inv.setItem(rows * 9 - 5, Util.item(Material.ENDER_EYE, "&a&lHızlı Katıl",
                List.of("&7Sana en uygun arenayı bulur."), pl.keyItem, "quick"));
        p.openInventory(inv);
    }

    private static ItemStack arenaItem(SkyWarsPlugin pl, Arena a) {
        Arena.State s = a.getState();
        Material m = switch (s) {
            case WAITING -> Material.LIME_CONCRETE;
            case STARTING -> Material.YELLOW_CONCRETE;
            case ACTIVE -> Material.RED_CONCRETE;
            default -> Material.GRAY_CONCRETE;
        };
        List<String> lore = new ArrayList<>();
        lore.add("&7Durum: " + s.label);
        lore.add("&7Oyuncu: &f" + a.alivePlayers() + "&7/&f" + a.effectiveMax());
        lore.add("&7Harita: &f" + a.map);
        lore.add("");
        if (s == Arena.State.WAITING || s == Arena.State.STARTING) lore.add("&eTıkla ve katıl!");
        else if (s == Arena.State.ACTIVE || s == Arena.State.ENDING) lore.add("&eTıkla ve izle!");
        else lore.add("&cŞu an katılınamaz.");
        ItemStack it = Util.item(m, "&a&l" + a.name, lore, pl.keyArena, a.name);
        it.setAmount(Math.max(1, Math.min(64, a.alivePlayers())));
        return it;
    }

    public static void openKits(SkyWarsPlugin pl, Player p) {
        List<KitManager.Kit> list = new ArrayList<>(pl.kits.all());
        int rows = Math.min(6, Math.max(3, (list.size() + 8) / 9 + 1));
        Holder h = new Holder("kits");
        Inventory inv = Bukkit.createInventory(h, rows * 9, Util.c("&8SkyWars - Kit Seç"));
        h.inv = inv;
        KitManager.Kit sel = pl.kits.selected(p);
        int slot = 0;
        for (KitManager.Kit k : list) {
            if (slot >= rows * 9) break;
            List<String> lore = new ArrayList<>(k.desc);
            lore.add("");
            boolean ok = pl.kits.canUse(p, k);
            boolean selected = sel != null && sel.id.equals(k.id);
            lore.add(!ok ? "&cKilitli (izin yok)" : selected ? "&a&lSEÇİLİ" : "&eSeçmek için tıkla");
            ItemStack it = Util.item(k.icon, k.name, lore, pl.keyKit, k.id);
            if (selected) {
                ItemMeta meta = it.getItemMeta();
                if (meta != null) {
                    meta.setEnchantmentGlintOverride(true);
                    it.setItemMeta(meta);
                }
            }
            inv.setItem(slot++, it);
        }
        p.openInventory(inv);
    }

    public static void click(SkyWarsPlugin pl, Player p, Holder h, ItemStack it) {
        if (h.type.equals("arenas")) {
            String tag = Util.tag(it, pl.keyItem);
            if ("quick".equals(tag)) {
                p.closeInventory();
                pl.arenas.quickJoin(p);
                return;
            }
            String an = Util.tag(it, pl.keyArena);
            if (an == null) return;
            Arena a = pl.arenas.get(an);
            if (a == null) return;
            p.closeInventory();
            if (a.getState() == Arena.State.ACTIVE || a.getState() == Arena.State.ENDING) a.spectate(p);
            else a.join(p);
        } else if (h.type.equals("kits")) {
            String id = Util.tag(it, pl.keyKit);
            if (id == null) return;
            KitManager.Kit k = pl.kits.get(id);
            if (k == null) return;
            if (!pl.kits.canUse(p, k)) {
                pl.send(p, "&cBu kiti kullanma iznin yok!");
                return;
            }
            pl.stats.get(p).kit = k.id;
            pl.send(p, "&7Kit seçildi: " + k.name);
            openKits(pl, p);
        }
    }
}
