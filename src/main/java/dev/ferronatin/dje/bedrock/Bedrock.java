package dev.ferronatin.dje.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tudo de Bedrock que os plugins precisam, num lugar só.
 *
 * <ul>
 *   <li>{@link #isBedrock(Player)}: pelo motor DBE (Geyser no servidor) ou, sem ele, pela API do
 *   Geyser/Floodgate. Funciona com Geyser em proxy + Floodgate também.</li>
 *   <li>{@link #onlyJava(Entity)} / {@link #onlyBedrock(Entity)}: mostra uma entidade só para um lado.
 *   Use para dar uma alternativa visual ao Bedrock, que NÃO desenha BlockDisplay/ItemDisplay.</li>
 * </ul>
 */
public final class Bedrock implements Listener {

    public enum Audience { ALL, JAVA, BEDROCK }

    private final Plugin plugin;
    private volatile BedrockBridge bridge;
    private final Map<UUID, Audience> rules = new ConcurrentHashMap<>();

    private Method geyserApi, geyserIsBedrock, floodgateApi, floodgateIsPlayer;
    private boolean lookedUp;

    public Bedrock(Plugin plugin) {
        this.plugin = plugin;
    }

    public void bridge(BedrockBridge bridge) {
        this.bridge = bridge;
    }

    /** Motor DBE (null se o Geyser-Spigot não estiver no servidor ou estiver desligado). */
    public BedrockBridge bridge() {
        return bridge;
    }

    public boolean engineActive() {
        return bridge != null;
    }

    public boolean isBedrock(Player p) {
        BedrockBridge b = bridge;
        if (b != null && b.isBedrock(p)) return true;
        return viaApis(p.getUniqueId());
    }

    private synchronized void lookup() {
        if (lookedUp) return;
        lookedUp = true;
        try {
            Class<?> c = Class.forName("org.geysermc.geyser.api.GeyserApi", false, loaderOf("Geyser-Spigot"));
            geyserApi = c.getMethod("api");
            geyserIsBedrock = c.getMethod("isBedrockPlayer", UUID.class);
        } catch (Throwable ignored) { }
        try {
            Class<?> c = Class.forName("org.geysermc.floodgate.api.FloodgateApi", false, loaderOf("floodgate"));
            floodgateApi = c.getMethod("getInstance");
            floodgateIsPlayer = c.getMethod("isFloodgatePlayer", UUID.class);
        } catch (Throwable ignored) { }
    }

    private static ClassLoader loaderOf(String pluginName) {
        Plugin p = Bukkit.getPluginManager().getPlugin(pluginName);
        return p != null ? p.getClass().getClassLoader() : Bedrock.class.getClassLoader();
    }

    private boolean viaApis(UUID id) {
        lookup();
        try {
            if (floodgateIsPlayer != null && (boolean) floodgateIsPlayer.invoke(floodgateApi.invoke(null), id)) return true;
        } catch (Throwable ignored) { }
        try {
            if (geyserIsBedrock != null && (boolean) geyserIsBedrock.invoke(geyserApi.invoke(null), id)) return true;
        } catch (Throwable ignored) { }
        return false;
    }

    // ----------------------------------------------------------- visibilidade

    /** A entidade só aparece para jogadores do Java. */
    public void onlyJava(Entity e) { audience(e, Audience.JAVA); }

    /** A entidade só aparece para jogadores do Bedrock. */
    public void onlyBedrock(Entity e) { audience(e, Audience.BEDROCK); }

    public void audience(Entity e, Audience audience) {
        if (audience == Audience.ALL) rules.remove(e.getUniqueId());
        else rules.put(e.getUniqueId(), audience);
        for (Player p : Bukkit.getOnlinePlayers()) apply(p, e, audience);
    }

    /** Esquece regras de entidades que não existem mais. */
    public void cleanup() {
        rules.keySet().removeIf(id -> {
            Entity e = Bukkit.getEntity(id);
            return e == null || !e.isValid();
        });
    }

    private void apply(Player p, Entity e, Audience a) {
        boolean bedrock = isBedrock(p);
        boolean show = a == Audience.ALL || (a == Audience.BEDROCK) == bedrock;
        if (show) p.showEntity(plugin, e); else p.hideEntity(plugin, e);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (rules.isEmpty()) return;
        Player p = event.getPlayer();
        // o Geyser/Floodgate pode demorar um tick para registrar a sessão
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            for (Map.Entry<UUID, Audience> r : rules.entrySet()) {
                Entity e = Bukkit.getEntity(r.getKey());
                if (e != null) apply(p, e, r.getValue());
            }
        }, 5L);
    }
}
