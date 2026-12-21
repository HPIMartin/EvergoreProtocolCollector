package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.util.Optional;

public record StockItem(String item, Optional<Integer> quality, Optional<String> variant) {}
