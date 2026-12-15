package com.bhavashesh.radar.connector;

import com.bhavashesh.radar.model.MonitoredSource;
import com.bhavashesh.radar.model.SourceType;
import java.util.List;

public interface JobSourceConnector {
    boolean supports(SourceType type);
    List<DiscoveredJob> fetchJobs(MonitoredSource source) throws Exception;
}
