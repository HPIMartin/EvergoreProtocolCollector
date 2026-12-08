package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

public record StockMomentsWire(@JsonProperty("moments") List<Instant> moments) {}
