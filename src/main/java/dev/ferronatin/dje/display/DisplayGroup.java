package dev.ferronatin.dje.display;

import dev.ferronatin.dje.DJEContext;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.inventory.ItemStack;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Vários displays que se movem como um objeto só (árvore, portão, lápide...).
 *
 * Todas as partes ficam na MESMA posição de entidade (a origem do grupo); a
 * forma de cada uma está na matriz local dela. Assim, girar ou mover o grupo é
 * só trocar a {@link Pose}: cada parte recebe {@code pose × local}, e o cliente
 * interpola tudo junto, sem nenhuma peça "escorregar".
 */
public final class DisplayGroup {

    /** Uma parte do grupo: a entidade e a forma dela em relação à origem. */
    public record Part(Display entity, Matrix4f local) {
        public Part {
            local = new Matrix4f(local);
        }
    }

    private final DJEContext ctx;
    private Location origin;
    private final List<Part> parts = new ArrayList<>();
    private Pose pose = Pose.identity();
    private List<BlockState> capturedBlocks = List.of();
    private boolean removed;
    /** Tick a partir do qual o cliente já conhece todas as partes (pode animar). */
    private int readyTick;

    public DisplayGroup(DJEContext ctx, Location origin) {
        this.ctx = ctx;
        this.origin = origin.clone();
        this.origin.setYaw(0);
        this.origin.setPitch(0);
    }

    // ------------------------------------------------------------------ partes

    /** Adiciona um display já criado NA ORIGEM do grupo. */
    public DisplayGroup add(Display entity, Matrix4f local) {
        parts.add(new Part(entity, local));
        Transforms.apply(entity, pose.toMatrix().mul(local), 0);
        // o cliente precisa receber a entidade antes de uma interpolação; senão pula direto pro fim
        readyTick = org.bukkit.Bukkit.getCurrentTick() + 2;
        return this;
    }

    public DisplayGroup block(BlockData data, Matrix4f local) {
        return add(ctx.block(origin, data, DisplayOptions.of()), local);
    }

    public DisplayGroup block(BlockData data, Matrix4f local, DisplayOptions options) {
        return add(ctx.block(origin, data, options), local);
    }

    public DisplayGroup item(ItemStack item, Matrix4f local) {
        return add(ctx.item(origin, item, DisplayOptions.of()), local);
    }

    public DisplayGroup text(Component text, Matrix4f local) {
        return add(ctx.text(origin, text, DisplayOptions.of()), local);
    }

    /** Pixel de cor de w x h blocos com canto em (x, y, z) no plano XY. */
    public DisplayGroup pixel(Color color, float x, float y, float z, float w, float h) {
        return add(ctx.pixel(origin, color, DisplayOptions.of()), Transforms.pixel(x, y, z, w, h));
    }

    public List<Part> parts() {
        return Collections.unmodifiableList(parts);
    }

    public List<Display> entities() {
        List<Display> list = new ArrayList<>(parts.size());
        for (Part p : parts) list.add(p.entity());
        return list;
    }

    public int size() {
        return parts.size();
    }

    public Location origin() {
        return origin.clone();
    }

    public DJEContext context() {
        return ctx;
    }

    /** True quando já dá para animar sem o cliente pular a interpolação. */
    public boolean isReady() {
        return org.bukkit.Bukkit.getCurrentTick() >= readyTick;
    }

    public boolean isRemoved() {
        return removed;
    }

    /** True se alguma parte ainda existe no mundo. */
    public boolean isValid() {
        if (removed) return false;
        for (Part p : parts) if (p.entity().isValid()) return true;
        return false;
    }

    // ----------------------------------------------------------------- pontos

    /** Onde um ponto do grupo (coordenadas locais) está no mundo, com a pose atual. */
    public Location worldPoint(org.joml.Vector3f local) {
        org.joml.Vector3f v = pose.toMatrix().transformPosition(new org.joml.Vector3f(local));
        return origin.clone().add(v.x, v.y, v.z);
    }

    /**
     * Centro de uma parte no mundo, com a pose atual. Para blocos capturados é o
     * lugar onde o bloco "caiu" (útil para dropar itens ou recolocar blocos).
     */
    public Location partCenter(Part part) {
        org.joml.Vector3f c = part.local().transformPosition(new org.joml.Vector3f(0.5f, 0.5f, 0.5f));
        return worldPoint(c);
    }

    // -------------------------------------------------------------- movimento

    public Pose pose() {
        return pose;
    }

    /** Troca a pose do grupo, com interpolação nativa de {@code ticks}. */
    public void pose(Pose pose, int ticks) {
        this.pose = pose;
        Matrix4f m = pose.toMatrix();
        for (Part p : parts) {
            if (p.entity().isValid()) Transforms.apply(p.entity(), new Matrix4f(m).mul(p.local()), ticks);
        }
    }

    /** Leva o grupo inteiro para outro lugar (liso se {@code ticks} > 0). */
    public void teleport(Location to, int ticks) {
        Location target = to.clone();
        target.setYaw(0);
        target.setPitch(0);
        this.origin = target;
        for (Part p : parts) {
            Display d = p.entity();
            if (!d.isValid()) continue;
            d.setTeleportDuration(Math.max(0, Math.min(59, ticks)));
            d.teleport(target);
        }
    }

    /** Remove todas as partes. Não devolve blocos capturados (veja {@link #restoreBlocks()}). */
    public void remove() {
        removed = true;
        for (Part p : parts) p.entity().remove();
        parts.clear();
    }

    // ------------------------------------------------------ blocos capturados

    /** Blocos originais guardados por {@link BlockCapture} (se foram tirados do mundo). */
    public List<BlockState> capturedBlocks() {
        return capturedBlocks;
    }

    public void capturedBlocks(List<BlockState> states) {
        this.capturedBlocks = List.copyOf(states);
    }

    /** Coloca de volta no mundo os blocos que a captura tirou. */
    public void restoreBlocks() {
        for (BlockState s : capturedBlocks) s.update(true, false);
        capturedBlocks = List.of();
    }
}
