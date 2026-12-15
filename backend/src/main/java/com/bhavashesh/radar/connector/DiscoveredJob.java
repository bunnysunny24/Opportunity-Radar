package com.bhavashesh.radar.connector;

import com.bhavashesh.radar.model.SourceType;
import java.time.Instant;

public record DiscoveredJob(
        String externalId,
        String company,
        String title,
        String location,
        String salary,
        String eligibility,
        String skills,
        String descriptionSnippet,
        SourceType sourceType,
        String sourceName,
        String applyUrl,
        Instant postedAt,
        Instant deadline
) {}
