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
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Component
public class LeverConnector implements JobSourceConnector {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final JobMatchingService matchingService;
    private final RadarSettingsRepository settingsRepo;

    public LeverConnector(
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
        return type == SourceType.LEVER;
    }

    @Override
    public List<DiscoveredJob> fetchJobs(MonitoredSource source) throws Exception {
        String url = source.getEndpointUrl();
        if ((url == null || url.isBlank()) && source.getBoardToken() != null && !source.getBoardToken().isBlank()) {
            url = "https://api.lever.co/v0/postings/" + source.getBoardToken().trim() + "?mode=json";
        }
        if (url == null || url.isBlank()) {
            return List.of();
        }
        RadarSettings settings = settingsRepo.findById(1L).orElseGet(RadarSettings::new);
        boolean indiaOnly = settings.isIndiaOnly();
        boolean internOnly = settings.isInternAnd2027Only();

        List<DiscoveredJob> results = restClient.get()
                .uri(url)
                .exchange((req, res) -> {
                    if (res.getStatusCode().isError()) {
                        throw new IllegalStateException("Lever HTTP " + res.getStatusCode().value());
                    }
                    return parsePostingsStream(res.getBody(), source, indiaOnly, internOnly);
                });
        return results != null ? results : List.of();
    }

    private List<DiscoveredJob> parsePostingsStream(
            InputStream body,
            MonitoredSource source,
            boolean indiaOnly,
            boolean internOnly) throws IOException {
        List<DiscoveredJob> results = new ArrayList<>();
        if (body == null) return results;

        try (JsonParser parser = objectMapper.getFactory().createParser(body)) {
            if (parser.nextToken() != JsonToken.START_ARRAY) {
                return results;
            }
            while (parser.nextToken() != JsonToken.END_ARRAY) {
                JsonNode job = objectMapper.readTree(parser);
                if (job == null) continue;
                String title = job.path("text").asText("").trim();
                String applyUrl = job.path("hostedUrl").asText(job.path("applyUrl").asText("")).trim();
                if (title.isEmpty() || applyUrl.isEmpty()) {
                    continue;
                }
                String location = job.path("categories").path("location").asText("Unspecified").trim();
                if (indiaOnly && !matchingService.isIndiaLocation(location)) {
                    continue;
                }
                if (internOnly && !matchingService.isCandidateTitle(title)) {
                    continue;
                }

                String externalId = job.path("id").asText("");
                String commitment = job.path("categories").path("commitment").asText("").trim();
                String fullText = job.path("descriptionPlain").asText("").trim();
                if (fullText.length() > 8000) {
                    fullText = fullText.substring(0, 8000);
                }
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
        }
        return results;
    }
}
