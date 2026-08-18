package example.health;

import example.health.AppointmentNoticeService.AppointmentEvent;
import example.health.AppointmentNoticeService.AppointmentStatus;
import example.health.AppointmentNoticeService.NoticeUpload;

public final class AppointmentWorkflowExample {
    public static void main(String[] args) {
        StorageConfig config = StorageConfig.fromEnvironment();
        AppointmentNoticeService service = new AppointmentNoticeService(new InfraiStorageClient(config));
        NoticeUpload upload = service.prepare(new AppointmentEvent("tenant-school-clinic-42", "appt-1042", AppointmentStatus.CONFIRMED));
        System.out.println("Bucket ready: " + upload.bucket());
        System.out.println("Object key: " + upload.key());
        System.out.println("Upload with " + upload.method() + " " + upload.uploadUrl());
        System.out.println("Content-Type: " + upload.contentType());
    }
}
