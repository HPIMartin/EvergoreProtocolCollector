package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.util.List;

public record ThresholdsPage(String text, List<List<String>> rows, List<List<String>> choices) {}
