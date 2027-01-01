package com.soullink.chaos;

import com.soullink.chaos.command.SoulLinkCommand;
import com.soullink.chaos.config.PluginConfig;
import com.soullink.chaos.listener.SoulLinkListener;
import com.soullink.chaos.manager.EventScheduler;
import com.soullink.chaos.manager.SquadManager;
import com.soullink.chaos.manager.SyncManager;
import com.soullink.chaos.model.Squad;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class SoulLinkChaosPlugin extends JavaPlugin {

    private PluginConfig pluginConfig;
    private SquadManager squadManager;
    private SyncManager syncManager;
    private EventScheduler eventScheduler;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.pluginConfig = new PluginConfig();
        this.pluginConfig.load(getConfig());

        this.squadManager = new SquadManager();
        this.syncManager = new SyncManager(this, squadManager, pluginConfig);
        this.eventScheduler = new EventScheduler(this, squadManager, syncManager, pluginConfig);

        getServer().getPluginManager().registerEvents(
                new SoulLinkListener(this, squadManager, syncManager, eventScheduler, pluginConfig),
                this
        );

        SoulLinkCommand commandHandler = new SoulLinkCommand(this, squadManager, syncManager, eventScheduler, pluginConfig);
        PluginCommand cmd = getCommand("soullink");
        if (cmd != null) {
            cmd.setExecutor(commandHandler);
            cmd.setTabCompleter(commandHandler);
        }

        getLogger().info("SoulLinkChaos enabled! Use /soullink start to begin a linked-squad event.");
    }

    @Override
    public void onDisable() {
        if (eventScheduler != null) {
            eventScheduler.stop();
        }
        if (syncManager != null) {
            syncManager.clearScoreboardTeams();
        }
        if (squadManager != null) {
            squadManager.clearSquads();
            squadManager.setEventActive(false);
        }
    }

    public void reloadPluginConfig() {
        reloadConfig();
        pluginConfig.load(getConfig());
    }

    /**
     * Collects eligible online players, pairs them into linked squads, equalizes health,
     * applies team colors, and starts the event scheduler.
     */
    public int startEvent(int squadSize) {
        List<UUID> eligible = collectEligiblePlayers();
        if (eligible.size() < 2) {
            return 0;
        }

        List<Squad> squads = squadManager.pairPlayers(eligible, squadSize, pluginConfig.getOverflowStrategy());
        if (squads.isEmpty()) {
            return 0;
        }

        squadManager.setEventActive(true);
        for (Squad squad : squads) {
            syncManager.equalizeSquadHealth(squad);
        }
        syncManager.applyScoreboardTeams();
        eventScheduler.start();

        announceSquads("SOUL-LINK STARTED!", squads);
        return squads.size();
    }

    /**
     * Shuffles all eligible online players into brand-new linked squads mid-event.
     */
    public void shuffleActiveSquads() {
        List<UUID> eligible = collectEligiblePlayers();
        if (eligible.size() < 2) {
            return;
        }

        List<Squad> squads = squadManager.pairPlayers(eligible, squadManager.getActiveSquadSize(), pluginConfig.getOverflowStrategy());
        if (pluginConfig.isEqualizeHealthOnShuffle()) {
            for (Squad squad : squads) {
                syncManager.equalizeSquadHealth(squad);
            }
        }
        syncManager.applyScoreboardTeams();
        announceSquads("SQUADS SHUFFLED!", squads);
    }

    public void stopEvent() {
        eventScheduler.stop();
        syncManager.clearScoreboardTeams();
        squadManager.clearSquads();
        squadManager.setEventActive(false);
        Bukkit.broadcast(Component.text("✦ Soul-Link Chaos has ended! Your health is your own again.", NamedTextColor.YELLOW));
    }

    private List<UUID> collectEligiblePlayers() {
        List<UUID> eligible = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission("soullink.bypass")) {
                continue;
            }
            if (pluginConfig.getExcludedGameModes().contains(player.getGameMode())) {
                continue;
            }
            eligible.add(player.getUniqueId());
        }
        return eligible;
    }

    private void announceSquads(String header, List<Squad> squads) {
        for (Squad squad : squads) {
            List<String> names = new ArrayList<>();
            for (UUID id : squad.getMembers()) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    names.add(p.getName());
                }
            }
            String roster = String.join(", ", names);
            Title title = Title.title(
                    Component.text(header, NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD),
                    Component.text(squad.getName() + ": " + roster, squad.getColor()),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))
            );
            for (UUID id : squad.getMembers()) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && p.isOnline()) {
                    p.showTitle(title);
                    p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.9f, 1.1f);
                    p.sendMessage(Component.text("❤ Linked into ", NamedTextColor.LIGHT_PURPLE)
                            .append(Component.text(squad.getName(), squad.getColor(), TextDecoration.BOLD))
                            .append(Component.text(" with: " + roster, NamedTextColor.WHITE)));
                }
            }
        }
    }
}
