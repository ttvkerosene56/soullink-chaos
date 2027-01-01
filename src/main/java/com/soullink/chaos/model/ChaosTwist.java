package com.soullink.chaos.model;

import net.kyori.adventure.text.format.NamedTextColor;

public enum ChaosTwist {
    NONE("None", "Standard Soul-Link rules", NamedTextColor.GRAY),
    DOUBLE_DAMAGE("Double Trouble", "All incoming damage is multiplied by 1.5x!", NamedTextColor.RED),
    SHARED_POTIONS("Potion Link", "Potion effects spread to your whole squad!", NamedTextColor.LIGHT_PURPLE),
    DISTANCE_TETHER("Soul Tether", "Stay close to your squad or take tether damage!", NamedTextColor.GOLD),
    LOW_GRAVITY("Moon Bounce", "Squads get Jump Boost & Slow Falling!", NamedTextColor.AQUA);

    private final String displayName;
    private final String description;
    private final NamedTextColor color;

    ChaosTwist(String displayName, String description, NamedTextColor color) {
        this.displayName = displayName;
        this.description = description;
        this.color = color;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public NamedTextColor getColor() {
        return color;
    }
}
