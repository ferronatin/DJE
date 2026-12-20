package dev.ferronatin.dje.util;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Seleção de área com dois cantos por jogador ({@code /x pos1} e {@code /x pos2}),
 * com contorno de partículas para conferir. Cada plugin tem a sua.
 */
public final class Selection {

    private final Plugin plugin;
    private final Map<UUID, Location> pos1 = new HashMap<>();
    private final Map<UUID, Location> pos2 = new HashMap<>();
    private final Map<UUID, BukkitTask> preview = new HashMap<>();

    public Selection(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Bloco que o jogador está olhando (até 8 blocos) ou o bloco onde ele está. */
    public static Location target(Player p) {
        Block b = p.getTargetBlockExact(8);
        return (b != null ? b.getLocation() : p.getLocation().getBlock().getLocation());
    }

    public Location pos1(Player p, Location l) { pos1.put(p.getUniqueId(), l.toBlockLocation()); show(p); return l.toBlockLocation(); }
    public Location pos2(Player p, Location l) { pos2.put(p.getUniqueId(), l.toBlockLocation()); show(p); return l.toBlockLocation(); }

    /** Região escolhida, ou null se faltar um canto ou estiverem em mundos diferentes. */
    public Region region(Player p) {
        Location a = pos1.get(p.getUniqueId()), b = pos2.get(p.getUniqueId());
        if (a == null || b == null || !a.getWorld().equals(b.getWorld())) return null;
        return Region.of(a, b);
    }

    public void clear(Player p) {
        pos1.remove(p.getUniqueId());
        pos2.remove(p.getUniqueId());
        BukkitTask t = preview.remove(p.getUniqueId());
        if (t != null) t.cancel();
    }

    /** Mostra o contorno da região (ou do canto escolhido) por 5 segundos. */
    public void show(Player p) {
        BukkitTask old = preview.remove(p.getUniqueId());
        if (old != null) old.cancel();
        int[] runs = {0};
        preview.put(p.getUniqueId(), plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (!p.isOnline() || runs[0]++ > 10) { BukkitTask t = preview.remove(p.getUniqueId()); if (t != null) t.cancel(); return; }
            Region r = region(p);
            if (r != null && r.bukkitWorld() == p.getWorld()) outline(p, r);
            else {
                Location a = pos1.get(p.getUniqueId()), b = pos2.get(p.getUniqueId());
                if (a != null && a.getWorld() == p.getWorld()) outline(p, Region.of(a, a));
                if (b != null && b.getWorld() == p.getWorld()) outline(p, Region.of(b, b));
            }
        }, 0L, 10L));
    }

    private static void outline(Player p, Region r) {
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 170, 0), 0.8f);
        double x1 = r.minX(), y1 = r.minY(), z1 = r.minZ(), x2 = r.maxX() + 1, y2 = r.maxY() + 1, z2 = r.maxZ() + 1;
        double step = Math.max(0.5, Math.max(r.sizeX(), Math.max(r.sizeY(), r.sizeZ())) / 24.0);
        for (double x = x1; x <= x2; x += step) {
            dot(p, dust, x, y1, z1); dot(p, dust, x, y2, z1); dot(p, dust, x, y1, z2); dot(p, dust, x, y2, z2);
        }
        for (double y = y1; y <= y2; y += step) {
            dot(p, dust, x1, y, z1); dot(p, dust, x2, y, z1); dot(p, dust, x1, y, z2); dot(p, dust, x2, y, z2);
        }
        for (double z = z1; z <= z2; z += step) {
            dot(p, dust, x1, y1, z); dot(p, dust, x2, y1, z); dot(p, dust, x1, y2, z); dot(p, dust, x2, y2, z);
        }
    }

    private static void dot(Player p, Particle.DustOptions d, double x, double y, double z) {
        p.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, d);
    }
}
