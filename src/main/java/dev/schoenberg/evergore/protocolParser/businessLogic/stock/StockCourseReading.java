package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.time.Instant;

public record StockCourseReading(Instant readAt, int stadtlager, int gildenlager) {}
