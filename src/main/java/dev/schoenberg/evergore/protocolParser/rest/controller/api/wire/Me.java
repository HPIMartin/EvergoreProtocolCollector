package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import com.fasterxml.jackson.annotation.JsonProperty;

public record Me(@JsonProperty("name") String name, @JsonProperty("canChangePassword") boolean canChangePassword, @JsonProperty("notice") boolean notice,
		@JsonProperty("role") String role) {}
