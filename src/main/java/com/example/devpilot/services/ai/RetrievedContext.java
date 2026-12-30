package com.example.devpilot.services.ai;

import com.example.devpilot.dto.CitationDto;

import java.util.List;

/**
 * Result of the retrieval step in RAG: relevant code snippets plus source citations.
 */
public record RetrievedContext(
        List<CitationDto> citations,
        String contextText) {
}
