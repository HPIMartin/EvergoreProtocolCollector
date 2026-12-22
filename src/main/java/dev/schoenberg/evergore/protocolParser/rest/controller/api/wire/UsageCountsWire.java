package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

public record UsageCountsWire(@JsonProperty("logins") int logins, @JsonProperty("pageLoads") int pageLoads, @JsonProperty("logouts") int logouts,
		@JsonProperty("daysUsed") int daysUsed, @JsonProperty("latestUse") Instant latestUse, @JsonProperty("overview") int overview, @JsonProperty("stock") int stock,
		@JsonProperty("thresholds") int thresholds, @JsonProperty("bankOwn") int bankOwn, @JsonProperty("bankOthers") int bankOthers, @JsonProperty("storageOwn") int storageOwn,
		@JsonProperty("storageOthers") int storageOthers, @JsonProperty("explanation") int explanation, @JsonProperty("passwordChange") int passwordChange,
		@JsonProperty("admin") int admin, @JsonProperty("noView") int noView, @JsonProperty("beforeDeductions") int beforeDeductions,
		@JsonProperty("overviewSorted") int overviewSorted, @JsonProperty("ledgerSorted") int ledgerSorted, @JsonProperty("ledgerPaged") int ledgerPaged) {}
