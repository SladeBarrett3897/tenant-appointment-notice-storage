package example.health;

public record StorageConfig(String apiKey, String baseUrl, int presignSeconds, long maxNoticeBytes) {
    public static StorageConfig fromEnvironment() {
        String key = System.getenv("INFRAI_API_KEY");
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("Set INFRAI_API_KEY before starting the service");
        }
        return new StorageConfig(
                key,
                env("INFRAI_BASE_URL", "https://api.infrai.cc"),
                Integer.parseInt(env("NOTICE_URL_TTL_SECONDS", "300")),
                Long.parseLong(env("NOTICE_MAX_BYTES", "16384")));
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
