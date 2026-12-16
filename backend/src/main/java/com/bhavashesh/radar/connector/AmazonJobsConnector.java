package com.bhavashesh.radar.connector;

import com.bhavashesh.radar.model.MonitoredSource;
import com.bhavashesh.radar.model.SourceType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class AmazonJobsConnector implements JobSourceConnector {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public AmazonJobsConnector(RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(SourceType type) {
        return type == SourceType.AMAZON_JOBS;
    }

    @Override
    public List<DiscoveredJob> fetchJobs(MonitoredSource source) throws Exception {
        List<String> urls = List.of(
                "https://www.amazon.jobs/en/search.json?offset=0&result_limit=25&sort=recent&country=IND&category_type=studentprograms",
                "https://www.amazon.jobs/en/search.json?offset=0&result_limit=25&sort=recent&country=IND&base_query=intern"
        );

        Map<String, DiscoveredJob> byId = new LinkedHashMap<>();
        for (String url : urls) {
            fetchFromUrl(url, source, byId);
        }
        return new ArrayList<>(byId.values());
    }

    private void fetchFromUrl(String url, MonitoredSource source, Map<String, DiscoveredJob> out) throws Exception {
        String raw = restClient.get().uri(url).retrieve().body(String.class);
        if (raw == null || raw.isBlank()) return;

        JsonNode root = objectMapper.readTree(raw);
        JsonNode jobs = root.path("jobs");
        if (!jobs.isArray()) return;

        for (JsonNode job : jobs) {
            String title = job.path("title").asText("").trim();
            String jobPath = job.path("job_path").asText("").trim();
            String id = job.path("id_icims").asText(jobPath);
            if (title.isEmpty() || jobPath.isEmpty() || out.containsKey(id)) continue;

            String applyUrl = jobPath.startsWith("http") ? jobPath : "https://www.amazon.jobs" + jobPath;
            String location = job.path("normalized_location").asText(job.path("location").asText("India")).trim();
            String descHtml = job.path("description_short").asText("") + " "
                    + job.path("basic_qualifications").asText("") + " "
                    + job.path("preferred_qualifications").asText("");
            String fullText = Jsoup.parse(descHtml).text().replaceAll("\\s+", " ").trim();
            if (fullText.length() > 8000) fullText = fullText.substring(0, 8000);
            String snippet = fullText.length() > 480 ? fullText.substring(0, 477) + "..." : fullText;

            out.put(id, new DiscoveredJob(
                    id,
                    "Amazon",
                    title,
                    location,
                    null,
                    null,
                    null,
                    snippet,
                    SourceType.AMAZON_JOBS,
                    "Amazon Jobs (" + source.getCompanyName() + ")",
                    applyUrl,
                    Instant.now(),
                    null,
                    fullText
            ));
        }
    }
}
