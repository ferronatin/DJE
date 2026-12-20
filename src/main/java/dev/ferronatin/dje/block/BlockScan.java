package dev.ferronatin.dje.block;

import org.bukkit.block.Block;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Predicate;

/** Busca de blocos conectados (árvores, veios de minério, portões). */
public final class BlockScan {

    private BlockScan() {
    }

    /**
     * Blocos ligados a {@code start} que passam no filtro, até {@code max}.
     *
     * @param diagonal considera os 26 vizinhos (árvores com galhos tortos) em vez dos 6 de face
     */
    public static Set<Block> connected(Block start, Predicate<Block> filter, int max, boolean diagonal) {
        Set<Block> found = new LinkedHashSet<>();
        if (!filter.test(start)) return found;
        ArrayDeque<Block> queue = new ArrayDeque<>();
        queue.add(start);
        found.add(start);
        while (!queue.isEmpty() && found.size() < max) {
            Block b = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        int manhattan = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                        if (manhattan == 0 || (!diagonal && manhattan > 1)) continue;
                        Block n = b.getRelative(dx, dy, dz);
                        if (found.contains(n) || !filter.test(n)) continue;
                        found.add(n);
                        queue.add(n);
                        if (found.size() >= max) return found;
                    }
                }
            }
        }
        return found;
    }

    /** Todos os blocos de uma caixa entre dois cantos (inclusive) que passam no filtro. */
    public static Set<Block> box(Block a, Block b, Predicate<Block> filter) {
        Set<Block> out = new LinkedHashSet<>();
        if (!a.getWorld().equals(b.getWorld())) return out;
        int x1 = Math.min(a.getX(), b.getX()), x2 = Math.max(a.getX(), b.getX());
        int y1 = Math.min(a.getY(), b.getY()), y2 = Math.max(a.getY(), b.getY());
        int z1 = Math.min(a.getZ(), b.getZ()), z2 = Math.max(a.getZ(), b.getZ());
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++) {
                    Block blk = a.getWorld().getBlockAt(x, y, z);
                    if (filter.test(blk)) out.add(blk);
                }
        return out;
    }
}
