package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Stream;

import dev.schoenberg.evergore.protocolParser.LogText;
import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.Step;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.StockOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPageSource;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPages;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockReadFailure;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.GildenkassePageReader;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.StockPageReader;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.StorageStock;
import dev.schoenberg.evergore.protocolParser.domain.CatalogLookup;

public class GuildStockReading {
	private static final String FAILED = "Reading the guild's stock failed";
	private static final String NOTHING_KEPT = "; no reading is kept.";

	private final StockPageSource source;
	private final GameSessionHolder holder;
	private final StockPageReader storageReader;
	private final GildenkassePageReader bankReader;
	private final StockReadings readings;
	private final LastRunStatus lastRunStatus;
	private final Clock clock;
	private final Logger logger;

	public GuildStockReading(StockPageSource source, GameSessionHolder holder, StockPageReader storageReader, GildenkassePageReader bankReader, StockReadings readings,
			LastRunStatus lastRunStatus, Clock clock, Logger logger) {
		this.source = source;
		this.holder = holder;
		this.storageReader = storageReader;
		this.bankReader = bankReader;
		this.readings = readings;
		this.lastRunStatus = lastRunStatus;
		this.clock = clock;
		this.logger = logger;
	}

	public Step<StockOutcome> run() {
		Instant startedAt = clock.instant().truncatedTo(ChronoUnit.MILLIS);
		StockOutcome outcome = read(startedAt);
		Instant endedAt = clock.instant();
		if (outcome == StockOutcome.NOT_READ) {
			lastRunStatus.recordStockReadingFailure(endedAt);
		}
		nameTheUnknownItemsOfTheNewestReading();
		return new Step<>(outcome, endedAt);
	}

	private StockOutcome read(Instant startedAt) {
		try {
			StockPages pages = source.load(holder.current());
			StorageStock stadtlager = storageReader.read(Storage.STADTLAGER, pages.stadtlager());
			StorageStock gildenlager = storageReader.read(Storage.GILDENLAGER, pages.gildenlager());
			List<StockHolding> holdings = Stream.concat(stadtlager.holdings().stream(), gildenlager.holdings().stream()).toList();
			readings.keep(new StockReading(startedAt, bankReader.read(pages.guildBank()), holdings));
			warnWithoutCategories("Stadtlager", stadtlager);
			warnWithoutCategories("Gildenlager", gildenlager);
			return StockOutcome.READ;
		} catch (StockReadFailure e) {
			logger.error(failureText(e));
			return StockOutcome.NOT_READ;
		} catch (RuntimeException e) {
			logger.error(FAILED + NOTHING_KEPT, e);
			return StockOutcome.NOT_READ;
		}
	}

	private void warnWithoutCategories(String name, StorageStock stock) {
		if (!stock.categoriesFit()) {
			logger.warn("The categories of the " + name + " do not fit its rows; its stock is kept without them.");
		}
	}

	private void nameTheUnknownItemsOfTheNewestReading() {
		try {
			List<String> unknown = readings.newest().map(GuildStockReading::unknownItemsOf).orElse(List.of());
			lastRunStatus.recordStockNames(unknown);
		} catch (RuntimeException e) {
			logger.error("Naming the unknown items of the guild's stock failed; the names stay as they were.", e);
		}
	}

	private static List<String> unknownItemsOf(StockReading reading) {
		return reading.holdings().stream().map(StockHolding::item).filter(item -> CatalogLookup.itemFor(item).isEmpty()).distinct().toList();
	}

	private static String failureText(StockReadFailure failure) {
		String part = switch (failure.part()) {
			case STOCK -> "";
			case STADTLAGER -> " at the Stadtlager";
			case GILDENLAGER -> " at the Gildenlager";
			case GILDENKASSE -> " at the Gildenkasse";
		};
		String row = failure.row().map(text -> ", at the row " + LogText.quoted(text)).orElse("");
		return FAILED + part + row + NOTHING_KEPT;
	}
}
