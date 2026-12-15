package com.bhavashesh.radar.connector;

import com.bhavashesh.radar.model.MonitoredSource;
import com.bhavashesh.radar.model.SourceType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class WorkdayConnector implements JobSourceConnector {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public WorkdayConnector(RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(SourceType type) {
        return type == SourceType.WORKDAY;
    }

    @Override
    public List<DiscoveredJob> fetchJobs(MonitoredSource source) throws Exception {
        String endpointUrl = source.getEndpointUrl().trim();
        URI uri = URI.create(endpointUrl);
        String origin = uri.getScheme() + "://" + uri.getHost();
        String siteBase = origin;
        String[] parts = uri.getPath().split("/");
        if (parts.length >= 5 && "wday".equals(parts[1]) && "cxs".equals(parts[2])) {
            siteBase = origin + "/" + parts[4];
        }

        Map<String, DiscoveredJob> byPath = new LinkedHashMap<>();
        for (String queryText : List.of("india intern", "india graduate", "india apprentice", "india")) {
            fetchQuery(endpointUrl, siteBase, source, queryText, byPath);
        }
        return new ArrayList<>(byPath.values());
    }

    private void fetchQuery(
            String endpointUrl,
            String siteBase,
            MonitoredSource source,
            String searchText,
            Map<String, DiscoveredJob> out) throws Exception {
        Map<String, Object> payload = Map.of(
                "appliedFacets", Map.of(),
                "limit", 20,
                "offset", 0,
                "searchText", searchText
        );

        String raw = restClient.post()
                .uri(endpointUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(String.class);

        if (raw == null || raw.isBlank()) return;

        JsonNode root = objectMapper.readTree(raw);
        JsonNode postings = root.path("jobPostings");
        if (!postings.isArray()) return;

        for (JsonNode post : postings) {
            String title = post.path("title").asText("").trim();
            String externalPath = post.path("externalPath").asText("").trim();
            if (title.isEmpty() || externalPath.isEmpty()) continue;

            String applyUrl = externalPath.startsWith("http") ? externalPath : siteBase + externalPath;
            String location = post.path("locationsText").asText("Unspecified").trim();
            String postedOn = post.path("postedOn").asText("").trim();
            String snippet = postedOn.isEmpty() ? "Workday Career Portal listing" : "Posted: " + postedOn;

            out.putIfAbsent(externalPath, new DiscoveredJob(
                    externalPath,
                    source.getCompanyName(),
                    title,
                    location,
                    null,
                    null,
                    null,
                    snippet,
                    SourceType.WORKDAY,
                    source.getCompanyName() + " (Workday)",
                    applyUrl,
                    Instant.now(),
                    null
            ));
        }
    }
}
