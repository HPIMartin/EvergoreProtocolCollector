package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.util.List;

public record Notice(String text, List<String> buttons, List<String> pageButtons) {}
