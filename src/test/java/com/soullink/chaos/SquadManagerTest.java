package com.soullink.chaos;

import com.soullink.chaos.manager.SquadManager;
import com.soullink.chaos.model.OverflowStrategy;
import com.soullink.chaos.model.Squad;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class SquadManagerTest {

    private List<UUID> players(int count) {
        return IntStream.range(0, count).mapToObj(i -> UUID.randomUUID()).toList();
    }

    @Test
    void pairPlayersEvenlyIntoDuos() {
        SquadManager manager = new SquadManager(new Random(42));
        List<UUID> ids = players(6);

        List<Squad> squads = manager.pairPlayers(ids, 2, OverflowStrategy.ADD_TO_EXISTING);

        assertEquals(3, squads.size());
        for (Squad squad : squads) {
            assertEquals(2, squad.size());
        }
        for (UUID id : ids) {
            assertTrue(manager.getSquad(id).isPresent());
        }
    }

    @Test
    void overflowAddToExistingCreatesTrioForFivePlayers() {
        SquadManager manager = new SquadManager(new Random(42));
        List<UUID> ids = players(5);

        List<Squad> squads = manager.pairPlayers(ids, 2, OverflowStrategy.ADD_TO_EXISTING);

        assertEquals(2, squads.size());
        List<Integer> sizes = squads.stream().map(Squad::size).sorted().toList();
        assertEquals(List.of(2, 3), sizes);
    }

    @Test
    void overflowSmallerSquadCreatesExtraSquad() {
        SquadManager manager = new SquadManager(new Random(42));
        List<UUID> ids = players(7);

        List<Squad> squads = manager.pairPlayers(ids, 3, OverflowStrategy.SMALLER_SQUAD);

        assertEquals(3, squads.size());
        List<Integer> sizes = squads.stream().map(Squad::size).sorted().toList();
        assertEquals(List.of(1, 3, 3), sizes);
    }

    @Test
    void overflowSoloLeavesRemainderUnlinked() {
        SquadManager manager = new SquadManager(new Random(42));
        List<UUID> ids = players(5);

        List<Squad> squads = manager.pairPlayers(ids, 2, OverflowStrategy.SOLO);

        assertEquals(2, squads.size());
        long linkedCount = ids.stream().filter(id -> manager.getSquad(id).isPresent()).count();
        assertEquals(4, linkedCount);
    }

    @Test
    void manualLinkAndUnlinkDisbandsSoloRemainder() {
        SquadManager manager = new SquadManager(new Random(42));
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();

        Squad squad = manager.linkPlayers(List.of(p1, p2));
        assertTrue(manager.areTeammates(p1, p2));
        assertEquals(2, squad.size());

        assertTrue(manager.unlinkPlayer(p1));
        assertFalse(manager.areTeammates(p1, p2));
        assertTrue(manager.getSquad(p1).isEmpty());
        assertTrue(manager.getSquad(p2).isEmpty());
        assertTrue(manager.getAllSquads().isEmpty());
    }

    @Test
    void lateJoinerJoinsSmallestSquad() {
        SquadManager manager = new SquadManager(new Random(42));
        List<UUID> ids = players(5);
        manager.pairPlayers(ids, 2, OverflowStrategy.ADD_TO_EXISTING); // sizes: 3 and 2

        UUID late = UUID.randomUUID();
        Optional<Squad> assigned = manager.assignLateJoiner(late);

        assertTrue(assigned.isPresent());
        assertEquals(3, assigned.get().size());
        assertEquals(List.of(3, 3), manager.getAllSquads().stream().map(Squad::size).sorted().toList());
    }
}
