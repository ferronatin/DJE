package dev.ferronatin.dje.model;

import dev.ferronatin.dje.display.Transforms;
import org.bukkit.Material;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Converte um {@link BBModel} em peças de display (veja {@link BakeOptions}).
 *
 * Cada face de cubo vira um ou mais "pixels" (text display " " com cor de fundo), posicionados
 * exatamente sobre a face; ou o cubo inteiro vira um BlockDisplay com o bloco de cor mais parecida.
 */
public final class ModelBaker {

    private static final String[] FACES = {"north", "south", "east", "west", "up", "down"};

    private ModelBaker() {
    }

    public static BakedModel bake(BBModel model, BakeOptions opt) {
        List<BakedModel.Part> parts = new ArrayList<>();
        List<FlatFace> flat = new ArrayList<>();
        for (int i = 0; i < model.elements.size(); i++) {
            BBModel.Element e = model.elements.get(i);
            int bone = model.elementBone.get(i);
            Matrix4f elem = elementMatrix(e);
            if (opt.mode == BakeOptions.Mode.BLOCOS) {
                bakeBlock(model, e, i, bone, elem, opt, parts);
            } else {
                int cap = opt.mode == BakeOptions.Mode.CORES ? 1 : opt.detail;
                for (String face : FACES) {
                    BBModel.Face f = e.faces().get(face);
                    if (f == null) continue;
                    if (opt.cull && hidden(model, i, face)) continue;
                    if (cap == 1 && !e.rotated()) {
                        // modo CORES: guarda para juntar faces vizinhas de mesma cor depois
                        List<BakedModel.Part> one = new ArrayList<>();
                        bakeFace(model, e, i, bone, elem, face, f, 1, opt, one);
                        if (!one.isEmpty()) flat.add(new FlatFace(face, e, i, bone, one.get(0).argb));
                        continue;
                    }
                    bakeFace(model, e, i, bone, elem, face, f, cap, opt, parts);
                }
            }
        }
        if (!flat.isEmpty()) mergeFlat(model, flat, parts);
        return new BakedModel(model, parts, opt.scale, opt.fullBright);
    }

    // ===================================================== juntar faces (CORES)

    /** Face de cor única de um cubo sem giro, num plano alinhado aos eixos. */
    private static final class FlatFace {
        final String face;
        final int axis;        // eixo da normal (0=x,1=y,2=z)
        final float plane;     // coordenada do plano
        float a1, a2, b1, b2;  // retângulo nos outros dois eixos
        final int element, bone, argb;
        final BBModel.Element source;
        boolean dead;

        FlatFace(String face, BBModel.Element e, int element, int bone, int argb) {
            this.face = face;
            this.element = element;
            this.bone = bone;
            this.argb = argb;
            this.source = e;
            float[] f = e.from(), t = e.to();
            switch (face) {
                case "east" -> { axis = 0; plane = t[0]; }
                case "west" -> { axis = 0; plane = f[0]; }
                case "up" -> { axis = 1; plane = t[1]; }
                case "down" -> { axis = 1; plane = f[1]; }
                case "south" -> { axis = 2; plane = t[2]; }
                default -> { axis = 2; plane = f[2]; }
            }
            int ia = axis == 0 ? 1 : 0, ib = axis == 2 ? 1 : 2;
            a1 = f[ia]; a2 = t[ia]; b1 = f[ib]; b2 = t[ib];
        }

        String key() {
            return face + "|" + bone + "|" + Math.round(plane * 1000) + "|" + argb;
        }
    }

    private static boolean eq(float x, float y) {
        return Math.abs(x - y) < 1e-3f;
    }

