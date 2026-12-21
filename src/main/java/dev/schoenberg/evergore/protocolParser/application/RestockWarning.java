package dev.schoenberg.evergore.protocolParser.application;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;

public record RestockWarning(StockItem item, int quantity, int threshold) {}
