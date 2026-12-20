package dev.ferronatin.dje.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.logging.Level;

/**
 * DBE (Bedrock Engine) embutido no DJE: jogadores do Bedrock entrando pelo Geyser veem os modelos
 * com fidelidade, sem resource pack e sem outro plugin.
 *
 * Pixels: os text displays de cor (pixels do .bbmodel) viram formas de texto de depuração do Bedrock,
 * em vez da tradução do Geyser, que deforma retângulos. Colisão: os shulkers invisíveis da colisão
 * ganham o tamanho certo no cliente Bedrock e deixam de aparecer.
 * Tudo por reflexão no Geyser-Spigot do mesmo servidor; sem Geyser, nada disso liga.
 */
public final class BedrockBridge implements Listener {

    public enum PixelMode { FULL, MOBILE, BALANCED, QUALITY, OFF }

    private final Plugin plugin;
    private final BedrockConfig cfg;
    private final GeyserWire wire;
    private final PixelEngine pixels;
    private BukkitTask task;
    private long failures;

    private final Map<UUID, PixelMode> pixelOverride = new HashMap<>();
    private final Map<UUID, GeyserWire.CollisionMode> collisionOverride = new HashMap<>();
    private final Map<UUID, Long> retryAt = new HashMap<>();
    private final Map<UUID, Map<Integer, ColliderBounds>> patched = new HashMap<>();
    private final Set<UUID> collisionPending = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Integer> collisionApplied = new ConcurrentHashMap<>();
    private long ticks;

    private BedrockBridge(Plugin plugin, BedrockConfig cfg, GeyserWire wire, BiPredicate<Player, Entity> studioHidden) {
        this.plugin = plugin;
        this.cfg = cfg;
        this.wire = wire;
        this.pixels = new PixelEngine(plugin, wire, cfg, studioHidden);
    }

    /** Liga se o Geyser-Spigot estiver no servidor. Devolve null quando não dá. */
    public static BedrockBridge start(Plugin plugin, BedrockConfig cfg, boolean folia, BiPredicate<Player, Entity> studioHidden) {
        Plugin geyser = Bukkit.getPluginManager().getPlugin("Geyser-Spigot");
        if (geyser == null || !geyser.isEnabled()) return null;
        if (!cfg.bool("ligado", true)) return null;
        if (folia) {
            plugin.getLogger().warning("Bedrock (DBE): ainda não roda no Folia; jogadores do Bedrock veem a tradução normal do Geyser.");
            return null;
        }
        try {
            GeyserWire wire = new GeyserWire(geyser.getClass().getClassLoader(), plugin.getLogger());
            BedrockBridge bridge = new BedrockBridge(plugin, cfg, wire, studioHidden);
            Bukkit.getPluginManager().registerEvents(bridge, plugin);
            bridge.schedule();
            plugin.getLogger().info("Bedrock (DBE) ligado: modelos com fidelidade para jogadores do Geyser.");
            return bridge;
        } catch (Throwable e) {
            plugin.getLogger().log(Level.WARNING, "Bedrock (DBE): esta versão do Geyser não é compatível; ficando com a tradução normal.", e);
            return null;
        }
    }

