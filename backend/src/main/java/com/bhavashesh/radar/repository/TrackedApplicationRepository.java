package com.bhavashesh.radar.repository;

import com.bhavashesh.radar.model.TrackedApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface TrackedApplicationRepository extends JpaRepository<TrackedApplication, Long> {
    List<TrackedApplication> findAllByOrderByUpdatedAtDesc();
    Optional<TrackedApplication> findFirstByCompanyIgnoreCaseAndRoleTitleIgnoreCase(String company, String roleTitle);
    Optional<TrackedApplication> findFirstByCompanyIgnoreCaseOrderByUpdatedAtDesc(String company);
    Optional<TrackedApplication> findByJobOpportunityId(Long jobOpportunityId);
}