    /** Junta retângulos encostados de mesma cor no mesmo plano; cada resultado vira um pixel só. */
    private static void mergeFlat(BBModel model, List<FlatFace> faces, List<BakedModel.Part> out) {
        java.util.Map<String, List<FlatFace>> groups = new java.util.HashMap<>();
        for (FlatFace f : faces) groups.computeIfAbsent(f.key(), k -> new ArrayList<>()).add(f);
        Matrix4f unit = Transforms.pixelUnit();
        for (List<FlatFace> g : groups.values()) {
            boolean merged = true;
            while (merged) {
                merged = false;
                for (int i = 0; i < g.size(); i++) {
                    FlatFace p = g.get(i);
                    if (p.dead) continue;
                    for (int j = 0; j < g.size(); j++) {
                        FlatFace q = g.get(j);
                        if (i == j || q.dead) continue;
                        if (eq(p.b1, q.b1) && eq(p.b2, q.b2) && (eq(p.a2, q.a1) || eq(q.a2, p.a1))) {
                            p.a1 = Math.min(p.a1, q.a1); p.a2 = Math.max(p.a2, q.a2); q.dead = true; merged = true;
                        } else if (eq(p.a1, q.a1) && eq(p.a2, q.a2) && (eq(p.b2, q.b1) || eq(q.b2, p.b1))) {
                            p.b1 = Math.min(p.b1, q.b1); p.b2 = Math.max(p.b2, q.b2); q.dead = true; merged = true;
                        }
                    }
                }
            }
            for (FlatFace f : g) {
                if (f.dead) continue;
                float[] from = new float[3], to = new float[3];
                int ia = f.axis == 0 ? 1 : 0, ib = f.axis == 2 ? 1 : 2;
                from[f.axis] = f.plane; to[f.axis] = f.plane;
                from[ia] = f.a1; to[ia] = f.a2; from[ib] = f.b1; to[ib] = f.b2;
                Vector3f[] basis = faceBasis(f.face, from, to);
                Matrix4f rect = new Matrix4f(
                        basis[1].x, basis[1].y, basis[1].z, 0,
                        basis[2].x, basis[2].y, basis[2].z, 0,
                        basis[3].x, basis[3].y, basis[3].z, 0,
                        basis[0].x, basis[0].y, basis[0].z, 1);
                out.add(new BakedModel.Part(f.bone, f.element, f.source.name(), rect.mul(unit), f.argb, null,
                        f.source.from(), f.source.to()));
            }
        }
    }

    /** Giro do cubo em volta da origem dele (ordem ZYX, igual ao Blockbench). */
    static Matrix4f elementMatrix(BBModel.Element e) {
        Matrix4f m = new Matrix4f();
        if (!e.rotated()) return m;
        float[] o = e.origin(), r = e.rotation();
        return m.translate(o[0], o[1], o[2])
                .rotateZ((float) Math.toRadians(r[2]))
                .rotateY((float) Math.toRadians(r[1]))
                .rotateX((float) Math.toRadians(r[0]))
                .translate(-o[0], -o[1], -o[2]);
    }

    // ================================================================ faces

    /** Cantos da face vista de fora: O = canto inferior esquerdo, U = para a direita, V = para cima. */
    private static Vector3f[] faceBasis(String face, float[] a, float[] b) {
        float x1 = a[0], y1 = a[1], z1 = a[2], x2 = b[0], y2 = b[1], z2 = b[2];
        return switch (face) {
            case "north" -> new Vector3f[]{new Vector3f(x2, y1, z1), new Vector3f(x1 - x2, 0, 0), new Vector3f(0, y2 - y1, 0), new Vector3f(0, 0, -1)};
            case "south" -> new Vector3f[]{new Vector3f(x1, y1, z2), new Vector3f(x2 - x1, 0, 0), new Vector3f(0, y2 - y1, 0), new Vector3f(0, 0, 1)};
            case "east" -> new Vector3f[]{new Vector3f(x2, y1, z2), new Vector3f(0, 0, z1 - z2), new Vector3f(0, y2 - y1, 0), new Vector3f(1, 0, 0)};
            case "west" -> new Vector3f[]{new Vector3f(x1, y1, z1), new Vector3f(0, 0, z2 - z1), new Vector3f(0, y2 - y1, 0), new Vector3f(-1, 0, 0)};
            case "up" -> new Vector3f[]{new Vector3f(x1, y2, z2), new Vector3f(x2 - x1, 0, 0), new Vector3f(0, 0, z1 - z2), new Vector3f(0, 1, 0)};
            default -> new Vector3f[]{new Vector3f(x1, y1, z1), new Vector3f(x2 - x1, 0, 0), new Vector3f(0, 0, z2 - z1), new Vector3f(0, -1, 0)};
        };
    }

