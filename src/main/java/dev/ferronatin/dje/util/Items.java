package dev.ferronatin.dje.util;

import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Guarda itens como texto (Base64) para salvar em YAML, sem perder nada (encantos, nomes, componentes). */
public final class Items {

    private Items() {
    }

    /** Uma string por item; vazio para espaço vazio. */
    public static List<String> encode(ItemStack[] items) {
        List<String> out = new ArrayList<>(items.length);
        for (ItemStack it : items) out.add(encode(it));
        return out;
    }

    public static String encode(ItemStack item) {
        if (item == null || item.getType().isAir() || item.getAmount() <= 0) return "";
        return Base64.getEncoder().encodeToString(item.serializeAsBytes());
    }

    public static ItemStack[] decode(List<String> data) {
        ItemStack[] out = new ItemStack[data.size()];
        for (int i = 0; i < out.length; i++) out[i] = decode(data.get(i));
        return out;
    }

    public static ItemStack decode(String data) {
        if (data == null || data.isEmpty()) return null;
        try {
            return ItemStack.deserializeBytes(Base64.getDecoder().decode(data));
        } catch (Exception e) {
            return null;
        }
    }

    /** Quantos itens de verdade tem no vetor. */
    public static int count(ItemStack[] items) {
        int n = 0;
        for (ItemStack it : items) if (it != null && !it.getType().isAir()) n++;
        return n;
    }
}
