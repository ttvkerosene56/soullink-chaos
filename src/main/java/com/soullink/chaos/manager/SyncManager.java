package com.soullink.chaos.manager;

import com.soullink.chaos.SoulLinkChaosPlugin;
import com.soullink.chaos.config.PluginConfig;
import com.soullink.chaos.model.Squad;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Synchronizes health, absorption, hunger, potion effects, deaths, and scoreboard teams
 * across linked squads with strict re-entrancy guards to prevent recursive event loops.
 */
public final class SyncManager {

    private final SoulLinkChaosPlugin plugin;
    private final SquadManager squadManager;
    private final PluginConfig config;

    // Tracks squad IDs currently undergoing a synchronized update to avoid infinite event cascades.
    private final Set<Integer> syncingSquads = new HashSet<>();
    // Tracks players currently being killed by a linked squad death so their death doesn't re-broadcast.
    private final Set<UUID> linkedDeathVictims = new HashSet<>();

    public SyncManager(SoulLinkChaosPlugin plugin, SquadManager squadManager, PluginConfig config) {
        this.plugin = plugin;
        this.squadManager = squadManager;
        this.config = config;
    }

    public boolean isSquadSyncing(int squadId) {
        return syncingSquads.contains(squadId);
    }

    public boolean isLinkedDeathVictim(UUID playerId) {
        return linkedDeathVictims.contains(playerId);
    }

    public void clearLinkedDeathVictim(UUID playerId) {
        linkedDeathVictims.remove(playerId);
    }

    /**
     * Propagates a health & absorption change from {@code source} to all online living teammates.
     */
    public void syncHealthFrom(Player source, double targetHealth, double targetAbsorption, boolean isDamage, String causeLabel) {
        Optional<Squad> squadOpt = squadManager.getSquad(source.getUniqueId());
        if (squadOpt.isEmpty()) {
            return;
        }
        Squad squad = squadOpt.get();
        if (!syncingSquads.add(squad.getId())) {
            return;
        }

        try {
            double clampedHealth = Math.max(0.0, targetHealth);
            double clampedAbsorption = Math.max(0.0, targetAbsorption);

            for (UUID memberId : squad.getMembers()) {
                if (memberId.equals(source.getUniqueId())) {
                    continue;
                }
                Player mate = Bukkit.getPlayer(memberId);
                if (mate == null || !mate.isOnline() || mate.isDead()) {
                    continue;
                }

                double maxHp = getMaxHealth(mate);
                double appliedHp = Math.min(maxHp, clampedHealth);

                if (config.isSyncAbsorption()) {
                    mate.setAbsorptionAmount(clampedAbsorption);
                }

                if (appliedHp <= 0.0) {
                    linkedDeathVictims.add(mate.getUniqueId());
                    mate.setHealth(0.0);
                } else {
                    mate.setHealth(appliedHp);
                    if (isDamage && config.isTeammateHurtEffect()) {
                        mate.playHurtAnimation(0.0f);
                        mate.playSound(mate.getLocation(), Sound.ENTITY_PLAYER_HURT, 0.8f, 1.0f);
                    }
                }

                if (isDamage && config.isBlameDamageSource() && causeLabel != null && !causeLabel.isEmpty()) {
                    mate.sendActionBar(Component.text("💔 ", NamedTextColor.RED)
                            .append(Component.text(source.getName(), squad.getColor()))
                            .append(Component.text(" took damage (" + causeLabel + ")", NamedTextColor.GRAY)));
                }
            }
        } finally {
            syncingSquads.remove(squad.getId());
        }
    }

    /**
     * Kills all remaining living teammates when a squad member dies.
     */
    public void propagateSquadDeath(Player deceased, String deathReason) {
        Optional<Squad> squadOpt = squadManager.getSquad(deceased.getUniqueId());
        if (squadOpt.isEmpty()) {
            return;
        }
        Squad squad = squadOpt.get();
        if (!syncingSquads.add(squad.getId())) {
            return;
        }

        try {
            List<Player> affected = new ArrayList<>();
            for (UUID memberId : squad.getMembers()) {
                if (memberId.equals(deceased.getUniqueId())) {
                    continue;
                }
                Player mate = Bukkit.getPlayer(memberId);
                if (mate != null && mate.isOnline() && !mate.isDead()) {
                    linkedDeathVictims.add(mate.getUniqueId());
                    affected.add(mate);
                    mate.setHealth(0.0);
                }
            }

            if (config.isBroadcastSquadDeath() && !affected.isEmpty()) {
                String suffix = (deathReason != null && !deathReason.isBlank()) ? " (" + deathReason + ")" : "";
                Bukkit.broadcast(Component.text("☠ ", NamedTextColor.DARK_RED)
                        .append(Component.text(deceased.getName(), squad.getColor()))
                        .append(Component.text(" dragged ", NamedTextColor.RED))
                        .append(Component.text(squad.getName(), squad.getColor()))
                        .append(Component.text(" to the grave" + suffix + "!", NamedTextColor.RED)));
            }
        } finally {
            syncingSquads.remove(squad.getId());
        }
    }

