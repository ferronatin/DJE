package dev.ferronatin.dje.model;

import org.bukkit.Material;

import java.util.LinkedHashMap;
import java.util.Map;

/** Blocos de cor lisa e a cor média de cada um, para o modo BLOCOS. */
final class BlockPalette {

    private static final Map<Material, int[]> COLORS = new LinkedHashMap<>();

    private static void add(Material m, int r, int g, int b) {
        COLORS.put(m, new int[]{r, g, b});
    }

    static {
        add(Material.WHITE_CONCRETE, 207, 213, 214);
        add(Material.ORANGE_CONCRETE, 224, 97, 0);
        add(Material.MAGENTA_CONCRETE, 169, 48, 159);
        add(Material.LIGHT_BLUE_CONCRETE, 35, 137, 198);
        add(Material.YELLOW_CONCRETE, 240, 175, 21);
        add(Material.LIME_CONCRETE, 94, 168, 24);
        add(Material.PINK_CONCRETE, 213, 101, 142);
        add(Material.GRAY_CONCRETE, 54, 57, 61);
        add(Material.LIGHT_GRAY_CONCRETE, 125, 125, 115);
        add(Material.CYAN_CONCRETE, 21, 119, 136);
        add(Material.PURPLE_CONCRETE, 100, 31, 156);
        add(Material.BLUE_CONCRETE, 44, 46, 143);
        add(Material.BROWN_CONCRETE, 96, 59, 31);
        add(Material.GREEN_CONCRETE, 73, 91, 36);
        add(Material.RED_CONCRETE, 142, 32, 32);
        add(Material.BLACK_CONCRETE, 8, 10, 15);
        add(Material.WHITE_TERRACOTTA, 209, 178, 161);
        add(Material.ORANGE_TERRACOTTA, 161, 83, 37);
        add(Material.MAGENTA_TERRACOTTA, 149, 88, 108);
        add(Material.LIGHT_BLUE_TERRACOTTA, 113, 108, 137);
        add(Material.YELLOW_TERRACOTTA, 186, 133, 35);
        add(Material.LIME_TERRACOTTA, 103, 117, 52);
        add(Material.PINK_TERRACOTTA, 161, 78, 78);
        add(Material.GRAY_TERRACOTTA, 57, 42, 35);
        add(Material.LIGHT_GRAY_TERRACOTTA, 135, 106, 97);
        add(Material.CYAN_TERRACOTTA, 86, 91, 91);
        add(Material.PURPLE_TERRACOTTA, 118, 70, 86);
        add(Material.BLUE_TERRACOTTA, 74, 59, 91);
        add(Material.BROWN_TERRACOTTA, 77, 51, 35);
        add(Material.GREEN_TERRACOTTA, 76, 83, 42);
        add(Material.RED_TERRACOTTA, 143, 61, 46);
        add(Material.BLACK_TERRACOTTA, 37, 22, 16);
        add(Material.TERRACOTTA, 152, 94, 67);
        add(Material.QUARTZ_BLOCK, 235, 229, 222);
        add(Material.SNOW_BLOCK, 249, 254, 254);
        add(Material.GOLD_BLOCK, 246, 208, 61);
        add(Material.IRON_BLOCK, 220, 220, 220);
        add(Material.OAK_PLANKS, 162, 130, 78);
        add(Material.SPRUCE_PLANKS, 114, 84, 48);
        add(Material.DARK_OAK_PLANKS, 66, 43, 20);
        add(Material.BIRCH_PLANKS, 192, 175, 121);
        add(Material.REDSTONE_BLOCK, 175, 24, 5);
        add(Material.EMERALD_BLOCK, 42, 203, 87);
        add(Material.DIAMOND_BLOCK, 98, 237, 228);
        add(Material.LAPIS_BLOCK, 31, 67, 140);
        add(Material.COPPER_BLOCK, 192, 107, 79);
        add(Material.PACKED_ICE, 141, 180, 250);
    }

    private BlockPalette() {
    }

    static Material nearest(int r, int g, int b) {
        Material best = Material.WHITE_CONCRETE;
        double bestD = Double.MAX_VALUE;
        for (Map.Entry<Material, int[]> e : COLORS.entrySet()) {
            int[] c = e.getValue();
            // distância "redmean": barata e bem melhor que RGB puro para o olho
            double rm = (r + c[0]) / 2.0;
            double dr = r - c[0], dg = g - c[1], db = b - c[2];
            double d = (2 + rm / 256) * dr * dr + 4 * dg * dg + (2 + (255 - rm) / 256) * db * db;
            if (d < bestD) { bestD = d; best = e.getKey(); }
        }
        return best;
    }
}
