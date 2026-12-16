package com.bhavashesh.radar.connector;

import com.bhavashesh.radar.model.MonitoredSource;
import com.bhavashesh.radar.model.SourceType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Component
public class GreenhouseConnector implements JobSourceConnector {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public GreenhouseConnector(RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(SourceType type) {
        return type == SourceType.GREENHOUSE;
    }

    @Override
    public List<DiscoveredJob> fetchJobs(MonitoredSource source) throws Exception {
        String url = source.getEndpointUrl();
        if ((url == null || url.isBlank()) && source.getBoardToken() != null && !source.getBoardToken().isBlank()) {
            url = "https://boards-api.greenhouse.io/v1/boards/" + source.getBoardToken().trim() + "/jobs?content=true";
        }
        String raw = restClient.get().uri(url).retrieve().body(String.class);
        if (raw == null || raw.isBlank()) {
            return List.of();
        }

        JsonNode root = objectMapper.readTree(raw);
        JsonNode jobsNode = root.path("jobs");
        List<DiscoveredJob> results = new ArrayList<>();
        if (!jobsNode.isArray()) {
            return results;
        }

        for (JsonNode job : jobsNode) {
            String title = job.path("title").asText("").trim();
            String applyUrl = job.path("absolute_url").asText("").trim();
            if (title.isEmpty() || applyUrl.isEmpty()) {
                continue;
            }
            String externalId = job.path("id").asText("");
            String location = job.path("location").path("name").asText("Unspecified").trim();
            String rawContent = job.path("content").asText("");
            String fullText = rawContent.isBlank() ? "" : Jsoup.parse(Jsoup.parse(rawContent).text()).text();
            if (fullText.length() > 8000) {
                fullText = fullText.substring(0, 8000);
            }
            String snippet = fullText.length() > 480 ? fullText.substring(0, 477) + "..." : fullText;

            Instant postedAt = parseIsoInstant(job.path("first_published").asText(job.path("updated_at").asText("")));
            results.add(new DiscoveredJob(
                    externalId,
                    source.getCompanyName(),
                    title,
                    location,
                    null,
                    null,
                    null,
                    snippet,
                    SourceType.GREENHOUSE,
                    source.getCompanyName() + " (Greenhouse)",
                    applyUrl,
                    postedAt,
                    null,
                    fullText
            ));
        }
        return results;
    }

    private Instant parseIsoInstant(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (Exception ignored) {
            try {
                return Instant.parse(value);
            } catch (Exception ignored2) {
                return null;
            }
        }
    }
}
