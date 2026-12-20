package dev.ferronatin.dje.interact;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Liga os cliques nas entidades Interaction às {@link Hitbox} registradas. */
public final class HitboxRegistry implements Listener {

    private static final Map<UUID, Hitbox> BY_ENTITY = new ConcurrentHashMap<>();

    public static void register(Hitbox h) {
        BY_ENTITY.put(h.entity().getUniqueId(), h);
    }

    public static void unregister(Hitbox h) {
        BY_ENTITY.remove(h.entity().getUniqueId());
    }

    /** Hitbox de uma entidade, ou null. */
    public static Hitbox of(Entity e) {
        return BY_ENTITY.get(e.getUniqueId());
    }

    public static int size() {
        return BY_ENTITY.size();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRight(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Hitbox h = BY_ENTITY.get(e.getRightClicked().getUniqueId());
        if (h != null && h.fire(e.getPlayer(), true)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLeft(PrePlayerAttackEntityEvent e) {
        Hitbox h = BY_ENTITY.get(e.getAttacked().getUniqueId());
        if (h != null && h.fire(e.getPlayer(), false)) e.setCancelled(true);
    }
}
