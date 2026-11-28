package dev.schoenberg.evergore.protocolParser.application;

import java.util.List;

public record MemberLedgers(String member, List<OpenedLedger> ledgers) {}
