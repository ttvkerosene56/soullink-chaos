package com.soullink.chaos.manager;

import com.soullink.chaos.SoulLinkChaosPlugin;
import com.soullink.chaos.config.PluginConfig;
import com.soullink.chaos.model.ChaosTwist;
import com.soullink.chaos.model.Squad;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Runs periodic event timers: shuffle countdowns, Chaos Twist rotation, Distance Tether checks,
 * BossBar updates, and ActionBar squad HUD.
 */
public final class EventScheduler {

    private static final ChaosTwist[] ROTATABLE_TWISTS = {
            ChaosTwist.DOUBLE_DAMAGE,
            ChaosTwist.SHARED_POTIONS,
            ChaosTwist.DISTANCE_TETHER,
            ChaosTwist.LOW_GRAVITY
    };

    private final SoulLinkChaosPlugin plugin;
    private final SquadManager squadManager;
    private final SyncManager syncManager;
    private final PluginConfig config;
    private final Random random = new Random();

    private BukkitTask heartbeatTask;
    private BossBar bossBar;

    private int shuffleSecondsRemaining;
    private int twistSecondsRemaining;
    private int tickCounter = 0;
    private ChaosTwist activeTwist = ChaosTwist.NONE;

    public EventScheduler(
            SoulLinkChaosPlugin plugin,
            SquadManager squadManager,
            SyncManager syncManager,
            PluginConfig config
    ) {
        this.plugin = plugin;
        this.squadManager = squadManager;
        this.syncManager = syncManager;
        this.config = config;
    }

    public ChaosTwist getActiveTwist() {
        return activeTwist;
    }

    public void setActiveTwist(ChaosTwist twist) {
        this.activeTwist = twist == null ? ChaosTwist.NONE : twist;
        if (squadManager.isEventActive()) {
            announceTwist(this.activeTwist);
            updateBossBar();
        }
    }

    public void start() {
        stop();
        this.shuffleSecondsRemaining = config.getShuffleIntervalSeconds();
        this.twistSecondsRemaining = config.getRandomTwistsIntervalSeconds();
        this.tickCounter = 0;

        if (config.isTetherEnabled()) {
            this.activeTwist = ChaosTwist.DISTANCE_TETHER;
        } else if (config.isSyncPotions()) {
            this.activeTwist = ChaosTwist.SHARED_POTIONS;
        } else {
            this.activeTwist = ChaosTwist.NONE;
        }

        if (config.isBossBarEnabled()) {
            this.bossBar = BossBar.bossBar(
                    Component.text("Soul-Link Chaos Active", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD),
                    1.0f,
                    BossBar.Color.PURPLE,
                    BossBar.Overlay.PROGRESS
            );
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.showBossBar(bossBar);
            }
        }

