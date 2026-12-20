package dev.ferronatin.dje.camera;

import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
import dev.ferronatin.dje.anim.Easing;
import dev.ferronatin.dje.bedrock.Bedrock;
import dev.ferronatin.dje.util.Keys;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Cinemáticas: a câmera do jogador passeia por um {@link CameraPath}.
 *
 * Java: o jogador vira espectador "dentro" de um ItemDisplay invisível que
 * anda pelo trajeto com interpolação de teleporte (movimento liso).
 * Bedrock: espectar entidades não funciona bem pelo Geyser, então o próprio
 * jogador é teleportado pelo trajeto, em modo espectador.
 *
 * O modo de jogo e o lugar de antes ficam salvos no jogador: se o servidor
 * cair no meio, ele volta ao normal quando entrar de novo.
 */
public final class Cinematics implements Listener {

    /** Uma cinemática tocando. */
    public final class Session {
        final String owner;
        final Player player;
        final CameraPath path;
        final int ticks;
        final Easing easing;
        final Runnable onEnd;
        final boolean bedrock;
        ItemDisplay camera;
        BukkitTask task;
        int elapsed;
        boolean ending;

        Session(String owner, Player player, CameraPath path, int ticks, Easing easing, Runnable onEnd, boolean bedrock) {
            this.owner = owner;
            this.player = player;
            this.path = path;
            this.ticks = Math.max(1, ticks);
            this.easing = easing == null ? Easing.EASE_IN_OUT : easing;
            this.onEnd = onEnd;
            this.bedrock = bedrock;
        }

        public Player player() { return player; }
        public boolean isRunning() { return !ending; }

        /** Para agora e devolve o jogador. {@code onEnd} não roda. */
        public void stop() { finish(this, false); }
    }

    private final Plugin plugin;
    private final Bedrock bedrock;
    private final Map<UUID, Session> sessions = new HashMap<>();

    public Cinematics(Plugin plugin, Bedrock bedrock) {
        this.plugin = plugin;
        this.bedrock = bedrock;
    }

    public boolean isWatching(Player p) {
        return sessions.containsKey(p.getUniqueId());
    }

    /**
     * Começa a cinemática. Se o jogador já está em outra, a anterior é parada.
     *
     * @param onEnd roda quando o trajeto termina (o jogador já voltou ao normal)
     */
    public Session play(String owner, Player player, CameraPath path, int ticks, Easing easing, Runnable onEnd) {
        if (path.size() == 0) throw new IllegalArgumentException("Trajeto vazio");
        Session old = sessions.get(player.getUniqueId());
        if (old != null) finish(old, false);

        saveState(player);
        Session s = new Session(owner, player, path, ticks, easing, onEnd, bedrock.isBedrock(player));
        sessions.put(player.getUniqueId(), s);

        Location start = path.sample(0);
        player.setGameMode(GameMode.SPECTATOR);
        player.teleport(start);

        if (!s.bedrock) {
            s.camera = start.getWorld().spawn(start, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setTeleportDuration(2);
                Keys.mark(d, owner);
            });
            // espera o cliente conhecer a câmera antes de prender nela
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!s.ending && s.camera.isValid()) player.setSpectatorTarget(s.camera);
            }, 2L);
        }
        s.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(s), 1L, 1L);
        return s;
    }

    private void tick(Session s) {
        if (s.ending) return;
        if (!s.player.isOnline()) { finish(s, false); return; }
        s.elapsed++;
        double t = s.easing.apply(s.elapsed / (double) s.ticks);
        Location at = s.path.sample(t);
        if (s.bedrock) {
            s.player.teleport(at);
        } else if (s.camera != null && s.camera.isValid()) {
            s.camera.teleport(at);
            if (s.elapsed > 3 && s.player.getSpectatorTarget() != s.camera) s.player.setSpectatorTarget(s.camera);
        }
        if (s.elapsed >= s.ticks) finish(s, true);
    }

    private void finish(Session s, boolean completed) {
        if (s.ending) return;
        s.ending = true;
        sessions.remove(s.player.getUniqueId());
        if (s.task != null) s.task.cancel();
        if (s.player.isOnline()) {
            if (s.player.getSpectatorTarget() != null) s.player.setSpectatorTarget(null);
            restoreState(s.player);
        }
        if (s.camera != null) s.camera.remove();
        if (completed && s.onEnd != null) {
            try { s.onEnd.run(); } catch (Throwable t) { plugin.getLogger().log(Level.WARNING, "[DJE] erro no fim da cinemática", t); }
        }
    }

    /** Para as cinemáticas de um dono (null = todas). */
    public void stopAll(String owner) {
        for (Session s : new ArrayList<>(sessions.values())) {
            if (owner == null || owner.equals(s.owner)) finish(s, false);
        }
    }

    public int count(String owner) {
        if (owner == null) return sessions.size();
        int n = 0;
        for (Session s : sessions.values()) if (owner.equals(s.owner)) n++;
        return n;
    }

    // --------------------------------------------------------- estado salvo

    private static void saveState(Player p) {
        if (p.getPersistentDataContainer().has(Keys.CINEMATIC)) return; // já tem um estado "de verdade" salvo
        Location l = p.getLocation();
        String v = String.join("|", p.getGameMode().name(), l.getWorld().getName(),
                Double.toString(l.getX()), Double.toString(l.getY()), Double.toString(l.getZ()),
                Float.toString(l.getYaw()), Float.toString(l.getPitch()),
                Boolean.toString(p.getAllowFlight()), Boolean.toString(p.isFlying()));
        p.getPersistentDataContainer().set(Keys.CINEMATIC, PersistentDataType.STRING, v);
    }

    private void restoreState(Player p) {
        String v = p.getPersistentDataContainer().get(Keys.CINEMATIC, PersistentDataType.STRING);
        p.getPersistentDataContainer().remove(Keys.CINEMATIC);
        if (v == null) return;
        try {
            String[] a = v.split("\\|");
            GameMode mode = GameMode.valueOf(a[0].toUpperCase(Locale.ROOT));
            World w = Bukkit.getWorld(a[1]);
            if (w != null) p.teleport(new Location(w, Double.parseDouble(a[2]), Double.parseDouble(a[3]),
                    Double.parseDouble(a[4]), Float.parseFloat(a[5]), Float.parseFloat(a[6])));
            p.setGameMode(mode);
            p.setAllowFlight(Boolean.parseBoolean(a[7]));
            if (p.getAllowFlight()) p.setFlying(Boolean.parseBoolean(a[8]));
        } catch (Exception e) {
            plugin.getLogger().warning("[DJE] estado de cinemática inválido em " + p.getName() + ": " + v);
        }
    }

    // --------------------------------------------------------------- eventos

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStopSpectating(PlayerStopSpectatingEntityEvent e) {
        Session s = sessions.get(e.getPlayer().getUniqueId());
        if (s != null && !s.ending) e.setCancelled(true); // shift não tira da cinemática
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Session s = sessions.get(e.getPlayer().getUniqueId());
        if (s != null) finish(s, false);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        // sobrou de um crash no meio de uma cinemática
        if (e.getPlayer().getPersistentDataContainer().has(Keys.CINEMATIC)) restoreState(e.getPlayer());
    }
}
