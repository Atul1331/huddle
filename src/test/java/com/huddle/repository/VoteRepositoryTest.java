package com.huddle.repository;

import com.huddle.entity.QueueEntry;
import com.huddle.entity.Room;
import com.huddle.entity.Song;
import com.huddle.entity.User;
import com.huddle.entity.Vote;
import com.huddle.enums.UserType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional // every test is rolled back
class VoteRepositoryTest {

    @Autowired
    private VoteRepository votes;

    @Autowired
    private QueueEntryRepository entries;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private SongRepository songs;

    @Autowired
    private UserRepository users;

    @Autowired
    private EntityManager entityManager;

    @Test
    void aUserCannotVoteTwiceForOneEntry() {
        User user = saveUser();
        QueueEntry entry = saveEntry(saveRoom("TESTVA", user), user);
        saveVote(entry, user);

        assertThrows(DataIntegrityViolationException.class, () -> saveVote(entry, user));
    }

    @Test
    void talliesVotesAndMarksTheAskersOwn() {
        User asker = saveUser();
        User other = saveUser();
        Room room = saveRoom("TESTVB", asker);
        QueueEntry both = saveEntry(room, asker);
        QueueEntry othersOnly = saveEntry(room, asker);
        saveEntry(room, asker); // no votes
        saveVote(both, asker);
        saveVote(both, other);
        saveVote(othersOnly, other);

        List<VoteTally> tallies = votes.tallyWaiting(room.getId(), asker.getId());

        assertEquals(2, tallies.size());
        assertTrue(tallies.contains(new VoteTally(both.getId(), 2L, 1L)));
        assertTrue(tallies.contains(new VoteTally(othersOnly.getId(), 1L, 0L)));
    }

    @Test
    void votesOnRemovedEntriesNoLongerCount() {
        User user = saveUser();
        Room room = saveRoom("TESTVC", user);
        QueueEntry kept = saveEntry(room, user);
        QueueEntry removed = saveEntry(room, user);
        saveVote(kept, user);
        saveVote(removed, user);

        removed.remove();
        entries.flush();

        assertEquals(1, votes.countActive(room.getId(), user.getId()));
        assertEquals(1, votes.tallyWaiting(room.getId(), user.getId()).size());
    }

    @Test
    void deletesOnlyThatUsersVotesInThatRoom() {
        User leaver = saveUser();
        User stayer = saveUser();
        Room room = saveRoom("TESTVD", stayer);
        Room other = saveRoom("TESTVE", stayer);
        QueueEntry here = saveEntry(room, stayer);
        QueueEntry elsewhere = saveEntry(other, stayer);
        saveVote(here, leaver);
        saveVote(here, stayer);
        saveVote(elsewhere, leaver);

        votes.deleteByRoomAndUser(room.getId(), leaver.getId());

        assertTrue(votes.findByQueueEntryIdAndUserId(here.getId(), leaver.getId()).isEmpty());
        assertTrue(votes.findByQueueEntryIdAndUserId(here.getId(), stayer.getId()).isPresent());
        assertEquals(1, votes.countActive(other.getId(), leaver.getId()));
    }

    @Test
    void deletingAUserDeletesTheirVotes() {
        User host = saveUser();
        User voter = saveUser();
        QueueEntry entry = saveEntry(saveRoom("TESTVF", host), host);
        saveVote(entry, voter);
        entityManager.clear();

        users.deleteById(voter.getId());
        entityManager.flush();
        entityManager.clear();

        assertTrue(votes.findByQueueEntryIdAndUserId(entry.getId(), voter.getId()).isEmpty());
    }

    private User saveUser() {
        return users.save(new User("Asha", UserType.GUEST, Instant.now()));
    }

    private Room saveRoom(String code, User host) {
        return rooms.saveAndFlush(new Room(code, "Party", host.getId(), 20, Instant.now()));
    }

    private QueueEntry saveEntry(Room room, User adder) {
        Song song = songs.save(new Song("Test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true));
        return entries.saveAndFlush(new QueueEntry(room.getId(), song, adder.getId(), Instant.now()));
    }

    private void saveVote(QueueEntry entry, User user) {
        votes.saveAndFlush(new Vote(entry.getId(), user.getId(), Instant.now()));
    }
}