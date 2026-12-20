package dev.ferronatin.dje.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;

/**
 * Mensagens em MiniMessage lidas de uma seção do config (normalmente
 * {@code mensagens:}). A chave {@code prefixo} é colocada antes de cada
 * mensagem enviada com {@link #send}.
 *
 * <pre>
 * Messages msg = new Messages(getConfig().getConfigurationSection("mensagens"));
 * msg.send(player, "criado", Messages.ph("nome", nome));
 * </pre>
 */
public final class Messages {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private ConfigurationSection section;

    public Messages(ConfigurationSection section) {
        reload(section);
    }

    public void reload(ConfigurationSection section) {
        this.section = section;
    }

    /** Texto cru da chave (sem prefixo). Chave ausente aparece em vermelho para achar fácil. */
    public String raw(String key) {
        String v = section == null ? null : section.getString(key);
        return v == null ? "<red>[mensagem faltando: " + key + "]" : v;
    }

    public boolean has(String key) {
        return section != null && section.isString(key) && !section.getString(key, "").isEmpty();
    }

    /** Mensagem sem prefixo. */
    public Component get(String key, TagResolver... placeholders) {
        return MM.deserialize(raw(key), placeholders);
    }

    /** Mensagem com prefixo. Chave com texto vazio não manda nada. */
    public void send(CommandSender to, String key, TagResolver... placeholders) {
        if (section != null && section.isString(key) && section.getString(key, "").isEmpty()) return;
        String prefix = section == null ? "" : section.getString("prefixo", "");
        to.sendMessage(MM.deserialize(prefix + raw(key), placeholders));
    }

    /** Várias linhas (lista no YAML), sem prefixo. */
    public void sendLines(CommandSender to, String key, TagResolver... placeholders) {
        List<String> lines = section == null ? List.of() : section.getStringList(key);
        if (lines.isEmpty()) { send(to, key, placeholders); return; }
        for (String l : lines) to.sendMessage(MM.deserialize(l, placeholders));
    }

    /** Título na tela. Tempos em ticks. */
    public static void title(Player p, String title, String subtitle, int fadeIn, int stay, int fadeOut, TagResolver... placeholders) {
        p.showTitle(Title.title(MM.deserialize(title == null ? "" : title, placeholders),
                MM.deserialize(subtitle == null ? "" : subtitle, placeholders),
                Title.Times.times(Duration.ofMillis(fadeIn * 50L), Duration.ofMillis(stay * 50L), Duration.ofMillis(fadeOut * 50L))));
    }

    /** Converte um texto MiniMessage qualquer. */
    public static Component parse(String miniMessage, TagResolver... placeholders) {
        return MM.deserialize(miniMessage == null ? "" : miniMessage, placeholders);
    }

    /** Placeholder de texto puro ({@code <nome>} no YAML). */
    public static TagResolver ph(String key, Object value) {
        return Placeholder.unparsed(key, String.valueOf(value));
    }

    /** Placeholder que aceita MiniMessage no valor. */
    public static TagResolver phRich(String key, String miniMessage) {
        return Placeholder.parsed(key, miniMessage);
    }
}
