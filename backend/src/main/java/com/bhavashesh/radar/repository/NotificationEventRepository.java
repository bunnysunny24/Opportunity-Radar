package com.bhavashesh.radar.repository;

import com.bhavashesh.radar.model.NotificationEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface NotificationEventRepository extends JpaRepository<NotificationEvent, Long> {
    List<NotificationEvent> findTop100ByOrderByCreatedAtDesc();
    long countByReadFlagFalse();
    List<NotificationEvent> findByReadFlagFalse();

    @Modifying
    @Query("DELETE FROM NotificationEvent n WHERE n.jobId = :jobId")
    void deleteByJobId(@Param("jobId") Long jobId);
}
