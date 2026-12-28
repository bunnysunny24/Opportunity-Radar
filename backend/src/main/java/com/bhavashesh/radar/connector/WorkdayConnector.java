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
import java.util.*;
import java.util.regex.Pattern;

@Component
public class WorkdayConnector implements JobSourceConnector {

    private static final Pattern MULTI_LOCATION_PATTERN = Pattern.compile("^\\d+\\s+Locations?$", Pattern.CASE_INSENSITIVE);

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

        // Probe first with "intern" so we discover the portal's India country facet if available
        JsonNode initialRoot = postSearch(endpointUrl, Map.of(), 20, 0, "intern");
        FacetRef indiaFacet = extractIndiaFacet(initialRoot);

        if (indiaFacet != null) {
            Map<String, List<String>> indiaApplied = Map.of(indiaFacet.param(), List.of(indiaFacet.id()));
            for (String queryText : List.of("intern", "graduate", "apprentice", "trainee", "human resources", "recruiter", "")) {
                JsonNode firstPage = postSearch(endpointUrl, indiaApplied, 20, 0, queryText);
                collectPostings(firstPage, siteBase, cxsBase, source, true, byPath);
                int total = firstPage != null ? firstPage.path("total").asInt(0) : 0;
                if (("intern".equals(queryText) || "apprentice".equals(queryText)) && total > 20) {
                    JsonNode secondPage = postSearch(endpointUrl, indiaApplied, 20, 20, queryText);
                    collectPostings(secondPage, siteBase, cxsBase, source, true, byPath);
                }
            }
        } else {
            collectPostings(initialRoot, siteBase, cxsBase, source, false, byPath);
            for (String queryText : List.of("india intern", "india graduate", "india apprentice", "india human resources", "india recruiter", "india")) {
                JsonNode root = postSearch(endpointUrl, Map.of(), 20, 0, queryText);
                collectPostings(root, siteBase, cxsBase, source, false, byPath);
            }
        }

        return new ArrayList<>(byPath.values());
    }

    private record FacetRef(String param, String id) {}

    private FacetRef extractIndiaFacet(JsonNode root) {
        if (root == null) return null;
        JsonNode facets = root.path("facets");
        if (!facets.isArray()) return null;

        for (JsonNode facet : facets) {
            String param = facet.path("facetParameter").asText("");
            if (!"Location_Country".equalsIgnoreCase(param) && !"locationCountry".equalsIgnoreCase(param)) {
                continue;
            }
            for (JsonNode val : facet.path("values")) {
                String desc = val.path("descriptor").asText("").trim();
                if ("India".equalsIgnoreCase(desc)) {
                    String id = val.path("id").asText("").trim();
                    if (!id.isEmpty()) {
                        return new FacetRef(param, id);
                    }
                }
            }
        }
        return null;
    }

    private JsonNode postSearch(
            String endpointUrl,
            Map<String, List<String>> appliedFacets,
            int limit,
            int offset,
            String searchText) throws Exception {
        Map<String, Object> payload = Map.of(
                "appliedFacets", appliedFacets,
                "limit", limit,
                "offset", offset,
                "searchText", searchText
        );
        String raw = restClient.post()
                .uri(endpointUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(String.class);
        if (raw == null || raw.isBlank()) return null;
        return objectMapper.readTree(raw);
    }

    private void collectPostings(
            JsonNode root,
            String siteBase,
            String cxsBase,
            MonitoredSource source,
            boolean indiaFacetLocked,
            Map<String, DiscoveredJob> out) {
        if (root == null) return;
        JsonNode postings = root.path("jobPostings");
        if (!postings.isArray()) return;

        for (JsonNode post : postings) {
            String title = post.path("title").asText("").trim();
            String externalPath = post.path("externalPath").asText("").trim();
            if (title.isEmpty() || externalPath.isEmpty() || out.containsKey(externalPath)) continue;

            String applyUrl = externalPath.startsWith("http") ? externalPath : siteBase + externalPath;
            String location = post.path("locationsText").asText("Unspecified").trim();
            String postedOn = post.path("postedOn").asText("").trim();

            boolean isMultiLoc = MULTI_LOCATION_PATTERN.matcher(location).matches();
            boolean maybeIndia = matchingService.isIndiaLocation(location) || (indiaFacetLocked && isMultiLoc);
            String fullDescription = postedOn.isEmpty() ? "Workday Career Portal listing" : "Posted: " + postedOn;

            if (maybeIndia && matchingService.isCandidateTitle(title)) {
                DetailInfo detail = fetchDetail(cxsBase + externalPath);
                if (!detail.description().isBlank()) {
                    fullDescription = detail.description();
                }
                if (isMultiLoc && !detail.combinedLocations().isBlank()) {
                    location = detail.combinedLocations();
                } else if (indiaFacetLocked && isMultiLoc) {
                    location = "India (" + location + ")";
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

    private record DetailInfo(String description, String combinedLocations) {}

    private DetailInfo fetchDetail(String detailUrl) {
        try {
            String detailJson = restClient.get()
                    .uri(detailUrl)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(String.class);
            if (detailJson == null || detailJson.isBlank()) return new DetailInfo("", "");
            JsonNode info = objectMapper.readTree(detailJson).path("jobPostingInfo");
            String html = info.path("jobDescription").asText("");
            String desc = html.isBlank() ? "" : Jsoup.parse(html).text().replaceAll("\\s+", " ").trim();

            List<String> locs = new ArrayList<>();
            String primaryLoc = info.path("location").asText("").trim();
            if (!primaryLoc.isEmpty()) locs.add(primaryLoc);
            for (JsonNode addLoc : info.path("additionalLocations")) {
                String v = addLoc.asText("").trim();
                if (!v.isEmpty()) locs.add(v);
            }
            return new DetailInfo(desc, String.join("; ", locs));
        } catch (Exception ignored) {
            return new DetailInfo("", "");
        }
    }
}
