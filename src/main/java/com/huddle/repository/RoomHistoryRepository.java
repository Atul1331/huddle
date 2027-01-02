package com.huddle.repository;

import com.huddle.entity.RoomHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RoomHistoryRepository extends JpaRepository<RoomHistory, UUID> {
}