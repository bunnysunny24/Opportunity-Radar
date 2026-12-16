package com.bhavashesh.radar.repository;

import com.bhavashesh.radar.model.NotificationEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationEventRepository extends JpaRepository<NotificationEvent, Long> {
    List<NotificationEvent> findTop100ByOrderByCreatedAtDesc();
    long countByReadFlagFalse();
    List<NotificationEvent> findByReadFlagFalse();
    void deleteByJobId(Long jobId);
}
