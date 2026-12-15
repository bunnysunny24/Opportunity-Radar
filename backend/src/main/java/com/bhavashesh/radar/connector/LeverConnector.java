package com.bhavashesh.radar.connector;

import com.bhavashesh.radar.model.MonitoredSource;
import com.bhavashesh.radar.model.SourceType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Component
public class LeverConnector implements JobSourceConnector {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public LeverConnector(RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(SourceType type) {
        return type == SourceType.LEVER;
    }

    @Override
    public List<DiscoveredJob> fetchJobs(MonitoredSource source) throws Exception {
        String url = source.getEndpointUrl();
        if ((url == null || url.isBlank()) && source.getBoardToken() != null && !source.getBoardToken().isBlank()) {
            url = "https://api.lever.co/v0/postings/" + source.getBoardToken().trim() + "?mode=json";
        }
        String raw = restClient.get().uri(url).retrieve().body(String.class);
        if (raw == null || raw.isBlank()) {
            return List.of();
        }

        JsonNode arr = objectMapper.readTree(raw);
        List<DiscoveredJob> results = new ArrayList<>();
        if (!arr.isArray()) {
            return results;
        }

        for (JsonNode job : arr) {
            String title = job.path("text").asText("").trim();
            String applyUrl = job.path("hostedUrl").asText(job.path("applyUrl").asText("")).trim();
            if (title.isEmpty() || applyUrl.isEmpty()) {
                continue;
            }
            String externalId = job.path("id").asText("");
            String location = job.path("categories").path("location").asText("Unspecified").trim();
            String commitment = job.path("categories").path("commitment").asText("").trim();
            String fullText = job.path("descriptionPlain").asText("").trim();
            String snippet = fullText.length() > 500 ? fullText.substring(0, 497) + "..." : fullText;
            long createdMs = job.path("createdAt").asLong(0);
            Instant postedAt = createdMs > 0 ? Instant.ofEpochMilli(createdMs) : null;

            results.add(new DiscoveredJob(
                    externalId,
                    source.getCompanyName(),
                    title,
                    location,
                    null,
                    commitment.isEmpty() ? null : commitment,
                    null,
                    snippet,
                    SourceType.LEVER,
                    source.getCompanyName() + " (Lever)",
                    applyUrl,
                    postedAt,
                    null,
                    fullText
            ));
        }
        return results;
    }
}
