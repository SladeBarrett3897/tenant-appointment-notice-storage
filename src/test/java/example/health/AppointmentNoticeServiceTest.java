package example.health;

import example.health.AppointmentNoticeService.AppointmentEvent;
import example.health.AppointmentNoticeService.AppointmentStatus;
import example.health.AppointmentNoticeService.NoticeStorage;
import example.health.AppointmentNoticeService.NoticeUpload;

public final class AppointmentNoticeServiceTest {
    public static void main(String[] args) {
        RecordingStorage storage = new RecordingStorage();
        AppointmentNoticeService service = new AppointmentNoticeService(storage);
        NoticeUpload first = service.prepare(new AppointmentEvent("clinic-east", "Visit 17", AppointmentStatus.CONFIRMED));
        NoticeUpload second = service.prepare(new AppointmentEvent("clinic-east", "Visit 17", AppointmentStatus.CONFIRMED));

        check(first.bucket().equals(second.bucket()), "same tenant must select the same bucket");
        check(first.key().equals("appointment-notices/visit-17/confirmed.json"), "notice key must describe the workflow state");
        check(storage.bucket.equals(first.bucket()), "bucket must be created before presigning");
        check(storage.order.equals("create,presign"), "setup must precede the object operation");
        check(storage.firstRequestId.equals(storage.lastRequestId), "repeated workflow input must keep one idempotency key");

        try {
            service.prepare(new AppointmentEvent("clinic-east", "Visit 18", AppointmentStatus.DRAFT));
            throw new AssertionError("draft appointment should not produce a notice");
        } catch (IllegalArgumentException expected) {
            check(storage.calls == 2, "rejected workflow must not call storage");
        }
        System.out.println("PASS confirmed appointment is tenant-scoped and draft is rejected");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class RecordingStorage implements NoticeStorage {
        String bucket;
        String order = "";
        String firstRequestId;
        String lastRequestId;
        int calls;

        @Override public void createBucket(String name) {
            bucket = name;
            order = "create";
        }

        @Override public String presignNoticePut(String bucket, String key, String idempotencyKey) {
            order += ",presign";
            calls++;
            if (firstRequestId == null) firstRequestId = idempotencyKey;
            lastRequestId = idempotencyKey;
            return "https://upload.example/notice";
        }
    }
}
