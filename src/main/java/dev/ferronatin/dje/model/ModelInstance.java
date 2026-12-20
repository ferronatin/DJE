package dev.ferronatin.dje.model;

import dev.ferronatin.dje.DJEContext;
import dev.ferronatin.dje.anim.Animation;
import dev.ferronatin.dje.anim.Animator;
import dev.ferronatin.dje.display.DisplayOptions;
import dev.ferronatin.dje.display.Pose;
import dev.ferronatin.dje.display.Transforms;
import io.papermc.paper.entity.TeleportFlag;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import net.kyori.adventure.text.Component;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Uma cópia de um {@link BakedModel} no mundo.
 *
 * As peças andam montadas em ItemDisplays invisíveis (os "veículos", até 64 peças cada: o jogo procura
 * cada passageiro numa lista, e listas enormes ficam lentas). Mover o modelo é mover só os veículos
 * ({@link #moveTo}): o jogo leva as peças junto, liso, sem mandar um pacote por peça.
 * Animações do Blockbench ({@link #play}) e poses ({@link #pose}, {@link #posePart}) mexem nas matrizes.
 */
public final class ModelInstance {

    private static final class Entry {
        Display entity;
        final BakedModel.Part part;   // null = peça extra
        final Matrix4f extraLocal;    // peça extra: matriz em blocos, relativa à origem
        String selection;
        Matrix4f last;

        Entry(BakedModel.Part part, Matrix4f extraLocal) {
            this.part = part;
            this.extraLocal = extraLocal;
        }
    }

    private final DJEContext ctx;
    private final BakedModel model;
    /** Peças por veículo. O jogo acha a posição de cada passageiro com indexOf: custo cresce ao quadrado. */
    private static final int PER_VEHICLE = 64;

    private final ItemDisplay vehicle;
    private final List<ItemDisplay> vehicles = new ArrayList<>();
    private int mounted;
    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, Predicate<Entry>> selections = new LinkedHashMap<>();
    private final Map<String, Pose> selectionPoses = new HashMap<>();
    private Pose root = Pose.identity();
    private Matrix4f[] boneWorld;
    private boolean removed;
    private boolean ready;
    private Runnable onReady;

    // animação
    private BBModel.Animation anim;
    private boolean loop;
    private float time;
    private int step = 2;
    private int counter;
    private Animator.Handle ticker;

    private ModelInstance(DJEContext ctx, BakedModel model, Location at) {
        this.ctx = ctx;
        this.model = model;
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        this.vehicle = ctx.spawn(l, ItemDisplay.class, DisplayOptions.of().teleportDuration(3), null);
        vehicles.add(vehicle);
        this.boneWorld = model.boneWorld(null, 0);
        for (BakedModel.Part p : model.parts) entries.add(new Entry(p, null));
    }

    /**
     * Coloca o modelo no mundo criando {@code perTick} peças por tick (0 = todas de uma vez),
     * para não travar o servidor com modelos grandes. {@code onReady} roda quando todas existem.
     */
    public static ModelInstance spawn(DJEContext ctx, BakedModel model, Location at, int perTick, Consumer<ModelInstance> onReady) {
        ModelInstance m = new ModelInstance(ctx, model, at);
        m.onReady = onReady == null ? null : () -> onReady.accept(m);
        int batch = perTick <= 0 ? Integer.MAX_VALUE : perTick;
        int[] next = {0};
        ctx.play(new Animation() {
            @Override
            public boolean tick() {
                if (m.removed) return true;
                int end = (int) Math.min(m.entries.size(), (long) next[0] + batch);
                for (int i = next[0]; i < end; i++) m.spawnEntry(m.entries.get(i));
                next[0] = end;
                if (next[0] < m.entries.size()) return false;
                m.ready = true;
                if (m.onReady != null) m.onReady.run();
                return true;
            }
        });
        return m;
    }

    private void spawnEntry(Entry e) {
        if (e.entity != null) return;
        Location at = vehicle.getLocation();
        DisplayOptions o = DisplayOptions.of().viewRange(2.5f);
        if (model.fullBright) o.fullBright();
        if (e.part != null && e.part.isPixel()) {
            int argb = e.part.argb;
            e.entity = ctx.spawn(at, TextDisplay.class, o, d -> {
                d.text(Component.text(" "));
                d.setBackgroundColor(Color.fromARGB(argb));
                d.setDefaultBackground(false);
                d.setShadowed(false);
                d.setLineWidth(200);
            });
        } else if (e.part != null) {
            e.entity = ctx.spawn(at, BlockDisplay.class, o, d -> d.setBlock(e.part.block.createBlockData()));
        }
        if (e.entity == null) return;
        Matrix4f m = matrixOf(e);
        Transforms.apply(e.entity, m, 0);
        e.last = m;
        mount(e.entity);
    }

    /** Monta a peça no veículo atual; a cada 64 peças cria outro veículo no mesmo lugar. */
    private void mount(Display d) {
        int index = mounted / PER_VEHICLE;
        while (vehicles.size() <= index) {
            ItemDisplay v = ctx.spawn(vehicle.getLocation(), ItemDisplay.class, DisplayOptions.of().teleportDuration(vehicle.getTeleportDuration()), null);
            vehicles.add(v);
        }
        vehicles.get(index).addPassenger(d);
        mounted++;
    }

    // ================================================================= dados

    public BakedModel model() { return model; }
    public ItemDisplay vehicle() { return vehicle; }
    public boolean isReady() { return ready; }
    public boolean isValid() { return !removed && vehicle.isValid(); }
    public Location location() { return vehicle.getLocation(); }
    public int entityCount() { return entries.size(); }

    // ============================================================ movimento

    /** Leva o modelo inteiro (liso em {@code ticks}, até 59). Só um pacote, qualquer que seja o tamanho. */
    public void moveTo(Location to, int ticks) {
        if (!isValid()) return;
        Location l = to.clone();
        l.setYaw(0);
        l.setPitch(0);
        int d = Math.max(0, Math.min(59, ticks));
        for (ItemDisplay v : vehicles) {
            if (v.getTeleportDuration() != d) v.setTeleportDuration(d);
            v.teleport(l, TeleportFlag.EntityState.RETAIN_PASSENGERS);
        }
    }

    /**
     * Pose do modelo inteiro (giro, escala, deslocamento) em blocos, em volta da origem.
     * Atenção: refaz a matriz de todas as peças. Para mover, prefira {@link #moveTo}.
     */
    public void pose(Pose pose, int ticks) {
        this.root = pose;
        render(ticks, true);
    }

    public Pose pose() { return root; }

    /** Dá nome a um grupo de peças (ex.: a tampa do presente) para posar separado com {@link #posePart}. */
    public ModelInstance select(String name, Predicate<BakedModel.Part> filter) {
        selections.put(name, e -> e.part != null && filter.test(e.part));
        for (Entry e : entries) if (e.selection == null && selections.get(name).test(e)) e.selection = name;
        return this;
    }

    /** Pose extra de um grupo de peças (em blocos, antes da pose do modelo). */
    public void posePart(String name, Pose pose, int ticks) {
        selectionPoses.put(name, pose);
        List<Entry> list = new ArrayList<>();
        for (Entry e : entries) if (name.equals(e.selection)) list.add(e);
        for (Entry e : list) apply(e, ticks, true);
    }

    /**
     * Junta um display seu ao modelo (paraquedas, rédeas, texto...). Ele anda junto, gira com a pose do
     * modelo e com a pose do grupo {@code selection} (pode ser null).
     */
    public void addExtra(Display display, Matrix4f localBlocks, String selection) {
        Entry e = new Entry(null, new Matrix4f(localBlocks));
        e.entity = display;
        e.selection = selection;
        entries.add(e);
        ctx.track(display);
        if (!display.getLocation().equals(vehicle.getLocation())) display.teleport(vehicle.getLocation());
        Matrix4f m = matrixOf(e);
        Transforms.apply(display, m, 0);
        e.last = m;
        mount(display);
    }

    /** Remove do mundo as peças de um grupo (ex.: o paraquedas depois de pousar). */
    public void removePart(String name) {
        entries.removeIf(e -> {
            if (!name.equals(e.selection)) return false;
            if (e.entity != null) e.entity.remove();
            return true;
        });
    }

    // ============================================================ animação

    /** Toca uma animação do Blockbench pelo nome. {@code loop} null = usa o modo salvo no arquivo. */
    public boolean play(String name, Boolean loop) {
        BBModel.Animation a = model.source.animation(name);
        if (a == null) return false;
        this.anim = a;
        this.loop = loop != null ? loop : "loop".equals(a.loop());
        this.time = 0;
        this.counter = 0;
        if (ticker == null || ticker.isDone()) {
            ticker = ctx.play(new Animation() {
                @Override
                public boolean tick() {
                    return !tickAnimation();
                }
            });
        }
        return true;
    }

    /** De quantos em quantos ticks a animação manda pose nova (o cliente interpola o meio). */
    public void animationStep(int ticks) {
        this.step = Math.max(1, ticks);
    }

    /** Para e volta à pose de descanso. */
    public void stop() {
        anim = null;
        if (ticker != null) ticker.cancel();
        ticker = null;
        boneWorld = model.boneWorld(null, 0);
        render(step, false);
    }

    public String animation() {
        return anim == null ? "" : anim.name();
    }

    /** @return true enquanto ainda tem animação tocando */
    private boolean tickAnimation() {
        if (removed || anim == null) return false;
        if (!ready) return true;
        time += 0.05f;
        if (time > anim.length()) {
            if (loop) time %= Math.max(0.05f, anim.length());
            else if ("hold".equals(anim.loop())) {
                boneWorld = model.boneWorld(anim, anim.length());
                render(step, false);
                anim = null;
                return false;
            } else {
                stop();
                return false;
            }
        }
        if (counter++ % step != 0) return true;
        // pose do FIM deste passo, para o cliente interpolar até ela
        float target = Math.min(anim.length(), time + 0.05f * (step - 1));
        boneWorld = model.boneWorld(anim, loop ? target % Math.max(0.05f, anim.length()) : target);
        render(step, false);
        return true;
    }

    // ============================================================ matrizes

    private Matrix4f matrixOf(Entry e) {
        Matrix4f m = root.toMatrix();
        if (e.selection != null) {
            Pose p = selectionPoses.get(e.selection);
            if (p != null) m.mul(p.toMatrix());
        }
        if (e.part != null) {
            float s = model.scale / 16f;
            m.scale(s);
            if (e.part.bone >= 0) m.mul(boneWorld[e.part.bone]);
            m.mul(e.part.local);
        } else {
            m.mul(e.extraLocal);
        }
        return m;
    }

    private void apply(Entry e, int ticks, boolean force) {
        if (e.entity == null || !e.entity.isValid()) return;
        Matrix4f m = matrixOf(e);
        if (!force && e.last != null && m.equals(e.last, 1e-4f)) return; // nada mudou: não manda pacote
        Transforms.apply(e.entity, m, ticks);
        e.last = m;
    }

    private void render(int ticks, boolean force) {
        for (Entry e : entries) apply(e, ticks, force);
    }

    // ============================================================== remover

    public void remove() {
        removed = true;
        if (ticker != null) ticker.cancel();
        for (Entry e : entries) if (e.entity != null) e.entity.remove();
        for (ItemDisplay v : vehicles) v.remove();
        entries.clear();
    }
}
