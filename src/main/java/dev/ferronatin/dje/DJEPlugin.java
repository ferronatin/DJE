package dev.ferronatin.dje;

import dev.ferronatin.dje.bedrock.Bedrock;
import dev.ferronatin.dje.bedrock.BedrockBridge;
import dev.ferronatin.dje.bedrock.BedrockConfig;
import dev.ferronatin.dje.block.TempBlocks;
import dev.ferronatin.dje.camera.Cinematics;
import dev.ferronatin.dje.interact.HitboxRegistry;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class DJEPlugin extends JavaPlugin implements Listener {

    private static DJEPlugin instance;

    private final Map<String, DJEContext> contexts = new LinkedHashMap<>();
    private final BedrockConfig bedrockConfig = new BedrockConfig();
    private Bedrock bedrock;
    private TempBlocks tempBlocks;
    private Cinematics cinematics;
    private int animationStep = 2;

    static DJEPlugin instance() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        loadSettings();

        bedrock = new Bedrock(this);
        tempBlocks = new TempBlocks(this);
        tempBlocks.start(getConfig().getInt("blocos-temporarios.intervalo-ticks", 10));
        cinematics = new Cinematics(this, bedrock);

        var pm = getServer().getPluginManager();
        pm.registerEvents(this, this);
        pm.registerEvents(new HitboxRegistry(), this);
        pm.registerEvents(cinematics, this);
        pm.registerEvents(bedrock, this);

        // o Geyser termina de ligar depois: tenta o motor no primeiro tick
        Bukkit.getScheduler().runTask(this, this::startBedrock);
        Bukkit.getScheduler().runTaskTimer(this, () -> bedrock.cleanup(), 20L * 60, 20L * 60);

        PluginCommand cmd = getCommand("dje");
        if (cmd != null) {
            DJECommand c = new DJECommand(this);
            cmd.setExecutor(c);
            cmd.setTabCompleter(c);
        }
        getLogger().info("DJE " + getPluginMeta().getVersion() + " pronto.");
    }

    @Override
    public void onDisable() {
        for (DJEContext c : contexts.values()) c.close();
        contexts.clear();
        if (cinematics != null) cinematics.stopAll(null);
        if (tempBlocks != null) tempBlocks.shutdown();
        if (bedrock != null && bedrock.bridge() != null) bedrock.bridge().shutdown();
        instance = null;
    }

    private void startBedrock() {
        BedrockBridge bridge = BedrockBridge.start(this, bedrockConfig, false, (player, entity) -> false);
        bedrock.bridge(bridge);
    }

    void reload() {
        reloadConfig();
        loadSettings();
        if (bedrock.bridge() != null) bedrock.bridge().reload();
        else startBedrock();
    }

    private void loadSettings() {
        animationStep = Math.max(1, getConfig().getInt("animacao.passo-ticks", 2));
        ConfigurationSection bed = getConfig().getConfigurationSection("bedrock");
        bedrockConfig.set(bed == null ? Map.of() : toMap(bed));
    }

    /** Seção do YAML -> mapas aninhados (o formato que o motor Bedrock lê). */
    private static Map<String, Object> toMap(ConfigurationSection s) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : s.getKeys(false)) {
            Object v = s.get(k);
            out.put(k, v instanceof ConfigurationSection sub ? toMap(sub) : v);
        }
        return out;
    }

    // ------------------------------------------------------------------------

    synchronized DJEContext context(Plugin owner) {
        if (owner == null) throw new IllegalArgumentException("plugin nulo");
        if (!owner.isEnabled() && owner != this)
            throw new IllegalStateException(owner.getName() + " ainda não está ligado: pegue o contexto no onEnable");
        DJEContext c = contexts.get(owner.getName());
        if (c == null || c.isClosed()) {
            c = new DJEContext(this, owner);
            contexts.put(owner.getName(), c);
            if (getConfig().getBoolean("debug")) getLogger().info(owner.getName() + " começou a usar o DJE.");
        }
        return c;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPluginDisable(PluginDisableEvent e) {
        DJEContext c = contexts.remove(e.getPlugin().getName());
        if (c != null) {
            c.close();
            if (getConfig().getBoolean("debug")) getLogger().info(e.getPlugin().getName() + " desligou: tudo dele foi limpo.");
        }
    }

    Collection<DJEContext> contexts() {
        return Collections.unmodifiableCollection(contexts.values());
    }

    public Bedrock bedrock() { return bedrock; }
    public TempBlocks tempBlocks() { return tempBlocks; }
    public Cinematics cinematics() { return cinematics; }
    public int animationStep() { return animationStep; }
}
