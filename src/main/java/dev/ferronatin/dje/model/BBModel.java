package dev.ferronatin.dje.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Um arquivo {@code .bbmodel} do Blockbench (formato "free"/genérico), lido como está:
 * cubos, grupos (ossos), texturas embutidas e animações.
 *
 * Unidades: as do Blockbench (16 = 1 bloco). Quem converte para displays é o {@link ModelBaker}.
 */
public final class BBModel {

    /** Face de um cubo: região da textura (u1,v1,u2,v2 no espaço de UV), textura e giro. */
    public record Face(float u1, float v1, float u2, float v2, int texture, int rotation) { }

    /** Cubo. {@code faces} por nome: north, south, east, west, up, down. */
    public record Element(String name, String uuid, float[] from, float[] to, float[] origin, float[] rotation,
                          Map<String, Face> faces) {
        public boolean rotated() {
            return rotation != null && (rotation[0] != 0 || rotation[1] != 0 || rotation[2] != 0);
        }
    }

    /** Grupo/osso. {@code parent} = índice do pai (−1 = raiz). */
    public record Bone(String name, String uuid, float[] origin, float[] rotation, int parent) { }

    /** Textura decodificada + tamanho do espaço de UV dela. */
    public record Texture(String name, BufferedImage image, int uvWidth, int uvHeight) { }

    /** Um keyframe: tempo (s), valores x/y/z e interpolação (linear, catmullrom, step). */
    public record Keyframe(float time, float x, float y, float z, String interpolation) { }

    /** Keyframes de um osso, por canal (rotation, position, scale), já ordenados por tempo. */
    public record Animator(int bone, Map<String, List<Keyframe>> channels) { }

    /** Animação: duração (s), modo (loop, once, hold) e animadores. */
    public record Animation(String name, float length, String loop, List<Animator> animators) { }

    public final String name;
    public final List<Element> elements = new ArrayList<>();
    public final List<Bone> bones = new ArrayList<>();
    /** Osso dono de cada elemento (−1 = nenhum, fica na raiz). */
    public final List<Integer> elementBone = new ArrayList<>();
    public final List<Texture> textures = new ArrayList<>();
    public final List<Animation> animations = new ArrayList<>();

    private BBModel(String name) {
        this.name = name;
    }

    // ================================================================ leitura

    public static BBModel load(File file) throws IOException {
        try (InputStream in = Files.newInputStream(file.toPath())) {
            return load(in, file.getName().replaceFirst("\\.bbmodel$", ""));
        }
    }

