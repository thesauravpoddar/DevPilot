package com.example.devpilot.services.ai;

public final class RagSettings {
    public static final int TOP_K_CHUNKS = 8;

    public static final long STREAMING_TIMEOUT_MS = 100_000l; // 60 seconds

    public static final String METADATA_REPO_ID = "repoId";

    private RagSettings() {}
}
