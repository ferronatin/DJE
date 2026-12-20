package dev.ferronatin.dje;

import dev.ferronatin.dje.anim.Easing;
import dev.ferronatin.dje.block.BlockScan;
import dev.ferronatin.dje.camera.CameraPath;
import dev.ferronatin.dje.display.DisplayGroup;
import dev.ferronatin.dje.display.Pose;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** /dje status | bedrock ... | reload | demo <grupo|arvore|pixel|camera|bloco> */
final class DJECommand implements TabExecutor {

    private static final String P = "§8[§6DJE§8] §7";
    private final DJEPlugin plugin;

    DJECommand(DJEPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status" -> status(sender);
            case "reload" -> {
                plugin.reload();
                sender.sendMessage(P + "Config recarregada.");
            }
            case "bedrock" -> {
                if (plugin.bedrock().bridge() == null) {
                    sender.sendMessage(P + "Motor Bedrock desligado (Geyser-Spigot não encontrado ou bedrock.ligado: false).");
                    return true;
                }
                plugin.bedrock().bridge().command(sender, Arrays.copyOfRange(args, 1, args.length), P);
            }
            case "demo" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage(P + "Só jogadores.");
                    return true;
                }
                demo(p, args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "grupo");
            }
            default -> help(sender, label);
        }
        return true;
    }

    private void status(CommandSender s) {
        s.sendMessage(P + "DJE §f" + plugin.getPluginMeta().getVersion());
        s.sendMessage(P + "Bedrock (DBE): " + (plugin.bedrock().engineActive() ? "§aligado" : "§cdesligado §8(sem Geyser-Spigot)"));
        s.sendMessage(P + "Blocos temporários: §f" + plugin.tempBlocks().count(null)
                + "§7  Cinemáticas: §f" + plugin.cinematics().count(null));
        if (plugin.contexts().isEmpty()) {
            s.sendMessage(P + "Nenhum plugin usando o DJE ainda.");
            return;
        }
        for (DJEContext c : plugin.contexts()) {
            s.sendMessage("§8 • §f" + c.name() + "§7: " + c.entityCount() + " entidades, "
                    + c.animator().running() + " animações, " + c.hitboxCount() + " áreas clicáveis");
        }
    }

    private void help(CommandSender s, String label) {
        s.sendMessage(P + "/" + label + " status §8- o que está usando o DJE");
        s.sendMessage(P + "/" + label + " bedrock [status|pixels|colisao] §8- motor Bedrock");
        s.sendMessage(P + "/" + label + " demo <grupo|arvore|pixel|camera|bloco> §8- testes visuais");
        s.sendMessage(P + "/" + label + " reload");
    }

    // ------------------------------------------------------------------ demos

    private void demo(Player p, String which) {
        DJEContext dje = DJE.of(plugin);
        Location front = p.getLocation().add(p.getLocation().getDirection().setY(0).normalize().multiply(4));
        front.setX(front.getBlockX());
        front.setY(Math.floor(front.getY()));
        front.setZ(front.getBlockZ());

        switch (which) {
            case "grupo" -> {
                // "parede" 3x3 que tomba na aresta de baixo, quica e levanta de volta
                DisplayGroup g = dje.group(front);
                Material[] cores = {Material.RED_CONCRETE, Material.ORANGE_CONCRETE, Material.YELLOW_CONCRETE};
                for (int y = 0; y < 3; y++)
                    for (int x = 0; x < 3; x++)
                        g.block(cores[y].createBlockData(), new org.joml.Matrix4f().translate(x - 1, y, 0));
                Pose caida = Pose.identity().pivot(0, 0, 1).rotateX((float) (Math.PI / 2));
                dje.timeline()
                        .wait(10)
                        .pose(g, caida, 25, Easing.BOUNCE_OUT)
                        .run(() -> front.getWorld().playSound(front, Sound.BLOCK_ANVIL_LAND, 1f, 0.6f))
                        .wait(30)
                        .pose(g, Pose.identity(), 20, Easing.BACK_OUT)
                        .wait(30)
                        .run(g::remove)
                        .play();
                p.sendMessage(P + "Grupo de 9 blocos tombando com BOUNCE_OUT.");
            }
            case "arvore" -> {
                Block alvo = p.getTargetBlockExact(8);
                if (alvo == null || !(Tag.LOGS.isTagged(alvo.getType()) || Tag.LEAVES.isTagged(alvo.getType()))) {
                    p.sendMessage(P + "§cOlhe para o tronco de uma árvore (até 8 blocos)."
                            + (alvo == null ? "" : " §8(mirando: " + alvo.getType().getKey().getKey() + ")"));
                    return;
                }
                Set<Block> arvore = BlockScan.connected(alvo,
                        b -> Tag.LOGS.isTagged(b.getType()) || Tag.LEAVES.isTagged(b.getType()), 400, true);
                Location base = alvo.getLocation();
                DisplayGroup g = dje.capture(arvore, base, true);
                // tomba para longe do jogador, girando na base do tronco
                Vector away = base.toVector().add(new Vector(0.5, 0, 0.5)).subtract(p.getLocation().toVector()).setY(0).normalize();
                org.joml.Vector3f axis = new org.joml.Vector3f((float) away.getZ(), 0, (float) -away.getX());
                Pose caida = Pose.identity().pivot(0.5f, 0f, 0.5f).rotate(axis, (float) (Math.PI / 2 * 0.95));
                dje.timeline()
                        .wait(2)
                        .run(() -> base.getWorld().playSound(base, Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, 1f, 0.5f))
                        .pose(g, caida, 30, Easing.CUBIC_IN)
                        .run(() -> base.getWorld().spawnParticle(Particle.CLOUD, base.clone().add(away.clone().multiply(4)), 40, 2, 0.5, 2, 0.02))
                        .wait(40)
                        .run(() -> { g.remove(); g.restoreBlocks(); })
                        .play();
                p.sendMessage(P + "Árvore com " + arvore.size() + " blocos caindo (volta ao normal em seguida).");
            }
            case "pixel" -> {
                // carinha 5x5 de pixels (text displays) — a parte que o motor Bedrock desenha
                DisplayGroup g = dje.group(front.clone().add(0, 1, 0));
                int[][] face = {{0,1,1,1,0},{1,0,1,0,1},{1,1,1,1,1},{1,0,0,0,1},{0,1,1,1,0}};
                for (int y = 0; y < 5; y++)
                    for (int x = 0; x < 5; x++)
                        g.pixel(face[4 - y][x] == 1 ? Color.fromARGB(255, 255, 200, 0) : Color.fromARGB(255, 40, 20, 0),
                                x * 0.25f - 0.625f, y * 0.25f, 0f, 0.25f, 0.25f);
                dje.timeline()
                        .pose(g, Pose.identity().pivot(0, 0.625f, 0).rotateY((float) Math.PI), 40, Easing.EASE_IN_OUT)
                        .pose(g, Pose.identity(), 40, Easing.EASE_IN_OUT)
                        .wait(40).run(g::remove).play();
                p.sendMessage(P + "Pixel art de 25 pixels girando.");
            }
            case "camera" -> {
                Location c = p.getLocation();
                CameraPath path = new CameraPath();
                for (int i = 0; i <= 4; i++) {
                    double a = Math.toRadians(i * 90);
                    Location pt = c.clone().add(Math.sin(a) * 8, 4, Math.cos(a) * 8);
                    pt.setDirection(c.toVector().subtract(pt.toVector()));
                    path.add(pt);
                }
                dje.cinematic(p, path, 120, Easing.EASE_IN_OUT, () -> p.sendMessage(P + "Fim da cinemática."));
                p.sendMessage(P + "Cinemática de 6 segundos em volta de você.");
            }
            case "bloco" -> {
                Block alvo = p.getTargetBlockExact(8);
                if (alvo == null) {
                    p.sendMessage(P + "§cOlhe para um bloco.");
                    return;
                }
                dje.tempBlock(alvo, Material.BEDROCK.createBlockData(), 60, b ->
                        b.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, b.getLocation().add(0.5, 0.5, 0.5), 15, 0.4, 0.4, 0.4));
                p.sendMessage(P + "Bloco virou bedrock por 3 segundos.");
            }
            default -> p.sendMessage(P + "§cDemos: grupo, arvore, pixel, camera, bloco");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : List.of("status", "bedrock", "demo", "reload")) if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("demo")) {
            for (String s : List.of("grupo", "arvore", "pixel", "camera", "bloco")) if (s.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(s);
        } else if (args.length >= 2 && args[0].equalsIgnoreCase("bedrock") && plugin.bedrock().bridge() != null) {
            return plugin.bedrock().bridge().complete(Arrays.copyOfRange(args, 1, args.length));
        }
        return out;
    }
}
