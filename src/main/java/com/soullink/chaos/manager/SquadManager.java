package com.soullink.chaos.manager;

import com.soullink.chaos.model.OverflowStrategy;
import com.soullink.chaos.model.Squad;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Manages squad creation, automatic pairing, shuffling, manual linking, and lookups.
 * Designed without direct Bukkit server coupling so core pairing logic is cleanly unit-testable.
 */
public final class SquadManager {

    private final Map<Integer, Squad> squadsById = new LinkedHashMap<>();
    private final Map<UUID, Integer> playerToSquadId = new HashMap<>();
    private final Random random;

    private int nextSquadId = 1;
    private boolean eventActive = false;
    private int activeSquadSize = 2;

    public SquadManager() {
        this(new Random());
    }

    public SquadManager(Random random) {
        this.random = random;
    }

    public boolean isEventActive() {
        return eventActive;
    }

    public void setEventActive(boolean active) {
        this.eventActive = active;
    }

    public int getActiveSquadSize() {
        return activeSquadSize;
    }

    /**
     * Automatically pairs the given players into squads of {@code squadSize}, applying
     * {@code overflowStrategy} for any leftover players.
     */
    public List<Squad> pairPlayers(Collection<UUID> players, int squadSize, OverflowStrategy overflowStrategy) {
        clearSquads();
        this.activeSquadSize = Math.max(2, squadSize);

        List<UUID> pool = new ArrayList<>(players);
        Collections.shuffle(pool, random);

        if (pool.isEmpty()) {
            return Collections.emptyList();
        }

        int fullSquadCount = pool.size() / activeSquadSize;
        int remainder = pool.size() % activeSquadSize;
        int index = 0;

        for (int i = 0; i < fullSquadCount; i++) {
            Squad squad = createSquad();
            for (int j = 0; j < activeSquadSize; j++) {
                assignPlayerToSquad(pool.get(index++), squad);
            }
        }

        if (remainder > 0) {
            List<UUID> leftovers = pool.subList(index, pool.size());
            switch (overflowStrategy) {
                case ADD_TO_EXISTING -> {
                    if (squadsById.isEmpty()) {
                        if (leftovers.size() >= 2) {
                            Squad squad = createSquad();
                            for (UUID id : leftovers) {
                                assignPlayerToSquad(id, squad);
                            }
                        }
                    } else {
                        List<Squad> existing = new ArrayList<>(squadsById.values());
                        for (int i = 0; i < leftovers.size(); i++) {
                            Squad target = existing.get(i % existing.size());
                            assignPlayerToSquad(leftovers.get(i), target);
                        }
                    }
                }
                case SMALLER_SQUAD -> {
                    Squad smallSquad = createSquad();
                    for (UUID id : leftovers) {
                        assignPlayerToSquad(id, smallSquad);
                    }
                }
                case SOLO -> {
                    // Leftover players intentionally remain unlinked.
                }
            }
        }

        return new ArrayList<>(squadsById.values());
    }

    /**
     * Links the specified players into a single new squad, removing them from any previous squads.
     */
    public Squad linkPlayers(Collection<UUID> players) {
        if (players == null || players.size() < 2) {
            throw new IllegalArgumentException("At least 2 players are required to form a linked squad.");
        }
        for (UUID id : players) {
            unlinkPlayer(id);
        }
        Squad squad = createSquad();
        for (UUID id : players) {
            assignPlayerToSquad(id, squad);
        }
        return squad;
    }

    /**
     * Assigns a late-joining player to the smallest existing squad (or creates a squad if needed).
     */
    public Optional<Squad> assignLateJoiner(UUID playerId) {
        if (playerToSquadId.containsKey(playerId)) {
            return getSquad(playerId);
        }
        return squadsById.values().stream()
                .min(Comparator.comparingInt(Squad::size).thenComparingInt(Squad::getId))
                .map(smallest -> {
                    assignPlayerToSquad(playerId, smallest);
                    return smallest;
                });
    }

    /**
     * Removes a player from their squad. If the squad drops below 2 members, it is disbanded
     * unless it is the only way to keep state clean (solo squads are removed).
     */
    public boolean unlinkPlayer(UUID playerId) {
        Integer squadId = playerToSquadId.remove(playerId);
        if (squadId == null) {
            return false;
        }
        Squad squad = squadsById.get(squadId);
        if (squad != null) {
            squad.removeMember(playerId);
            if (squad.size() <= 1) {
                for (UUID remaining : new ArrayList<>(squad.getMembers())) {
                    playerToSquadId.remove(remaining);
                }
                squadsById.remove(squadId);
            }
        }
        return true;
    }

    public Optional<Squad> getSquad(UUID playerId) {
        Integer id = playerToSquadId.get(playerId);
        return id == null ? Optional.empty() : Optional.ofNullable(squadsById.get(id));
    }

    public boolean areTeammates(UUID first, UUID second) {
        if (first == null || second == null) {
            return false;
        }
        Integer s1 = playerToSquadId.get(first);
        return s1 != null && s1.equals(playerToSquadId.get(second));
    }

    public List<Squad> getAllSquads() {
        return Collections.unmodifiableList(new ArrayList<>(squadsById.values()));
    }

    public void clearSquads() {
        squadsById.clear();
        playerToSquadId.clear();
        nextSquadId = 1;
    }

    private Squad createSquad() {
        Squad squad = new Squad(nextSquadId++);
        squadsById.put(squad.getId(), squad);
        return squad;
    }

    private void assignPlayerToSquad(UUID playerId, Squad squad) {
        squad.addMember(playerId);
        playerToSquadId.put(playerId, squad.getId());
    }
}
