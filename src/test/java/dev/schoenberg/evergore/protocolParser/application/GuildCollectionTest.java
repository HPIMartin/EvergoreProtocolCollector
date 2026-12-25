package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepositoryStub;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.CollectionKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.KeptCollection;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsStep;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RecomputeOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.Step;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.StockOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.FakeMetaInformationRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepositoryStub;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessionFailed;
import dev.schoenberg.evergore.protocolParser.dataExtraction.RecordingGameSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class GuildCollectionTest {

	private static final Instant FIXED_NOW = Instant.parse("2026-06-21T12:00:00Z");
	private static final Instant STARTED_AT = Instant.parse("2026-06-21T11:55:00Z");

	private LastRunStatus lastRunStatus;
	private FailableExtractor extractor;
	private FailableEvaluator evaluator;
	private RecordingCreateAccounts accounts;
	private AtomicInteger hookRunCount;
	private LoggerSpy logger;
	private List<String> events;
	private RecordingGameSession session;
	private RuntimeException openFailure;
	private int sessionsOpened;
	private GameSessionHolder holder;
	private RecordingStockReading stockReading;
	private Optional<GameSession> seenByTheProtocols;
	private RecordingCollectionHistory history;
	private CollectionRecorder recorder;
	private GuildCollection tested;

	@BeforeEach
	void setup() {
		events = new ArrayList<>();
		lastRunStatus = new LastRunStatus();
		extractor = new FailableExtractor();
		evaluator = new FailableEvaluator();
		accounts = new RecordingCreateAccounts(evaluator);
		hookRunCount = new AtomicInteger();
		logger = new LoggerSpy();
		history = new RecordingCollectionHistory();
		recorder = CollectionRecorder.begin(history, STARTED_AT, CollectionKind.DAILY, logger);
		session = new RecordingGameSession() {
			@Override
			public void close() {
				events.add("close");
				super.close();
			}
		};
		holder = new GameSessionHolder(() -> {
			events.add("open");
			sessionsOpened++;
			if (openFailure != null) {
				throw openFailure;
			}
			return session;
		}, logger);
		stockReading = new RecordingStockReading();
		extractor.onLoad = () -> {
			events.add("scrape");
			seenByTheProtocols = holder.current();
		};
		evaluator.onEvaluate = () -> events.add("recompute");
		accounts.onCreate = () -> events.add("accounts");
		stockReading.onRun = () -> events.add("stock");
		tested = new GuildCollection(extractor, evaluator, accounts, () -> {
			events.add("hook");
			hookRunCount.incrementAndGet();
		}, holder, stockReading, lastRunStatus, Clock.fixed(FIXED_NOW, ZoneOffset.UTC), logger);
	}

	@Test
	void readsTheStockAfterTheProtocolsTheirRecomputeAndTheAccountsAndRunsTheHookLast() {
		tested.run(recorder);

		assertThat(events).containsExactly("open", "scrape", "recompute", "accounts", "stock", "close", "hook");
	}

	@Test
	void readsTheStockAfterAFailedScrape() {
		extractor.failOnLoad = true;

		tested.run(recorder);

		assertThat(events).containsExactly("open", "scrape", "recompute", "accounts", "stock", "close", "hook");
	}

	@Test
	void readsTheStockAfterAFailedRecomputeAndStillRethrowsItWithoutTheHook() {
		evaluator.failOnEvaluate = true;

		Throwable thrown = catchThrowable(() -> tested.run(recorder));

		assertThat(thrown).isInstanceOf(RuntimeException.class).hasMessage("evaluateData failed");
		assertThat(events).containsExactly("open", "scrape", "recompute", "stock", "close");
	}

	@Test
	void opensOneSessionBeforeTheScrapeAndHandsItToTheProtocolsAndToTheStockReading() {
		tested.run(recorder);

		assertThat(sessionsOpened).isEqualTo(1);
		assertThat(seenByTheProtocols).containsSame(session);
		assertThat(stockReading.seenSession).containsSame(session);
	}

	@Test
	void closesTheSessionOnce() {
		tested.run(recorder);

		assertThat(session.closed()).isEqualTo(1);
	}

	@Test
	void closesTheSessionOnceWhenTheRecomputeFails() {
		evaluator.failOnEvaluate = true;

		catchThrowable(() -> tested.run(recorder));

		assertThat(session.closed()).isEqualTo(1);
	}

	@Test
	void handsNoSessionToTheProtocolsNorToTheStockReadingWhenNoneCouldBeOpenedAndGoesOn() {
		openFailure = new GameSessionFailed("\"refused\"");

		tested.run(recorder);

		assertThat(seenByTheProtocols).isEmpty();
		assertThat(stockReading.seenSession).isEmpty();
		assertThat(events).containsExactly("open", "scrape", "recompute", "accounts", "stock", "hook");
	}

	@Test
	void runsTheHookWhenTheSessionCannotBeClosed() {
		session.failingToClose(new RuntimeException("quit failed"));

		tested.run(recorder);

		assertThat(hookRunCount.get()).isEqualTo(1);
		assertThat(logger.errorMessages()).containsExactly("Failed to close the game session");
	}

	@Test
	void createsTheAccountsOfEveryKnownAvatarAfterTheRecompute() {
		tested.run(recorder);

		assertThat(accounts.runsAfterTheRecompute).isEqualTo(1);
		assertThat(accounts.runsBeforeTheRecompute).isZero();
	}

	@Test
	void createsTheAccountsAfterAFailedScrapeToo() {
		extractor.failOnLoad = true;

		tested.run(recorder);

		assertThat(accounts.runsAfterTheRecompute).isEqualTo(1);
	}

	@Test
	void keepsTheRecomputesOutcomeWhenCreatingTheAccountsFails() {
		accounts.failOnCreate = true;

		tested.run(recorder);

		assertThat(lastRunStatus.snapshot().lastSuccessfulRecompute()).contains(FIXED_NOW);
		assertThat(lastRunStatus.snapshot().lastRecomputeFailure()).isEmpty();
	}

	@Test
	void runsTheHookWhenCreatingTheAccountsFails() {
		accounts.failOnCreate = true;

		tested.run(recorder);

		assertThat(hookRunCount.get()).isEqualTo(1);
	}

	@Test
	void logsTheFailureOfCreatingTheAccountsAsAnError() {
		accounts.failOnCreate = true;

		tested.run(recorder);

		assertThat(logger.errorMessages()).containsExactly("Creating the accounts failed; the recompute stands.");
		assertThat(logger.errorThrowables()).extracting(Throwable::getMessage).containsExactly("createAccounts failed");
	}

	@Test
	void createsNoAccountsWhenTheRecomputeFails() {
		evaluator.failOnEvaluate = true;

		assertThatThrownBy(() -> tested.run(recorder)).isInstanceOf(RuntimeException.class);

		assertThat(accounts.runsBeforeTheRecompute + accounts.runsAfterTheRecompute).isZero();
	}

	@Test
	void logsTheReadOfTheGameWithoutCallingTheCollectionScheduled() {
		tested.run(recorder);

		assertThat(logger.infoMessages()).contains("Extraction started...", "Extraction finished!");
	}

	@Test
	void recordsSuccessfulScrapeAndRecomputeAfterASuccessfulRun() {
		tested.run(recorder);

		assertThat(lastRunStatus.snapshot().lastSuccessfulScrape()).contains(FIXED_NOW);
		assertThat(lastRunStatus.snapshot().lastSuccessfulRecompute()).contains(FIXED_NOW);
	}

	@Test
	void recomputeStillRunsAfterAFailedScrape() {
		extractor.failOnLoad = true;

		tested.run(recorder);

		assertThat(evaluator.evaluateCalled).isTrue();
		assertThat(lastRunStatus.snapshot().lastScrapeFailure()).contains(FIXED_NOW);
		assertThat(lastRunStatus.snapshot().lastSuccessfulScrape()).isEmpty();
		assertThat(lastRunStatus.snapshot().lastSuccessfulRecompute()).contains(FIXED_NOW);
	}

	@Test
	void logsTheCauseOfProtocolsItCouldNotStoreAndDatesThemAsAScrapeFailure() {
		IllegalStateException cause = new IllegalStateException("the ledgers cannot be saved");
		extractor.failure = new ProtocolsNotStored(cause);

		tested.run(recorder);
		List<Throwable> logged = logger.errorThrowables();
		Optional<Instant> scrapeFailure = lastRunStatus.snapshot().lastScrapeFailure();

		assertThat(logged).containsExactly(cause);
		assertThat(scrapeFailure).contains(FIXED_NOW);
	}

	@Test
	void doesNotRecordWhenEvaluateDataThrows() {
		evaluator.failOnEvaluate = true;

		assertThatThrownBy(() -> tested.run(recorder)).isInstanceOf(RuntimeException.class);

		assertThat(lastRunStatus.snapshot().lastSuccessfulScrape()).contains(FIXED_NOW);
		assertThat(lastRunStatus.snapshot().lastRecomputeFailure()).contains(FIXED_NOW);
		assertThat(lastRunStatus.snapshot().lastSuccessfulRecompute()).isEmpty();
	}

	@Test
	void doesNotRunTheHookWhenRecomputeFails() {
		evaluator.failOnEvaluate = true;

		assertThatThrownBy(() -> tested.run(recorder)).isInstanceOf(RuntimeException.class);

		assertThat(hookRunCount.get()).isZero();
	}

	@Test
	void runsTheHookAfterAFailedScrapeButASuccessfulRecompute() {
		extractor.failOnLoad = true;

		tested.run(recorder);

		assertThat(hookRunCount.get()).isEqualTo(1);
	}

	@Test
	void handsBothNameListsOfTheRecomputeToTheLastRunStatusWithoutSwappingThem() {
		evaluator.unknownItems = List.of("Unobtainium");
		evaluator.zeroValuedItems = List.of("Übungsstück-Sorandilaxt");

		tested.run(recorder);

		assertThat(lastRunStatus.snapshot().unknownItemNames()).containsExactly("Unobtainium");
		assertThat(lastRunStatus.snapshot().zeroValuedItemNames()).containsExactly("Übungsstück-Sorandilaxt");
	}

	@Test
	void forwardsTheRunsUnknownItemsToLastRunStatus() {
		evaluator.unknownItems = List.of("Unobtainium");

		tested.run(recorder);

		assertThat(lastRunStatus.snapshot().unknownItemNames()).containsExactly("Unobtainium");
	}

	@Test
	void keepsTheCollectionAfterEachStepAndItsEndAfterTheStockReadingBeforeTheSessionClosesAndTheHookRuns() {
		history.onCall = () -> events.add("keep");

		tested.run(recorder);

		assertThat(events).containsExactly("open", "scrape", "keep", "recompute", "keep", "accounts", "stock", "keep", "keep", "close", "hook");
	}

	@Test
	void keepsTheWholeCollectionWithTheOutcomeAndMomentOfEveryStepAndTheMovementsTheProtocolsAdded() {
		extractor.added = new MovementsAdded(3, 4);
		KeptCollection whole = KeptCollection
				.started(STARTED_AT, CollectionKind.DAILY)
				.withProtocols(ProtocolsStep.stored(FIXED_NOW, new MovementsAdded(3, 4)))
				.withRecompute(new Step<>(RecomputeOutcome.SUCCEEDED, FIXED_NOW))
				.withStock(new Step<>(StockOutcome.READ, FIXED_NOW))
				.endedAt(FIXED_NOW);

		tested.run(recorder);

		assertThat(history.kept).last().isEqualTo(whole);
	}

	@Test
	void keepsProtocolsThatCouldNotBeReadAsNotReadAtTheMomentTheyFailed() {
		extractor.failOnLoad = true;

		tested.run(recorder);

		assertThat(history.kept).last().extracting(KeptCollection::protocols).isEqualTo(Optional.of(ProtocolsStep.notRead(FIXED_NOW)));
	}

	@Test
	void keepsProtocolsThatCouldNotBeStoredAsNotStoredAtTheMomentTheyFailed() {
		extractor.failure = new ProtocolsNotStored(new IllegalStateException("the ledgers cannot be saved"));

		tested.run(recorder);

		assertThat(history.kept).last().extracting(KeptCollection::protocols).isEqualTo(Optional.of(ProtocolsStep.notStored(FIXED_NOW)));
	}

	@Test
	void keepsAFailedRecomputeAndStillTheStockReadingAndTheEndOfACollectionThatDidNotSucceed() {
		evaluator.failOnEvaluate = true;

		catchThrowable(() -> tested.run(recorder));

		assertThat(history.kept).last().satisfies(finished -> {
			assertThat(finished.recompute()).contains(new Step<>(RecomputeOutcome.FAILED, FIXED_NOW));
			assertThat(finished.stock()).contains(new Step<>(StockOutcome.READ, FIXED_NOW));
			assertThat(finished.endedAt()).contains(FIXED_NOW);
			assertThat(finished.succeeded()).isFalse();
		});
	}

	@Test
	void keepsAFailedStockReadingAndTheEndOfACollectionThatStillSucceeded() {
		stockReading.outcome = StockOutcome.NOT_READ;

		tested.run(recorder);

		assertThat(history.kept).last().satisfies(finished -> {
			assertThat(finished.stock()).contains(new Step<>(StockOutcome.NOT_READ, FIXED_NOW));
			assertThat(finished.endedAt()).contains(FIXED_NOW);
			assertThat(finished.succeeded()).isTrue();
		});
	}

	@Test
	void keepsEveryOutcomeOfACollectionWhoseThreeStepsAllFailed() {
		extractor.failOnLoad = true;
		evaluator.failOnEvaluate = true;
		stockReading.outcome = StockOutcome.NOT_READ;

		catchThrowable(() -> tested.run(recorder));

		assertThat(history.kept).last().satisfies(finished -> {
			assertThat(finished.protocols()).contains(ProtocolsStep.notRead(FIXED_NOW));
			assertThat(finished.recompute()).contains(new Step<>(RecomputeOutcome.FAILED, FIXED_NOW));
			assertThat(finished.stock()).contains(new Step<>(StockOutcome.NOT_READ, FIXED_NOW));
			assertThat(finished.endedAt()).contains(FIXED_NOW);
		});
	}

	@Test
	void keepsNoEndWhereAnErrorFliesThroughTheRecompute() {
		evaluator.onEvaluate = () -> {
			throw new OutOfMemoryError("exhausted");
		};

		Throwable thrown = catchThrowable(() -> tested.run(recorder));

		assertThat(thrown).isInstanceOf(OutOfMemoryError.class);
		assertThat(history.kept).last().satisfies(unfinished -> {
			assertThat(unfinished.protocols()).isPresent();
			assertThat(unfinished.recompute()).isEmpty();
			assertThat(unfinished.stock()).isPresent();
			assertThat(unfinished.endedAt()).isEmpty();
		});
	}

	@Test
	void datesEachSuccessfulStepInTheCollectionWithTheMomentLastRunStatusDatesItWith() {
		tested = new GuildCollection(extractor, evaluator, accounts, () -> {}, holder, stockReading, lastRunStatus, new TickingClock(FIXED_NOW), logger);

		tested.run(recorder);
		LastRunStatus.Snapshot status = lastRunStatus.snapshot();

		assertThat(history.kept).last().satisfies(finished -> {
			assertThat(finished.protocols().orElseThrow().at()).isEqualTo(status.lastSuccessfulScrapeInstant());
			assertThat(finished.recompute().orElseThrow().at()).isEqualTo(status.lastSuccessfulRecomputeInstant());
			assertThat(finished.endedAt().orElseThrow()).isAfter(finished.recompute().orElseThrow().at());
		});
	}

	@Test
	void datesEachFailedStepInTheCollectionWithTheMomentLastRunStatusDatesItWith() {
		extractor.failOnLoad = true;
		evaluator.failOnEvaluate = true;
		tested = new GuildCollection(extractor, evaluator, accounts, () -> {}, holder, stockReading, lastRunStatus, new TickingClock(FIXED_NOW), logger);

		catchThrowable(() -> tested.run(recorder));
		LastRunStatus.Snapshot status = lastRunStatus.snapshot();

		assertThat(history.kept).last().satisfies(finished -> {
			assertThat(finished.protocols().orElseThrow().at()).isEqualTo(status.lastScrapeFailureInstant());
			assertThat(finished.recompute().orElseThrow().at()).isEqualTo(status.lastRecomputeFailureInstant());
		});
	}

	@Test
	void finishesWithTheSuccessDatesAndNoFailureAndLogsEveryTroubleWhereTheHistoryFailsOnEveryCall() {
		history.failOnEveryCall(new IllegalStateException("the list cannot be saved"));
		CollectionRecorder failing = CollectionRecorder.begin(history, STARTED_AT, CollectionKind.DAILY, logger);

		tested.run(failing);
		List<String> errors = logger.errorMessages();
		LastRunStatus.Snapshot status = lastRunStatus.snapshot();

		assertThat(errors).hasSize(5);
		assertThat(status.lastSuccessfulScrape()).contains(FIXED_NOW);
		assertThat(status.lastSuccessfulRecompute()).contains(FIXED_NOW);
		assertThat(status.lastScrapeFailure()).isEmpty();
		assertThat(status.lastRecomputeFailure()).isEmpty();
		assertThat(hookRunCount.get()).isEqualTo(1);
	}

	@Test
	void keepsTheFullCollectionAtTheEndWhereOnlyTheFirstCallOfTheHistoryFailed() {
		history.failOnTheFirstCallOnly(new IllegalStateException("the list was locked"));
		CollectionRecorder failingOnce = CollectionRecorder.begin(history, STARTED_AT, CollectionKind.DAILY, logger);
		KeptCollection whole = KeptCollection
				.started(STARTED_AT, CollectionKind.DAILY)
				.withProtocols(ProtocolsStep.stored(FIXED_NOW, new MovementsAdded(0, 0)))
				.withRecompute(new Step<>(RecomputeOutcome.SUCCEEDED, FIXED_NOW))
				.withStock(new Step<>(StockOutcome.READ, FIXED_NOW))
				.endedAt(FIXED_NOW);

		tested.run(failingOnce);

		assertThat(history.kept).last().isEqualTo(whole);
	}

	private static class TickingClock extends Clock {
		private Instant now;

		TickingClock(Instant now) {
			this.now = now;
		}

		@Override
		public Instant instant() {
			now = now.plusSeconds(1);
			return now;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			throw new UnsupportedOperationException();
		}
	}

	private static class FailableExtractor extends EvergoreDataExtractor {
		boolean failOnLoad;
		MovementsAdded added = new MovementsAdded(0, 0);
		RuntimeException failure;
		Runnable onLoad = () -> {};

		FailableExtractor() {
			super(null, null, null, null, null, null, null);
		}

		@Override
		public MovementsAdded loadData() {
			onLoad.run();
			if (failure != null) {
				throw failure;
			}
			if (failOnLoad) {
				throw new RuntimeException("loadData failed");
			}
			return added;
		}
	}

	private static class RecordingCreateAccounts extends CreateAccounts {
		private final FailableEvaluator evaluator;
		boolean failOnCreate;
		Runnable onCreate = () -> {};
		int runsBeforeTheRecompute;
		int runsAfterTheRecompute;

		RecordingCreateAccounts(FailableEvaluator evaluator) {
			super(null, null, null, null, null);
			this.evaluator = evaluator;
		}

		@Override
		public void forEveryKnownAvatar() {
			onCreate.run();
			if (evaluator.evaluateCalled) {
				runsAfterTheRecompute++;
			} else {
				runsBeforeTheRecompute++;
			}
			if (failOnCreate) {
				throw new RuntimeException("createAccounts failed");
			}
		}
	}

	private class RecordingStockReading extends GuildStockReading {
		Runnable onRun = () -> {};
		Optional<GameSession> seenSession;
		StockOutcome outcome = StockOutcome.READ;

		RecordingStockReading() {
			super(null, null, null, null, null, null, null, null);
		}

		@Override
		public Step<StockOutcome> run() {
			seenSession = holder.current();
			onRun.run();
			return new Step<>(outcome, FIXED_NOW);
		}
	}

	private static class FailableEvaluator extends EvergoreDataEvaluator {
		boolean failOnEvaluate;
		boolean evaluateCalled;
		Runnable onEvaluate = () -> {};
		List<String> unknownItems = List.of();
		List<String> zeroValuedItems = List.of();

		FailableEvaluator() {
			super(new FakeMetaInformationRepository(), new StorageRepositoryStub(), new BankRepositoryStub(), null, null, Clock.fixed(FIXED_NOW, ZoneOffset.UTC), new LoggerSpy());
		}

		@Override
		public EvaluationResult evaluateData() {
			onEvaluate.run();
			evaluateCalled = true;
			if (failOnEvaluate) {
				throw new RuntimeException("evaluateData failed");
			}
			return new EvaluationResultFixture().unknownItemNames(unknownItems).zeroValuedItemNames(zeroValuedItems).build();
		}
	}
}
