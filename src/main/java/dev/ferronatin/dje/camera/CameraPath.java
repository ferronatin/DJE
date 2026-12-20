package dev.ferronatin.dje.camera;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Trajeto de câmera: uma lista de pontos (posição + direção) ligados por uma
 * curva suave (Catmull-Rom), que passa exatamente por todos eles.
 */
public final class CameraPath {

    private final List<Location> points = new ArrayList<>();

    public CameraPath add(Location point) {
        if (!points.isEmpty() && !points.get(0).getWorld().equals(point.getWorld()))
            throw new IllegalArgumentException("Todos os pontos precisam estar no mesmo mundo");
        points.add(point.clone());
        return this;
    }

    public List<Location> points() {
        return Collections.unmodifiableList(points);
    }

    public int size() {
        return points.size();
    }

    public World world() {
        return points.isEmpty() ? null : points.get(0).getWorld();
    }

    /** Ponto da curva em {@code t} (0 = início, 1 = fim). */
    public Location sample(double t) {
        if (points.isEmpty()) throw new IllegalStateException("Trajeto vazio");
        if (points.size() == 1) return points.get(0).clone();
        t = Math.max(0, Math.min(1, t));
        int segments = points.size() - 1;
        double scaled = t * segments;
        int i = Math.min(segments - 1, (int) Math.floor(scaled));
        double u = scaled - i;

        Location p0 = points.get(Math.max(0, i - 1));
        Location p1 = points.get(i);
        Location p2 = points.get(i + 1);
        Location p3 = points.get(Math.min(points.size() - 1, i + 2));

        double x = catmull(p0.getX(), p1.getX(), p2.getX(), p3.getX(), u);
        double y = catmull(p0.getY(), p1.getY(), p2.getY(), p3.getY(), u);
        double z = catmull(p0.getZ(), p1.getZ(), p2.getZ(), p3.getZ(), u);

        // direção: interpolação suave do yaw pelo caminho mais curto
        double s = u * u * (3 - 2 * u);
        float yaw = (float) (p1.getYaw() + wrap(p2.getYaw() - p1.getYaw()) * s);
        float pitch = (float) (p1.getPitch() + (p2.getPitch() - p1.getPitch()) * s);
        return new Location(p1.getWorld(), x, y, z, yaw, pitch);
    }

    private static double catmull(double p0, double p1, double p2, double p3, double t) {
        double t2 = t * t, t3 = t2 * t;
        return 0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3);
    }

    private static double wrap(double deg) {
        deg %= 360;
        if (deg >= 180) deg -= 360;
        if (deg < -180) deg += 360;
        return deg;
    }

    // ------------------------------------------------------------- salvar/ler

    /** Grava os pontos numa seção de config (lista de x, y, z, yaw, pitch). */
    public void save(ConfigurationSection section) {
        if (points.isEmpty()) return;
        section.set("mundo", world().getName());
        List<List<Double>> list = new ArrayList<>();
        for (Location l : points) list.add(List.of(l.getX(), l.getY(), l.getZ(), (double) l.getYaw(), (double) l.getPitch()));
        section.set("pontos", list);
    }

    /** Lê o que {@link #save} gravou. Devolve null se o mundo não existir. */
    public static CameraPath load(ConfigurationSection section) {
        World w = org.bukkit.Bukkit.getWorld(section.getString("mundo", ""));
        if (w == null) return null;
        CameraPath path = new CameraPath();
        for (Object o : section.getList("pontos", List.of())) {
            if (!(o instanceof List<?> l) || l.size() < 5) continue;
            path.add(new Location(w, num(l.get(0)), num(l.get(1)), num(l.get(2)), (float) num(l.get(3)), (float) num(l.get(4))));
        }
        return path;
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(o));
    }
}
