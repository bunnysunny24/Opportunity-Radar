package com.bhavashesh.radar.connector;

import com.bhavashesh.radar.model.MonitoredSource;
import com.bhavashesh.radar.model.SourceType;
import com.bhavashesh.radar.service.JobMatchingService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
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
    private final JobMatchingService matchingService;

    public WorkdayConnector(
            RestClient restClient,
            ObjectMapper objectMapper,
            JobMatchingService matchingService) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
        this.matchingService = matchingService;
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
        String cxsBase = origin;
        String[] parts = uri.getPath().split("/");
        if (parts.length >= 5 && "wday".equals(parts[1]) && "cxs".equals(parts[2])) {
            siteBase = origin + "/" + parts[4];
            cxsBase = origin + "/wday/cxs/" + parts[3] + "/" + parts[4];
        }

        Map<String, DiscoveredJob> byPath = new LinkedHashMap<>();
        for (String queryText : List.of("india intern", "india graduate", "india apprentice", "india")) {
            fetchQuery(endpointUrl, siteBase, cxsBase, source, queryText, byPath);
        }
        return new ArrayList<>(byPath.values());
    }

    private void fetchQuery(
            String endpointUrl,
            String siteBase,
            String cxsBase,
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
            if (title.isEmpty() || externalPath.isEmpty() || out.containsKey(externalPath)) continue;

            String applyUrl = externalPath.startsWith("http") ? externalPath : siteBase + externalPath;
            String location = post.path("locationsText").asText("Unspecified").trim();
            String postedOn = post.path("postedOn").asText("").trim();

            String fullDescription = postedOn.isEmpty() ? "Workday Career Portal listing" : "Posted: " + postedOn;
            // Fetch full Workday JD only for candidate India + Intern/Apprentice/2027/Grad titles
            if (matchingService.isIndiaLocation(location) && matchingService.isCandidateTitle(title)) {
                String fetchedDesc = fetchFullDescription(cxsBase + externalPath);
                if (!fetchedDesc.isBlank()) {
                    fullDescription = fetchedDesc;
                }
            }

            String snippet = fullDescription.length() > 480
                    ? fullDescription.substring(0, 477) + "..."
                    : fullDescription;

            out.put(externalPath, new DiscoveredJob(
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
                    null,
                    fullDescription
            ));
        }
    }

    private String fetchFullDescription(String detailUrl) {
        try {
            String detailJson = restClient.get()
                    .uri(detailUrl)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(String.class);
            if (detailJson == null || detailJson.isBlank()) return "";
            JsonNode info = objectMapper.readTree(detailJson).path("jobPostingInfo");
            String html = info.path("jobDescription").asText("");
            if (html.isBlank()) return "";
            return Jsoup.parse(html).text().replaceAll("\\s+", " ").trim();
        } catch (Exception ignored) {
            return "";
        }
    }
}
