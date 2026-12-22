package dev.schoenberg.evergore.protocolParser.application;

import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;

public record OfferedItem(StockItem item, Optional<Integer> threshold, Optional<Boolean> shown) {}
