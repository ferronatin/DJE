package dev.ferronatin.dje.model;

import org.bukkit.Material;
import org.joml.Matrix4f;

import java.util.Collections;
import java.util.List;

/**
 * Modelo já convertido em peças de display, pronto para colocar no mundo com
 * {@link dev.ferronatin.dje.DJEContext#spawnModel}. Pode ser usado por quantas cópias quiser.
 */
public final class BakedModel {

    /** Uma peça: um pixel (text display de cor) ou um bloco. Matriz em unidades do Blockbench. */
    public static final class Part {
        final int bone;
        final int element;
        final String elementName;
        final Matrix4f local;
        final int argb;          // pixel
        final Material block;     // bloco
        final float[] from, to;

        Part(int bone, int element, String elementName, Matrix4f local, int argb, Material block, float[] from, float[] to) {
            this.bone = bone;
            this.element = element;
            this.elementName = elementName;
            this.local = local;
            this.argb = argb;
            this.block = block;
            this.from = from;
            this.to = to;
        }

        public boolean isPixel() { return block == null; }
        public int bone() { return bone; }
        public int element() { return element; }
        public String elementName() { return elementName; }
        /** Canto mínimo do cubo de origem (unidades do Blockbench). */
        public float[] from() { return from.clone(); }
        public float[] to() { return to.clone(); }
        public Matrix4f local() { return new Matrix4f(local); }
        public int argb() { return argb; }
        public Material block() { return block; }
    }

    final BBModel source;
    final List<Part> parts;
    final float scale;
    final boolean fullBright;

    BakedModel(BBModel source, List<Part> parts, float scale, boolean fullBright) {
        this.source = source;
        this.parts = parts;
        this.scale = scale;
        this.fullBright = fullBright;
    }

    public String name() { return source.name; }
    public List<Part> parts() { return Collections.unmodifiableList(parts); }
    public int size() { return parts.size(); }
    public float scale() { return scale; }
    public BBModel source() { return source; }

    public List<String> animations() {
        return source.animations.stream().map(BBModel.Animation::name).toList();
    }

    /** Nome do osso de uma peça ("" se não tem). */
    public String boneName(Part p) {
        return p.bone < 0 ? "" : source.bones.get(p.bone).name();
    }

    /** True se a peça pertence ao osso {@code name} ou a algum filho dele. */
    public boolean inBone(Part p, String name) {
        int b = p.bone;
        while (b >= 0) {
            if (source.bones.get(b).name().equalsIgnoreCase(name)) return true;
            b = source.bones.get(b).parent();
        }
        return false;
    }

    // ============================================================ animação

    /**
     * Matriz de cada osso no espaço do modelo (unidades do Blockbench) num instante da animação.
     * {@code anim} null = pose de descanso.
     */
    Matrix4f[] boneWorld(BBModel.Animation anim, float time) {
        int n = source.bones.size();
        Matrix4f[] world = new Matrix4f[n];
        float[][] rot = new float[n][], pos = new float[n][], scl = new float[n][];
        if (anim != null) {
            for (BBModel.Animator a : anim.animators()) {
                rot[a.bone()] = sample(a.channels().get("rotation"), time, 0f);
                pos[a.bone()] = sample(a.channels().get("position"), time, 0f);
                scl[a.bone()] = sample(a.channels().get("scale"), time, 1f);
            }
        }
        for (int i = 0; i < n; i++) {
            BBModel.Bone b = source.bones.get(i);
            float[] o = b.origin();
            float rx = b.rotation()[0], ry = b.rotation()[1], rz = b.rotation()[2];
            float px = 0, py = 0, pz = 0;
            // convenção das animações do Blockbench: X e Y da rotação e X da posição vão invertidos
            if (rot[i] != null) { rx -= rot[i][0]; ry -= rot[i][1]; rz += rot[i][2]; }
            if (pos[i] != null) { px = -pos[i][0]; py = pos[i][1]; pz = pos[i][2]; }
            Matrix4f m = new Matrix4f();
            if (b.parent() >= 0) m.set(world[b.parent()]);
            m.translate(o[0] + px, o[1] + py, o[2] + pz)
                    .rotateZ((float) Math.toRadians(rz))
                    .rotateY((float) Math.toRadians(ry))
                    .rotateX((float) Math.toRadians(rx));
            if (scl[i] != null) m.scale(scl[i][0], scl[i][1], scl[i][2]);
            m.translate(-o[0], -o[1], -o[2]);
            world[i] = m;
        }
        return world;
    }

    private static float[] sample(List<BBModel.Keyframe> kfs, float t, float def) {
        if (kfs == null || kfs.isEmpty()) return null;
        if (t <= kfs.get(0).time()) return vec(kfs.get(0));
        BBModel.Keyframe last = kfs.get(kfs.size() - 1);
        if (t >= last.time()) return vec(last);
        int k = 0;
        while (k < kfs.size() - 2 && kfs.get(k + 1).time() <= t) k++;
        BBModel.Keyframe a = kfs.get(k), b = kfs.get(k + 1);
        float span = b.time() - a.time();
        float u = span <= 0 ? 0 : (t - a.time()) / span;
        if ("step".equals(a.interpolation())) return vec(a);
        if ("catmullrom".equals(a.interpolation()) || "catmullrom".equals(b.interpolation())) {
            BBModel.Keyframe p0 = kfs.get(Math.max(0, k - 1)), p3 = kfs.get(Math.min(kfs.size() - 1, k + 2));
            return new float[]{catmull(p0.x(), a.x(), b.x(), p3.x(), u), catmull(p0.y(), a.y(), b.y(), p3.y(), u),
                    catmull(p0.z(), a.z(), b.z(), p3.z(), u)};
        }
        return new float[]{a.x() + (b.x() - a.x()) * u, a.y() + (b.y() - a.y()) * u, a.z() + (b.z() - a.z()) * u};
    }

    private static float[] vec(BBModel.Keyframe k) {
        return new float[]{k.x(), k.y(), k.z()};
    }

    private static float catmull(float p0, float p1, float p2, float p3, float t) {
        float t2 = t * t, t3 = t2 * t;
        return 0.5f * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3);
    }
}
