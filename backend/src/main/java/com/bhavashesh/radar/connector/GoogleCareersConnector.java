package com.bhavashesh.radar.connector;

import com.bhavashesh.radar.model.MonitoredSource;
import com.bhavashesh.radar.model.SourceType;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class GoogleCareersConnector implements JobSourceConnector {

    private static final Pattern JOB_PATH_PATTERN = Pattern.compile("jobs/results/(\\d{10,20}-[a-z0-9\\-]+)");
    private static final Pattern TITLE_TAG_PATTERN = Pattern.compile("<title>([^<]+)</title>", Pattern.CASE_INSENSITIVE);
    private static final Pattern QUAL_PATTERN = Pattern.compile(
            "Minimum qualifications(.*?)(?:Preferred qualifications|About the job|</script>)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    private final RestClient restClient;

    public GoogleCareersConnector(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public boolean supports(SourceType type) {
        return type == SourceType.GOOGLE_CAREERS;
    }

    @Override
    public List<DiscoveredJob> fetchJobs(MonitoredSource source) throws Exception {
        String url = source.getEndpointUrl();
        if (url == null || url.isBlank()) {
            url = "https://www.google.com/about/careers/applications/jobs/results/?location=India&target_level=INTERN_AND_APPRENTICE";
        }
        String html = restClient.get().uri(url).retrieve().body(String.class);
        if (html == null || html.isBlank()) return List.of();

        Set<String> jobPaths = new LinkedHashSet<>();
        Matcher matcher = JOB_PATH_PATTERN.matcher(html);
        while (matcher.find()) {
            jobPaths.add(matcher.group(1));
            if (jobPaths.size() >= 15) break;
        }
        html = null; // allow large page HTML to be GC'd before fetching details

        List<DiscoveredJob> results = new ArrayList<>();
        for (String path : jobPaths) {
            String applyUrl = "https://www.google.com/about/careers/applications/jobs/results/" + path;
            String title = slugToTitle(path);
            String fullText = "Google Careers India opportunity";

            try {
                String detailHtml = restClient.get().uri(applyUrl).retrieve().body(String.class);
                if (detailHtml != null && !detailHtml.isBlank()) {
                    Matcher tm = TITLE_TAG_PATTERN.matcher(detailHtml);
                    if (tm.find()) {
                        String pageTitle = Jsoup.parse(tm.group(1)).text()
                                .replace(" — Google Careers", "")
                                .replace(" - Google Careers", "")
                                .trim();
                        if (!pageTitle.isBlank()) title = pageTitle;
                    }
                    Matcher qm = QUAL_PATTERN.matcher(detailHtml);
                    if (qm.find()) {
                        String qualText = Jsoup.parse(qm.group(1)).text()
                                .replaceFirst("^[:\\-\\s]+", "")
                                .replaceAll("\\s+", " ")
                                .trim();
                        if (!qualText.isBlank()) {
                            fullText = qualText.length() > 4000 ? qualText.substring(0, 4000) : qualText;
                        }
                    }
                }
            } catch (Exception ignored) {
            }

            String snippet = fullText.length() > 480 ? fullText.substring(0, 477) + "..." : fullText;
            results.add(new DiscoveredJob(
                    path,
                    "Google",
                    title,
                    "India (Bengaluru / Hyderabad / Pune / Gurgaon)",
                    null,
                    null,
                    null,
                    snippet,
                    SourceType.GOOGLE_CAREERS,
                    "Google Careers",
                    applyUrl,
                    Instant.now(),
                    null,
                    fullText
            ));
        }
        return results;
    }

    private String slugToTitle(String path) {
        int dash = path.indexOf('-');
        String slug = dash > 0 ? path.substring(dash + 1) : path;
        String[] words = slug.split("-");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }
}