    private void schedule() {
        if (task != null) task.cancel();
        long period = Math.max(2, (long) cfg.num("poll-ticks", 5));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20, period);
    }

    public void reload() {
        schedule();
        for (Player p : Bukkit.getOnlinePlayers()) restore(p);
        retryAt.clear();
    }

    public void shutdown() {
        if (task != null) task.cancel();
        task = null;
        for (Player p : Bukkit.getOnlinePlayers()) restore(p);
    }

    /** Tag de scoreboard que marca as entidades criadas pelo DJE. */
    public static final String TAG = "dje";

    /** Peças criadas pelo DJE. Entidades do DE Studio ("destudio") ficam com o motor do próprio DE Studio. */
    static boolean owned(Entity e) {
        return e.getScoreboardTags().contains(TAG);
    }

    private static boolean ownedCollider(Entity e) {
        return e instanceof Shulker s && owned(e) && s.isInvisible() && e.getVehicle() instanceof ItemDisplay carrier && owned(carrier);
    }

    public boolean isBedrock(Player p) {
        try {
            return wire.session(p.getUniqueId()) != null;
        } catch (Exception e) {
            return false;
        }
    }

    /** Peça que o motor de pixels está escondendo para esse jogador (o DE Studio não deve mostrar de volta). */
    public boolean keepsHidden(Player p, Entity e) {
        return pixels.hides(p, e);
    }

    private PixelMode pixelMode(Player p) {
        PixelMode o = pixelOverride.get(p.getUniqueId());
        if (o != null) return o;
        try {
            return PixelMode.valueOf(cfg.str("pixels-modo", "full").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return PixelMode.FULL;
        }
    }

    private GeyserWire.CollisionMode collisionMode(Player p) {
        GeyserWire.CollisionMode o = collisionOverride.get(p.getUniqueId());
        if (o != null) return o;
        try {
            return GeyserWire.CollisionMode.valueOf(cfg.str("colisao-modo", "exact").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return GeyserWire.CollisionMode.EXACT;
        }
    }

    private void tick() {
        ticks++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            try {
                Object session = wire.session(id);
                if (session == null) continue;
                if (!wire.ready(session)) continue;
                PixelMode mode = pixelMode(p);
                if (mode == PixelMode.OFF) {
                    if (pixels.active(p)) pixels.stop(p);
                } else if (!pixels.active(p) || pixels.mode(p) != PixelEngine.Mode.valueOf(mode.name())) {
                    Long wait = retryAt.get(id);
                    if (wait == null || ticks >= wait) {
                        try {
                            pixels.start(p, PixelEngine.Mode.valueOf(mode.name()));
                            retryAt.remove(id);
                        } catch (Exception e) {
                            // Tenta de novo daqui a pouco (a sessão pode ainda estar entrando)
                            retryAt.put(id, ticks + 40);
                            if (failures++ < 5) plugin.getLogger().log(Level.WARNING, "DBE pixels " + p.getName(), e);
                        }
                    }
                } else {
                    pixels.tick(p);
                }
                fixColliders(p, collisionMode(p));
            } catch (Exception e) {
                if (failures++ < 5) plugin.getLogger().log(Level.WARNING, "DBE " + p.getName(), e);
            }
        }
    }

    private void fixColliders(Player p, GeyserWire.CollisionMode mode) throws Exception {
        UUID id = p.getUniqueId();
        Object session = wire.session(id);
        if (session == null || !wire.ready(session)) return;
        Map<Integer, ColliderBounds> previous = patched.computeIfAbsent(id, k -> new HashMap<>());
        boolean on = mode != GeyserWire.CollisionMode.OFF;
        if (!on && previous.isEmpty()) return;
        if (!collisionPending.add(id)) return;
        Map<Integer, ColliderBounds> current = new HashMap<>();
        if (on) {
            for (Entity e : p.getNearbyEntities(64, 64, 64)) {
                if (!ownedCollider(e)) continue;
                org.bukkit.util.BoundingBox b = e.getBoundingBox();
                // Shulker fechado: altura da caixa = tamanho (atributo de escala só existe a partir da 1.20.5)
                float scale = (float) Math.max(0.01, b.getHeight());
                try {
                    current.put(e.getEntityId(), ColliderBounds.of(e.getEntityId(), e.getVehicle().getEntityId(),
                            b.getMinX(), b.getMinY(), b.getMinZ(), b.getMaxX(), b.getMaxY(), b.getMaxZ(), scale));
                } catch (IllegalArgumentException ignored) {
                    // caixa inválida: fica com o padrão do Geyser
                }
            }
        }
        Map<Integer, ColliderBounds> restore = new HashMap<>(previous);
        restore.keySet().removeAll(current.keySet());
        previous.clear();
        previous.putAll(current);
        try {
            wire.run(session, () -> {
                try {
                    for (ColliderBounds box : restore.values()) wire.collider(session, box, GeyserWire.CollisionMode.OFF);
                    int applied = 0;
                    for (ColliderBounds box : current.values()) if (wire.collider(session, box, mode)) applied++;
                    collisionApplied.put(id, applied);
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING, "DBE collision", e);
                } finally {
                    collisionPending.remove(id);
                }
            });
        } catch (Exception e) {
            collisionPending.remove(id);
            throw e;
        }
    }

    private void restore(Player p) {
        pixels.stop(p);
        try {
            fixColliders(p, GeyserWire.CollisionMode.OFF);
        } catch (Exception ignored) {
            // sessão já fechada
        }
        patched.remove(p.getUniqueId());
        collisionApplied.remove(p.getUniqueId());
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        restore(e.getPlayer());
        pixelOverride.remove(id);
        collisionOverride.remove(id);
        retryAt.remove(id);
        collisionPending.remove(id);
    }

    @EventHandler
    public void world(PlayerChangedWorldEvent e) {
        restore(e.getPlayer());
    }

    // ---------- /dje bedrock ----------

    public List<String> complete(String[] args) {
        if (args.length == 1) return List.of("status", "pixels", "colisao", "collision");
        if (args.length == 2 && args[0].equalsIgnoreCase("pixels")) return List.of("full", "mobile", "balanced", "quality", "off", "auto");
        if (args.length == 2 && (args[0].equalsIgnoreCase("colisao") || args[0].equalsIgnoreCase("collision")))
            return List.of("exact", "scaled", "server", "legacy", "off", "auto");
        if (args.length >= 2) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) if (isBedrock(p)) names.add(p.getName());
            return names;
        }
        return List.of();
    }

    private Player target(CommandSender sender, String name) {
        if (name != null) {
            Player p = Bukkit.getPlayerExact(name);
            return p != null && isBedrock(p) ? p : null;
        }
        if (sender instanceof Player p && isBedrock(p)) return p;
        Player only = null;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!isBedrock(p)) continue;
            if (only != null) return null;
            only = p;
        }
        return only;
    }

    /** args sem o "bedrock". Mensagens em português;  */
    public void command(CommandSender sender, String[] args, String prefix) {
        String action = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        java.util.function.Consumer<String> say = m -> sender.sendMessage(prefix + m);
        switch (action) {
            case "pixels" -> {
                if (args.length < 2) { say.accept("§cUso: /dje bedrock pixels <full|mobile|balanced|quality|off|auto> [jogador]"); return; }
                Player p = target(sender, args.length > 2 ? args[2] : null);
                if (p == null) { say.accept("§cJogador do Bedrock não encontrado."); return; }
                String v = args[1].toLowerCase(Locale.ROOT);
                if (v.equals("auto")) pixelOverride.remove(p.getUniqueId());
                else {
                    try { pixelOverride.put(p.getUniqueId(), PixelMode.valueOf(v.toUpperCase(Locale.ROOT))); }
                    catch (IllegalArgumentException e) { say.accept("§cModo inválido."); return; }
                }
                if (pixels.active(p)) pixels.stop(p);
                retryAt.remove(p.getUniqueId());
                say.accept("§7Pixels do Bedrock para §f" + p.getName() + "§7: §f" + pixelMode(p).name().toLowerCase(Locale.ROOT));
            }
            case "colisao", "collision" -> {
                if (args.length < 2) { say.accept("§cUso: /dje bedrock colisao <exact|scaled|server|legacy|off|auto> [jogador]"); return; }
                Player p = target(sender, args.length > 2 ? args[2] : null);
                if (p == null) { say.accept("§cJogador do Bedrock não encontrado."); return; }
                String v = args[1].toLowerCase(Locale.ROOT);
                if (v.equals("auto")) collisionOverride.remove(p.getUniqueId());
                else {
                    try { collisionOverride.put(p.getUniqueId(), GeyserWire.CollisionMode.valueOf(v.toUpperCase(Locale.ROOT))); }
                    catch (IllegalArgumentException e) { say.accept("§cModo inválido."); return; }
                }
                say.accept("§7Colisão do Bedrock para §f" + p.getName() + "§7: §f" + collisionMode(p).name().toLowerCase(Locale.ROOT));
            }
            default -> {
                int n = 0;
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (!isBedrock(p)) continue;
                    n++;
                    String version = "?";
                    try { version = wire.version(wire.session(p.getUniqueId())); } catch (Exception ignored) { }
                    say.accept("§f" + p.getName() + " §8(Bedrock " + version + ")§7 pixels §f" + pixelMode(p).name().toLowerCase(Locale.ROOT)
                            + "§7, colisão §f" + collisionMode(p).name().toLowerCase(Locale.ROOT) + "§7 (" + collisionApplied.getOrDefault(p.getUniqueId(), 0) + ")");
                    say.accept("§8" + pixels.stats(p));
                }
                if (n == 0) say.accept("§7Bedrock (DBE) ligado. Nenhum jogador do Bedrock online.");
            }
        }
    }
}
