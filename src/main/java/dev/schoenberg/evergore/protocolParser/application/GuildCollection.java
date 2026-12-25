package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsStep;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RecomputeOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.Step;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;

public class GuildCollection {
	private static final String SCRAPE_FAILED = "Scrape failed; the recompute still runs on the stored rows.";

	private final Logger logger;
	private final EvergoreDataExtractor dataExtractor;
	private final EvergoreDataEvaluator evaluation;
	private final CreateAccounts createAccounts;
	private final PostCollectionHook hook;
	private final GameSessionHolder session;
	private final GuildStockReading stockReading;
	private final LastRunStatus lastRunStatus;
	private final Clock clock;

	public GuildCollection(EvergoreDataExtractor dataExtractor, EvergoreDataEvaluator evaluation, CreateAccounts createAccounts, PostCollectionHook hook, GameSessionHolder session,
			GuildStockReading stockReading, LastRunStatus lastRunStatus, Clock clock, Logger logger) {
		this.dataExtractor = dataExtractor;
		this.evaluation = evaluation;
		this.createAccounts = createAccounts;
		this.hook = hook;
		this.session = session;
		this.stockReading = stockReading;
		this.lastRunStatus = lastRunStatus;
		this.clock = clock;
		this.logger = logger;
	}

	public void run(CollectionRecorder recorder) {
		session.open();
		try {
			scrape(recorder);
			try {
				recompute(recorder);
				createAccounts();
			} finally {
				readTheStock(recorder);
			}
		} finally {
			session.close();
		}
		hook.run();
	}

	private void scrape(CollectionRecorder recorder) {
		logger.info("Extraction started...");
		ProtocolsRead read = readAndStoreTheProtocols();
		Instant endedAt = clock.instant();
		if (read.outcome() == ProtocolsOutcome.STORED) {
			lastRunStatus.recordSuccessfulScrape(endedAt);
			logger.info("Extraction finished!");
		} else {
			lastRunStatus.recordScrapeFailure(endedAt);
		}
		recorder.protocols(new ProtocolsStep(read.outcome(), endedAt, read.added()));
	}

	private ProtocolsRead readAndStoreTheProtocols() {
		try {
			return new ProtocolsRead(ProtocolsOutcome.STORED, Optional.of(dataExtractor.loadData()));
		} catch (ProtocolsNotStored e) {
			logger.error(SCRAPE_FAILED, e.getCause());
			return new ProtocolsRead(ProtocolsOutcome.NOT_STORED, Optional.empty());
		} catch (RuntimeException e) {
			logger.error(SCRAPE_FAILED, e);
			return new ProtocolsRead(ProtocolsOutcome.NOT_READ, Optional.empty());
		}
	}

	private void recompute(CollectionRecorder recorder) {
		logger.info("Evaluate Data...");
		EvaluationResult result;
		try {
			result = evaluation.evaluateData();
		} catch (RuntimeException e) {
			Instant failedAt = clock.instant();
			lastRunStatus.recordRecomputeFailure(failedAt);
			recorder.recompute(new Step<>(RecomputeOutcome.FAILED, failedAt));
			throw e;
		}
		Instant succeededAt = clock.instant();
		lastRunStatus.recordSuccessfulRecompute(succeededAt, result);
		logger.info("Data evaluation done!");
		recorder.recompute(new Step<>(RecomputeOutcome.SUCCEEDED, succeededAt));
	}

	private void createAccounts() {
		try {
			createAccounts.forEveryKnownAvatar();
		} catch (RuntimeException e) {
			logger.error("Creating the accounts failed; the recompute stands.", e);
		}
	}

	private void readTheStock(CollectionRecorder recorder) {
		recorder.stock(stockReading.run());
		recorder.end(clock.instant());
	}

	private record ProtocolsRead(ProtocolsOutcome outcome, Optional<MovementsAdded> added) {}
}
