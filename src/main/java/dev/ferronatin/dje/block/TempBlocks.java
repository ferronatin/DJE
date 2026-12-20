package dev.ferronatin.dje.block;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Blocos trocados por um tempo, que voltam sozinhos (minério que regenera,
 * bloco quebrado em arena, ponte que some...).
 *
 * As trocas ficam salvas em {@code plugins/DJE/blocos-temporarios.yml}: se o
 * servidor cair, os blocos originais voltam quando ele ligar de novo. Ao
 * desligar normalmente (ou o plugin dono desligar), tudo é devolvido na hora.
 */
public final class TempBlocks {

    /** Uma troca pendente. */
    public static final class Entry {
        final String owner;
        final String world;
        final int x, y, z;
        final String original;
        long restoreAt;
        transient Consumer<Block> onRestore;

        Entry(String owner, String world, int x, int y, int z, String original, long restoreAt) {
            this.owner = owner;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.original = original;
            this.restoreAt = restoreAt;
        }

        String key() { return key(world, x, y, z); }
        static String key(String w, int x, int y, int z) { return w + ";" + x + ";" + y + ";" + z; }
    }

    private final Plugin plugin;
    private final File file;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private BukkitTask task;
    private boolean dirty;

    public TempBlocks(Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "blocos-temporarios.yml");
    }

    public void start(int intervalTicks) {
        load();
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, Math.max(1, intervalTicks));
    }

    public void shutdown() {
        if (task != null) task.cancel();
        task = null;
        restoreAll(null);
        save();
    }

    /**
     * Troca o bloco por {@code temporary} e devolve o original depois de {@code ticks}.
     * Se o bloco já está trocado, só renova o tempo (o original continua o primeiro).
     *
     * @param onRestore roda quando o bloco volta (partícula, som...); pode ser null
     */
    public void set(String owner, Block block, BlockData temporary, long ticks, Consumer<Block> onRestore) {
        set(owner, block, temporary, null, ticks, onRestore);
    }

    /**
     * Igual ao outro, mas diz qual é o bloco original (útil quando o bloco já foi
     * quebrado, por exemplo dentro de um BlockBreakEvent, e no mundo só tem ar).
     */
    public void set(String owner, Block block, BlockData temporary, BlockData original, long ticks, Consumer<Block> onRestore) {
        String k = Entry.key(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        long at = System.currentTimeMillis() + ticks * 50L;
        Entry e = entries.get(k);
        if (e == null) {
            e = new Entry(owner, block.getWorld().getName(), block.getX(), block.getY(), block.getZ(),
                    (original != null ? original : block.getBlockData()).getAsString(), at);
            entries.put(k, e);
        } else {
            e.restoreAt = at;
        }
        e.onRestore = onRestore;
        block.setBlockData(temporary, false);
        dirty = true;
    }

    public boolean isTemporary(Block block) {
        return entries.containsKey(Entry.key(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()));
    }

    /** Dado do bloco original de um bloco trocado, ou null. */
    public BlockData original(Block block) {
        Entry e = entries.get(Entry.key(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()));
        return e == null ? null : Bukkit.createBlockData(e.original);
    }

    /** Devolve agora um bloco trocado. */
    public boolean restore(Block block) {
        Entry e = entries.remove(Entry.key(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()));
        if (e == null) return false;
        apply(e);
        dirty = true;
        return true;
    }

    /** Devolve todos os blocos de um dono (null = de todos). */
    public int restoreAll(String owner) {
        int n = 0;
        for (Entry e : new ArrayList<>(entries.values())) {
            if (owner != null && !owner.equals(e.owner)) continue;
            if (Bukkit.getWorld(e.world) == null) continue; // mundo descarregado: fica salvo para depois
            entries.remove(e.key());
            apply(e);
            n++;
        }
        if (n > 0) dirty = true;
        return n;
    }

    /** Devolve agora os blocos de um dono que passam no filtro (ex.: os de uma região). */
    public int restoreWhere(String owner, java.util.function.Predicate<org.bukkit.Location> filter) {
        int n = 0;
        for (Entry e : new ArrayList<>(entries.values())) {
            if (owner != null && !owner.equals(e.owner)) continue;
            World w = Bukkit.getWorld(e.world);
            if (w == null || !filter.test(new org.bukkit.Location(w, e.x, e.y, e.z))) continue;
            entries.remove(e.key());
            apply(e);
            n++;
        }
        if (n > 0) dirty = true;
        return n;
    }

    /** Quantos blocos de um dono passam no filtro. */
    public int countWhere(String owner, java.util.function.Predicate<org.bukkit.Location> filter) {
        int n = 0;
        for (Entry e : entries.values()) {
            if (owner != null && !owner.equals(e.owner)) continue;
            World w = Bukkit.getWorld(e.world);
            if (w != null && filter.test(new org.bukkit.Location(w, e.x, e.y, e.z))) n++;
        }
        return n;
    }

    public int count(String owner) {
        if (owner == null) return entries.size();
        int n = 0;
        for (Entry e : entries.values()) if (owner.equals(e.owner)) n++;
        return n;
    }

    // ------------------------------------------------------------------------

    private void tick() {
        long now = System.currentTimeMillis();
        List<Entry> due = new ArrayList<>();
        for (Entry e : entries.values()) if (e.restoreAt <= now && Bukkit.getWorld(e.world) != null) due.add(e);
        for (Entry e : due) {
            entries.remove(e.key());
            apply(e);
            dirty = true;
        }
        if (dirty) save();
    }

    private void apply(Entry e) {
        World w = Bukkit.getWorld(e.world);
        if (w == null) return;
        Block b = w.getBlockAt(e.x, e.y, e.z);
        try {
            b.setBlockData(Bukkit.createBlockData(e.original), false);
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("[DJE] bloco temporário inválido em " + e.key() + ": " + e.original);
            return;
        }
        if (e.onRestore != null) {
            try { e.onRestore.accept(b); } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "[DJE] erro ao devolver bloco", t);
            }
        }
    }

    private void load() {
        entries.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection list = yml.getConfigurationSection("blocos");
        if (list == null) return;
        long now = System.currentTimeMillis();
        for (String id : list.getKeys(false)) {
            ConfigurationSection s = list.getConfigurationSection(id);
            if (s == null) continue;
            // sobrou de um crash: volta no próximo tick em que o mundo existir
            Entry e = new Entry(s.getString("dono", "?"), s.getString("mundo"), s.getInt("x"), s.getInt("y"), s.getInt("z"),
                    s.getString("original"), Math.min(now, s.getLong("volta")));
            if (e.world != null && e.original != null) entries.put(e.key(), e);
        }
        if (!entries.isEmpty()) plugin.getLogger().info("[DJE] " + entries.size() + " bloco(s) temporário(s) de antes serão devolvidos.");
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        int i = 0;
        for (Entry e : entries.values()) {
            String p = "blocos." + (i++);
            yml.set(p + ".dono", e.owner);
            yml.set(p + ".mundo", e.world);
            yml.set(p + ".x", e.x);
            yml.set(p + ".y", e.y);
            yml.set(p + ".z", e.z);
            yml.set(p + ".original", e.original);
            yml.set(p + ".volta", e.restoreAt);
        }
        try {
            file.getParentFile().mkdirs();
            yml.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().warning("[DJE] não deu para salvar blocos-temporarios.yml: " + ex.getMessage());
        }
    }
}