    /**
     * Synchronizes hunger and saturation across the squad.
     */
    public void syncHungerFrom(Player source, int foodLevel, float saturation) {
        Optional<Squad> squadOpt = squadManager.getSquad(source.getUniqueId());
        if (squadOpt.isEmpty()) {
            return;
        }
        Squad squad = squadOpt.get();
        if (!syncingSquads.add(squad.getId())) {
            return;
        }

        try {
            int clampedFood = Math.max(0, Math.min(20, foodLevel));
            float clampedSat = Math.max(0.0f, Math.min(clampedFood, saturation));
            for (UUID memberId : squad.getMembers()) {
                if (memberId.equals(source.getUniqueId())) {
                    continue;
                }
                Player mate = Bukkit.getPlayer(memberId);
                if (mate != null && mate.isOnline() && !mate.isDead()) {
                    mate.setFoodLevel(clampedFood);
                    mate.setSaturation(clampedSat);
                }
            }
        } finally {
            syncingSquads.remove(squad.getId());
        }
    }

    /**
     * Propagates a potion effect addition/change/removal to all teammates.
     */
    public void syncPotionFrom(Player source, PotionEffect newEffect, PotionEffectType removedType) {
        Optional<Squad> squadOpt = squadManager.getSquad(source.getUniqueId());
        if (squadOpt.isEmpty()) {
            return;
        }
        Squad squad = squadOpt.get();
        if (!syncingSquads.add(squad.getId())) {
            return;
        }

        try {
            for (UUID memberId : squad.getMembers()) {
                if (memberId.equals(source.getUniqueId())) {
                    continue;
                }
                Player mate = Bukkit.getPlayer(memberId);
                if (mate == null || !mate.isOnline() || mate.isDead()) {
                    continue;
                }
                if (newEffect != null) {
                    mate.addPotionEffect(newEffect);
                } else if (removedType != null) {
                    mate.removePotionEffect(removedType);
                }
            }
        } finally {
            syncingSquads.remove(squad.getId());
        }
    }

    /**
     * Syncs a single player's health and hunger to match their squadmates (used on join/respawn).
     */
    public void syncPlayerToSquad(Player player) {
        Optional<Squad> squadOpt = squadManager.getSquad(player.getUniqueId());
        if (squadOpt.isEmpty()) {
            return;
        }
        Squad squad = squadOpt.get();
        if (!syncingSquads.add(squad.getId())) {
            return;
        }

        try {
            for (UUID memberId : squad.getMembers()) {
                if (memberId.equals(player.getUniqueId())) {
                    continue;
                }
                Player mate = Bukkit.getPlayer(memberId);
                if (mate != null && mate.isOnline() && !mate.isDead() && mate.getHealth() > 0.0) {
                    double maxHp = getMaxHealth(player);
                    player.setHealth(Math.min(maxHp, mate.getHealth()));
                    if (config.isSyncAbsorption()) {
                        player.setAbsorptionAmount(mate.getAbsorptionAmount());
                    }
                    if (config.isSyncHunger()) {
                        player.setFoodLevel(mate.getFoodLevel());
                        player.setSaturation(mate.getSaturation());
                    }
                    return;
                }
            }
        } finally {
            syncingSquads.remove(squad.getId());
        }
    }

    /**
     * Equalizes all living online members of a squad to their average health (used on start/shuffle).
     */
    public void equalizeSquadHealth(Squad squad) {
        if (!syncingSquads.add(squad.getId())) {
            return;
        }
        try {
            List<Player> living = getOnlineLivingMembers(squad);
            if (living.isEmpty()) {
                return;
            }
            double totalHealth = 0.0;
            int totalFood = 0;
            for (Player p : living) {
                totalHealth += p.getHealth();
                totalFood += p.getFoodLevel();
            }
            double avgHealth = Math.max(1.0, totalHealth / living.size());
            int avgFood = Math.max(1, Math.min(20, totalFood / living.size()));

            for (Player p : living) {
                p.setHealth(Math.min(getMaxHealth(p), avgHealth));
                if (config.isSyncHunger()) {
                    p.setFoodLevel(avgFood);
                }
            }
        } finally {
            syncingSquads.remove(squad.getId());
        }
    }

    /**
     * Applies scoreboard team colors and friendly-fire rules for all active squads.
     */
    public void applyScoreboardTeams() {
        clearScoreboardTeams();
        if (!config.isColoredTeams()) {
            return;
        }

        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Squad squad : squadManager.getAllSquads()) {
            Team team = scoreboard.getTeam(squad.getScoreboardTeamName());
            if (team == null) {
                team = scoreboard.registerNewTeam(squad.getScoreboardTeamName());
            }
            team.color(squad.getColor());
            team.prefix(Component.text("[" + squad.getName() + "] ", squad.getColor()));
            team.setAllowFriendlyFire(!config.isDisableFriendlyFire());

            for (UUID memberId : squad.getMembers()) {
                Player player = Bukkit.getPlayer(memberId);
                if (player != null) {
                    team.addEntry(player.getName());
                }
            }
        }
    }

    public void clearScoreboardTeams() {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team team : new ArrayList<>(scoreboard.getTeams())) {
            if (team.getName().startsWith("sl_squad_")) {
                team.unregister();
            }
        }
    }

    public List<Player> getOnlineLivingMembers(Squad squad) {
        List<Player> result = new ArrayList<>();
        for (UUID id : squad.getMembers()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && player.isOnline() && !player.isDead()) {
                result.add(player);
            }
        }
        return result;
    }

    public static double getMaxHealth(Player player) {
        AttributeInstance attr = player.getAttribute(Attribute.GENERIC_MAX_HEALTH);
        return attr != null ? attr.getValue() : 20.0;
    }
}
