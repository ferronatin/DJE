package dev.ferronatin.dje.model;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.PrintWriter;

/** Só roda com -Ddje.dump=pasta: converte os .bbmodel da pasta e grava os quads para conferir em imagem. */
class BakeDumpTest {

    @Test
    void dump() throws Exception {
        String dir = System.getProperty("dje.dump");
        if (dir == null) return;
        String modes = System.getProperty("dje.modes", "CORES,DETALHE");
        float time = Float.parseFloat(System.getProperty("dje.time", "-1"));
        String animName = System.getProperty("dje.anim", "");
        for (File f : new File(dir).listFiles((d, n) -> n.endsWith(".bbmodel"))) {
            BBModel m = BBModel.load(f);
            for (String mode : modes.split(",")) {
                BakedModel baked = ModelBaker.bake(m, BakeOptions.of().mode(BakeOptions.Mode.parse(mode)).detail(Integer.getInteger("dje.detail", 8)).quantize(Integer.getInteger("dje.quant", 0)));
                BBModel.Animation anim = animName.isEmpty() ? null : m.animation(animName);
                Matrix4f[] world = baked.boneWorld(anim, Math.max(0, time));
                File out = new File(dir, f.getName() + "." + mode + (anim != null ? "." + animName + "@" + time : "") + ".quads");
                try (PrintWriter w = new PrintWriter(out)) {
                    for (BakedModel.Part p : baked.parts) {
                        Matrix4f full = new Matrix4f();
                        if (p.bone >= 0) full.set(world[p.bone]);
                        full.mul(p.local);
                        if (p.isPixel()) {
                            // fundo do text display: x -0.05..0.075, y 0..0.25
                            float[][] c = {{-0.05f, 0}, {0.075f, 0}, {0.075f, 0.25f}, {-0.05f, 0.25f}};
                            StringBuilder sb = new StringBuilder("P " + Integer.toHexString(p.argb & 0xFFFFFF));
                            for (float[] q : c) { Vector3f v = full.transformPosition(new Vector3f(q[0], q[1], 0)); sb.append(' ').append(v.x).append(' ').append(v.y).append(' ').append(v.z); }
                            w.println(sb);
                        } else {
                            StringBuilder sb = new StringBuilder("B " + p.block.name());
                            for (int i = 0; i < 8; i++) { Vector3f v = full.transformPosition(new Vector3f(i & 1, (i >> 1) & 1, (i >> 2) & 1)); sb.append(' ').append(v.x).append(' ').append(v.y).append(' ').append(v.z); }
                            w.println(sb);
                        }
                    }
                }
                System.out.println(f.getName() + " " + mode + ": " + baked.size() + " partes");
            }
        }
    }
}
