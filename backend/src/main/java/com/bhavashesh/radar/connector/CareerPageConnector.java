package com.bhavashesh.radar.connector;

import com.bhavashesh.radar.model.MonitoredSource;
import com.bhavashesh.radar.model.SourceType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Component
public class CareerPageConnector implements JobSourceConnector {

    private static final List<String> LINK_KEYWORDS = List.of(
            "intern", "software", "engineer", "developer", "backend", "graduate",
            "apprentice", "analyst", "data", "ai", "ml", "trainee", "sde"
    );

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public CareerPageConnector(RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(SourceType type) {
        return type == SourceType.CAREER_PAGE || type == SourceType.RSS_FEED || type == SourceType.THIRD_PARTY;
    }

    @Override
    public List<DiscoveredJob> fetchJobs(MonitoredSource source) throws Exception {
        String url = source.getEndpointUrl().trim();
        String body = restClient.get().uri(url).retrieve().body(String.class);
        if (body == null || body.isBlank()) {
            return List.of();
        }

        if (source.getConnectorType() == SourceType.RSS_FEED
                || body.trim().startsWith("<?xml")
                || body.contains("<rss")
                || body.contains("<feed")) {
            return parseRssOrAtom(body, source);
        }

        return parseHtmlCareerPage(body, url, source);
    }

    private List<DiscoveredJob> parseRssOrAtom(String xml, MonitoredSource source) {
        Document doc = Jsoup.parse(xml, source.getEndpointUrl(), Parser.xmlParser());
        List<DiscoveredJob> results = new ArrayList<>();

        Elements items = doc.select("item");
        if (items.isEmpty()) {
            items = doc.select("entry");
        }
        for (Element item : items) {
            String title = textOf(item, "title");
            String link = textOf(item, "link");
            if (link.isEmpty()) {
                Element linkEl = item.selectFirst("link[href]");
                if (linkEl != null) link = linkEl.attr("href").trim();
            }
            if (title.isEmpty() || link.isEmpty()) continue;

            String desc = Jsoup.parse(textOf(item, "description", "summary", "content")).text();
            if (desc.length() > 500) desc = desc.substring(0, 497) + "...";

            results.add(new DiscoveredJob(
                    link,
                    source.getCompanyName(),
                    title,
                    "See listing",
                    null,
                    null,
                    null,
                    desc,
                    source.getConnectorType(),
                    source.getCompanyName() + " (Feed)",
                    link,
                    parseDate(textOf(item, "pubDate", "updated", "published")),
                    null
            ));
        }
        return results;
    }

    private List<DiscoveredJob> parseHtmlCareerPage(String html, String baseUrl, MonitoredSource source) {
        Document doc = Jsoup.parse(html, baseUrl);
        List<DiscoveredJob> results = new ArrayList<>();

        // 1. Prefer Schema.org JobPosting JSON-LD if available on the page
        for (Element script : doc.select("script[type=application/ld+json]")) {
            try {
                JsonNode node = objectMapper.readTree(script.data());
                extractJsonLdJobs(node, source, results);
            } catch (Exception ignored) {
            }
        }
        if (!results.isEmpty()) {
            return results;
        }

        // 2. Fallback: extract job-like anchor links from career portals
        Set<String> seenUrls = new LinkedHashSet<>();
        for (Element a : doc.select("a[href]")) {
            String title = a.text().trim();
            String href = a.absUrl("href").trim();
            if (title.length() < 5 || title.length() > 140 || href.isEmpty() || !seenUrls.add(href)) {
                continue;
            }
            String lower = (title + " " + href).toLowerCase();
            boolean matches = LINK_KEYWORDS.stream().anyMatch(lower::contains);
            if (!matches) continue;

            results.add(new DiscoveredJob(
                    href,
                    source.getCompanyName(),
                    title,
                    "See listing",
                    null,
                    null,
                    null,
                    "Discovered from " + source.getCompanyName() + " career portal",
                    source.getConnectorType(),
                    source.getCompanyName() + " Careers",
                    href,
                    null,
                    null
            ));
            if (results.size() >= 30) break;
        }
        return results;
    }

    private void extractJsonLdJobs(JsonNode node, MonitoredSource source, List<DiscoveredJob> out) {
        if (node == null) return;
        if (node.isArray()) {
            for (JsonNode child : node) extractJsonLdJobs(child, source, out);
            return;
        }
        if (node.has("@graph")) {
            extractJsonLdJobs(node.get("@graph"), source, out);
        }
        String type = node.path("@type").asText("");
        if ("JobPosting".equalsIgnoreCase(type)) {
            String title = node.path("title").asText("").trim();
            String url = node.path("url").asText(source.getEndpointUrl()).trim();
            if (title.isEmpty()) return;
            String company = node.path("hiringOrganization").path("name").asText(source.getCompanyName());
            String location = node.path("jobLocation").path("address").path("addressLocality").asText("See listing");
            String desc = Jsoup.parse(node.path("description").asText("")).text();
            if (desc.length() > 500) desc = desc.substring(0, 497) + "...";

            out.add(new DiscoveredJob(
                    url,
                    company,
                    title,
                    location,
                    null,
                    null,
                    null,
                    desc,
                    source.getConnectorType(),
                    source.getCompanyName() + " Careers",
                    url,
                    parseDate(node.path("datePosted").asText("")),
                    parseDate(node.path("validThrough").asText(""))
            ));
        }
    }

    private String textOf(Element parent, String... tags) {
        for (String tag : tags) {
            Element el = parent.selectFirst(tag);
            if (el != null && !el.text().isBlank()) return el.text().trim();
        }
        return "";
    }

    private Instant parseDate(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return OffsetDateTime.parse(raw).toInstant();
        } catch (Exception ignored) {
            return null;
        }
    }
}
