package dev.ferronatin.dje.anim;

/**
 * Algo que anda um tick por vez. O {@link Animator} chama {@link #tick()} a cada
 * tick do servidor até ela devolver true (terminou) ou ser cancelada.
 */
public interface Animation {

    /** Chamado uma vez, no primeiro tick. */
    default void start() {
    }

    /** @return true quando terminou */
    boolean tick();

    /** Chamado se a animação for cancelada antes do fim. */
    default void cancel() {
    }
}
