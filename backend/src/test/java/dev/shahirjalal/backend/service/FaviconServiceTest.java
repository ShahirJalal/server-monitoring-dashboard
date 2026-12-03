package dev.shahirjalal.backend.service;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class FaviconServiceTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1, 2, 3};
    private static final byte[] ICO = {0, 0, 1, 0, 1, 0, 16, 16};
    private static final byte[] SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes(StandardCharsets.UTF_8);
    private static final byte[] HTML_404 = "<!doctype html><title>Not found</title>".getBytes(StandardCharsets.UTF_8);

    /** Serves canned responses and records what was asked for. */
    private static class FakeWeb implements java.util.function.Function<URI, Optional<byte[]>> {
        final Map<String, byte[]> pages = new HashMap<>();
        final List<String> requested = new ArrayList<>();

        FakeWeb page(String url, String html) {
            pages.put(url, html.getBytes(StandardCharsets.UTF_8));
            return this;
        }

        FakeWeb file(String url, byte[] body) {
            pages.put(url, body);
            return this;
        }

        @Override
        public Optional<byte[]> apply(URI uri) {
            requested.add(uri.toString());
            return Optional.ofNullable(pages.get(uri.toString()));
        }
    }

    private static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-03T10:00:00Z");

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final MutableClock clock = new MutableClock();

    @Test
    void prefersTheIconThePageDeclares() {
        FakeWeb web = new FakeWeb()
                .page("https://notes.example.com/", "<head><link rel=\"icon\" type=\"image/svg+xml\" href=\"favicon.svg\"></head>")
                .file("https://notes.example.com/favicon.svg", SVG)
                .file("https://notes.example.com/favicon.ico", ICO);

        var icon = new FaviconService(web, clock, Set.of()).get("https://notes.example.com").orElseThrow();

        assertThat(icon.contentType()).isEqualTo("image/svg+xml");
        assertThat(web.requested).doesNotContain("https://notes.example.com/favicon.ico");
    }

    @Test
    void fallsBackToFaviconIcoAtTheRoot() {
        FakeWeb web = new FakeWeb()
                .page("https://example.com/app/", "<head><title>No icon link</title></head>")
                .file("https://example.com/favicon.ico", ICO);

        var icon = new FaviconService(web, clock, Set.of()).get("https://example.com/app");

        assertThat(icon).map(FaviconService.Favicon::contentType).contains("image/x-icon");
    }

    @Test
    void skipsDeclaredIconsThatArentImages() {
        FakeWeb web = new FakeWeb()
                .page("https://example.com/", "<link rel='shortcut icon' href='/missing.png'>")
                .file("https://example.com/missing.png", HTML_404)
                .file("https://example.com/favicon.ico", PNG);

        assertThat(new FaviconService(web, clock, Set.of()).get("https://example.com"))
                .map(FaviconService.Favicon::contentType).contains("image/png");
    }

    @Test
    void stockIconsCountAsNone() {
        FakeWeb web = new FakeWeb()
                .page("https://example.com/", "<link rel=icon href=x>")
                .file("https://example.com/favicon.ico", ICO);
        FaviconService service = new FaviconService(web, clock, Set.of(FaviconService.sha256(ICO)));

        assertThat(service.get("https://example.com")).isEmpty();
    }

    @Test
    void rejectsOversizedIconsAndNonImages() {
        byte[] big = new byte[FaviconService.MAX_ICON_BYTES + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        FaviconService service = new FaviconService(new FakeWeb(), clock, Set.of());

        assertThat(service.toFavicon(big)).isEmpty();
        assertThat(service.toFavicon(HTML_404)).isEmpty();
        assertThat(service.toFavicon(PNG)).isPresent();
    }

    @Test
    void sniffsCommonImageTypes() {
        assertThat(FaviconService.sniff(PNG)).contains("image/png");
        assertThat(FaviconService.sniff(ICO)).contains("image/x-icon");
        assertThat(FaviconService.sniff("  <?xml version=\"1.0\"?>\n<svg/>".getBytes())).contains("image/svg+xml");
        assertThat(FaviconService.sniff(HTML_404)).isEmpty();
    }

    @Test
    void declaredIconsResolveRelativeAndIgnoreOtherLinks() {
        String html = """
                <link rel="stylesheet" href="styles.css">
                <link rel="mask-icon" href="/mask.svg">
                <link href="https://cdn.example.org/i.svg" rel="icon">
                <link rel="apple-touch-icon" href="/touch.png">
                <link rel="icon" href="javascript:alert(1)">
                """;

        assertThat(FaviconService.declaredIcons(URI.create("https://example.com/"), html.getBytes()))
                .containsExactly(URI.create("https://cdn.example.org/i.svg"));
    }

    @Test
    void cachesResultsAndRetriesMissesAfterAnHour() {
        FakeWeb web = new FakeWeb().page("https://example.com/", "<title>x</title>");
        FaviconService service = new FaviconService(web, clock, Set.of());

        assertThat(service.get("https://example.com")).isEmpty();
        int requests = web.requested.size();
        web.file("https://example.com/favicon.ico", ICO);

        assertThat(service.get("https://example.com")).isEmpty();
        assertThat(web.requested).hasSize(requests);

        clock.now = clock.now.plus(Duration.ofMinutes(61));
        assertThat(service.get("https://example.com")).isPresent();
    }

    @Test
    void noUrlMeansNoIconAndNoRequest() {
        FakeWeb web = new FakeWeb();
        FaviconService service = new FaviconService(web, clock, Set.of());

        assertThat(service.get(null)).isEmpty();
        assertThat(service.get("")).isEmpty();
        assertThat(service.get("ftp://example.com")).isEmpty();
        assertThat(web.requested).isEmpty();
    }
}
