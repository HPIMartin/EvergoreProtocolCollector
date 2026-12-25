package dev.schoenberg.evergore.protocolParser.acceptance.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import io.micronaut.context.ApplicationContext;
import io.micronaut.context.ApplicationContextBuilder;
import io.micronaut.context.env.PropertySource;
import io.micronaut.http.server.exceptions.ServerStartupException;
import io.micronaut.runtime.server.EmbeddedServer;

import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionStall;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocols;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock;
import dev.schoenberg.evergore.protocolParser.acceptance.world.LedgerFaults;
import dev.schoenberg.evergore.protocolParser.acceptance.world.OperatorSettings;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ScenarioDatabase;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ScenarioPasswords;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ScenarioTime;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;
import dev.schoenberg.evergore.protocolParser.application.AccountRepository;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.application.PasswordHasher;
import dev.schoenberg.evergore.protocolParser.application.StockReadings;
import dev.schoenberg.evergore.protocolParser.application.UsageRecordQueue;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.LoginName;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.PasswordState;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepository;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.EntityParser;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

public class RunningService {
	private static final String TEST_ENVIRONMENT = "test";
	private static final String OPERATOR_ENVIRONMENT = "the operator's environment variables";
	private static final String SERVER_PORT = "micronaut.server.port";
	private static final Duration PORT_WAIT = Duration.ofSeconds(15);
	private static final Duration PORT_RETRY = Duration.ofMillis(200);
	private static final Map<String, Object> ACCEPTANCE_PROPERTIES = Map.of(SERVER_PORT, -1, "micronaut.health.monitor.enabled", false);

	private final GameProtocols protocols;
	private final GameStock stock;
	private final ScenarioTime time;
	private final LedgerFaults faults;
	private final ScenarioDatabase database;
	private final ServiceLog log;
	private final OperatorSettings settings;
	private final ScenarioPasswords passwords;
	private final CollectionStall stall;
	private final List<TrackedCollections> executorsLeftBehind = new ArrayList<>();
	private final List<Thread> dailyCollectionsLeftBehind = new ArrayList<>();
	private ApplicationContext context;
	private EmbeddedServer server;
	private boolean asDeployed;
	private int collectionsRun;
	private Thread dailyCollection;
	private AtomicReference<Throwable> dailyCollectionFailure;

	public RunningService(GameProtocols protocols, GameStock stock, ScenarioTime time, LedgerFaults faults, ScenarioDatabase database, ServiceLog log, OperatorSettings settings,
			ScenarioPasswords passwords, CollectionStall stall) {
		this.protocols = protocols;
		this.stock = stock;
		this.time = time;
		this.faults = faults;
		this.database = database;
		this.log = log;
		this.settings = settings;
		this.passwords = passwords;
		this.stall = stall;
	}

	public void start() {
		OwnThread.run(() -> startHere(builder().environments(TEST_ENVIRONMENT, AcceptanceEnvironment.NAME)));
	}

	public void restart() {
		Map<String, Object> onTheSamePort = new HashMap<>(ACCEPTANCE_PROPERTIES);
		onTheSamePort.put(SERVER_PORT, port());
		stop();
		if (asDeployed) {
			startOnceThePortIsFree(() -> deployed(onTheSamePort));
		} else {
			startOnceThePortIsFree(() -> builder(onTheSamePort).environments(TEST_ENVIRONMENT, AcceptanceEnvironment.NAME));
		}
	}

	public void restartLeavingTheRunningCollectionsBehind() {
		executorsLeftBehind.add(context.getBean(TrackedCollections.class));
		if (dailyCollection != null) {
			dailyCollectionsLeftBehind.add(dailyCollection);
			dailyCollection = null;
		}
		restart();
	}

	public void awaitTheCollectionsLeftBehind() {
		for (Thread daily : dailyCollectionsLeftBehind) {
			joinTheEndOf(daily);
		}
		for (TrackedCollections executor : executorsLeftBehind) {
			executor.awaitEnded();
		}
		dailyCollectionsLeftBehind.clear();
		executorsLeftBehind.clear();
	}

	private static void joinTheEndOf(Thread daily) {
		try {
			daily.join();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while a daily collection left behind ended", e);
		}
	}

	private void startOnceThePortIsFree(Supplier<ApplicationContextBuilder> builder) {
		Instant giveUp = Instant.now().plus(PORT_WAIT);
		while (true) {
			try {
				OwnThread.run(() -> startHere(builder.get()));
				return;
			} catch (ServerStartupException portStillHeld) {
				stop();
				if (Instant.now().isAfter(giveUp)) {
					throw portStillHeld;
				}
				silentThrow(() -> Thread.sleep(PORT_RETRY.toMillis()));
			}
		}
	}

