package dev.ferronatin.dje.bedrock;

import java.util.Map;

/** Bloco "bedrock" do config.json. Caminhos com ponto ("pixels.profiles.full.distance") entram nos objetos. */
public final class BedrockConfig {
    private volatile Map<String, Object> root = Map.of();

    public void set(Map<String, Object> values) {
        root = values == null ? Map.of() : values;
    }

    private Object get(String path) {
        Object cur = root;
        for (String part : path.split("\\.")) {
            if (!(cur instanceof Map<?, ?> m)) return null;
            cur = m.get(part);
        }
        return cur;
    }

    double num(String path, double def) {
        Object v = get(path);
        return v instanceof Number n ? n.doubleValue() : def;
    }

    boolean bool(String path, boolean def) {
        Object v = get(path);
        return v instanceof Boolean b ? b : def;
    }

    String str(String path, String def) {
        Object v = get(path);
        return v == null ? def : String.valueOf(v);
    }
}
