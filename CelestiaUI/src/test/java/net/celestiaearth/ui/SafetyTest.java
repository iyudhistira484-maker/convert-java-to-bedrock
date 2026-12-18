package net.celestiaearth.ui;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SafetyTest {
    @Test void rejectsAmounts() {
        for (String bad : new String[]{"NaN", "Infinity", "-1", "0", "1e3", "1\n", "/100", "1;op", "0.001", "1000001", "9999999999999999999999999"})
            assertThrows(IllegalArgumentException.class, () -> Safety.amount(bad, "1000000"));
        assertEquals("1.5", Safety.amount("1.50", "1000000"));
    }
    @Test void sanitizesMessages() {
        assertEquals("halo", Safety.message("/ha\r\n\0lo", 200));
        assertThrows(IllegalArgumentException.class, () -> Safety.message(" \n ", 200));
        assertThrows(IllegalArgumentException.class, () -> Safety.message("a".repeat(201), 200));
        assertThrows(IllegalArgumentException.class, () -> Safety.command("pay A 1\nstop"));
    }
    @Test void checksTargetsAndUrls() {
        assertTrue(Safety.name(".Pemain_1", "."));
        assertTrue(Safety.name("*Pemain", "*"));
        assertFalse(Safety.name(".Pemain stop", "."));
        assertFalse(Safety.name("@a", "."));
        assertThrows(IllegalArgumentException.class, () -> Safety.url("javascript:alert(1)"));
        assertThrows(IllegalArgumentException.class, () -> Safety.url("https://user:pass@example.com"));
        assertEquals("https://map.celestiaearth.net", Safety.url("https://map.celestiaearth.net"));
    }
    @Test void compass() {
        assertEquals("S", Safety.direction(0)); assertEquals("U", Safety.direction(180));
        assertEquals("T", Safety.direction(-90)); assertEquals("B", Safety.direction(90));
        assertEquals("S", Safety.direction(360));
    }
}
