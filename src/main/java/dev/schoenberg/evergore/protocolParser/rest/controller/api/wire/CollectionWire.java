package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

public record CollectionWire(@JsonProperty("startedAt") Instant startedAt, @JsonProperty("kind") String kind, @JsonProperty("endedAt") Instant endedAt,
		@JsonProperty("outcome") String outcome, @JsonProperty("failedSteps") List<String> failedSteps, @JsonProperty("bankAdded") Integer bankAdded,
		@JsonProperty("storageAdded") Integer storageAdded) {}
