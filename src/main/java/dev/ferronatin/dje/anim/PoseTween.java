package dev.ferronatin.dje.anim;

import dev.ferronatin.dje.display.DisplayGroup;
import dev.ferronatin.dje.display.Pose;

/**
 * Leva um {@link DisplayGroup} da pose atual até {@code target} em {@code ticks}.
 *
 * LINEAR usa só a interpolação nativa do jogo (um pacote). As outras curvas
 * mandam uma pose nova a cada {@code step} ticks e o cliente interpola o meio,
 * então a curva fica lisa com poucos pacotes.
 */
public final class PoseTween implements Animation {

    private final DisplayGroup group;
    private final Pose target;
    private final int ticks;
    private final Easing easing;
    private final int step;
    private Pose from;
    private int elapsed;
    private boolean begun;

    public PoseTween(DisplayGroup group, Pose target, int ticks, Easing easing, int step) {
        this.group = group;
        this.target = target;
        this.ticks = Math.max(1, ticks);
        this.easing = easing == null ? Easing.LINEAR : easing;
        this.step = Math.max(1, step);
    }

    private void begin() {
        begun = true;
        from = group.pose();
        if (easing == Easing.LINEAR) group.pose(target, ticks);
        else if (easing == Easing.STEP) group.pose(target, 0);
    }

    @Override
    public boolean tick() {
        if (!group.isValid()) return true;
        if (!begun) {
            if (!group.isReady()) return false; // peças recém-criadas: espera o cliente
            begin();
        }
        elapsed++;
        if (easing == Easing.LINEAR || easing == Easing.STEP) return elapsed >= ticks;

        if (elapsed >= ticks) {
            group.pose(target, Math.min(step, ticks));
            return true;
        }
        // manda a pose do FIM deste passo; o cliente leva "step" ticks até ela
        if ((elapsed - 1) % step == 0) {
            int next = Math.min(ticks, elapsed - 1 + step);
            float t = (float) easing.apply(next / (double) ticks);
            group.pose(Pose.lerp(from, target, t), next - (elapsed - 1));
        }
        return false;
    }
}
