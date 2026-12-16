package com.bhavashesh.radar.connector;

import com.bhavashesh.radar.model.MonitoredSource;
import com.bhavashesh.radar.model.RadarSettings;
import com.bhavashesh.radar.model.SourceType;
import com.bhavashesh.radar.repository.RadarSettingsRepository;
import com.bhavashesh.radar.service.JobMatchingService;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Component
public class GreenhouseConnector implements JobSourceConnector {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final JobMatchingService matchingService;
    private final RadarSettingsRepository settingsRepo;

    public GreenhouseConnector(
            RestClient restClient,
            ObjectMapper objectMapper,
            JobMatchingService matchingService,
            RadarSettingsRepository settingsRepo) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
        this.matchingService = matchingService;
        this.settingsRepo = settingsRepo;
    }

    @Override
    public boolean supports(SourceType type) {
        return type == SourceType.GREENHOUSE;
    }

    @Override
    public List<DiscoveredJob> fetchJobs(MonitoredSource source) throws Exception {
        String baseListUrl = resolveListUrl(source);
        if (baseListUrl == null || baseListUrl.isBlank()) {
            return List.of();
        }
        RadarSettings settings = settingsRepo.findById(1L).orElseGet(RadarSettings::new);
        boolean indiaOnly = settings.isIndiaOnly();
        boolean internOnly = settings.isInternAnd2027Only();

        List<DiscoveredJob> candidates = restClient.get()
                .uri(baseListUrl)
                .exchange((req, res) -> {
                    if (res.getStatusCode().isError()) {
                        throw new IllegalStateException("Greenhouse HTTP " + res.getStatusCode().value());
                    }
                    return parseJobsStream(res.getBody(), source, baseListUrl, indiaOnly, internOnly);
                });

        return candidates != null ? candidates : List.of();
    }

    private String resolveListUrl(MonitoredSource source) {
        String url = source.getEndpointUrl();
        if ((url == null || url.isBlank()) && source.getBoardToken() != null && !source.getBoardToken().isBlank()) {
            return "https://boards-api.greenhouse.io/v1/boards/" + source.getBoardToken().trim() + "/jobs";
        }
        if (url == null) return null;
        // Strip ?content=true so multi-megabyte full-board HTML payloads are not buffered in memory
        return url.trim().replaceAll("\\?content=true$", "");
    }

    private List<DiscoveredJob> parseJobsStream(
            InputStream body,
            MonitoredSource source,
            String baseListUrl,
            boolean indiaOnly,
            boolean internOnly) throws IOException {
        List<DiscoveredJob> results = new ArrayList<>();
        if (body == null) return results;

        try (JsonParser parser = objectMapper.getFactory().createParser(body)) {
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                return results;
            }
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                String fieldName = parser.currentName();
                parser.nextToken();
                if ("jobs".equals(fieldName) && parser.currentToken() == JsonToken.START_ARRAY) {
                    while (parser.nextToken() != JsonToken.END_ARRAY) {
                        JsonNode job = objectMapper.readTree(parser);
                        if (job == null) continue;
                        DiscoveredJob discovered = toCandidateJob(job, source, baseListUrl, indiaOnly, internOnly);
                        if (discovered != null) {
                            results.add(discovered);
                        }
                    }
                } else {
                    parser.skipChildren();
                }
            }
        }
        return results;
    }

    private DiscoveredJob toCandidateJob(
            JsonNode job,
            MonitoredSource source,
            String baseListUrl,
            boolean indiaOnly,
            boolean internOnly) {
        String title = job.path("title").asText("").trim();
        String applyUrl = job.path("absolute_url").asText("").trim();
        if (title.isEmpty() || applyUrl.isEmpty()) {
            return null;
        }
        String location = job.path("location").path("name").asText("Unspecified").trim();
        if (indiaOnly && !matchingService.isIndiaLocation(location)) {
            return null;
        }
        if (internOnly && !matchingService.isCandidateTitle(title)) {
            return null;
        }

        String externalId = job.path("id").asText("");
        String rawContent = job.path("content").asText("");
        if (rawContent.isBlank() && !externalId.isBlank()) {
            rawContent = fetchJobDetailContent(baseListUrl, externalId);
        }

        String fullText = cleanHtmlContent(rawContent);
        String snippet = fullText.length() > 480 ? fullText.substring(0, 477) + "..." : fullText;
        Instant postedAt = parseIsoInstant(job.path("first_published").asText(job.path("updated_at").asText("")));

        return new DiscoveredJob(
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
        );
    }

    private String fetchJobDetailContent(String baseListUrl, String externalId) {
        try {
            String detailUrl = baseListUrl.endsWith("/jobs")
                    ? baseListUrl + "/" + externalId
                    : baseListUrl.replaceFirst("/jobs(\\?.*)?$", "/jobs/" + externalId);
            String detailJson = restClient.get().uri(detailUrl).retrieve().body(String.class);
            if (detailJson == null || detailJson.isBlank()) return "";
            return objectMapper.readTree(detailJson).path("content").asText("");
        } catch (Exception ignored) {
            return "";
        }
    }

    private String cleanHtmlContent(String rawContent) {
        if (rawContent == null || rawContent.isBlank()) return "";
        String fullText = Jsoup.parse(Jsoup.parse(rawContent).text()).text().replaceAll("\\s+", " ").trim();
        return fullText.length() > 8000 ? fullText.substring(0, 8000) : fullText;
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
