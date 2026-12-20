package dev.ferronatin.dje.anim;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.logging.Level;

/**
 * Um único relógio por plugin que roda todas as animações dele. Fica parado
 * (sem tarefa agendada) quando não há nada animando.
 */
public final class Animator {

    /** Controle de uma animação que está tocando. */
    public static final class Handle {
        private final Animation animation;
        private boolean started;
        private boolean done;
        private boolean cancelled;
        private Runnable onEnd;

        Handle(Animation animation) {
            this.animation = animation;
        }

        /** Roda quando a animação termina normalmente (não roda se for cancelada). */
        public Handle onEnd(Runnable r) {
            this.onEnd = r;
            return this;
        }

        public void cancel() {
            if (done) return;
            done = true;
            cancelled = true;
            animation.cancel();
        }

        public boolean isDone() { return done; }
        public boolean isCancelled() { return cancelled; }
        public Animation animation() { return animation; }
    }

    private final Plugin owner;
    private final List<Handle> running = new ArrayList<>();
    private final List<Handle> pending = new ArrayList<>();
    private BukkitTask task;
    private boolean ticking;

    public Animator(Plugin owner) {
        this.owner = owner;
    }

    public Handle play(Animation animation) {
        Handle h = new Handle(animation);
        if (ticking) pending.add(h); else running.add(h);
        if (task == null) task = Bukkit.getScheduler().runTaskTimer(owner, this::tick, 1L, 1L);
        return h;
    }

    public int running() {
        return running.size() + pending.size();
    }

    public void cancelAll() {
        for (Handle h : new ArrayList<>(running)) h.cancel();
        for (Handle h : new ArrayList<>(pending)) h.cancel();
        running.clear();
        pending.clear();
        stopTask();
    }

    private void tick() {
        ticking = true;
        try {
            Iterator<Handle> it = running.iterator();
            while (it.hasNext()) {
                Handle h = it.next();
                if (h.done) { it.remove(); continue; }
                boolean finished;
                try {
                    if (!h.started) { h.started = true; h.animation.start(); }
                    finished = h.animation.tick();
                } catch (Throwable t) {
                    owner.getLogger().log(Level.WARNING, "[DJE] erro numa animação", t);
                    finished = true;
                }
                if (finished && !h.done) {
                    h.done = true;
                    it.remove();
                    if (h.onEnd != null) {
                        try { h.onEnd.run(); } catch (Throwable t) {
                            owner.getLogger().log(Level.WARNING, "[DJE] erro no fim de uma animação", t);
                        }
                    }
                }
            }
        } finally {
            ticking = false;
        }
        if (!pending.isEmpty()) {
            running.addAll(pending);
            pending.clear();
        }
        if (running.isEmpty()) stopTask();
    }

    private void stopTask() {
        if (task != null) task.cancel();
        task = null;
    }
}
