package dev.ferronatin.dje.display;

import dev.ferronatin.dje.DJEContext;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Transforma blocos do mundo em um {@link DisplayGroup}: cada bloco vira um
 * BlockDisplay idêntico, na mesma posição. É a base da árvore que cai, do
 * portão que abre e de qualquer construção que precise se mexer.
 */
public final class BlockCapture {

    private BlockCapture() {
    }

    /**
     * @param origin          origem do grupo (pivôs e poses usam coordenadas relativas a ela)
     * @param removeOriginals tira os blocos do mundo (sem física) e guarda o estado
     *                        para {@link DisplayGroup#restoreBlocks()}
     */
    public static DisplayGroup capture(DJEContext ctx, Collection<Block> blocks, Location origin,
                                       boolean removeOriginals, DisplayOptions options) {
        DisplayGroup group = new DisplayGroup(ctx, origin);
        List<BlockState> states = new ArrayList<>();
        double ox = origin.getX(), oy = origin.getY(), oz = origin.getZ();
        for (Block b : blocks) {
            if (b.getType().isAir()) continue;
            Matrix4f local = new Matrix4f().translate((float) (b.getX() - ox), (float) (b.getY() - oy), (float) (b.getZ() - oz));
            group.add(ctx.block(group.origin(), b.getBlockData(), options), local);
            if (removeOriginals) {
                states.add(b.getState());
                b.setType(Material.AIR, false);
            }
        }
        group.capturedBlocks(states);
        return group;
    }
}