    private static void bakeFace(BBModel model, BBModel.Element e, int index, int bone, Matrix4f elem, String face,
                                 BBModel.Face f, int cap, BakeOptions opt, List<BakedModel.Part> out) {
        Vector3f[] basis = faceBasis(face, e.from(), e.to());
        if (basis[1].lengthSquared() < 1e-8f || basis[2].lengthSquared() < 1e-8f) return; // face sem área
        if (f.texture() < 0 || f.texture() >= model.textures.size()) return;
        BBModel.Texture tex = model.textures.get(f.texture());
        BufferedImage img = tex.image();
        float sx = img.getWidth() / (float) tex.uvWidth(), sy = img.getHeight() / (float) tex.uvHeight();
        int texW = Math.max(1, Math.round(Math.abs(f.u2() - f.u1()) * sx));
        int texH = Math.max(1, Math.round(Math.abs(f.v2() - f.v1()) * sy));
        if (Math.abs(f.u2() - f.u1()) < 1e-6 || Math.abs(f.v2() - f.v1()) < 1e-6) return;
        boolean swap = f.rotation() == 90 || f.rotation() == 270;
        int cols = Math.min(cap, swap ? texH : texW), rows = Math.min(cap, swap ? texW : texH);
        int samplesX = Math.min(8, Math.max(1, (swap ? texH : texW) / cols));
        int samplesY = Math.min(8, Math.max(1, (swap ? texW : texH) / rows));

        // cor de cada célula (0 = transparente): a cor que mais aparece nela, para o pixel art ficar nítido
        int[][] grid = new int[rows][cols];
        java.util.HashMap<Integer, Integer> votes = new java.util.HashMap<>();
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < cols; i++) {
                votes.clear();
                int n = 0, total = 0;
                for (int sj = 0; sj < samplesY; sj++) {
                    for (int si = 0; si < samplesX; si++) {
                        float s = (i + (si + 0.5f) / samplesX) / cols, t = (j + (sj + 0.5f) / samplesY) / rows;
                        float[] st = rotate(s, t, f.rotation());
                        float u = f.u1() + (f.u2() - f.u1()) * st[0], v = f.v1() + (f.v2() - f.v1()) * st[1];
                        int px = clamp((int) Math.floor(u * sx), img.getWidth()), py = clamp((int) Math.floor(v * sy), img.getHeight());
                        int argb = img.getRGB(px, py);
                        total++;
                        if ((argb >>> 24) < 128) continue;
                        argb |= 0xFF000000;
                        if (opt.colorFilter != null) argb = opt.colorFilter.applyAsInt(argb) | 0xFF000000;
                        if (opt.quantize > 1) argb = quantize(argb, opt.quantize);
                        votes.merge(argb, 1, Integer::sum);
                        n++;
                    }
                }
                if (n * 2 < total) { grid[j][i] = 0; continue; }
                int best = 0, bestCount = -1;
                for (java.util.Map.Entry<Integer, Integer> v : votes.entrySet()) {
                    if (v.getValue() > bestCount) { best = v.getKey(); bestCount = v.getValue(); }
                }
                grid[j][i] = best;
            }
        }

        // junta células vizinhas de mesma cor em retângulos
        boolean[][] used = new boolean[rows][cols];
        Matrix4f unit = Transforms.pixelUnit();
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < cols; i++) {
                int c = grid[j][i];
                if (used[j][i] || c == 0) continue;
                int w = 1;
                while (i + w < cols && !used[j][i + w] && grid[j][i + w] == c) w++;
                int h = 1;
                outer:
                while (j + h < rows) {
                    for (int k = 0; k < w; k++) if (used[j + h][i + k] || grid[j + h][i + k] != c) break outer;
                    h++;
                }
                for (int y = j; y < j + h; y++) for (int x = i; x < i + w; x++) used[y][x] = true;

                float u0 = i / (float) cols, du = w / (float) cols;
                float v0 = 1f - (j + h) / (float) rows, dv = h / (float) rows;
                Vector3f o = new Vector3f(basis[0]).add(new Vector3f(basis[1]).mul(u0)).add(new Vector3f(basis[2]).mul(v0));
                Vector3f U = new Vector3f(basis[1]).mul(du), V = new Vector3f(basis[2]).mul(dv), N = basis[3];
                Matrix4f rect = new Matrix4f(
                        U.x, U.y, U.z, 0,
                        V.x, V.y, V.z, 0,
                        N.x, N.y, N.z, 0,
                        o.x, o.y, o.z, 1);
                Matrix4f local = new Matrix4f(elem).mul(rect).mul(unit);
                out.add(new BakedModel.Part(bone, index, e.name(), local, c, null, e.from(), e.to()));
            }
        }
    }

    /** Coordenadas da face (s,t a partir do canto superior esquerdo) → coordenadas na região da textura. */
    private static float[] rotate(float s, float t, int rotation) {
        return switch (rotation) {
            case 90 -> new float[]{t, 1 - s};
            case 180 -> new float[]{1 - s, 1 - t};
            case 270 -> new float[]{1 - t, s};
            default -> new float[]{s, t};
        };
    }

    // ================================================================ blocos

    private static void bakeBlock(BBModel model, BBModel.Element e, int index, int bone, Matrix4f elem, BakeOptions opt, List<BakedModel.Part> out) {
        long r = 0, g = 0, b = 0, n = 0;
        for (Map.Entry<String, BBModel.Face> fe : e.faces().entrySet()) {
            BBModel.Face f = fe.getValue();
            if (f.texture() < 0 || f.texture() >= model.textures.size()) continue;
            BBModel.Texture tex = model.textures.get(f.texture());
            BufferedImage img = tex.image();
            float sx = img.getWidth() / (float) tex.uvWidth(), sy = img.getHeight() / (float) tex.uvHeight();
            for (int sj = 0; sj < 6; sj++) {
                for (int si = 0; si < 6; si++) {
                    float u = f.u1() + (f.u2() - f.u1()) * (si + 0.5f) / 6, v = f.v1() + (f.v2() - f.v1()) * (sj + 0.5f) / 6;
                    int argb = img.getRGB(clamp((int) (u * sx), img.getWidth()), clamp((int) (v * sy), img.getHeight()));
                    if ((argb >>> 24) < 128) continue;
                    if (opt.colorFilter != null) argb = opt.colorFilter.applyAsInt(argb);
                    r += (argb >> 16) & 255; g += (argb >> 8) & 255; b += argb & 255; n++;
                }
            }
        }
        if (n == 0) return;
        Material mat = BlockPalette.nearest((int) (r / n), (int) (g / n), (int) (b / n));
        float[] a = e.from(), c = e.to();
        // cubos achatados (planos) ganham uma espessura mínima para aparecer
        float dx = Math.max(0.2f, c[0] - a[0]), dy = Math.max(0.2f, c[1] - a[1]), dz = Math.max(0.2f, c[2] - a[2]);
        float ox = (c[0] - a[0]) < 0.2f ? (a[0] + c[0]) / 2 - 0.1f : a[0];
        float oy = (c[1] - a[1]) < 0.2f ? (a[1] + c[1]) / 2 - 0.1f : a[1];
        float oz = (c[2] - a[2]) < 0.2f ? (a[2] + c[2]) / 2 - 0.1f : a[2];
        Matrix4f local = new Matrix4f(elem).translate(ox, oy, oz).scale(dx, dy, dz);
        out.add(new BakedModel.Part(bone, index, e.name(), local, 0, mat, a, c));
    }

    // ================================================================ ajuda

    /**
     * Face coberta por outros cubos parados do mesmo osso (um ou vários juntos): ninguém vê,
     * então não vira entidade. Confere uma grade de pontos logo para fora da face.
     */
    private static boolean hidden(BBModel m, int index, String face) {
        BBModel.Element e = m.elements.get(index);
        if (e.rotated()) return false;
        int bone = m.elementBone.get(index);
        Vector3f[] basis = faceBasis(face, e.from(), e.to());
        Vector3f n = new Vector3f(basis[3]).mul(0.02f);
        List<BBModel.Element> near = new ArrayList<>();
        float[] a = e.from(), b = e.to();
        for (int k = 0; k < m.elements.size(); k++) {
            if (k == index) continue;
            BBModel.Element o = m.elements.get(k);
            if (o.rotated() || m.elementBone.get(k) != bone) continue;
            if (o.to()[0] < a[0] - 0.05f || o.from()[0] > b[0] + 0.05f || o.to()[1] < a[1] - 0.05f || o.from()[1] > b[1] + 0.05f
                    || o.to()[2] < a[2] - 0.05f || o.from()[2] > b[2] + 0.05f) continue;
            near.add(o);
        }
        if (near.isEmpty()) return false;
        int g = 5;
        for (int j = 0; j < g; j++) {
            for (int i = 0; i < g; i++) {
                float s = 0.02f + 0.96f * i / (g - 1), t = 0.02f + 0.96f * j / (g - 1);
                Vector3f q = new Vector3f(basis[0]).add(new Vector3f(basis[1]).mul(s)).add(new Vector3f(basis[2]).mul(t)).add(n);
                boolean covered = false;
                for (BBModel.Element o : near) {
                    if (q.x > o.from()[0] && q.x < o.to()[0] && q.y > o.from()[1] && q.y < o.to()[1] && q.z > o.from()[2] && q.z < o.to()[2]) {
                        covered = true;
                        break;
                    }
                }
                if (!covered) return false;
            }
        }
        return true;
    }

    private static int clamp(int v, int max) {
        return Math.max(0, Math.min(max - 1, v));
    }

    private static int quantize(int argb, int step) {
        int r = Math.min(255, ((argb >> 16) & 255) / step * step + step / 2);
        int g = Math.min(255, ((argb >> 8) & 255) / step * step + step / 2);
        int b = Math.min(255, (argb & 255) / step * step + step / 2);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
