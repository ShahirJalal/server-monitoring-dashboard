package dev.shahirjalal.backend.service;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the icon a website shows in its browser tab, so the dashboard can show it
 * next to the app. The server fetches it rather than the visitor's browser: the
 * dashboard's CSP only allows images from itself, and visitors shouldn't be sent
 * off to every tracked site.
 *
 * Order: the icon the homepage declares ({@code <link rel="icon">}), then
 * {@code /favicon.ico}. Only real image bytes are accepted (checked by their magic
 * number, not the remote Content-Type), and framework stock icons count as none --
 * otherwise every untouched Angular app would show the same "A".
 */
@Service
public class FaviconService {

    public record Favicon(byte[] data, String contentType) { }

    static final int MAX_ICON_BYTES = 100 * 1024;
    static final int MAX_PAGE_BYTES = 512 * 1024;
    static final Duration FOUND_TTL = Duration.ofHours(24);
    static final Duration MISSING_TTL = Duration.ofHours(1);

    /** SHA-256 of stock icons that say nothing about the site. */
    static final Set<String> STOCK_ICONS = Set.of(
            // Angular CLI's default favicon.ico (v17+).
            "f9102be80297c0529207607be5277b4f90bca89d65988fa1771b91c7894e815f");

    private static final Pattern LINK_TAG = Pattern.compile("<link\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern REL = Pattern.compile("\\brel\\s*=\\s*[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern HREF = Pattern.compile("\\bhref\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    private record Cached(Optional<Favicon> icon, Instant expires) { }

    private final Function<URI, Optional<byte[]>> fetcher;
    private final Clock clock;
    private final Set<String> stockIcons;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public FaviconService() {
        this(new HttpFetcher(), Clock.systemUTC(), STOCK_ICONS);
    }

    FaviconService(Function<URI, Optional<byte[]>> fetcher, Clock clock, Set<String> stockIcons) {
        this.fetcher = fetcher;
        this.clock = clock;
        this.stockIcons = stockIcons;
    }

    /** The site's favicon, or empty if it has none worth showing. Cached per URL. */
    public Optional<Favicon> get(String siteUrl) {
        if (siteUrl == null || !siteUrl.matches("^https?://\\S+$")) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        Cached cached = cache.get(siteUrl);
        if (cached != null && cached.expires().isAfter(now)) {
            return cached.icon();
        }
        Optional<Favicon> icon = resolve(siteUrl);
        cache.put(siteUrl, new Cached(icon, now.plus(icon.isPresent() ? FOUND_TTL : MISSING_TTL)));
        return icon;
    }

    private Optional<Favicon> resolve(String siteUrl) {
        URI base;
        try {
            base = URI.create(siteUrl.endsWith("/") ? siteUrl : siteUrl + "/");
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        List<URI> candidates = new ArrayList<>();
        fetcher.apply(base).ifPresent(page -> candidates.addAll(declaredIcons(base, page)));
        candidates.add(base.resolve("/favicon.ico"));

        for (URI candidate : candidates) {
            Optional<Favicon> icon = fetcher.apply(candidate).flatMap(this::toFavicon);
            if (icon.isPresent()) {
                return icon;
            }
        }
        return Optional.empty();
    }

    /** Icon links the page declares, in document order; mask/touch icons are skipped. */
    static List<URI> declaredIcons(URI base, byte[] page) {
        String html = new String(page, StandardCharsets.UTF_8);
        List<URI> icons = new ArrayList<>();
        Matcher tags = LINK_TAG.matcher(html);
        while (tags.find()) {
            String tag = tags.group();
            Matcher rel = REL.matcher(tag);
            Matcher href = HREF.matcher(tag);
            if (!rel.find() || !href.find()) {
                continue;
            }
            Set<String> rels = Set.of(rel.group(1).toLowerCase().trim().split("\\s+"));
            if (!rels.contains("icon")) {
                continue;
            }
            try {
                URI icon = base.resolve(href.group(1).trim().replace("&amp;", "&"));
                if ("http".equals(icon.getScheme()) || "https".equals(icon.getScheme())) {
                    icons.add(icon);
                }
            } catch (IllegalArgumentException ignored) {
                // Malformed href: try the next one.
            }
        }
        return icons;
    }

    Optional<Favicon> toFavicon(byte[] data) {
        if (data.length == 0 || data.length > MAX_ICON_BYTES || stockIcons.contains(sha256(data))) {
            return Optional.empty();
        }
        return sniff(data).map(type -> new Favicon(data, type));
    }

    /** The image type from the file's first bytes, or empty if it isn't an image we serve. */
    static Optional<String> sniff(byte[] d) {
        if (startsWith(d, 0x89, 'P', 'N', 'G')) return Optional.of("image/png");
        if (startsWith(d, 0, 0, 1, 0)) return Optional.of("image/x-icon");
        if (startsWith(d, 'G', 'I', 'F', '8')) return Optional.of("image/gif");
        if (startsWith(d, 0xFF, 0xD8, 0xFF)) return Optional.of("image/jpeg");
        if (d.length > 12 && startsWith(d, 'R', 'I', 'F', 'F') && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') {
            return Optional.of("image/webp");
        }
        String head = new String(d, 0, Math.min(d.length, 1024), StandardCharsets.UTF_8).stripLeading().toLowerCase();
        if ((head.startsWith("<svg") || head.startsWith("<?xml")) && head.contains("<svg")) {
            return Optional.of("image/svg+xml");
        }
        return Optional.empty();
    }

    private static boolean startsWith(byte[] data, int... prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if ((data[i] & 0xFF) != prefix[i]) return false;
        }
        return true;
    }

    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** GETs a URL with short timeouts, reading at most {@link #MAX_PAGE_BYTES}. Empty on any failure. */
    static class HttpFetcher implements Function<URI, Optional<byte[]>> {

        private final HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        @Override
        public Optional<byte[]> apply(URI uri) {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "server-monitor-favicon/1.0")
                    .GET()
                    .build();
            try {
                HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream body = response.body()) {
                    if (response.statusCode() != 200) {
                        return Optional.empty();
                    }
                    return Optional.of(body.readNBytes(MAX_PAGE_BYTES));
                }
            } catch (IOException e) {
                return Optional.empty();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Optional.empty();
            }
        }
    }
}
