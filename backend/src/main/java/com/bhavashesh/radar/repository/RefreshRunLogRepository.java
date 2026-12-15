package com.bhavashesh.radar.repository;

import com.bhavashesh.radar.model.RefreshRunLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RefreshRunLogRepository extends JpaRepository<RefreshRunLog, Long> {
    Optional<RefreshRunLog> findFirstByOrderByStartedAtDesc();
    List<RefreshRunLog> findTop20ByOrderByStartedAtDesc();
}
