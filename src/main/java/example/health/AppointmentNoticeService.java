package example.health;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

public final class AppointmentNoticeService {
    private final NoticeStorage storage;

    public AppointmentNoticeService(NoticeStorage storage) {
        this.storage = storage;
    }

    public NoticeUpload prepare(AppointmentEvent event) {
        if (event.status() != AppointmentStatus.CONFIRMED) {
            throw new IllegalArgumentException("Only confirmed appointments produce an operational notice");
        }
        String tenantToken = digest(event.tenantId()).substring(0, 20);
        String bucket = "clinic-" + tenantToken;
        String key = "appointment-notices/" + safeId(event.appointmentId()) + "/confirmed.json";
        String requestId = digest(event.tenantId() + ":" + event.appointmentId() + ":confirmed");
        String uploadUrl = storage.presignNoticePut(bucket, key, requestId);
        return new NoticeUpload(bucket, key, uploadUrl, "PUT", "application/json");
    }

    private static String safeId(String value) {
        String normalized = value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "-");
        if (normalized.isBlank()) throw new IllegalArgumentException("appointmentId needs letters or digits");
        return normalized;
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public enum AppointmentStatus { DRAFT, CONFIRMED, CANCELLED }
    public record AppointmentEvent(String tenantId, String appointmentId, AppointmentStatus status) {
        public AppointmentEvent {
            if (tenantId == null || tenantId.isBlank()) throw new IllegalArgumentException("tenantId is required");
            if (appointmentId == null || appointmentId.isBlank()) throw new IllegalArgumentException("appointmentId is required");
            if (status == null) throw new IllegalArgumentException("status is required");
        }
    }
    public record NoticeUpload(String bucket, String key, String uploadUrl, String method, String contentType) {}

    public interface NoticeStorage {
        void createBucket(String name);
        String presignNoticePut(String bucket, String key, String idempotencyKey);
    }
}
