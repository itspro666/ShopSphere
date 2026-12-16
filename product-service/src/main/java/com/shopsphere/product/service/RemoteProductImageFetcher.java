package com.shopsphere.product.service;

import jakarta.annotation.PreDestroy;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Fetches product images only from exact HTTPS host allowlists. The custom
 * HttpClient DNS resolver validates the actual address returned to the socket
 * connector, closing the DNS-check/connection race which exists when an
 * application validates DNS and then lets another client resolve the host again.
 * Image bytes are fully decoded and re-encoded as metadata-free JPEGs.
 */
@Service
public class RemoteProductImageFetcher {
    private static final int MAX_REDIRECTS = 2;
    private static final int MAX_RETRIES = 2;
    private static final int MAX_DIMENSION = 5_000;
    private static final long MAX_PIXELS = 15_000_000L;
    private final Set<String> allowedHosts;
    private final int maxImageBytes;
    private final CloseableHttpClient httpClient;

    public RemoteProductImageFetcher(
            @Value("${app.product-media.allowed-hosts:cdn.dummyjson.com,covers.openlibrary.org,fakestoreapi.com,upload.wikimedia.org}") String allowedHosts,
            @Value("${app.product-media.max-image-bytes:5242880}") int maxImageBytes
    ) {
        this.allowedHosts = Arrays.stream(allowedHosts.split(","))
                .map(String::trim).map(s -> s.toLowerCase(Locale.ROOT))
                .filter(s -> !s.isBlank()).collect(Collectors.toUnmodifiableSet());
        if (this.allowedHosts.isEmpty()) {
            throw new IllegalArgumentException("At least one trusted product-image host must be configured.");
        }
        if (maxImageBytes < 16 || maxImageBytes > 20 * 1024 * 1024) {
            throw new IllegalArgumentException("Product image byte limit must be between 16 bytes and 20 MB.");
        }
        this.maxImageBytes = maxImageBytes;

        ConnectionConfig connectionConfig = ConnectionConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(3))
                .setSocketTimeout(Timeout.ofSeconds(8))
                .build();
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.ofSeconds(3))
                .setResponseTimeout(Timeout.ofSeconds(8))
                .build();
        PoolingHttpClientConnectionManager connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(new PublicOnlyDnsResolver())
                .setDefaultConnectionConfig(connectionConfig)
                .setMaxConnTotal(16)
                .setMaxConnPerRoute(4)
                .build();
        this.httpClient = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .disableRedirectHandling()
                .disableAutomaticRetries()
                .build();

        ImageIO.setUseCache(false);
        ImageIO.scanForPlugins();
    }

    @PreDestroy
    void closeHttpClient() throws IOException {
        httpClient.close();
    }

    public DownloadedProductImage fetch(String rawUrl) {
        URI current = validateUri(rawUrl);
        int redirectCount = 0;
        int retryCount = 0;

        while (true) {
            HttpGet request = new HttpGet(current);
            request.setHeader("Accept", "image/jpeg,image/png,image/webp");
            request.setHeader("User-Agent", "ShopSphere-Product-Image-Validator/1.0");
            try (CloseableHttpResponse response = httpClient.execute(request)) {
                int status = response.getCode();
                if (isRedirect(status)) {
                    if (redirectCount++ >= MAX_REDIRECTS) {
                        throw new ProductImageImportException("Image URL exceeded the allowed redirect count.");
                    }
                    var locationHeader = response.getFirstHeader("Location");
                    if (locationHeader == null || locationHeader.getValue().isBlank()) {
                        throw new ProductImageImportException("Image server returned a redirect without a destination.");
                    }
                    current = validateUri(current.resolve(locationHeader.getValue()).toString());
                    continue;
                }

                if ((status == 429 || status >= 500) && retryCount++ < MAX_RETRIES) {
                    sleepBeforeRetry(response.getFirstHeader("Retry-After") == null
                            ? null : response.getFirstHeader("Retry-After").getValue());
                    continue;
                }
                if (status != 200) {
                    throw new ProductImageImportException("Image server returned HTTP " + status + ".");
                }

                HttpEntity entity = response.getEntity();
                if (entity == null) {
                    throw new ProductImageImportException("Image server returned an empty response.");
                }
                String contentType = entity.getContentType() == null ? ""
                        : entity.getContentType().split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
                if (!Set.of("image/jpeg", "image/jpg", "image/png", "image/webp").contains(contentType)) {
                    throw new ProductImageImportException("URL did not return a supported JPEG, PNG or WebP image.");
                }
                long declaredLength = entity.getContentLength();
                if (declaredLength > maxImageBytes) {
                    throw new ProductImageImportException("Image exceeds the maximum allowed file size.");
                }

                byte[] bytes;
                try (InputStream body = entity.getContent()) {
                    bytes = readBounded(body, maxImageBytes);
                }
                return decodeAndNormalize(bytes, contentType);
            } catch (ProductImageImportException exception) {
                throw exception;
            } catch (IOException exception) {
                throw new ProductImageImportException("Image host could not be reached, timed out, or returned an incomplete response.", exception);
            }
        }
    }

    URI validateUri(String rawUrl) {
        try {
            URI uri = new URI(rawUrl == null ? "" : rawUrl.trim()).normalize();
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || host.isBlank()
                    || uri.getUserInfo() != null || uri.getFragment() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)) {
                throw new ProductImageImportException("Image URL must be an HTTPS URL on port 443 without credentials or fragments.");
            }
            String normalizedHost = host.toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
            if (!allowedHosts.contains(normalizedHost)) {
                throw new ProductImageImportException("Image host is not on the ShopSphere product-image allowlist: " + normalizedHost);
            }
            return uri;
        } catch (URISyntaxException exception) {
            throw new ProductImageImportException("Image URL is malformed.", exception);
        }
    }

    /** Package-visible to keep address-policy tests deterministic without DNS. */
    static boolean isPublicUnicast(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) return false;
        byte[] b = address.getAddress();
        if (b.length == 4) {
            int a = b[0] & 0xff, second = b[1] & 0xff, third = b[2] & 0xff;
            if (a == 0 || a == 10 || a == 127 || a >= 224) return false;
            if (a == 100 && second >= 64 && second <= 127) return false;
            if (a == 169 && second == 254) return false;
            if (a == 172 && second >= 16 && second <= 31) return false;
            if (a == 192 && second == 0 && third == 0 && (b[3] & 0xff) != 9 && (b[3] & 0xff) != 10) return false;
            if (a == 192 && second == 0 && third == 2) return false;
            if (a == 192 && second == 88 && third == 99) return false;
            if (a == 192 && second == 168) return false;
            if (a == 198 && (second == 18 || second == 19 || (second == 51 && third == 100))) return false;
            if (a == 203 && second == 0 && third == 113) return false;
            return true;
        }
        if (b.length == 16) {
            if ((b[0] & 0xfe) == 0xfc) return false;
            if ((b[0] & 0xff) == 0xfe && (b[1] & 0xc0) == 0x80) return false;
            if ((b[0] & 0xff) == 0xff) return false;
            if ((b[0] & 0xe0) != 0x20) return false;
            int firstWord = ((b[0] & 0xff) << 8) | (b[1] & 0xff);
            int secondWord = ((b[2] & 0xff) << 8) | (b[3] & 0xff);
            // Exclude IETF special-purpose, documentation, benchmarking, ORCHID and 6to4 blocks.
            if (firstWord == 0x2001 && (secondWord <= 0x01ff || secondWord == 0x0db8
                    || secondWord == 0x0002 || (secondWord >= 0x0010 && secondWord <= 0x001f))) return false;
            if (firstWord == 0x2002) return false;
            return true;
        }
        return false;
    }

    DownloadedProductImage decodeAndNormalize(byte[] bytes, String responseContentType) {
        if (bytes.length < 16) throw new ProductImageImportException("Image file is empty or truncated.");
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) throw new ProductImageImportException("Image format could not be read.");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new ProductImageImportException("Image bytes are not a supported image file.");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                boolean contentTypeMatches = ((format.equals("jpeg") || format.equals("jpg"))
                        && (responseContentType.equals("image/jpeg") || responseContentType.equals("image/jpg")))
                        || (format.equals("png") && responseContentType.equals("image/png"))
                        || (format.equals("webp") && responseContentType.equals("image/webp"));
                if (!contentTypeMatches) throw new ProductImageImportException("Image content does not match its HTTP Content-Type.");
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                long pixels = (long) width * height;
                if (width < 32 || height < 32 || width > MAX_DIMENSION || height > MAX_DIMENSION || pixels > MAX_PIXELS) {
                    throw new ProductImageImportException("Image dimensions are outside the allowed range (32–5,000 pixels; 15 megapixels maximum).");
                }
                BufferedImage decoded = reader.read(0);
                if (decoded == null) throw new ProductImageImportException("Image decoder returned no image data.");
                BufferedImage rgb = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = rgb.createGraphics();
                try {
                    graphics.setColor(Color.WHITE);
                    graphics.fillRect(0, 0, width, height);
                    graphics.drawImage(decoded, 0, 0, null);
                } finally {
                    graphics.dispose();
                    decoded.flush();
                }
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                if (!ImageIO.write(rgb, "jpeg", output)) {
                    throw new ProductImageImportException("ShopSphere could not normalize the supplied image.");
                }
                rgb.flush();
                byte[] normalized = output.toByteArray();
                if (normalized.length == 0 || normalized.length > maxImageBytes) {
                    throw new ProductImageImportException("Normalized image exceeds the maximum allowed file size.");
                }
                return new DownloadedProductImage(normalized, sha256(normalized));
            } finally {
                reader.dispose();
            }
        } catch (ProductImageImportException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ProductImageImportException("Image data is corrupted or could not be decoded.", exception);
        }
    }

    private byte[] readBounded(InputStream input, int maxBytes) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream(Math.min(maxBytes, 64 * 1024));
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (output.size() + read > maxBytes) {
                throw new ProductImageImportException("Image exceeds the maximum allowed file size.");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private void sleepBeforeRetry(String retryAfter) {
        long millis = 1_000;
        if (retryAfter != null && !retryAfter.isBlank()) {
            try {
                millis = Math.multiplyExact(Long.parseLong(retryAfter.trim()), 1_000L);
            } catch (NumberFormatException | ArithmeticException ignored) {
                try {
                    long until = Duration.between(Instant.now(),
                            ZonedDateTime.parse(retryAfter.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).toMillis();
                    millis = Math.max(250, until);
                } catch (RuntimeException ignoredDate) {
                    millis = 1_000;
                }
            }
        }
        millis = Math.max(250, Math.min(5_000, millis));
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ProductImageImportException("Image retry was interrupted.", exception);
        }
    }

    private static final class PublicOnlyDnsResolver extends SystemDefaultDnsResolver implements DnsResolver {
        @Override
        public InetAddress[] resolve(String host) throws UnknownHostException {
            InetAddress[] addresses = super.resolve(host);
            if (addresses.length == 0 || Arrays.stream(addresses).anyMatch(address -> !isPublicUnicast(address))) {
                throw new UnknownHostException("Image host resolved to a non-public network destination.");
            }
            return addresses;
        }
    }
}
