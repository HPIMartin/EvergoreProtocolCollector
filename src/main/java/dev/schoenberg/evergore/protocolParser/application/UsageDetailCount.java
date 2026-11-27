package dev.schoenberg.evergore.protocolParser.application;

import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;

public record UsageDetailCount(UsageKind kind, Optional<String> detail, int count) {}
