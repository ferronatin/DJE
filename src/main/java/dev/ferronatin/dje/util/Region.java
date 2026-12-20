package dev.ferronatin.dje.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.List;

/** Caixa de blocos (inclusive nos dois cantos) num mundo. */
public record Region(String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    public static Region of(Location a, Location b) {
        if (!a.getWorld().equals(b.getWorld())) throw new IllegalArgumentException("Cantos em mundos diferentes");
        return new Region(a.getWorld().getName(),
                Math.min(a.getBlockX(), b.getBlockX()), Math.min(a.getBlockY(), b.getBlockY()), Math.min(a.getBlockZ(), b.getBlockZ()),
                Math.max(a.getBlockX(), b.getBlockX()), Math.max(a.getBlockY(), b.getBlockY()), Math.max(a.getBlockZ(), b.getBlockZ()));
    }

    public World bukkitWorld() {
        return Bukkit.getWorld(world);
    }

    public int sizeX() { return maxX - minX + 1; }
    public int sizeY() { return maxY - minY + 1; }
    public int sizeZ() { return maxZ - minZ + 1; }

    public long volume() {
        return (long) sizeX() * sizeY() * sizeZ();
    }

    public boolean contains(Location l) {
        return l.getWorld() != null && l.getWorld().getName().equals(world) && contains(l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }

    public boolean contains(Block b) {
        return b.getWorld().getName().equals(world) && contains(b.getX(), b.getY(), b.getZ());
    }

    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    /** Canto de menor coordenada, como Location de bloco. */
    public Location min() {
        return new Location(bukkitWorld(), minX, minY, minZ);
    }

    public Location center() {
        return new Location(bukkitWorld(), (minX + maxX + 1) / 2.0, (minY + maxY + 1) / 2.0, (minZ + maxZ + 1) / 2.0);
    }

    public BoundingBox box() {
        return new BoundingBox(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
    }

    /** Todos os blocos (cuidado com regiões grandes). */
    public List<Block> blocks() {
        World w = bukkitWorld();
        List<Block> out = new ArrayList<>();
        if (w == null) return out;
        for (int x = minX; x <= maxX; x++)
            for (int y = minY; y <= maxY; y++)
                for (int z = minZ; z <= maxZ; z++) out.add(w.getBlockAt(x, y, z));
        return out;
    }

    public void save(ConfigurationSection s) {
        s.set("mundo", world);
        s.set("min", List.of(minX, minY, minZ));
        s.set("max", List.of(maxX, maxY, maxZ));
    }

    public static Region load(ConfigurationSection s) {
        if (s == null) return null;
        List<Integer> a = s.getIntegerList("min"), b = s.getIntegerList("max");
        if (a.size() < 3 || b.size() < 3) return null;
        return new Region(s.getString("mundo", "world"), a.get(0), a.get(1), a.get(2), b.get(0), b.get(1), b.get(2));
    }

    @Override
    public String toString() {
        return world + " (" + minX + ", " + minY + ", " + minZ + ") → (" + maxX + ", " + maxY + ", " + maxZ + ")";
    }
}
