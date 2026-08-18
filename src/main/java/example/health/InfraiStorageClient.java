package example.health;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class InfraiStorageClient implements AppointmentNoticeService.NoticeStorage {
    private static final Pattern OK = Pattern.compile("\\\"ok\\\"\\s*:\\s*(true|false)");
    private static final Pattern DATA = Pattern.compile("\\\"data\\\"\\s*:\\s*\\{(.*?)\\}\\s*(?:,|})", Pattern.DOTALL);
    private static final Pattern ERROR = Pattern.compile("\\\"error\\\"\\s*:\\s*\\{(.*?)\\}\\s*(?:,|})", Pattern.DOTALL);
    private final HttpClient http;
    private final StorageConfig config;

    public InfraiStorageClient(StorageConfig config) {
        this(config, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    InfraiStorageClient(StorageConfig config, HttpClient http) {
        this.config = config;
        this.http = http;
    }

    @Override
    public void createBucket(String name) {
        // Canonical REST idiom: infrai.storage.bucket.create
        call("POST", "/v1/storage/bucket/create", "{\"name\":\"" + json(name) + "\"}");
    }

    @Override
    public String presignNoticePut(String bucket, String key, String idempotencyKey) {
        String body = "{\"op\":\"put\",\"expires_seconds\":" + config.presignSeconds()
                + ",\"content_type\":\"application/json\",\"max_bytes\":" + config.maxNoticeBytes()
                + ",\"idempotency_key\":\"" + json(idempotencyKey) + "\"}";
        String data = call("POST", "/v1/storage/object/presign/" + segment(bucket) + "/" + segment(key), body);
        return requiredString(data, "url");
    }

    private String call(String method, String path, String body) {
        for (int attempt = 0; attempt < 4; attempt++) {
            HttpResponse<String> response = send(method, path, body);
            Envelope envelope = decode(response.body());
            if (!envelope.ok()) {
                if (response.statusCode() == 429 && attempt < 3) {
                    pause(retryMillis(response, attempt));
                    continue;
                }
                throw new InfraiException(response.statusCode(), envelope.error());
            }
            if (response.statusCode() >= 500) {
                throw new InfraiException(response.statusCode(), "Unexpected service response");
            }
            return envelope.data();
        }
        throw new IllegalStateException("Retry loop exhausted");
    }

    private HttpResponse<String> send(String method, String path, String body) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(config.baseUrl() + path))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + config.apiKey())
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException("Storage transport failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Storage call interrupted", e);
        }
    }

    private static Envelope decode(String body) {
        Matcher ok = OK.matcher(body);
        if (!ok.find()) throw new IllegalStateException("Storage response is not an envelope");
        boolean success = Boolean.parseBoolean(ok.group(1));
        Matcher section = (success ? DATA : ERROR).matcher(body);
        if (!section.find()) throw new IllegalStateException("Storage envelope is missing its payload");
        return new Envelope(success, success ? section.group(1) : "", success ? "" : section.group(1));
    }

    private static String requiredString(String object, String field) {
        Matcher matcher = Pattern.compile("\\\"" + Pattern.quote(field) + "\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"])*)\\\"").matcher(object);
        if (!matcher.find()) throw new IllegalStateException("Storage data is missing " + field);
        return matcher.group(1).replace("\\/", "/").replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private static long retryMillis(HttpResponse<?> response, int attempt) {
        return response.headers().firstValue("Retry-After")
                .map(value -> {
                    try { return Long.parseLong(value) * 1000L; }
                    catch (NumberFormatException ignored) { return 250L * (1L << attempt); }
                }).orElse(250L * (1L << attempt));
    }

    private static void pause(long millis) {
        try { Thread.sleep(millis); }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Retry interrupted", e);
        }
    }

    private static String segment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String json(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private record Envelope(boolean ok, String data, String error) {}

    public static final class InfraiException extends RuntimeException {
        private final int statusCode;
        InfraiException(int statusCode, String error) {
            super("Storage request rejected: " + error);
            this.statusCode = statusCode;
        }
        public int statusCode() { return statusCode; }
    }
}
