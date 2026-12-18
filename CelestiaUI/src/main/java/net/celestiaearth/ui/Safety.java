package net.celestiaearth.ui;

import java.math.BigDecimal;
import java.net.URI;

/** Pure validation: deliberately no Bukkit dependencies, shared by both renderers. */
public final class Safety {
    private Safety() {}
    public static String amount(String raw, String maximum) {
        if (raw == null || raw.length() > 24 || !raw.matches("[0-9]{1,16}(\\.[0-9]{1,2})?"))
            throw new IllegalArgumentException("Masukkan angka positif, maksimal dua desimal.");
        BigDecimal value = new BigDecimal(raw);
        if (value.signum() <= 0 || value.compareTo(new BigDecimal(maximum)) > 0)
            throw new IllegalArgumentException("Nominal harus positif dan tidak melebihi batas transfer.");
        return value.stripTrailingZeros().toPlainString();
    }
    public static String message(String raw, int limit) {
        if (raw == null || raw.length() > 4096) throw new IllegalArgumentException("Pesan terlalu panjang.");
        String text = raw.replaceAll("[\\p{Cc}\\p{Cf}]", "").strip().replaceFirst("^/+", "").strip();
        if (text.isBlank() || text.length() > limit) throw new IllegalArgumentException("Pesan kosong atau terlalu panjang.");
        return text;
    }
    public static boolean name(String name, String prefix) {
        if (name == null || name.length() > 32) return false;
        String core = !prefix.isEmpty() && name.startsWith(prefix) ? name.substring(prefix.length()) : name;
        return core.matches("[A-Za-z0-9_]{1,20}");
    }
    public static String url(String raw) {
        try {
            URI u = URI.create(raw);
            if (!u.isAbsolute() || !("https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme()))
                || u.getHost() == null || u.getUserInfo() != null) throw new IllegalArgumentException();
            return u.toASCIIString();
        } catch (RuntimeException e) { throw new IllegalArgumentException("Tautan tidak valid."); }
    }
    public static String command(String raw) {
        String cmd = raw.replaceFirst("^/+", "");
        if (cmd.isBlank() || cmd.length() > 512 || cmd.codePoints().anyMatch(c -> Character.isISOControl(c) || Character.getType(c) == Character.FORMAT))
            throw new IllegalArgumentException("Perintah tidak valid.");
        return cmd;
    }
    public static String direction(float yaw) {
        return new String[]{"S", "BD", "B", "BL", "U", "TL", "T", "TG"}[Math.floorMod(Math.round(yaw / 45f), 8)];
    }
}
