package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepositoryStub;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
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
		tested.run();

		assertThat(events).containsExactly("open", "scrape", "recompute", "accounts", "stock", "close", "hook");
	}

	@Test
	void readsTheStockAfterAFailedScrape() {
		extractor.failOnLoad = true;

		tested.run();

		assertThat(events).containsExactly("open", "scrape", "recompute", "accounts", "stock", "close", "hook");
	}

	@Test
	void readsTheStockAfterAFailedRecomputeAndStillRethrowsItWithoutTheHook() {
		evaluator.failOnEvaluate = true;

		Throwable thrown = catchThrowable(() -> tested.run());

		assertThat(thrown).isInstanceOf(RuntimeException.class).hasMessage("evaluateData failed");
		assertThat(events).containsExactly("open", "scrape", "recompute", "stock", "close");
	}

	@Test
	void opensOneSessionBeforeTheScrapeAndHandsItToTheProtocolsAndToTheStockReading() {
		tested.run();

		assertThat(sessionsOpened).isEqualTo(1);
		assertThat(seenByTheProtocols).containsSame(session);
		assertThat(stockReading.seenSession).containsSame(session);
	}

	@Test
	void closesTheSessionOnce() {
		tested.run();

		assertThat(session.closed()).isEqualTo(1);
	}

	@Test
	void closesTheSessionOnceWhenTheRecomputeFails() {
		evaluator.failOnEvaluate = true;

		catchThrowable(() -> tested.run());

		assertThat(session.closed()).isEqualTo(1);
	}

	@Test
	void handsNoSessionToTheProtocolsNorToTheStockReadingWhenNoneCouldBeOpenedAndGoesOn() {
		openFailure = new GameSessionFailed("\"refused\"");

		tested.run();

		assertThat(seenByTheProtocols).isEmpty();
		assertThat(stockReading.seenSession).isEmpty();
		assertThat(events).containsExactly("open", "scrape", "recompute", "accounts", "stock", "hook");
	}

	@Test
	void runsTheHookWhenTheSessionCannotBeClosed() {
		session.failingToClose(new RuntimeException("quit failed"));

		tested.run();

		assertThat(hookRunCount.get()).isEqualTo(1);
		assertThat(logger.errorMessages()).containsExactly("Failed to close the game session");
	}

	@Test
	void createsTheAccountsOfEveryKnownAvatarAfterTheRecompute() {
		tested.run();

		assertThat(accounts.runsAfterTheRecompute).isEqualTo(1);
		assertThat(accounts.runsBeforeTheRecompute).isZero();
	}

	@Test
	void createsTheAccountsAfterAFailedScrapeToo() {
		extractor.failOnLoad = true;

		tested.run();

		assertThat(accounts.runsAfterTheRecompute).isEqualTo(1);
	}

	@Test
	void keepsTheRecomputesOutcomeWhenCreatingTheAccountsFails() {
		accounts.failOnCreate = true;

		tested.run();

		assertThat(lastRunStatus.snapshot().lastSuccessfulRecompute()).contains(FIXED_NOW);
		assertThat(lastRunStatus.snapshot().lastRecomputeFailure()).isEmpty();
	}

	@Test
	void runsTheHookWhenCreatingTheAccountsFails() {
		accounts.failOnCreate = true;

		tested.run();

		assertThat(hookRunCount.get()).isEqualTo(1);
	}

	@Test
	void logsTheFailureOfCreatingTheAccountsAsAnError() {
		accounts.failOnCreate = true;

		tested.run();

		assertThat(logger.errorMessages()).containsExactly("Creating the accounts failed; the recompute stands.");
		assertThat(logger.errorThrowables()).extracting(Throwable::getMessage).containsExactly("createAccounts failed");
	}

	@Test
	void createsNoAccountsWhenTheRecomputeFails() {
		evaluator.failOnEvaluate = true;

		assertThatThrownBy(() -> tested.run()).isInstanceOf(RuntimeException.class);

		assertThat(accounts.runsBeforeTheRecompute + accounts.runsAfterTheRecompute).isZero();
	}

	@Test
	void logsTheReadOfTheGameWithoutCallingTheCollectionScheduled() {
		tested.run();

		assertThat(logger.infoMessages()).contains("Extraction started...", "Extraction finished!");
	}

	@Test
	void recordsSuccessfulScrapeAndRecomputeAfterASuccessfulRun() {
		tested.run();

		assertThat(lastRunStatus.snapshot().lastSuccessfulScrape()).contains(FIXED_NOW);
		assertThat(lastRunStatus.snapshot().lastSuccessfulRecompute()).contains(FIXED_NOW);
	}

	@Test
	void recomputeStillRunsAfterAFailedScrape() {
		extractor.failOnLoad = true;

		tested.run();

		assertThat(evaluator.evaluateCalled).isTrue();
		assertThat(lastRunStatus.snapshot().lastScrapeFailure()).contains(FIXED_NOW);
		assertThat(lastRunStatus.snapshot().lastSuccessfulScrape()).isEmpty();
		assertThat(lastRunStatus.snapshot().lastSuccessfulRecompute()).contains(FIXED_NOW);
	}

	@Test
	void logsTheCauseOfProtocolsItCouldNotStoreAndDatesThemAsAScrapeFailure() {
		IllegalStateException cause = new IllegalStateException("the ledgers cannot be saved");
		extractor.failure = new ProtocolsNotStored(cause);

		tested.run();
		List<Throwable> logged = logger.errorThrowables();
		Optional<Instant> scrapeFailure = lastRunStatus.snapshot().lastScrapeFailure();

		assertThat(logged).containsExactly(cause);
		assertThat(scrapeFailure).contains(FIXED_NOW);
	}

	@Test
	void doesNotRecordWhenEvaluateDataThrows() {
		evaluator.failOnEvaluate = true;

		assertThatThrownBy(() -> tested.run()).isInstanceOf(RuntimeException.class);

		assertThat(lastRunStatus.snapshot().lastSuccessfulScrape()).contains(FIXED_NOW);
		assertThat(lastRunStatus.snapshot().lastRecomputeFailure()).contains(FIXED_NOW);
		assertThat(lastRunStatus.snapshot().lastSuccessfulRecompute()).isEmpty();
	}

	@Test
	void doesNotRunTheHookWhenRecomputeFails() {
		evaluator.failOnEvaluate = true;

		assertThatThrownBy(() -> tested.run()).isInstanceOf(RuntimeException.class);

		assertThat(hookRunCount.get()).isZero();
	}

	@Test
	void runsTheHookAfterAFailedScrapeButASuccessfulRecompute() {
		extractor.failOnLoad = true;

		tested.run();

		assertThat(hookRunCount.get()).isEqualTo(1);
	}

	@Test
	void handsBothNameListsOfTheRecomputeToTheLastRunStatusWithoutSwappingThem() {
		evaluator.unknownItems = List.of("Unobtainium");
		evaluator.zeroValuedItems = List.of("Übungsstück-Sorandilaxt");

		tested.run();

		assertThat(lastRunStatus.snapshot().unknownItemNames()).containsExactly("Unobtainium");
		assertThat(lastRunStatus.snapshot().zeroValuedItemNames()).containsExactly("Übungsstück-Sorandilaxt");
	}

	@Test
	void forwardsTheRunsUnknownItemsToLastRunStatus() {
		evaluator.unknownItems = List.of("Unobtainium");

		tested.run();

		assertThat(lastRunStatus.snapshot().unknownItemNames()).containsExactly("Unobtainium");
	}

	private static class FailableExtractor extends EvergoreDataExtractor {
		boolean failOnLoad;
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
			return new MovementsAdded(0, 0);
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

		RecordingStockReading() {
			super(null, null, null, null, null, null, null, null);
		}

		@Override
		public void run() {
			seenSession = holder.current();
			onRun.run();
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
