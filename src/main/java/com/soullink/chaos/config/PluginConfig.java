package com.soullink.chaos.config;

import com.soullink.chaos.model.OverflowStrategy;
import org.bukkit.GameMode;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public final class PluginConfig {

    private int defaultSquadSize;
    private OverflowStrategy overflowStrategy;
    private Set<GameMode> excludedGameModes;
    private boolean autoAssignLateJoiners;
    private boolean coloredTeams;
    private boolean disableFriendlyFire;

    private boolean syncHealth;
    private boolean syncHealing;
    private boolean syncAbsorption;
    private boolean syncHunger;
    private boolean syncPotions;
    private boolean teammateHurtEffect;
    private boolean broadcastSquadDeath;
    private boolean blameDamageSource;

    private boolean shuffleEnabled;
    private int shuffleIntervalSeconds;
    private int shuffleWarningSeconds;
    private boolean equalizeHealthOnShuffle;

    private boolean tetherEnabled;
    private double tetherMaxDistance;
    private double tetherDamagePerTick;
    private double tetherWarningRatio;

    private boolean randomTwistsEnabled;
    private int randomTwistsIntervalSeconds;

    private boolean bossBarEnabled;
    private boolean actionBarEnabled;

    public void load(FileConfiguration config) {
        this.defaultSquadSize = Math.max(2, config.getInt("squads.default-size", 2));
        this.overflowStrategy = OverflowStrategy.fromString(config.getString("squads.overflow-strategy", "ADD_TO_EXISTING"));

        this.excludedGameModes = EnumSet.noneOf(GameMode.class);
        List<String> modes = config.getStringList("squads.excluded-gamemodes");
        for (String mode : modes) {
            try {
                excludedGameModes.add(GameMode.valueOf(mode.trim().toUpperCase()));
            } catch (IllegalArgumentException ignored) {
            }
        }

        this.autoAssignLateJoiners = config.getBoolean("squads.auto-assign-late-joiners", true);
        this.coloredTeams = config.getBoolean("squads.colored-teams", true);
        this.disableFriendlyFire = config.getBoolean("squads.disable-friendly-fire", true);

        this.syncHealth = config.getBoolean("sync.health", true);
        this.syncHealing = config.getBoolean("sync.healing", true);
        this.syncAbsorption = config.getBoolean("sync.absorption", true);
        this.syncHunger = config.getBoolean("sync.hunger", true);
        this.syncPotions = config.getBoolean("sync.potions", false);
        this.teammateHurtEffect = config.getBoolean("sync.teammate-hurt-effect", true);
        this.broadcastSquadDeath = config.getBoolean("sync.broadcast-squad-death", true);
        this.blameDamageSource = config.getBoolean("sync.blame-damage-source", true);

        this.shuffleEnabled = config.getBoolean("chaos.shuffle.enabled", true);
        this.shuffleIntervalSeconds = Math.max(30, config.getInt("chaos.shuffle.interval-seconds", 300));
        this.shuffleWarningSeconds = Math.max(3, config.getInt("chaos.shuffle.warning-seconds", 10));
        this.equalizeHealthOnShuffle = config.getBoolean("chaos.shuffle.equalize-health-on-shuffle", true);

        this.tetherEnabled = config.getBoolean("chaos.tether.enabled", false);
        this.tetherMaxDistance = Math.max(10.0, config.getDouble("chaos.tether.max-distance", 60.0));
        this.tetherDamagePerTick = Math.max(0.5, config.getDouble("chaos.tether.damage-per-tick", 1.0));
        this.tetherWarningRatio = Math.min(0.95, Math.max(0.5, config.getDouble("chaos.tether.warning-ratio", 0.75)));

        this.randomTwistsEnabled = config.getBoolean("chaos.random-twists.enabled", false);
        this.randomTwistsIntervalSeconds = Math.max(30, config.getInt("chaos.random-twists.interval-seconds", 180));

        this.bossBarEnabled = config.getBoolean("hud.bossbar", true);
        this.actionBarEnabled = config.getBoolean("hud.actionbar", true);
    }

    public int getDefaultSquadSize() { return defaultSquadSize; }
    public OverflowStrategy getOverflowStrategy() { return overflowStrategy; }
    public Set<GameMode> getExcludedGameModes() { return excludedGameModes; }
    public boolean isAutoAssignLateJoiners() { return autoAssignLateJoiners; }
    public boolean isColoredTeams() { return coloredTeams; }
    public boolean isDisableFriendlyFire() { return disableFriendlyFire; }

    public boolean isSyncHealth() { return syncHealth; }
    public boolean isSyncHealing() { return syncHealing; }
    public boolean isSyncAbsorption() { return syncAbsorption; }
    public boolean isSyncHunger() { return syncHunger; }
    public void setSyncHunger(boolean syncHunger) { this.syncHunger = syncHunger; }
    public boolean isSyncPotions() { return syncPotions; }
    public void setSyncPotions(boolean syncPotions) { this.syncPotions = syncPotions; }
    public boolean isTeammateHurtEffect() { return teammateHurtEffect; }
    public boolean isBroadcastSquadDeath() { return broadcastSquadDeath; }
    public boolean isBlameDamageSource() { return blameDamageSource; }

    public boolean isShuffleEnabled() { return shuffleEnabled; }
    public void setShuffleEnabled(boolean shuffleEnabled) { this.shuffleEnabled = shuffleEnabled; }
    public int getShuffleIntervalSeconds() { return shuffleIntervalSeconds; }
    public int getShuffleWarningSeconds() { return shuffleWarningSeconds; }
    public boolean isEqualizeHealthOnShuffle() { return equalizeHealthOnShuffle; }

    public boolean isTetherEnabled() { return tetherEnabled; }
    public void setTetherEnabled(boolean tetherEnabled) { this.tetherEnabled = tetherEnabled; }
    public double getTetherMaxDistance() { return tetherMaxDistance; }
    public double getTetherDamagePerTick() { return tetherDamagePerTick; }
    public double getTetherWarningRatio() { return tetherWarningRatio; }

    public boolean isRandomTwistsEnabled() { return randomTwistsEnabled; }
    public void setRandomTwistsEnabled(boolean randomTwistsEnabled) { this.randomTwistsEnabled = randomTwistsEnabled; }
    public int getRandomTwistsIntervalSeconds() { return randomTwistsIntervalSeconds; }

    public boolean isBossBarEnabled() { return bossBarEnabled; }
    public boolean isActionBarEnabled() { return actionBarEnabled; }
}