        this.heartbeatTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickOneSecond, 20L, 20L);
        updateBossBar();
    }

    public void stop() {
        if (heartbeatTask != null) {
            heartbeatTask.cancel();
            heartbeatTask = null;
        }
        if (bossBar != null) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.hideBossBar(bossBar);
            }
            bossBar = null;
        }
        this.activeTwist = ChaosTwist.NONE;
    }

    public void showBossBarTo(Player player) {
        if (bossBar != null && config.isBossBarEnabled()) {
            player.showBossBar(bossBar);
        }
    }

    public void resetShuffleTimer() {
        this.shuffleSecondsRemaining = config.getShuffleIntervalSeconds();
    }

    private void tickOneSecond() {
        if (!squadManager.isEventActive()) {
            stop();
            return;
        }

        tickCounter++;

        // 1. Handle automatic squad shuffle countdown
        if (config.isShuffleEnabled()) {
            shuffleSecondsRemaining--;
            if (shuffleSecondsRemaining > 0 && shuffleSecondsRemaining <= config.getShuffleWarningSeconds()) {
                broadcastShuffleWarning(shuffleSecondsRemaining);
            } else if (shuffleSecondsRemaining <= 0) {
                plugin.shuffleActiveSquads();
                shuffleSecondsRemaining = config.getShuffleIntervalSeconds();
            }
        }

        // 2. Handle automatic random chaos twists
        if (config.isRandomTwistsEnabled()) {
            twistSecondsRemaining--;
            if (twistSecondsRemaining <= 0) {
                ChaosTwist next = pickNextTwist();
                setActiveTwist(next);
                twistSecondsRemaining = config.getRandomTwistsIntervalSeconds();
            }
        }

        // 3. Apply active twist mechanics
        if (activeTwist == ChaosTwist.LOW_GRAVITY) {
            applyLowGravityEffects();
        }
        if ((config.isTetherEnabled() || activeTwist == ChaosTwist.DISTANCE_TETHER) && tickCounter % 2 == 0) {
            checkDistanceTether();
        }

        // 4. Update HUD
        updateBossBar();
        if (config.isActionBarEnabled()) {
            updateActionBars();
        }
    }

    private void broadcastShuffleWarning(int secondsLeft) {
        if (secondsLeft <= 5 || secondsLeft == config.getShuffleWarningSeconds()) {
            Title title = Title.title(
                    Component.text("SHUFFLE IN " + secondsLeft, NamedTextColor.GOLD, TextDecoration.BOLD),
                    Component.text("Prepare for new Soul-Link squads!", NamedTextColor.YELLOW),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(200))
            );
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.showTitle(title);
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.0f + (5 - Math.min(5, secondsLeft)) * 0.15f);
            }
        }
    }

    private ChaosTwist pickNextTwist() {
        List<ChaosTwist> candidates = new ArrayList<>();
        for (ChaosTwist twist : ROTATABLE_TWISTS) {
            if (twist != activeTwist) {
                candidates.add(twist);
            }
        }
        return candidates.get(random.nextInt(candidates.size()));
    }

    private void announceTwist(ChaosTwist twist) {
        if (twist == ChaosTwist.NONE) {
            Bukkit.broadcast(Component.text("✦ Chaos Twist cleared — back to standard Soul-Link!", NamedTextColor.GRAY));
            return;
        }
        Title title = Title.title(
                Component.text("CHAOS TWIST!", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD),
                Component.text(twist.getDisplayName() + ": " + twist.getDescription(), twist.getColor()),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))
        );
        Bukkit.broadcast(Component.text("⚡ Chaos Twist Active: ", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD)
                .append(Component.text(twist.getDisplayName(), twist.getColor(), TextDecoration.BOLD))
                .append(Component.text(" — " + twist.getDescription(), NamedTextColor.WHITE)));
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.showTitle(title);
            player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.4f, 1.4f);
        }
    }

    private void applyLowGravityEffects() {
        PotionEffect jump = new PotionEffect(PotionEffectType.JUMP_BOOST, 60, 2, true, false, false);
        PotionEffect slowFall = new PotionEffect(PotionEffectType.SLOW_FALLING, 60, 0, true, false, false);
        for (Squad squad : squadManager.getAllSquads()) {
            for (Player player : syncManager.getOnlineLivingMembers(squad)) {
                player.addPotionEffect(jump);
                player.addPotionEffect(slowFall);
            }
        }
    }

    private void checkDistanceTether() {
        double maxDist = config.getTetherMaxDistance();
        double warnDist = maxDist * config.getTetherWarningRatio();
        double damage = config.getTetherDamagePerTick();

        for (Squad squad : squadManager.getAllSquads()) {
            List<Player> living = syncManager.getOnlineLivingMembers(squad);
            if (living.size() < 2) {
                continue;
            }
            for (Player player : living) {
                double nearest = findNearestTeammateDistance(player, living);
                if (nearest > maxDist) {
                    player.damage(damage);
                    player.getWorld().spawnParticle(
                            Particle.DUST,
                            player.getLocation().add(0, 1.0, 0),
                            12, 0.4, 0.5, 0.4,
                            new Particle.DustOptions(Color.RED, 1.2f)
                    );
                    player.sendActionBar(Component.text("⛓ TETHER SNAP! Regroup with your squad! ("
                            + (int) nearest + "m / " + (int) maxDist + "m)", NamedTextColor.RED, TextDecoration.BOLD));
                } else if (nearest > warnDist) {
                    player.sendActionBar(Component.text("⛓ Tether stretching! Stay close ("
                            + (int) nearest + "m / " + (int) maxDist + "m)", NamedTextColor.GOLD));
                }
            }
        }
    }

    private double findNearestTeammateDistance(Player target, List<Player> squadMembers) {
        double best = Double.MAX_VALUE;
        for (Player other : squadMembers) {
            if (other.equals(target)) {
                continue;
            }
            if (!other.getWorld().equals(target.getWorld())) {
                continue;
            }
            double dist = target.getLocation().distance(other.getLocation());
            if (dist < best) {
                best = dist;
            }
        }
        return best == Double.MAX_VALUE ? config.getTetherMaxDistance() + 10.0 : best;
    }

    private void updateBossBar() {
        if (bossBar == null || !config.isBossBarEnabled()) {
            return;
        }

        Component title = Component.text("Soul-Link Chaos", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD);
        float progress = 1.0f;

        if (config.isShuffleEnabled()) {
            title = title.append(Component.text(" | Shuffle: " + formatTime(Math.max(0, shuffleSecondsRemaining)), NamedTextColor.YELLOW));
            progress = Math.max(0.0f, Math.min(1.0f, (float) shuffleSecondsRemaining / config.getShuffleIntervalSeconds()));
        }

        if (activeTwist != ChaosTwist.NONE) {
            title = title.append(Component.text(" | Twist: ", NamedTextColor.GRAY))
                    .append(Component.text(activeTwist.getDisplayName(), activeTwist.getColor(), TextDecoration.BOLD));
        }

        bossBar.name(title);
        bossBar.progress(progress);
        bossBar.color(activeTwist == ChaosTwist.NONE ? BossBar.Color.PURPLE : BossBar.Color.RED);
    }

    private void updateActionBars() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Optional<Squad> squadOpt = squadManager.getSquad(player.getUniqueId());
            if (squadOpt.isEmpty()) {
                continue;
            }
            Squad squad = squadOpt.get();
            List<String> mateNames = new ArrayList<>();
            for (UUID id : squad.getMembers()) {
                if (id.equals(player.getUniqueId())) {
                    continue;
                }
                Player mate = Bukkit.getPlayer(id);
                if (mate != null && mate.isOnline()) {
                    mateNames.add(mate.getName());
                }
            }
            String matesText = mateNames.isEmpty() ? "Solo" : String.join(", ", mateNames);
            double hp = Math.round(player.getHealth() * 10.0) / 10.0;
            double maxHp = Math.round(SyncManager.getMaxHealth(player) * 10.0) / 10.0;

            player.sendActionBar(Component.text("❤ ", NamedTextColor.RED)
                    .append(Component.text(squad.getName(), squad.getColor(), TextDecoration.BOLD))
                    .append(Component.text(" (" + matesText + ") ", NamedTextColor.GRAY))
                    .append(Component.text("[" + hp + "/" + maxHp + "]", NamedTextColor.WHITE)));
        }
    }

    private static String formatTime(int totalSeconds) {
        int mins = totalSeconds / 60;
        int secs = totalSeconds % 60;
        return String.format("%d:%02d", mins, secs);
    }
}
