package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.util.List;

public record PageContents(List<String> storage, List<String> bank) {}
