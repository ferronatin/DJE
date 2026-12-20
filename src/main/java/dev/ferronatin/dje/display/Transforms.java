package dev.ferronatin.dje.display;

import org.bukkit.entity.Display;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Matrizes prontas para display entities. Lembrete: a ordem do JOML é lida da
 * direita para a esquerda (a última operação encadeada é a primeira aplicada).
 */
public final class Transforms {

    private Transforms() {
    }

    /** Lado do quadrado de um "pixel" de text display (" " com fundo) na escala 1. */
    public static final float PIXEL_WIDTH = 0.125f;
    public static final float PIXEL_HEIGHT = 0.25f;
    /** Deslocamento em X do fundo de um text display " ". */
    public static final float PIXEL_OFFSET_X = 0.05f;

    public static Matrix4f identity() {
        return new Matrix4f();
    }

    /** Bloco de 1x1x1 centralizado na posição da entidade (o padrão é o canto). */
    public static Matrix4f centered() {
        return new Matrix4f().translate(-0.5f, -0.5f, -0.5f);
    }

    /** Bloco centralizado em X/Z e apoiado no chão (Y começa em 0). */
    public static Matrix4f grounded() {
        return new Matrix4f().translate(-0.5f, 0f, -0.5f);
    }

    /** Bloco de tamanho {@code size}, centralizado. */
    public static Matrix4f centered(float size) {
        return new Matrix4f().scale(size).translate(-0.5f, -0.5f, -0.5f);
    }

    /**
     * Quadrado de 1x1 bloco feito com um text display " " (pixel de cor),
     * de (0,0) até (1,1) no plano XY local.
     */
    public static Matrix4f pixelUnit() {
        return new Matrix4f()
                .scale(1f / PIXEL_WIDTH, 1f / PIXEL_HEIGHT, 1f)
                .translate(PIXEL_OFFSET_X, 0f, 0f);
    }

    /** Pixel retangular de w x h blocos, com o canto inferior esquerdo em (x, y, z). */
    public static Matrix4f pixel(float x, float y, float z, float w, float h) {
        return new Matrix4f().translate(x, y, z).scale(w, h, 1f).mul(pixelUnit());
    }

    /** Rotação que leva o eixo {@code from} até a direção {@code to}. */
    public static Quaternionf rotationTo(Vector3f from, Vector3f to) {
        return new Quaternionf().rotationTo(from, new Vector3f(to).normalize());
    }

    /**
     * Bloco esticado de {@code from} até {@code to} (cabo, corrente, corda, viga).
     * O eixo Y do bloco vira a linha; {@code thickness} é a grossura em X/Z.
     * Posicione a entidade em {@code from} e use coordenadas relativas.
     */
    public static Matrix4f segment(Vector3f from, Vector3f to, float thickness) {
        Vector3f dir = new Vector3f(to).sub(from);
        float length = dir.length();
        if (length < 1e-6f) return new Matrix4f().scale(0f);
        return new Matrix4f()
                .translate(from)
                .rotate(rotationTo(new Vector3f(0, 1, 0), dir))
                .scale(thickness, length, thickness)
                .translate(-0.5f, 0f, -0.5f);
    }

    /** Rotação em volta de um ponto (pivô) e de um eixo, em radianos. */
    public static Matrix4f rotateAround(Vector3f pivot, Vector3f axis, float radians) {
        return new Matrix4f()
                .translate(pivot)
                .rotate(radians, new Vector3f(axis).normalize())
                .translate(-pivot.x, -pivot.y, -pivot.z);
    }

    public static Vector3f vec(Vector v) {
        return new Vector3f((float) v.getX(), (float) v.getY(), (float) v.getZ());
    }

    /** Aplica a matriz com interpolação de {@code ticks} (0 = na hora). */
    public static void apply(Display display, Matrix4f matrix, int ticks) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(Math.max(0, ticks));
        org.bukkit.util.Transformation fast = decompose(matrix);
        if (fast != null) display.setTransformation(fast);
        else display.setTransformationMatrix(matrix);
    }

    /**
     * Separa a matriz em translação + rotação + escala sem o SVD do jogo (que é lento), quando ela é
     * só giro e escala nos eixos (o caso de quase tudo no DJE). Devolve null se tiver cisalhamento.
     */
    public static org.bukkit.util.Transformation decompose(Matrix4f m) {
        Vector3f c0 = new Vector3f(m.m00(), m.m01(), m.m02());
        Vector3f c1 = new Vector3f(m.m10(), m.m11(), m.m12());
        Vector3f c2 = new Vector3f(m.m20(), m.m21(), m.m22());
        float sx = c0.length(), sy = c1.length(), sz = c2.length();
        if (sx < 1e-7f || sy < 1e-7f || sz < 1e-7f) return null;
        c0.div(sx); c1.div(sy); c2.div(sz);
        // colunas precisam ser perpendiculares (sem cisalhamento)
        if (Math.abs(c0.dot(c1)) > 1e-3f || Math.abs(c0.dot(c2)) > 1e-3f || Math.abs(c1.dot(c2)) > 1e-3f) return null;
        // base espelhada (determinante negativo): inverte um eixo da escala
        if (new Vector3f(c0).cross(c1).dot(c2) < 0) { c2.negate(); sz = -sz; }
        org.joml.Matrix3f r = new org.joml.Matrix3f(c0, c1, c2);
        Quaternionf q = new Quaternionf().setFromNormalized(r);
        return new org.bukkit.util.Transformation(
                new Vector3f(m.m30(), m.m31(), m.m32()), q, new Vector3f(sx, sy, sz), new Quaternionf());
    }
}