	public Optional<RuntimeException> restartAsDeployed() {
		stop();
		asDeployed = true;
		try {
			OwnThread.run(() -> startHere(deployed()));
			return Optional.empty();
		} catch (RuntimeException refused) {
			stop();
			return Optional.of(refused);
		}
	}

	public void runAsDeployed() {
		if (!asDeployed) {
			restartAsDeployed().ifPresent(refused -> {
				throw refused;
			});
		}
	}

	private ApplicationContextBuilder deployed() {
		return deployed(ACCEPTANCE_PROPERTIES);
	}

	private ApplicationContextBuilder deployed(Map<String, Object> base) {
		Map<String, Object> properties = new HashMap<>(base);
		properties.putAll(settings.properties());
		return builder(base)
				.environments(AcceptanceEnvironment.NAME)
				.environmentPropertySource(false)
				.properties(properties)
				.propertySources(PropertySource
						.of(OPERATOR_ENVIRONMENT, settings.environment(), PropertySource.PropertyConvention.ENVIRONMENT_VARIABLE, PropertySource.Origin.of(OPERATOR_ENVIRONMENT)));
	}

	private ApplicationContextBuilder builder() {
		return builder(ACCEPTANCE_PROPERTIES);
	}

	private ApplicationContextBuilder builder(Map<String, Object> properties) {
		return ApplicationContext.builder().deduceEnvironment(false).properties(properties).singletons(protocols, stock, time, faults, database, log, settings, passwords, stall);
	}

	private void startHere(ApplicationContextBuilder builder) {
		server = null;
		context = builder.build();
		context.start();
		server = context.getBean(EmbeddedServer.class).start();
	}

	public void stop() {
		if (context != null && context.isRunning()) {
			OwnThread.run(context::close);
		}
	}

	public boolean isRunning() {
		return context != null && context.isRunning() && server != null && server.isRunning();
	}

	public int runTheDailyCollection() {
		ManualTaskScheduler scheduler = context.getBean(ManualTaskScheduler.class);
		collectionsRun++;
		return OwnThread.call(() -> faults.duringCollection(scheduler::runRepeatingJobs));
	}

	public void startTheDailyCollectionInTheBackground() {
		ManualTaskScheduler scheduler = context.getBean(ManualTaskScheduler.class);
		collectionsRun++;
		AtomicReference<Throwable> failure = new AtomicReference<>();
		dailyCollectionFailure = failure;
		dailyCollection = Thread.ofPlatform().start(() -> {
			try {
				faults.duringCollection(scheduler::runRepeatingJobs);
			} catch (RuntimeException | Error e) {
				failure.set(e);
			} finally {
				stall.collectionEnded();
			}
		});
	}

	public void awaitTheDailyCollectionInTheBackground() {
		if (dailyCollection == null) {
			return;
		}
		try {
			dailyCollection.join();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while the daily collection ran", e);
		}
		dailyCollection = null;
		Throwable failure = dailyCollectionFailure.get();
		if (failure instanceof RuntimeException runtimeFailure) {
			throw runtimeFailure;
		}
		if (failure instanceof Error error) {
			throw error;
		}
	}

	public void awaitTheCollectionsEnded() {
		if (isRunning()) {
			awaitTheCollectionsStartedByHand();
			awaitTheDailyCollectionInTheBackground();
		}
	}

	public void awaitTheCollectionsStartedByHand() {
		context.getBean(TrackedCollections.class).awaitFinished();
	}

	public void storeWhatTheGameProtocolsShow() {
		OwnThread.run(context.getBean(EvergoreDataExtractor.class)::loadData);
	}

	public void storeInTheStorageLedger(List<String> protocolLines) {
		List<StorageEntry> entries = context
				.getBean(EntityParser.class)
				.parse(protocolLines)
				.stream()
				.flatMap(entry -> entry.items().stream().map(item -> new StorageEntry(entry.date(), entry.avatar(), item.quantity(), item.name(), item.quality(), entry.type())))
				.toList();
		OwnThread.run(() -> context.getBean(StorageRepository.class).add(entries));
	}

	public void storeTheStockReading(StockReading reading) {
		OwnThread.run(() -> context.getBean(StockReadings.class).keep(reading));
	}

	public void storeTheChosenPassword(String avatar, String password) {
		String nameKey = new LoginName(avatar).key();
		AccountRepository accounts = context.getBean(AccountRepository.class);
		PasswordHasher hasher = context.getBean(PasswordHasher.class);

		assertThat(accounts.findByNameKey(nameKey)).as("the account of %s", avatar).isPresent();
		OwnThread.run(() -> accounts.replacePassword(nameKey, hasher.hash(password), PasswordState.CHOSEN));
	}

	public void awaitTheUsageWritten() {
		OwnThread.run(context.getBean(UsageRecordQueue.class)::awaitWritten);
	}

	public int collectionsRun() {
		return collectionsRun;
	}

	public int port() {
		return server.getPort();
	}
}
