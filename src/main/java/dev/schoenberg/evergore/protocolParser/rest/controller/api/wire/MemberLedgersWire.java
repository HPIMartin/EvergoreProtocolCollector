package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

public record MemberLedgersWire(@JsonProperty("member") String member, @JsonProperty("ledgers") List<OpenedLedgerWire> ledgers) {}
