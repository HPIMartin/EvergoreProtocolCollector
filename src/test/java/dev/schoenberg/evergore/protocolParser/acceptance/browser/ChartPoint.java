package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.time.LocalDateTime;

public record ChartPoint(LocalDateTime moment, int quantity, double x, double y) {}
