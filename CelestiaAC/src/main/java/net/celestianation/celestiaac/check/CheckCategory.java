package net.celestianation.celestiaac.check;

import org.bukkit.Material;

public enum CheckCategory {
    COMBAT("Combat", "<#E74C3C>", Material.DIAMOND_SWORD),
    MOVEMENT("Gerakan", "<#3498DB>", Material.FEATHER),
    WORLD("Dunia & Blok", "<#F39C12>", Material.DIAMOND_PICKAXE),
    INVENTORY("Inventori", "<#DC5CEB>", Material.TOTEM_OF_UNDYING),
    EXPLOIT("Packet & Exploit", "<#9B59B6>", Material.COMMAND_BLOCK),
    VISUAL("Anti-Freecam / ESP", "<#2ECC71>", Material.ENDER_EYE);

    private final String label;
    private final String colorTag;
    private final Material icon;

    CheckCategory(String label, String colorTag, Material icon) {
        this.label = label;
        this.colorTag = colorTag;
        this.icon = icon;
    }

    public String label() {
        return label;
    }

    public String colorTag() {
        return colorTag;
    }

    public Material icon() {
        return icon;
    }
}
