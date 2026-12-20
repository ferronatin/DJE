package dev.ferronatin.dje;

import dev.ferronatin.dje.anim.Animation;
import dev.ferronatin.dje.anim.Animator;
import dev.ferronatin.dje.anim.Easing;
import dev.ferronatin.dje.anim.PoseTween;
import dev.ferronatin.dje.anim.Timeline;
import dev.ferronatin.dje.bedrock.Bedrock;
import dev.ferronatin.dje.block.TempBlocks;
import dev.ferronatin.dje.camera.CameraPath;
import dev.ferronatin.dje.camera.Cinematics;
import dev.ferronatin.dje.display.BlockCapture;
import dev.ferronatin.dje.display.DisplayGroup;
import dev.ferronatin.dje.display.DisplayOptions;
import dev.ferronatin.dje.display.Pose;
import dev.ferronatin.dje.display.Transforms;
import dev.ferronatin.dje.interact.Hitbox;
import dev.ferronatin.dje.interact.HitboxRegistry;
import dev.ferronatin.dje.util.Keys;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * O DJE do ponto de vista de UM plugin. Pegue com {@link DJE#of(Plugin)}.
 *
 * Tudo que passa por aqui fica "no nome" do seu plugin e é desfeito quando ele
 * desliga: entidades não persistentes, animações, áreas clicáveis, tarefas,
 * cinemáticas e blocos temporários.
 */
public final class DJEContext {

    private final DJEPlugin dje;
    private final Plugin owner;
    private final String name;
    private final Animator animator;
    private final Set<UUID> entities = ConcurrentHashMap.newKeySet();
    private final List<Hitbox> hitboxes = new ArrayList<>();
    private final List<BukkitTask> tasks = new ArrayList<>();
    private boolean closed;

    DJEContext(DJEPlugin dje, Plugin owner) {
        this.dje = dje;
        this.owner = owner;
        this.name = owner.getName();
        this.animator = new Animator(owner);
    }

    public Plugin owner() { return owner; }
    public String name() { return name; }
    public boolean isClosed() { return closed; }

    // ================================================================ displays

    public BlockDisplay block(Location at, BlockData data, DisplayOptions options) {
        return spawn(at, BlockDisplay.class, options, d -> d.setBlock(data));
    }

    public ItemDisplay item(Location at, ItemStack item, DisplayOptions options) {
        return spawn(at, ItemDisplay.class, options, d -> d.setItemStack(item));
    }

    public TextDisplay text(Location at, Component text, DisplayOptions options) {
        return spawn(at, TextDisplay.class, options, d -> d.text(text));
    }

    /**
     * Pixel de cor: um text display " " só com fundo. Por padrão é um quadrado
     * de 1x1 bloco ({@link Transforms#pixelUnit()}); passe outra matriz nas opções.
     * No Bedrock, o motor DBE desenha esses pixels sem deformar.
     */
    public TextDisplay pixel(Location at, Color argb, DisplayOptions options) {
        DisplayOptions o = options == null ? DisplayOptions.of() : options;
        return spawn(at, TextDisplay.class, o, d -> {
            d.text(Component.text(" "));
            d.setBackgroundColor(argb);
            d.setDefaultBackground(false);
            d.setShadowed(false);
            d.setSeeThrough(false);
            d.setLineWidth(200);
            if (o.matrixOrNull() == null) d.setTransformationMatrix(Transforms.pixelUnit());
        });
    }

    /** Cria qualquer tipo de display com as opções e uma configuração extra. */
    public <T extends Display> T spawn(Location at, Class<T> type, DisplayOptions options, Consumer<T> setup) {
        ensureOpen();
        DisplayOptions o = options == null ? DisplayOptions.of() : options;
        T e = at.getWorld().spawn(at, type, d -> {
            Keys.mark(d, name);
            o.applyTo(d);
            if (setup != null) setup.accept(d);
        });
        if (!o.isPersistent()) entities.add(e.getUniqueId());
        return e;
    }

    /** Passa a cuidar de uma entidade criada por fora (ela some quando o plugin desliga). */
    public <T extends Entity> T track(T entity) {
        Keys.mark(entity, name);
        entities.add(entity.getUniqueId());
        return entity;
    }

    // ================================================================== grupos

    /** Grupo vazio na origem; adicione partes com {@code block/item/pixel/add}. */
    public DisplayGroup group(Location origin) {
        ensureOpen();
        return new DisplayGroup(this, origin);
    }

    /** Copia blocos do mundo para um grupo (veja {@link BlockCapture}). */
    public DisplayGroup capture(Collection<Block> blocks, Location origin, boolean removeOriginals) {
        return BlockCapture.capture(this, blocks, origin, removeOriginals, DisplayOptions.of());
    }

    public DisplayGroup capture(Collection<Block> blocks, Location origin, boolean removeOriginals, DisplayOptions options) {
        return BlockCapture.capture(this, blocks, origin, removeOriginals, options);
    }

    // =============================================================== animação

    /** Anima um grupo da pose atual até {@code target}. */
    public Animator.Handle animate(DisplayGroup group, Pose target, int ticks, Easing easing) {
        ensureOpen();
        return animator.play(new PoseTween(group, target, ticks, easing, dje.animationStep()));
    }

    /** Toca uma animação sua. */
    public Animator.Handle play(Animation animation) {
        ensureOpen();
        return animator.play(animation);
    }

    /** Sequência de passos (animações, esperas, ações). Chame {@code play()} no fim. */
    public Timeline timeline() {
        ensureOpen();
        return new Timeline(animator, dje.animationStep());
    }

    public Animator animator() { return animator; }

    // ============================================================== modelos

    /** Lê um .bbmodel do Blockbench e converte em peças (veja {@link dev.ferronatin.dje.model.BakeOptions}). */
    public dev.ferronatin.dje.model.BakedModel loadModel(java.io.File file, dev.ferronatin.dje.model.BakeOptions options) throws java.io.IOException {
        return dev.ferronatin.dje.model.ModelBaker.bake(dev.ferronatin.dje.model.BBModel.load(file), options);
    }

    /** Lê um .bbmodel de dentro do jar do seu plugin (ex.: "modelos/presente.bbmodel"). */
    public dev.ferronatin.dje.model.BakedModel loadModel(String resource, dev.ferronatin.dje.model.BakeOptions options) throws java.io.IOException {
        try (java.io.InputStream in = owner.getResource(resource)) {
            if (in == null) throw new java.io.FileNotFoundException(resource);
            return dev.ferronatin.dje.model.ModelBaker.bake(dev.ferronatin.dje.model.BBModel.load(in, resource), options);
        }
    }

    /**
     * Coloca um modelo no mundo, criando {@code perTick} peças por tick (0 = tudo de uma vez).
     * {@code onReady} roda quando todas as peças existem (pode ser null).
     */
    public dev.ferronatin.dje.model.ModelInstance spawnModel(dev.ferronatin.dje.model.BakedModel model, Location at, int perTick,
                                                             java.util.function.Consumer<dev.ferronatin.dje.model.ModelInstance> onReady) {
        ensureOpen();
        return dev.ferronatin.dje.model.ModelInstance.spawn(this, model, at, perTick, onReady);
    }

    // ================================================================ cliques

    /** Área clicável invisível com o centro da base em {@code at}. */
    public Hitbox hitbox(Location at, float width, float height) {
        ensureOpen();
        Interaction e = at.getWorld().spawn(at, Interaction.class, i -> {
            i.setPersistent(false);
            i.setInteractionWidth(width);
            i.setInteractionHeight(height);
            i.setResponsive(true);
            Keys.mark(i, name);
        });
        entities.add(e.getUniqueId());
        Hitbox h = new Hitbox(e);
        HitboxRegistry.register(h);
        hitboxes.add(h);
        return h;
    }

    // ======================================================= blocos temporários

    /** Troca o bloco por {@code temporary} e devolve o original depois de {@code ticks}. */
    public void tempBlock(Block block, BlockData temporary, long ticks, Consumer<Block> onRestore) {
        ensureOpen();
        dje.tempBlocks().set(name, block, temporary, ticks, onRestore);
    }

    /** Igual, informando o bloco original (ex.: o minério que acabou de ser quebrado). */
    public void tempBlock(Block block, BlockData temporary, BlockData original, long ticks, Consumer<Block> onRestore) {
        ensureOpen();
        dje.tempBlocks().set(name, block, temporary, original, ticks, onRestore);
    }

    public TempBlocks tempBlocks() { return dje.tempBlocks(); }

    // ================================================================= câmera

    /** Passeia a câmera do jogador pelo trajeto. {@code onEnd} roda quando termina. */
    public Cinematics.Session cinematic(Player player, CameraPath path, int ticks, Easing easing, Runnable onEnd) {
        ensureOpen();
        return dje.cinematics().play(name, player, path, ticks, easing, onEnd);
    }

    public boolean isWatching(Player player) { return dje.cinematics().isWatching(player); }

    // ================================================================ Bedrock

    public Bedrock bedrock() { return dje.bedrock(); }

    public boolean isBedrock(Player player) { return dje.bedrock().isBedrock(player); }

    // ================================================================ tarefas

    /** Tarefa que é cancelada sozinha quando o plugin desliga. */
    public BukkitTask later(long ticks, Runnable r) {
        ensureOpen();
        BukkitTask t = Bukkit.getScheduler().runTaskLater(owner, r, ticks);
        tasks.add(t);
        return t;
    }

    public BukkitTask timer(long delay, long period, Runnable r) {
        ensureOpen();
        BukkitTask t = Bukkit.getScheduler().runTaskTimer(owner, r, delay, period);
        tasks.add(t);
        return t;
    }

    // ================================================================== limpeza

    /** Quantas entidades vivas este plugin tem pelo DJE. */
    public int entityCount() {
        entities.removeIf(id -> {
            Entity e = Bukkit.getEntity(id);
            return e == null || !e.isValid();
        });
        return entities.size();
    }

    public int hitboxCount() {
        hitboxes.removeIf(h -> !h.isValid());
        return hitboxes.size();
    }

    /** Desfaz tudo do plugin. Chamado sozinho quando ele desliga. */
    void close() {
        if (closed) return;
        closed = true;
        animator.cancelAll();
        for (BukkitTask t : tasks) t.cancel();
        tasks.clear();
        dje.cinematics().stopAll(name);
        dje.tempBlocks().restoreAll(name);
        for (Hitbox h : hitboxes) HitboxRegistry.unregister(h);
        hitboxes.clear();
        for (UUID id : entities) {
            Entity e = Bukkit.getEntity(id);
            if (e != null) e.remove();
        }
        entities.clear();
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("O contexto DJE de " + name + " já foi fechado (plugin desligado)");
    }
}