    public static BBModel load(InputStream in, String fallbackName) throws IOException {
        JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        BBModel m = new BBModel(str(root, "name", fallbackName));

        // cubos
        Map<String, Integer> elementByUuid = new HashMap<>();
        for (JsonElement je : arr(root, "elements")) {
            JsonObject e = je.getAsJsonObject();
            String type = str(e, "type", "cube");
            if (!type.equals("cube") || !e.has("from")) continue; // malhas livres não são suportadas
            Map<String, Face> faces = new LinkedHashMap<>();
            JsonObject fo = e.has("faces") ? e.getAsJsonObject("faces") : new JsonObject();
            for (Map.Entry<String, JsonElement> f : fo.entrySet()) {
                JsonObject fc = f.getValue().getAsJsonObject();
                if (!fc.has("uv") || !fc.has("texture") || fc.get("texture").isJsonNull()) continue;
                float[] uv = floats(fc.getAsJsonArray("uv"), 4);
                int tex;
                try { tex = fc.get("texture").getAsInt(); } catch (Exception ex) { tex = 0; }
                int rot = fc.has("rotation") ? fc.get("rotation").getAsInt() : 0;
                faces.put(f.getKey(), new Face(uv[0], uv[1], uv[2], uv[3], tex, ((rot % 360) + 360) % 360));
            }
            float[] from = floats(e.getAsJsonArray("from"), 3), to = floats(e.getAsJsonArray("to"), 3);
            float inflate = e.has("inflate") ? e.get("inflate").getAsFloat() : 0;
            if (inflate != 0) for (int i = 0; i < 3; i++) { from[i] -= inflate; to[i] += inflate; }
            Element el = new Element(str(e, "name", "cube"), str(e, "uuid", ""), from, to,
                    e.has("origin") ? floats(e.getAsJsonArray("origin"), 3) : new float[3],
                    e.has("rotation") ? floats(e.getAsJsonArray("rotation"), 3) : null, faces);
            elementByUuid.put(el.uuid(), m.elements.size());
            m.elements.add(el);
            m.elementBone.add(-1);
        }

        // grupos: no formato novo ficam em "groups" e o outliner só tem uuids;
        // no antigo, o próprio outliner tem os objetos dos grupos.
        Map<String, JsonObject> groupData = new HashMap<>();
        for (JsonElement je : arr(root, "groups")) {
            JsonObject g = je.getAsJsonObject();
            groupData.put(str(g, "uuid", ""), g);
        }
        walkOutliner(m, arr(root, "outliner"), -1, groupData, elementByUuid);

        // texturas
        for (JsonElement je : arr(root, "textures")) {
            JsonObject t = je.getAsJsonObject();
            BufferedImage img = null;
            String src = str(t, "source", "");
            if (src.startsWith("data:")) {
                byte[] bytes = Base64.getDecoder().decode(src.substring(src.indexOf(',') + 1));
                img = ImageIO.read(new ByteArrayInputStream(bytes));
            }
            if (img == null) throw new IOException("Textura não embutida no .bbmodel: " + str(t, "name", "?")
                    + " (no Blockbench: clique com o direito na textura > Embutir/Internal)");
            int w = t.has("uv_width") ? t.get("uv_width").getAsInt() : img.getWidth();
            int h = t.has("uv_height") ? t.get("uv_height").getAsInt() : img.getHeight();
            if (w <= 0) w = img.getWidth();
            if (h <= 0) h = img.getHeight();
            m.textures.add(new Texture(str(t, "name", "textura"), img, w, h));
        }
        // texturas sem uv_width em arquivos antigos usam a "resolution" do projeto
        if (root.has("resolution")) {
            JsonObject r = root.getAsJsonObject("resolution");
            for (int i = 0; i < m.textures.size(); i++) {
                Texture t = m.textures.get(i);
                JsonObject tj = arr(root, "textures").get(i).getAsJsonObject();
                if (!tj.has("uv_width")) m.textures.set(i, new Texture(t.name(), t.image(), r.get("width").getAsInt(), r.get("height").getAsInt()));
            }
        }

        // animações
        Map<String, Integer> boneByUuid = new HashMap<>();
        for (int i = 0; i < m.bones.size(); i++) boneByUuid.put(m.bones.get(i).uuid(), i);
        for (JsonElement je : arr(root, "animations")) {
            JsonObject a = je.getAsJsonObject();
            List<Animator> animators = new ArrayList<>();
            if (a.has("animators")) {
                for (Map.Entry<String, JsonElement> an : a.getAsJsonObject("animators").entrySet()) {
                    JsonObject ao = an.getValue().getAsJsonObject();
                    if (!"bone".equals(str(ao, "type", "bone"))) continue;
                    Integer bone = boneByUuid.get(an.getKey());
                    if (bone == null) continue;
                    Map<String, List<Keyframe>> channels = new HashMap<>();
                    for (JsonElement ke : arr(ao, "keyframes")) {
                        JsonObject k = ke.getAsJsonObject();
                        JsonArray dps = k.getAsJsonArray("data_points");
                        if (dps == null || dps.isEmpty()) continue;
                        JsonObject dp = dps.get(0).getAsJsonObject();
                        channels.computeIfAbsent(str(k, "channel", "rotation"), c -> new ArrayList<>())
                                .add(new Keyframe(k.get("time").getAsFloat(), num(dp, "x"), num(dp, "y"), num(dp, "z"),
                                        str(k, "interpolation", "linear")));
                    }
                    for (List<Keyframe> list : channels.values()) list.sort((x, y) -> Float.compare(x.time(), y.time()));
                    animators.add(new Animator(bone, channels));
                }
            }
            m.animations.add(new Animation(str(a, "name", "animacao"), a.has("length") ? a.get("length").getAsFloat() : 1f,
                    str(a, "loop", "once"), animators));
        }
        return m;
    }

    private static void walkOutliner(BBModel m, JsonArray nodes, int parent, Map<String, JsonObject> groupData, Map<String, Integer> elementByUuid) {
        for (JsonElement n : nodes) {
            if (n.isJsonPrimitive()) {
                Integer el = elementByUuid.get(n.getAsString());
                if (el != null) m.elementBone.set(el, parent);
                continue;
            }
            JsonObject node = n.getAsJsonObject();
            String uuid = str(node, "uuid", "");
            JsonObject g = groupData.getOrDefault(uuid, node);
            Bone b = new Bone(str(g, "name", str(node, "name", "grupo")), uuid,
                    g.has("origin") ? floats(g.getAsJsonArray("origin"), 3) : new float[3],
                    g.has("rotation") && g.get("rotation").isJsonArray() ? floats(g.getAsJsonArray("rotation"), 3) : new float[3],
                    parent);
            int index = m.bones.size();
            m.bones.add(b);
            walkOutliner(m, arr(node, "children"), index, groupData, elementByUuid);
        }
    }

    // ================================================================ ajuda

    public int bone(String name) {
        for (int i = 0; i < bones.size(); i++) if (bones.get(i).name().equalsIgnoreCase(name)) return i;
        return -1;
    }

    public Animation animation(String name) {
        for (Animation a : animations) if (a.name().equalsIgnoreCase(name)) return a;
        String simple = name.toLowerCase(Locale.ROOT).replace(' ', '_');
        for (Animation a : animations) if (a.name().toLowerCase(Locale.ROOT).replace(' ', '_').equals(simple)) return a;
        return null;
    }

    private static JsonArray arr(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
    }

    private static String str(JsonObject o, String key, String def) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : def;
    }

    private static float num(JsonObject o, String key) {
        if (!o.has(key) || o.get(key).isJsonNull()) return 0;
        try {
            return o.get(key).getAsFloat();
        } catch (Exception e) {
            try { return Float.parseFloat(o.get(key).getAsString().trim()); } catch (Exception ex) { return 0; } // molang não é suportado
        }
    }

    private static float[] floats(JsonArray a, int n) {
        float[] out = new float[n];
        for (int i = 0; i < n && a != null && i < a.size(); i++) out[i] = a.get(i).getAsFloat();
        return out;
    }
}
