package dev.ferronatin.dje;

import dev.ferronatin.dje.bedrock.Bedrock;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Porta de entrada do DJE para outros plugins.
 *
 * <pre>
 * // no onEnable do seu plugin (com depend: [DJE] no plugin.yml)
 * DJEContext dje = DJE.of(this);
 *
 * DisplayGroup portao = dje.capture(blocos, origem, true);
 * dje.animate(portao, Pose.identity().translate(0, 3, 0), 40, Easing.EASE_IN_OUT);
 * </pre>
 *
 * Tudo que for criado por um contexto (entidades, animações, áreas clicáveis,
 * câmeras, blocos temporários) é desfeito sozinho quando o plugin dono desliga.
 */
public final class DJE {

    private DJE() {
    }

    static DJEPlugin plugin() {
        DJEPlugin p = DJEPlugin.instance();
        if (p == null) throw new IllegalStateException("DJE não está ativo. Coloque depend: [DJE] no plugin.yml.");
        return p;
    }

    /** Contexto do seu plugin. Sempre devolve o mesmo objeto para o mesmo plugin. */
    public static DJEContext of(Plugin owner) {
        return plugin().context(owner);
    }

    /** Utilidades de Bedrock (Geyser/Floodgate). */
    public static Bedrock bedrock() {
        return plugin().bedrock();
    }

    /** Atalho: o jogador está jogando pelo Bedrock (Geyser)? */
    public static boolean isBedrock(Player player) {
        return plugin().bedrock().isBedrock(player);
    }

    /** Versão do DJE carregada. */
    public static String version() {
        return plugin().getPluginMeta().getVersion();
    }
}
