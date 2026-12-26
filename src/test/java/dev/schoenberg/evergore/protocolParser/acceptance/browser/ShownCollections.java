package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.util.List;

public record ShownCollections(List<String> columns, List<List<String>> rows) {}
