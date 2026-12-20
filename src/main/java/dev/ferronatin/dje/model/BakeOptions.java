package dev.ferronatin.dje.model;

import java.util.Locale;
import java.util.function.IntUnaryOperator;

/**
 * Como transformar um {@link BBModel} em displays.
 *
 * <ul>
 *   <li>{@link Mode#BLOCOS}: 1 BlockDisplay por cubo, com o bloco de cor mais parecida. O mais leve,
 *   mas não aparece no Bedrock.</li>
 *   <li>{@link Mode#CORES}: 1 pixel (text display) por face, com a cor média da face. Leve e aparece
 *   no Bedrock (motor DBE).</li>
 *   <li>{@link Mode#DETALHE}: cada face vira uma grade de até {@code detalhe} x {@code detalhe} pixels,
 *   juntando vizinhos de mesma cor. Fica parecido com o Blockbench; com detalhe alto pesa muito.</li>
 * </ul>
 */
public final class BakeOptions {

    public enum Mode {
        BLOCOS, CORES, DETALHE;

        public static Mode parse(String s) {
            try { return valueOf(s.toUpperCase(Locale.ROOT)); } catch (Exception e) { return CORES; }
        }
    }

    Mode mode = Mode.CORES;
    int detail = 4;
    float scale = 1f;
    int quantize = 0;
    boolean cull = true;
    boolean fullBright = false;
    IntUnaryOperator colorFilter;

    public static BakeOptions of() {
        return new BakeOptions();
    }

    public BakeOptions mode(Mode mode) { this.mode = mode; return this; }

    /** Máximo de pixels por lado de cada face no modo DETALHE (1 = igual a CORES). */
    public BakeOptions detail(int max) { this.detail = Math.max(1, max); return this; }

    /** Escala do modelo (1 = tamanho do Blockbench, 16 unidades = 1 bloco). */
    public BakeOptions scale(float scale) { this.scale = scale; return this; }

    /**
     * Arredonda as cores (0 = exatas; 4 a 32 = cada vez mais grosseiro). Texturas com ruído
     * juntam muito mais pixels com 8 ou 16, e o modelo fica bem mais leve.
     */
    public BakeOptions quantize(int step) { this.quantize = Math.max(0, step); return this; }

    /** Tira faces escondidas entre cubos encostados (padrão: sim). */
    public BakeOptions cull(boolean cull) { this.cull = cull; return this; }

    /** Luz máxima em todas as peças (bom para modelos no céu à noite). */
    public BakeOptions fullBright(boolean on) { this.fullBright = on; return this; }

    /** Muda as cores (ARGB → ARGB). Ex.: {@link #hueShift(float)} para fazer variações de cor. */
    public BakeOptions colorFilter(IntUnaryOperator filter) { this.colorFilter = filter; return this; }

    public Mode mode() { return mode; }
    public float scale() { return scale; }
    public boolean fullBright() { return fullBright; }

    /** Filtro que gira o matiz das cores em {@code degrees} graus (vermelho → verde = 120). */
    public static IntUnaryOperator hueShift(float degrees) {
        return argb -> {
            int a = argb >>> 24, r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
            float[] hsb = java.awt.Color.RGBtoHSB(r, g, b, null);
            int rgb = java.awt.Color.HSBtoRGB((hsb[0] + degrees / 360f) % 1f, hsb[1], hsb[2]);
            return (a << 24) | (rgb & 0xFFFFFF);
        };
    }

    /** Filtro que pinta tudo de um tom (mantém o claro/escuro). Ex.: dourado = 0xFFD7A520. */
    public static IntUnaryOperator tint(int rgb) {
        float[] target = java.awt.Color.RGBtoHSB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, null);
        return argb -> {
            int a = argb >>> 24, r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
            float[] hsb = java.awt.Color.RGBtoHSB(r, g, b, null);
            if (hsb[1] < 0.18f) return argb; // brancos, cinzas e pretos ficam como estão
            int out = java.awt.Color.HSBtoRGB(target[0], Math.max(hsb[1], target[1] * 0.8f), hsb[2]);
            return (a << 24) | (out & 0xFFFFFF);
        };
    }
}
