package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;

public record StorageStock(List<StockHolding> holdings, boolean categoriesFit) {}
