package dev.ferronatin.dje.display;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Posição, rotação e escala de um {@link DisplayGroup} inteiro, em volta de um
 * pivô. É imutável: cada método devolve uma pose nova.
 *
 * <pre>
 * // árvore tombando 90° para o leste, girando na base
 * Pose caida = Pose.identity().pivot(0.5f, 0f, 0.5f).rotateZ((float) -Math.PI / 2);
 * </pre>
 *
 * Duas poses podem ser misturadas com {@link #lerp}: posição e escala em linha
 * reta e rotação por slerp (sem deformar o modelo no meio do caminho).
 */
public final class Pose {

    private final Vector3f translation;
    private final Quaternionf rotation;
    private final Vector3f scale;
    private final Vector3f pivot;

    private Pose(Vector3f translation, Quaternionf rotation, Vector3f scale, Vector3f pivot) {
        this.translation = translation;
        this.rotation = rotation;
        this.scale = scale;
        this.pivot = pivot;
    }

    public static Pose identity() {
        return new Pose(new Vector3f(), new Quaternionf(), new Vector3f(1, 1, 1), new Vector3f());
    }

    public Vector3f translation() { return new Vector3f(translation); }
    public Quaternionf rotation() { return new Quaternionf(rotation); }
    public Vector3f scale() { return new Vector3f(scale); }
    public Vector3f pivot() { return new Vector3f(pivot); }

    /** Ponto em volta do qual a rotação e a escala acontecem (coordenadas do grupo). */
    public Pose pivot(float x, float y, float z) {
        return new Pose(translation(), rotation(), scale(), new Vector3f(x, y, z));
    }

    /** Deslocamento absoluto (substitui o anterior). */
    public Pose at(float x, float y, float z) {
        return new Pose(new Vector3f(x, y, z), rotation(), scale(), pivot());
    }

    /** Soma um deslocamento. */
    public Pose translate(float x, float y, float z) {
        return new Pose(translation().add(x, y, z), rotation(), scale(), pivot());
    }

    /** Rotação absoluta (substitui a anterior). */
    public Pose rotation(Quaternionf q) {
        return new Pose(translation(), new Quaternionf(q), scale(), pivot());
    }

    /** Soma uma rotação em volta de um eixo (radianos). */
    public Pose rotate(Vector3f axis, float radians) {
        Quaternionf q = new Quaternionf().rotateAxis(radians, new Vector3f(axis).normalize()).mul(rotation);
        return new Pose(translation(), q, scale(), pivot());
    }

    public Pose rotateX(float radians) { return rotate(new Vector3f(1, 0, 0), radians); }
    public Pose rotateY(float radians) { return rotate(new Vector3f(0, 1, 0), radians); }
    public Pose rotateZ(float radians) { return rotate(new Vector3f(0, 0, 1), radians); }

    /** Escala absoluta. */
    public Pose scale(float x, float y, float z) {
        return new Pose(translation(), rotation(), new Vector3f(x, y, z), pivot());
    }

    public Pose scale(float uniform) {
        return scale(uniform, uniform, uniform);
    }

    /** Matriz final: T · P · R · S · P⁻¹. */
    public Matrix4f toMatrix() {
        return new Matrix4f()
                .translate(translation)
                .translate(pivot)
                .rotate(rotation)
                .scale(scale)
                .translate(-pivot.x, -pivot.y, -pivot.z);
    }

    /** Mistura de {@code a} (t=0) até {@code b} (t=1). */
    public static Pose lerp(Pose a, Pose b, float t) {
        return new Pose(
                a.translation().lerp(b.translation, t),
                a.rotation().slerp(b.rotation, t),
                a.scale().lerp(b.scale, t),
                a.pivot().lerp(b.pivot, t));
    }

    @Override
    public String toString() {
        return "Pose{t=" + translation + ", r=" + rotation + ", s=" + scale + ", p=" + pivot + '}';
    }
}
