package dev.ferronatin.dje.util;

import dev.ferronatin.dje.bedrock.BedrockBridge;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;

/** Marcas que o DJE grava nas entidades que cria. */
public final class Keys {

    private Keys() {
    }

    /** PDC: nome do plugin dono da entidade. */
    public static final NamespacedKey OWNER = new NamespacedKey("dje", "owner");
    /** PDC: estado salvo do jogador durante uma cinemática (para voltar depois de um crash). */
    public static final NamespacedKey CINEMATIC = new NamespacedKey("dje", "cinematic");

    /** Marca a entidade como do DJE e do plugin dono. */
    public static void mark(Entity e, String owner) {
        e.addScoreboardTag(BedrockBridge.TAG);
        e.addScoreboardTag(BedrockBridge.TAG + "_" + owner.toLowerCase(java.util.Locale.ROOT));
        e.getPersistentDataContainer().set(OWNER, PersistentDataType.STRING, owner);
    }

    /** Plugin dono da entidade, ou null se não for do DJE. */
    public static String owner(Entity e) {
        return e.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING);
    }
}
