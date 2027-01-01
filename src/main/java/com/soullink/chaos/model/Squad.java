package com.soullink.chaos.model;

import net.kyori.adventure.text.format.NamedTextColor;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public final class Squad {

    private static final NamedTextColor[] PALETTE = {
            NamedTextColor.AQUA,
            NamedTextColor.GOLD,
            NamedTextColor.LIGHT_PURPLE,
            NamedTextColor.GREEN,
            NamedTextColor.YELLOW,
            NamedTextColor.RED,
            NamedTextColor.BLUE,
            NamedTextColor.DARK_AQUA,
            NamedTextColor.DARK_GREEN,
            NamedTextColor.DARK_PURPLE
    };

    private final int id;
    private final NamedTextColor color;
    private final Set<UUID> members = new LinkedHashSet<>();

    public Squad(int id) {
        this.id = id;
        this.color = PALETTE[(Math.max(1, id) - 1) % PALETTE.length];
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return "Squad #" + id;
    }

    public String getScoreboardTeamName() {
        return "sl_squad_" + id;
    }

    public NamedTextColor getColor() {
        return color;
    }

    public Set<UUID> getMembers() {
        return Collections.unmodifiableSet(members);
    }

    public boolean addMember(UUID playerId) {
        return members.add(playerId);
    }

    public boolean removeMember(UUID playerId) {
        return members.remove(playerId);
    }

    public boolean contains(UUID playerId) {
        return members.contains(playerId);
    }

    public int size() {
        return members.size();
    }

    public boolean isEmpty() {
        return members.isEmpty();
    }
}
