package dev.ferronatin.dje.anim;

/** Curvas de animação. {@link #apply} recebe e devolve valores de 0 a 1 (alguns passam de 1 e voltam). */
public enum Easing {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT,
    CUBIC_IN,
    CUBIC_OUT,
    CUBIC_IN_OUT,
    /** Passa um pouco do fim e volta (porta batendo). */
    BACK_OUT,
    /** Quica no final (algo caindo no chão). */
    BOUNCE_OUT,
    /** Balança como mola. */
    ELASTIC_OUT,
    /** Pula direto para o fim. */
    STEP;

    public double apply(double t) {
        t = Math.max(0, Math.min(1, t));
        return switch (this) {
            case LINEAR -> t;
            case EASE_IN -> t * t;
            case EASE_OUT -> 1 - (1 - t) * (1 - t);
            case EASE_IN_OUT -> t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
            case CUBIC_IN -> t * t * t;
            case CUBIC_OUT -> 1 - Math.pow(1 - t, 3);
            case CUBIC_IN_OUT -> t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
            case BACK_OUT -> {
                double c1 = 1.70158, c3 = c1 + 1;
                yield 1 + c3 * Math.pow(t - 1, 3) + c1 * Math.pow(t - 1, 2);
            }
            case BOUNCE_OUT -> bounce(t);
            case ELASTIC_OUT -> t == 0 || t == 1 ? t
                    : Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75) * (2 * Math.PI / 3)) + 1;
            case STEP -> t < 1 ? 0 : 1;
        };
    }

    private static double bounce(double t) {
        double n1 = 7.5625, d1 = 2.75;
        if (t < 1 / d1) return n1 * t * t;
        if (t < 2 / d1) return n1 * (t -= 1.5 / d1) * t + 0.75;
        if (t < 2.5 / d1) return n1 * (t -= 2.25 / d1) * t + 0.9375;
        return n1 * (t -= 2.625 / d1) * t + 0.984375;
    }
}
