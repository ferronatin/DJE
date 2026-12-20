package dev.ferronatin.dje.display;

import org.bukkit.Color;
import org.bukkit.entity.Display;
import org.joml.Matrix4f;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Opções comuns a qualquer display criado pelo DJE. Todos os métodos devolvem
 * o próprio objeto, para encadear:
 *
 * <pre>
 * DisplayOptions.of().matrix(Transforms.centered()).glow(Color.RED).viewRange(2f)
 * </pre>
 */
public final class DisplayOptions {

    Matrix4f matrix;
    Display.Billboard billboard = Display.Billboard.FIXED;
    Display.Brightness brightness;
    Color glow;
    float viewRange = 1.5f;
    float shadowRadius = 0f;
    float shadowStrength = 1f;
    float width = 0f;
    float height = 0f;
    int teleportDuration = 0;
    boolean persistent = false;
    final Set<String> tags = new LinkedHashSet<>();

    public static DisplayOptions of() {
        return new DisplayOptions();
    }

    /** Transformação inicial (veja {@link Transforms}). */
    public DisplayOptions matrix(Matrix4f matrix) {
        this.matrix = matrix == null ? null : new Matrix4f(matrix);
        return this;
    }

    public DisplayOptions billboard(Display.Billboard billboard) {
        this.billboard = billboard;
        return this;
    }

    /** Luz fixa (0 a 15). Útil para modelos que não podem ficar escuros. */
    public DisplayOptions brightness(int block, int sky) {
        this.brightness = new Display.Brightness(block, sky);
        return this;
    }

    public DisplayOptions fullBright() {
        return brightness(15, 15);
    }

    /** Contorno brilhante com cor. */
    public DisplayOptions glow(Color color) {
        this.glow = color;
        return this;
    }

    /** Multiplicador da distância de visão (1.0 = 64 blocos). */
    public DisplayOptions viewRange(float range) {
        this.viewRange = range;
        return this;
    }

    public DisplayOptions shadow(float radius, float strength) {
        this.shadowRadius = radius;
        this.shadowStrength = strength;
        return this;
    }

    /**
     * Caixa de corte do cliente. 0 (padrão) desliga o corte: o display sempre é
     * desenhado. Para modelos grandes, colocar o tamanho real economiza FPS.
     */
    public DisplayOptions cullBox(float width, float height) {
        this.width = width;
        this.height = height;
        return this;
    }

    /** Ticks de interpolação de teleporte (movimento liso ao mudar de lugar). */
    public DisplayOptions teleportDuration(int ticks) {
        this.teleportDuration = ticks;
        return this;
    }

    /**
     * Se true, a entidade é salva no mundo e NÃO é apagada quando o seu plugin
     * desliga (você cuida dela). Padrão false: some ao descarregar o chunk e é
     * limpa automaticamente.
     */
    public DisplayOptions persistent(boolean persistent) {
        this.persistent = persistent;
        return this;
    }

    /** Tag de scoreboard extra. */
    public DisplayOptions tag(String tag) {
        this.tags.add(tag);
        return this;
    }

    public boolean isPersistent() {
        return persistent;
    }

    /** Matriz escolhida (ou null se nenhuma). */
    public Matrix4f matrixOrNull() {
        return matrix == null ? null : new Matrix4f(matrix);
    }

    /** Aplica as opções num display já criado. */
    public void applyTo(Display d) {
        d.setPersistent(persistent);
        d.setBillboard(billboard);
        if (brightness != null) d.setBrightness(brightness);
        if (glow != null) {
            d.setGlowing(true);
            d.setGlowColorOverride(glow);
        }
        d.setViewRange(viewRange);
        d.setShadowRadius(shadowRadius);
        d.setShadowStrength(shadowStrength);
        d.setDisplayWidth(width);
        d.setDisplayHeight(height);
        d.setTeleportDuration(teleportDuration);
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(0);
        if (matrix != null) d.setTransformationMatrix(matrix);
        for (String t : tags) d.addScoreboardTag(t);
    }
}
