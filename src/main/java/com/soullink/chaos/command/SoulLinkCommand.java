package com.soullink.chaos.command;

import com.soullink.chaos.SoulLinkChaosPlugin;
import com.soullink.chaos.config.PluginConfig;
import com.soullink.chaos.manager.EventScheduler;
import com.soullink.chaos.manager.SquadManager;
import com.soullink.chaos.manager.SyncManager;
import com.soullink.chaos.model.ChaosTwist;
import com.soullink.chaos.model.Squad;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class SoulLinkCommand implements CommandExecutor, TabCompleter {

    private static final List<String> ADMIN_SUBCOMMANDS = List.of(
            "start", "stop", "shuffle", "link", "unlink", "list", "info", "twist", "reload"
    );
    private static final List<String> USER_SUBCOMMANDS = List.of("list", "info");
    private static final List<String> TWIST_OPTIONS = List.of(
            "shuffle", "hunger", "potions", "tether", "double", "gravity", "random", "none"
    );

    private final SoulLinkChaosPlugin plugin;
    private final SquadManager squadManager;
    private final SyncManager syncManager;
    private final EventScheduler eventScheduler;
    private final PluginConfig config;

    public SoulLinkCommand(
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

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "start" -> handleStart(sender, args);
            case "stop" -> handleStop(sender);
            case "shuffle" -> handleShuffle(sender);
            case "link" -> handleLink(sender, args);
            case "unlink" -> handleUnlink(sender, args);
            case "list" -> handleList(sender);
            case "info" -> handleInfo(sender, args);
            case "twist" -> handleTwist(sender, args);
            case "reload" -> handleReload(sender);
            default -> sendHelp(sender, label);
        }
        return true;
    }

    private void handleStart(CommandSender sender, String[] args) {
        if (!checkAdmin(sender)) return;

        int squadSize = config.getDefaultSquadSize();
        if (args.length >= 2) {
            try {
                squadSize = Integer.parseInt(args[1]);
                if (squadSize < 2) {
                    sender.sendMessage(Component.text("Squad size must be at least 2.", NamedTextColor.RED));
                    return;
                }
            } catch (NumberFormatException ex) {
                sender.sendMessage(Component.text("Invalid squad size: " + args[1], NamedTextColor.RED));
                return;
            }
        }

        int formed = plugin.startEvent(squadSize);
        if (formed == 0) {
            sender.sendMessage(Component.text("Not enough eligible online players to form squads!", NamedTextColor.RED));
        } else {
            sender.sendMessage(Component.text("Started Soul-Link Chaos with " + formed + " squad(s) of size " + squadSize + "!", NamedTextColor.GREEN));
        }
    }

    private void handleStop(CommandSender sender) {
        if (!checkAdmin(sender)) return;
        plugin.stopEvent();
        sender.sendMessage(Component.text("Soul-Link Chaos event stopped and all links cleared.", NamedTextColor.YELLOW));
    }

    private void handleShuffle(CommandSender sender) {
        if (!checkAdmin(sender)) return;
        if (!squadManager.isEventActive()) {
            sender.sendMessage(Component.text("No active event. Use /soullink start first.", NamedTextColor.RED));
            return;
        }
        plugin.shuffleActiveSquads();
        eventScheduler.resetShuffleTimer();
    }

    private void handleLink(CommandSender sender, String[] args) {
        if (!checkAdmin(sender)) return;
        if (args.length < 3) {
            sender.sendMessage(Component.text("Usage: /soullink link <player1> <player2> [player3...]", NamedTextColor.RED));
            return;
        }

        Set<UUID> targets = new LinkedHashSet<>();
        List<String> names = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            Player target = Bukkit.getPlayerExact(args[i]);
            if (target == null) {
                sender.sendMessage(Component.text("Player not online: " + args[i], NamedTextColor.RED));
                return;
            }
            if (targets.add(target.getUniqueId())) {
                names.add(target.getName());
            }
        }

        if (targets.size() < 2) {
            sender.sendMessage(Component.text("Provide at least 2 distinct online players.", NamedTextColor.RED));
            return;
        }

        Squad squad = squadManager.linkPlayers(targets);
        if (!squadManager.isEventActive()) {
            squadManager.setEventActive(true);
            eventScheduler.start();
        }
        syncManager.equalizeSquadHealth(squad);
        syncManager.applyScoreboardTeams();

        sender.sendMessage(Component.text("Linked ", NamedTextColor.GREEN)
                .append(Component.text(String.join(", ", names), squad.getColor()))
                .append(Component.text(" into " + squad.getName() + "!", NamedTextColor.GREEN)));
    }

    private void handleUnlink(CommandSender sender, String[] args) {
        if (!checkAdmin(sender)) return;
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /soullink unlink <player>", NamedTextColor.RED));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(Component.text("Player not online: " + args[1], NamedTextColor.RED));
            return;
        }
        boolean removed = squadManager.unlinkPlayer(target.getUniqueId());
        if (removed) {
            syncManager.applyScoreboardTeams();
            sender.sendMessage(Component.text("Unlinked " + target.getName() + " from their squad.", NamedTextColor.YELLOW));
        } else {
            sender.sendMessage(Component.text(target.getName() + " is not in a squad.", NamedTextColor.RED));
        }
    }

    private void handleList(CommandSender sender) {
        List<Squad> squads = squadManager.getAllSquads();
        if (squads.isEmpty()) {
            sender.sendMessage(Component.text("No active Soul-Link squads.", NamedTextColor.GRAY));
            return;
        }
        sender.sendMessage(Component.text("=== Active Soul-Link Squads (" + squads.size() + ") ===", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD));
        for (Squad squad : squads) {
            List<String> memberNames = new ArrayList<>();
            double sampleHp = -1;
            for (UUID id : squad.getMembers()) {
                Player online = Bukkit.getPlayer(id);
                if (online != null) {
                    memberNames.add(online.getName());
                    if (sampleHp < 0 && !online.isDead()) {
                        sampleHp = Math.round(online.getHealth() * 10.0) / 10.0;
                    }
                } else {
                    OfflinePlayer offline = Bukkit.getOfflinePlayer(id);
                    memberNames.add((offline.getName() != null ? offline.getName() : id.toString().substring(0, 6)) + " (offline)");
                }
            }
            String hpTag = sampleHp >= 0 ? " [" + sampleHp + " HP]" : "";
            sender.sendMessage(Component.text(" • ", NamedTextColor.DARK_GRAY)
                    .append(Component.text(squad.getName(), squad.getColor(), TextDecoration.BOLD))
                    .append(Component.text(": " + String.join(", ", memberNames), NamedTextColor.WHITE))
                    .append(Component.text(hpTag, NamedTextColor.RED)));
        }
    }

    private void handleInfo(CommandSender sender, String[] args) {
        Player target;
        if (args.length >= 2) {
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(Component.text("Player not online: " + args[1], NamedTextColor.RED));
                return;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            sender.sendMessage(Component.text("Specify a player: /soullink info <player>", NamedTextColor.RED));
            return;
        }

        Optional<Squad> squadOpt = squadManager.getSquad(target.getUniqueId());
        if (squadOpt.isEmpty()) {
            sender.sendMessage(Component.text(target.getName() + " is not currently soul-linked.", NamedTextColor.GRAY));
            return;
        }
        Squad squad = squadOpt.get();
        List<String> names = new ArrayList<>();
        for (UUID id : squad.getMembers()) {
            Player p = Bukkit.getPlayer(id);
            names.add(p != null ? p.getName() : id.toString().substring(0, 6));
        }
        sender.sendMessage(Component.text(target.getName() + " is in ", NamedTextColor.GRAY)
                .append(Component.text(squad.getName(), squad.getColor(), TextDecoration.BOLD))
                .append(Component.text(" with: " + String.join(", ", names), NamedTextColor.WHITE)));
    }

    private void handleTwist(CommandSender sender, String[] args) {
        if (!checkAdmin(sender)) return;
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /soullink twist <shuffle|hunger|potions|tether|double|gravity|random|none> [on|off]", NamedTextColor.RED));
            return;
        }

        String option = args[1].toLowerCase(Locale.ROOT);
        Boolean explicit = args.length >= 3 ? parseToggle(args[2]) : null;

        switch (option) {
            case "shuffle" -> {
                boolean next = explicit != null ? explicit : !config.isShuffleEnabled();
                config.setShuffleEnabled(next);
                eventScheduler.resetShuffleTimer();
                sender.sendMessage(Component.text("Auto-Shuffle is now " + (next ? "ON" : "OFF") + ".", NamedTextColor.GOLD));
            }
            case "hunger" -> {
                boolean next = explicit != null ? explicit : !config.isSyncHunger();
                config.setSyncHunger(next);
                sender.sendMessage(Component.text("Shared Hunger is now " + (next ? "ON" : "OFF") + ".", NamedTextColor.GOLD));
            }
            case "potions" -> {
                boolean next = explicit != null ? explicit : !config.isSyncPotions();
                config.setSyncPotions(next);
                if (next) eventScheduler.setActiveTwist(ChaosTwist.SHARED_POTIONS);
                else if (eventScheduler.getActiveTwist() == ChaosTwist.SHARED_POTIONS) eventScheduler.setActiveTwist(ChaosTwist.NONE);
                sender.sendMessage(Component.text("Shared Potions is now " + (next ? "ON" : "OFF") + ".", NamedTextColor.LIGHT_PURPLE));
            }
            case "tether" -> {
                boolean next = explicit != null ? explicit : !config.isTetherEnabled();
                config.setTetherEnabled(next);
                eventScheduler.setActiveTwist(next ? ChaosTwist.DISTANCE_TETHER : ChaosTwist.NONE);
                sender.sendMessage(Component.text("Soul Tether is now " + (next ? "ON" : "OFF") + ".", NamedTextColor.GOLD));
            }
            case "double" -> {
                boolean next = explicit != null ? explicit : eventScheduler.getActiveTwist() != ChaosTwist.DOUBLE_DAMAGE;
                eventScheduler.setActiveTwist(next ? ChaosTwist.DOUBLE_DAMAGE : ChaosTwist.NONE);
            }
            case "gravity" -> {
                boolean next = explicit != null ? explicit : eventScheduler.getActiveTwist() != ChaosTwist.LOW_GRAVITY;
                eventScheduler.setActiveTwist(next ? ChaosTwist.LOW_GRAVITY : ChaosTwist.NONE);
            }
            case "random" -> {
                boolean next = explicit != null ? explicit : !config.isRandomTwistsEnabled();
                config.setRandomTwistsEnabled(next);
                sender.sendMessage(Component.text("Random Chaos Twist Rotation is now " + (next ? "ON" : "OFF") + ".", NamedTextColor.LIGHT_PURPLE));
            }
            case "none" -> {
                config.setTetherEnabled(false);
                config.setRandomTwistsEnabled(false);
                eventScheduler.setActiveTwist(ChaosTwist.NONE);
            }
            default -> sender.sendMessage(Component.text("Unknown twist: " + option, NamedTextColor.RED));
        }
    }

    private void handleReload(CommandSender sender) {
        if (!checkAdmin(sender)) return;
        plugin.reloadPluginConfig();
        sender.sendMessage(Component.text("SoulLinkChaos config reloaded.", NamedTextColor.GREEN));
    }

    private boolean checkAdmin(CommandSender sender) {
        if (!sender.hasPermission("soullink.admin")) {
            sender.sendMessage(Component.text("You need soullink.admin permission to do that.", NamedTextColor.RED));
            return false;
        }
        return true;
    }

    private static Boolean parseToggle(String arg) {
        if ("on".equalsIgnoreCase(arg) || "true".equalsIgnoreCase(arg)) return true;
        if ("off".equalsIgnoreCase(arg) || "false".equalsIgnoreCase(arg)) return false;
        return null;
    }

    private void sendHelp(CommandSender sender, String label) {
        sender.sendMessage(Component.text("=== SoulLinkChaos Commands ===", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD));
        sender.sendMessage(Component.text("/" + label + " start [size]", NamedTextColor.AQUA)
                .append(Component.text(" - Pair online players & start event", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/" + label + " stop", NamedTextColor.AQUA)
                .append(Component.text(" - Stop event and clear links", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/" + label + " shuffle", NamedTextColor.AQUA)
                .append(Component.text(" - Immediately reshuffle all squads", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/" + label + " link <p1> <p2> [...]", NamedTextColor.AQUA)
                .append(Component.text(" - Manually link players", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/" + label + " unlink <player>", NamedTextColor.AQUA)
                .append(Component.text(" - Remove player from squad", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/" + label + " twist <type> [on|off]", NamedTextColor.AQUA)
                .append(Component.text(" - Toggle chaos twists live", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/" + label + " list | info [player]", NamedTextColor.AQUA)
                .append(Component.text(" - View active squads", NamedTextColor.GRAY)));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            List<String> base = sender.hasPermission("soullink.admin") ? ADMIN_SUBCOMMANDS : USER_SUBCOMMANDS;
            return filterPrefix(base, args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            return switch (sub) {
                case "start" -> filterPrefix(List.of("2", "3", "4"), args[1]);
                case "twist" -> filterPrefix(TWIST_OPTIONS, args[1]);
                case "link", "unlink", "info" -> filterPrefix(onlinePlayerNames(), args[1]);
                default -> Collections.emptyList();
            };
        }
        if (sub.equals("link")) {
            return filterPrefix(onlinePlayerNames(), args[args.length - 1]);
        }
        if (sub.equals("twist") && args.length == 3) {
            return filterPrefix(Arrays.asList("on", "off"), args[2]);
        }
        return Collections.emptyList();
    }

    private static List<String> onlinePlayerNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            names.add(p.getName());
        }
        return names;
    }

    private static List<String> filterPrefix(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String opt : options) {
            if (opt.toLowerCase(Locale.ROOT).startsWith(lower)) {
                matches.add(opt);
            }
        }
        return matches;
    }
}
