package me.skywars;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;

import java.util.ArrayList;
import java.util.List;

/** Geçici (otomatik üretilen) harita: orta ada + 6 ara ada + 12 dış ada. */
public final class TempMap {
    private TempMap() {}

    public static final int BASE_Y = 64;
    private static final int COUNT = 12;
    private static final double OUTER_R = 44;

    public static void applyDefaults(Arena a) {
        a.temp = true;
        a.min = 2;
        a.max = COUNT;
        a.midRadius = 28;
        a.borderSize = 150;
        a.scanRadius = 80;
        a.voidY = 30;
        a.centerX = 0.5;
        a.centerY = BASE_Y + 1;
        a.centerZ = 0.5;
        a.spawns.clear();
        a.spawns.addAll(spawns());
    }

    public static List<Arena.Pos> spawns() {
        List<Arena.Pos> l = new ArrayList<>();
        for (int i = 0; i < COUNT; i++) {
            double ang = 2 * Math.PI * i / COUNT;
            int x = (int) Math.round(Math.cos(ang) * OUTER_R);
            int z = (int) Math.round(Math.sin(ang) * OUTER_R);
            float yaw = (float) Math.toDegrees(Math.atan2(x, -z));
            l.add(new Arena.Pos(x + 0.5, BASE_Y + 1, z + 0.5, yaw, 0f));
        }
        return l;
    }

    public static void build(World w) {
        // Orta ada
        disc(w, 0, 0, 11, 12);
        for (int i = 0; i < 8; i++) {
            double a = 2 * Math.PI * i / 8;
            chest(w, (int) Math.round(Math.cos(a) * 7), (int) Math.round(Math.sin(a) * 7));
        }
        for (int i = 0; i < 4; i++) {
            double a = 2 * Math.PI * i / 4 + Math.PI / 4;
            chest(w, (int) Math.round(Math.cos(a) * 3), (int) Math.round(Math.sin(a) * 3));
        }
        // Ara adalar
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(i * 60 + 30);
            int x = (int) Math.round(Math.cos(a) * 24);
            int z = (int) Math.round(Math.sin(a) * 24);
            disc(w, x, z, 3.5, 5);
            chest(w, x, z);
        }
        // Dış (spawn) adalar
        for (int i = 0; i < COUNT; i++) {
            double a = 2 * Math.PI * i / COUNT;
            int x = (int) Math.round(Math.cos(a) * OUTER_R);
            int z = (int) Math.round(Math.sin(a) * OUTER_R);
            disc(w, x, z, 4.5, 6);
            chest(w, x - (int) Math.round(Math.cos(a) * 3), z - (int) Math.round(Math.sin(a) * 3));
            chest(w, x + (int) Math.round(-Math.sin(a) * 3), z + (int) Math.round(Math.cos(a) * 3));
        }
        w.setSpawnLocation(0, BASE_Y + 2, 0);
    }

    private static void disc(World w, int cx, int cz, double radius, int depth) {
        for (int d = 0; d < depth; d++) {
            double rad = radius * (1.0 - (double) d / depth);
            if (rad < 0.6) break;
            int r = (int) Math.ceil(rad);
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz <= rad * rad + 0.5) {
                        Material m = d == 0 ? Material.GRASS_BLOCK : (d <= 2 ? Material.DIRT : Material.STONE);
                        w.getBlockAt(cx + dx, BASE_Y - d, cz + dz).setType(m, false);
                    }
                }
            }
        }
    }

    private static void chest(World w, int x, int z) {
        Block b = w.getBlockAt(x, BASE_Y + 1, z);
        b.setType(Material.CHEST, false);
        BlockData data = b.getBlockData();
        if (data instanceof Directional dir) {
            BlockFace f;
            if (Math.abs(x) > Math.abs(z)) f = x > 0 ? BlockFace.WEST : BlockFace.EAST;
            else f = z > 0 ? BlockFace.NORTH : BlockFace.SOUTH;
            if (dir.getFaces().contains(f)) {
                dir.setFacing(f);
                b.setBlockData(dir, false);
            }
        }
    }
}
