package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import com.fasterxml.jackson.annotation.JsonProperty;

public record OpenedLedgerWire(@JsonProperty("ledger") String ledger, @JsonProperty("avatar") String avatar, @JsonProperty("count") int count) {}
