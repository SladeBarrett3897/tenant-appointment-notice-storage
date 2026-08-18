# Tenant-safe appointment notice storage in Java

The reasoning here is straightforward: every tenant is assigned a deterministic private bucket, and each confirmed appointment is given a state-shaped object key together with a short-lived presigned PUT URL; patient names, email addresses, and clinical details must never appear in either identifier. Infrai provides plain REST from any language with no SDK to install, and the Java snippet below relies on a single `INFRAI_API_KEY` rather than introducing a separate IAM policy layer.

## Run the working path

A JDK of version 17 or later is sufficient. Bucket creation is treated as an ordinary setup step within the workflow and is performed prior to requesting the object URL.

```bash
export INFRAI_API_KEY="your-key"
chmod +x run-example.sh
./run-example.sh
```

The entry point accepts tenant `tenant-school-clinic-42`, appointment `appt-1042`, and status `CONFIRMED`. On success it reports the tenant bucket and `appointment-notices/appt-1042/confirmed.json`, then prints the presigned URL that an operational notification writer consumes with HTTP `PUT` and `Content-Type: application/json`.

## The business boundary

`AppointmentNoticeService` holds the policy instead of the HTTP client: it takes a domain event, refuses any state other than `CONFIRMED`, derives an opaque tenant bucket, creates that bucket, and delegates to the reusable storage adapter for an upload URL. The deterministic request identifier ensures that replaying an identical appointment transition yields a stable write request, which matters for exactly-once reconciliation under audit.

The one substantive hazard is identifier construction. A bucket-per-tenant scheme is only patient-safe when bucket names and object keys contain no personally identifying or clinical data; this example therefore hashes the tenant ID and admits solely a normalized appointment reference in the key, consistent with compliance limits on secondary identifiers.

Configuration is layered through `StorageConfig`: `INFRAI_API_KEY` is mandatory, whereas `INFRAI_BASE_URL`, `NOTICE_URL_TTL_SECONDS`, and `NOTICE_MAX_BYTES` may override the teaching-oriented defaults. `InfraiStorageClient` sets every HTTP method explicitly, decodes the response envelope before classifying the outcome, exposes rejected calls with their caller-facing status, and applies backoff on rate limiting.

## Check the decision locally

```bash
classes="${TMPDIR:-/tmp}/tenant-notice-test-classes"
mkdir -p "$classes"
javac -d "$classes" src/main/java/example/health/*.java src/test/java/example/health/*.java
java -cp "$classes" example.health.AppointmentNoticeServiceTest
```

The deterministic test supplies one confirmed appointment twice and asserts the same tenant bucket, the key `appointment-notices/visit-17/confirmed.json`, bucket creation before presigning, and one stable request identifier. It then supplies a draft appointment and expects rejection prior to any storage interaction.

This repository limits itself to issuing the scoped upload instruction; the caller executes the resulting PUT with the operational notification JSON that its own privacy review authorizes.

## Setting up for real use: Tenant Appointment Notice Storage

The example above is deliberately minimal. A few things to wire up for real use: The details below apply to Tenant Appointment Notice Storage.

**Account & key**

**Tenant Appointment Notice Storage:** Your key comes from the [Infrai console](https://infrai.cc) (Google/GitHub); one key, one bill, no SDK to install for any of it. Full account & top-up guide: https://docs.infrai.cc.

**Tenant Appointment Notice Storage: Storage**
- **Tenant Appointment Notice Storage:** Create the bucket with the right ACL/region up front (`POST /v1/storage/bucket/create`); set CORS for browser uploads (`POST /v1/storage/bucket/set_cors`).
- **Tenant Appointment Notice Storage:** Presigned URLs expire — set the shortest workable lifetime. Persistent objects bill by GB·month; set a TTL/lifecycle so unused blobs are reclaimed.