package dev.ferronatin.dje.interact;

import org.bukkit.Location;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Área clicável invisível (entidade Interaction). Funciona até de mão vazia,
 * coisa que o clique no ar não faz (o cliente não avisa o servidor).
 *
 * <pre>
 * dje.hitbox(loc, 1.2f, 2f)
 *    .onRightClick(p -> abrirPortao())
 *    .cooldown(20);
 * </pre>
 */
public final class Hitbox {

    private final Interaction entity;
    private Consumer<Player> right;
    private Consumer<Player> left;
    private String permission;
    private int cooldownTicks;
    private final Map<UUID, Integer> lastUse = new HashMap<>();
    private Object data;

    public Hitbox(Interaction entity) {
        this.entity = entity;
    }

    public Interaction entity() { return entity; }

    public Hitbox onRightClick(Consumer<Player> action) { this.right = action; return this; }
    public Hitbox onLeftClick(Consumer<Player> action) { this.left = action; return this; }

    /** Clique direito ou esquerdo fazem a mesma coisa. */
    public Hitbox onClick(Consumer<Player> action) { this.right = action; this.left = action; return this; }

    /** Só quem tem a permissão consegue usar. */
    public Hitbox permission(String permission) { this.permission = permission; return this; }

    /** Tempo mínimo entre cliques do mesmo jogador. */
    public Hitbox cooldown(int ticks) { this.cooldownTicks = ticks; return this; }

    /** Mostra o "balanço" do braço ao clicar. */
    public Hitbox responsive(boolean responsive) { entity.setResponsive(responsive); return this; }

    public Hitbox size(float width, float height) {
        entity.setInteractionWidth(width);
        entity.setInteractionHeight(height);
        return this;
    }

    public Hitbox teleport(Location to) { entity.teleport(to); return this; }

    /** Guarda qualquer objeto seu junto (ex.: o portão que ela abre). */
    public Hitbox data(Object data) { this.data = data; return this; }

    @SuppressWarnings("unchecked")
    public <T> T data() { return (T) data; }

    public boolean isValid() { return entity.isValid(); }

    public void remove() {
        HitboxRegistry.unregister(this);
        entity.remove();
    }

    /** @return true se tratou o clique */
    boolean fire(Player p, boolean rightClick) {
        Consumer<Player> action = rightClick ? right : left;
        if (action == null) return false;
        if (permission != null && !p.hasPermission(permission)) return true;
        if (cooldownTicks > 0) {
            int now = org.bukkit.Bukkit.getCurrentTick();
            Integer last = lastUse.get(p.getUniqueId());
            if (last != null && now - last < cooldownTicks) return true;
            lastUse.put(p.getUniqueId(), now);
        }
        action.accept(p);
        return true;
    }
}
