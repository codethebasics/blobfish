package io.sector7.blobfish.controller.dto;

import java.time.Instant;
import java.util.Map;

public record MetricsResponse(Instant from, Instant to, Map<String, Long> counts) {
}
