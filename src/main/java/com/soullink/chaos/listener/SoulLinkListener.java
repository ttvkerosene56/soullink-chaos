package com.soullink.chaos.listener;

import com.soullink.chaos.SoulLinkChaosPlugin;
import com.soullink.chaos.config.PluginConfig;
import com.soullink.chaos.manager.EventScheduler;
import com.soullink.chaos.manager.SquadManager;
import com.soullink.chaos.manager.SyncManager;
import com.soullink.chaos.model.ChaosTwist;
import com.soullink.chaos.model.Squad;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.projectiles.ProjectileSource;

import java.util.Locale;
import java.util.Optional;

public final class SoulLinkListener implements Listener {

    private final SoulLinkChaosPlugin plugin;
    private final SquadManager squadManager;
    private final SyncManager syncManager;
    private final EventScheduler eventScheduler;
    private final PluginConfig config;

    public SoulLinkListener(
            SoulLinkChaosPlugin plugin,
            SquadManager squadManager,
            SyncManager syncManager,
            EventScheduler eventScheduler,
            PluginConfig config
    ) {
        this.plugin = plugin;
        this.squadManager = squadManager;
        this.syncManager = syncManager;
        this.eventScheduler = eventScheduler;
        this.config = config;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFriendlyFire(EntityDamageByEntityEvent event) {
        if (!config.isDisableFriendlyFire()) {
            return;
        }
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = resolveAttacker(event.getDamager());
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        if (squadManager.areTeammates(victim.getUniqueId(), attacker.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (!config.isSyncHealth()) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        Optional<Squad> squadOpt = squadManager.getSquad(player.getUniqueId());
        if (squadOpt.isEmpty() || syncManager.isSquadSyncing(squadOpt.get().getId())) {
            return;
        }

        // Apply Double Trouble chaos twist (1.5x damage) if active
        if (eventScheduler.getActiveTwist() == ChaosTwist.DOUBLE_DAMAGE) {
            event.setDamage(event.getDamage() * 1.5);
        }

        double finalDamage = event.getFinalDamage();
        if (finalDamage <= 0.0) {
            return;
        }

        String causeLabel = formatCause(event.getCause());
        // Schedule 1 tick later so Paper finishes applying absorption, armor, and Totem of Undying checks.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.isDead()) {
                return;
            }
            syncManager.syncHealthFrom(player, player.getHealth(), player.getAbsorptionAmount(), true, causeLabel);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerHeal(EntityRegainHealthEvent event) {
        if (!config.isSyncHealing()) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        Optional<Squad> squadOpt = squadManager.getSquad(player.getUniqueId());
        if (squadOpt.isEmpty() || syncManager.isSquadSyncing(squadOpt.get().getId())) {
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.isDead()) {
                return;
            }
            syncManager.syncHealthFrom(player, player.getHealth(), player.getAbsorptionAmount(), false, null);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotemPop(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        Optional<Squad> squadOpt = squadManager.getSquad(player.getUniqueId());
        if (squadOpt.isEmpty()) {
            return;
        }
        Squad squad = squadOpt.get();
        // Notify squadmates that a Totem of Undying just saved the entire squad!
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.isDead()) {
                return;
            }
            syncManager.syncHealthFrom(player, player.getHealth(), player.getAbsorptionAmount(), false, null);
            for (Player mate : syncManager.getOnlineLivingMembers(squad)) {
                if (!mate.equals(player)) {
                    mate.playSound(mate.getLocation(), Sound.ITEM_TOTEM_USE, 0.7f, 1.0f);
                    mate.sendMessage(Component.text("✦ ", NamedTextColor.GOLD)
                            .append(Component.text(player.getName(), squad.getColor()))
                            .append(Component.text(" popped a Totem of Undying and saved the squad!", NamedTextColor.YELLOW)));
                }
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (syncManager.isLinkedDeathVictim(player.getUniqueId())) {
            syncManager.clearLinkedDeathVictim(player.getUniqueId());
            return;
        }
        if (!config.isSyncHealth()) {
            return;
        }
        String cause = player.getLastDamageCause() != null
                ? formatCause(player.getLastDamageCause().getCause())
                : "unknown cause";
        syncManager.propagateSquadDeath(player, cause);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && !player.isDead()) {
                syncManager.syncPlayerToSquad(player);
            }
        }, 2L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (!config.isSyncHunger()) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        Optional<Squad> squadOpt = squadManager.getSquad(player.getUniqueId());
        if (squadOpt.isEmpty() || syncManager.isSquadSyncing(squadOpt.get().getId())) {
            return;
        }
        int newFoodLevel = event.getFoodLevel();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && !player.isDead()) {
                syncManager.syncHungerFrom(player, newFoodLevel, player.getSaturation());
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent event) {
        boolean potionsLinked = config.isSyncPotions() || eventScheduler.getActiveTwist() == ChaosTwist.SHARED_POTIONS;
        if (!potionsLinked) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        // Avoid syncing effects injected by our own Moon Bounce twist
        if (event.getCause() == EntityPotionEffectEvent.Cause.PLUGIN) {
            return;
        }
        Optional<Squad> squadOpt = squadManager.getSquad(player.getUniqueId());
        if (squadOpt.isEmpty() || syncManager.isSquadSyncing(squadOpt.get().getId())) {
            return;
        }

        switch (event.getAction()) {
            case ADDED, CHANGED -> syncManager.syncPotionFrom(player, event.getNewEffect(), null);
            case REMOVED, CLEARED -> {
                if (event.getOldEffect() != null) {
                    syncManager.syncPotionFrom(player, null, event.getOldEffect().getType());
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!squadManager.isEventActive()) {
            return;
        }

        eventScheduler.showBossBarTo(player);

        if (squadManager.getSquad(player.getUniqueId()).isEmpty()
                && config.isAutoAssignLateJoiners()
                && !player.hasPermission("soullink.bypass")
                && !config.getExcludedGameModes().contains(player.getGameMode())) {
            squadManager.assignLateJoiner(player.getUniqueId()).ifPresent(squad -> {
                syncManager.applyScoreboardTeams();
                player.sendMessage(Component.text("✦ You were linked into ", NamedTextColor.GOLD)
                        .append(Component.text(squad.getName(), squad.getColor()))
                        .append(Component.text("!", NamedTextColor.GOLD)));
            });
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && !player.isDead()) {
                syncManager.syncPlayerToSquad(player);
            }
        }, 5L);
    }

    private static Player resolveAttacker(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Player player) {
                return player;
            }
        }
        return null;
    }

    private static String formatCause(EntityDamageEvent.DamageCause cause) {
        return cause.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}
