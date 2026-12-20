package dev.ferronatin.dje.anim;

import dev.ferronatin.dje.display.DisplayGroup;
import dev.ferronatin.dje.display.Pose;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Sequência de passos: animações, esperas e ações.
 *
 * <pre>
 * dje.timeline()
 *    .pose(porta, aberta, 20, Easing.BACK_OUT)
 *    .run(() -> som)
 *    .wait(60)
 *    .pose(porta, fechada, 20, Easing.EASE_IN)
 *    .play();
 * </pre>
 */
public final class Timeline implements Animation {

    private final Animator animator;
    private final int step;
    private final List<Supplier<Animation>> steps = new ArrayList<>();
    private boolean loop;

    private int index = -1;
    private Animation current;

    public Timeline(Animator animator, int step) {
        this.animator = animator;
        this.step = step;
    }

    /** Anima um grupo até uma pose. */
    public Timeline pose(DisplayGroup group, Pose target, int ticks, Easing easing) {
        steps.add(() -> new PoseTween(group, target, ticks, easing, step));
        return this;
    }

    /** Adiciona qualquer animação (criada na hora em que o passo começa). */
    public Timeline then(Supplier<Animation> animation) {
        steps.add(animation);
        return this;
    }

    /** Espera {@code ticks} ticks. */
    public Timeline wait(int ticks) {
        steps.add(() -> new Animation() {
            int left = ticks;
            @Override public boolean tick() { return --left <= 0; }
        });
        return this;
    }

    /** Roda uma ação (som, partícula, trocar bloco...). Não gasta tick. */
    public Timeline run(Runnable action) {
        steps.add(() -> new Animation() {
            @Override public boolean tick() { action.run(); return true; }
            @Override public void start() { }
        });
        return this;
    }

    /** Recomeça do primeiro passo ao terminar. */
    public Timeline loop(boolean loop) {
        this.loop = loop;
        return this;
    }

    public Animator.Handle play() {
        return animator.play(this);
    }

    @Override
    public boolean tick() {
        // vários passos instantâneos (run) podem acontecer no mesmo tick
        for (int guard = 0; guard < 64; guard++) {
            if (current == null) {
                index++;
                if (index >= steps.size()) {
                    if (!loop || steps.isEmpty()) return true;
                    index = 0;
                }
                current = steps.get(index).get();
                current.start();
            }
            if (current.tick()) {
                current = null;
                continue;
            }
            return false;
        }
        return false;
    }

    @Override
    public void cancel() {
        if (current != null) current.cancel();
    }
}
