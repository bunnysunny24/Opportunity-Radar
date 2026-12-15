package com.bhavashesh.radar.repository;

import com.bhavashesh.radar.model.MonitoredSource;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MonitoredSourceRepository extends JpaRepository<MonitoredSource, Long> {
    List<MonitoredSource> findByEnabledTrue();
    List<MonitoredSource> findAllByOrderByCompanyNameAsc();
}
