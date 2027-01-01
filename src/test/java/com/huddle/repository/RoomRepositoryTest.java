package com.huddle.repository;

import com.huddle.entity.Room;
import com.huddle.entity.RoomMember;
import com.huddle.entity.User;
import com.huddle.enums.UserType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional // every test is rolled back
class RoomRepositoryTest {

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private RoomMemberRepository members;

    @Autowired
    private UserRepository users;

    @Autowired
    private EntityManager entityManager;

    @Test
    void listsOnlyActiveMembers() {
        User host = saveUser();
        User other = saveUser();
        Room room = saveRoom("TESTAA", host.getId());
        members.save(new RoomMember(room.getId(), host, "Asha", Instant.now()));
        RoomMember left = members.save(new RoomMember(room.getId(), other, "Ravi", Instant.now()));
        left.leave(Instant.now());

        var active = members.findByRoomIdAndLeftAtIsNullOrderByJoinedAtAsc(room.getId());

        assertEquals(1, active.size());
        assertEquals(host.getId(), active.get(0).getUser().getId());
        assertEquals("Asha", active.get(0).getDisplayName());
    }

    @Test
    void rejectsADuplicateRoomCode() {
        User host = saveUser();
        saveRoom("TESTBB", host.getId());

        assertThrows(DataIntegrityViolationException.class, () -> saveRoom("TESTBB", host.getId()));
    }

    @Test
    void rejectsASecondRowForTheSameMember() {
        User user = saveUser();
        Room room = saveRoom("TESTCC", user.getId());
        members.saveAndFlush(new RoomMember(room.getId(), user, "Asha", Instant.now()));

        assertThrows(DataIntegrityViolationException.class,
                () -> members.saveAndFlush(new RoomMember(room.getId(), user, "Asha", Instant.now())));
    }

    @Test
    void rejectsAnActiveRoomWithoutAHost() {
        assertThrows(DataIntegrityViolationException.class, () -> saveRoom("TESTDD", null));
    }

    @Test
    void deletingAUserKeepsTheirMembershipRow() {
        User user = saveUser();
        Room room = saveRoom("TESTEE", user.getId());
        RoomMember member = members.save(new RoomMember(room.getId(), user, "Asha", Instant.now()));
        member.leave(Instant.now());
        room.close(Instant.now());
        entityManager.flush();
        entityManager.clear();

        users.deleteById(user.getId());
        entityManager.flush();
        entityManager.clear();

        assertNull(members.findById(member.getId()).orElseThrow().getUser());
        assertNull(rooms.findById(room.getId()).orElseThrow().getHostUserId());
    }

    private User saveUser() {
        return users.save(new User("Asha", UserType.GUEST, Instant.now()));
    }

    private Room saveRoom(String code, UUID hostUserId) {
        return rooms.saveAndFlush(new Room(code, "Party", hostUserId, 50, Instant.now()));
    }
}