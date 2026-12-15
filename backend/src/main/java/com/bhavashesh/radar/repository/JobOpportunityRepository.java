package com.bhavashesh.radar.repository;

import com.bhavashesh.radar.model.JobOpportunity;
import com.bhavashesh.radar.model.JobStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface JobOpportunityRepository extends JpaRepository<JobOpportunity, Long>, JpaSpecificationExecutor<JobOpportunity> {
    Optional<JobOpportunity> findByDedupKey(String dedupKey);
    List<JobOpportunity> findAllByOrderByDiscoveredAtDesc();
    List<JobOpportunity> findByDiscoveredAtAfterOrderByDiscoveredAtDesc(Instant after);
    long countByStatusNot(JobStatus status);
    long countByDiscoveredAtAfter(Instant after);
}
