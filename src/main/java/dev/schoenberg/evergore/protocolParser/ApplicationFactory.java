package dev.schoenberg.evergore.protocolParser;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

import jakarta.inject.Named;
import jakarta.inject.Singleton;

import io.micronaut.context.annotation.Bean;
import io.micronaut.context.annotation.Factory;
import org.openqa.selenium.support.ui.Sleeper;

import dev.schoenberg.evergore.protocolParser.application.AccountRepository;
import dev.schoenberg.evergore.protocolParser.application.AdminKey;
import dev.schoenberg.evergore.protocolParser.application.AtomicWrite;
import dev.schoenberg.evergore.protocolParser.application.ChangePassword;
import dev.schoenberg.evergore.protocolParser.application.ChangeRole;
import dev.schoenberg.evergore.protocolParser.application.ChooseNewPassword;
import dev.schoenberg.evergore.protocolParser.application.CollectionHistory;
import dev.schoenberg.evergore.protocolParser.application.Collections;
import dev.schoenberg.evergore.protocolParser.application.CreateAccounts;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataEvaluator;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.application.GameSessionHolder;
import dev.schoenberg.evergore.protocolParser.application.GuildCollection;
import dev.schoenberg.evergore.protocolParser.application.GuildStockReading;
import dev.schoenberg.evergore.protocolParser.application.LastCollections;
import dev.schoenberg.evergore.protocolParser.application.LastRunStatus;
import dev.schoenberg.evergore.protocolParser.application.ListAccounts;
import dev.schoenberg.evergore.protocolParser.application.LogIn;
import dev.schoenberg.evergore.protocolParser.application.LogOut;
import dev.schoenberg.evergore.protocolParser.application.LoginGenerations;
import dev.schoenberg.evergore.protocolParser.application.LoginStart;
import dev.schoenberg.evergore.protocolParser.application.LostUsageRecords;
import dev.schoenberg.evergore.protocolParser.application.ManageRestockThresholds;
import dev.schoenberg.evergore.protocolParser.application.PasswordCheck;
import dev.schoenberg.evergore.protocolParser.application.PasswordGenerator;
import dev.schoenberg.evergore.protocolParser.application.PasswordHasher;
import dev.schoenberg.evergore.protocolParser.application.ReadRestockWarnings;
import dev.schoenberg.evergore.protocolParser.application.ResetPassword;
import dev.schoenberg.evergore.protocolParser.application.RestingAccounts;
import dev.schoenberg.evergore.protocolParser.application.RestockThresholds;
import dev.schoenberg.evergore.protocolParser.application.ShownBlueprintMovements;
import dev.schoenberg.evergore.protocolParser.application.SignedLogins;
import dev.schoenberg.evergore.protocolParser.application.StockPageChoices;
import dev.schoenberg.evergore.protocolParser.application.StockReadings;
import dev.schoenberg.evergore.protocolParser.application.ThreadEnd;
import dev.schoenberg.evergore.protocolParser.application.UsageFigures;
import dev.schoenberg.evergore.protocolParser.application.UsageNotice;
import dev.schoenberg.evergore.protocolParser.application.UsageRecordQueue;
import dev.schoenberg.evergore.protocolParser.application.UsageRecordReader;
import dev.schoenberg.evergore.protocolParser.application.UsageRecordRepository;
import dev.schoenberg.evergore.protocolParser.application.UsageRecording;
import dev.schoenberg.evergore.protocolParser.application.UsageReports;
import dev.schoenberg.evergore.protocolParser.application.UsageWriting;
import dev.schoenberg.evergore.protocolParser.application.ValidLogins;
import dev.schoenberg.evergore.protocolParser.businessLogic.Constants;
import dev.schoenberg.evergore.protocolParser.businessLogic.KnownAvatars;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.PasswordRule;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.contribution.AvatarContributions;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepository;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessions;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PageSource;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPageSource;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.EntityParser;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.EntryFactory;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.GildenkassePageReader;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.StockPageReader;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.database.SqliteAtomicWrite;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;
import dev.schoenberg.evergore.protocolParser.database.account.AccountDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.bank.BankDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.collection.CollectionHistoryDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.metaInformation.MetaInformationDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.stock.RestockThresholdDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.stock.StockPageChoiceDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.stock.StockReadingDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.storage.ShownBlueprintMovementDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.storage.StorageDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.usage.UsageRecordDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.helper.concurrent.CollectionThreads;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;
import dev.schoenberg.evergore.protocolParser.helper.config.PasswordHashConfiguration;
import dev.schoenberg.evergore.protocolParser.helper.config.UsageWritingConfiguration;
import dev.schoenberg.evergore.protocolParser.helper.fileLoader.AlternativeFileLoaderWrapper;
import dev.schoenberg.evergore.protocolParser.helper.fileLoader.DiscFileLoader;
import dev.schoenberg.evergore.protocolParser.helper.fileLoader.ResourceFileLoader;
import dev.schoenberg.evergore.protocolParser.helper.security.Argon2idPasswordHasher;
import dev.schoenberg.evergore.protocolParser.helper.security.JwtLogins;
import dev.schoenberg.evergore.protocolParser.helper.security.RandomPasswordGenerator;
import dev.schoenberg.evergore.protocolParser.helper.selenium.FileLoader;

@Factory
public class ApplicationFactory {
	private static final String USAGE_WRITER = "usage-writer";
	private static final String COLLECTION_EXECUTOR = "collections";

	@Singleton
	public FileLoader fileLoader(Configuration config, Logger logger) {
		return new AlternativeFileLoaderWrapper(new DiscFileLoader(config), new ResourceFileLoader(), logger);
	}

	@Singleton
	public EvergoreDataExtractor evergoreDataExtractor(PageSource pageSource, BankRepository bankRepo, StorageRepository storageRepo, ShownBlueprintMovements shownMovements,
			AtomicWrite atomicWrite, EntityParser parser, GameSessionHolder sessions) {
		return new EvergoreDataExtractor(pageSource, bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);
	}

	@Singleton
	public EntityParser entityParser(Logger logger) {
		return new EntityParser(new EntryFactory(logger));
	}

	@Singleton
	public KnownAvatars knownAvatars(BankRepository bankRepo, StorageRepository storageRepo) {
		return new KnownAvatars(bankRepo, storageRepo);
	}

	@Singleton
	public AvatarContributions avatarContributions(KnownAvatars knownAvatars, MetaInformationRepository metaRepo, BankRepository bankRepo, StorageRepository storageRepo) {
		return new AvatarContributions(knownAvatars, metaRepo, bankRepo, storageRepo);
	}

	@Singleton
	public EvergoreDataEvaluator evergoreDataEvaluator(MetaInformationRepository metaRepo, StorageRepository storageRepo, BankRepository bankRepo, KnownAvatars knownAvatars,
			ShownBlueprintMovements shownMovements, Clock clock, Logger logger) {
		return new EvergoreDataEvaluator(metaRepo, storageRepo, bankRepo, knownAvatars, shownMovements, clock, logger);
	}

	@Singleton
	public GuildCollection guildCollection(EvergoreDataExtractor dataExtractor, EvergoreDataEvaluator evaluation, CreateAccounts createAccounts, PostCollectionHook hook,
			GameSessionHolder session, GuildStockReading stockReading, LastRunStatus lastRunStatus, Clock clock, Logger logger) {
		return new GuildCollection(dataExtractor, evaluation, createAccounts, hook, session, stockReading, lastRunStatus, clock, logger);
	}

	@Singleton
	public GameSessionHolder gameSessionHolder(GameSessions sessions, Logger logger) {
		return new GameSessionHolder(sessions, logger);
	}

	@Singleton
	public GuildStockReading guildStockReading(StockPageSource source, GameSessionHolder session, StockReadings readings, LastRunStatus lastRunStatus, Clock clock, Logger logger) {
		return new GuildStockReading(source, session, new StockPageReader(), new GildenkassePageReader(), readings, lastRunStatus, clock, logger);
	}

	@Singleton
	public Collections collections(GuildCollection collection, @Named(COLLECTION_EXECUTOR) ExecutorService executor, Clock clock, CollectionHistory history, Logger logger) {
		return new Collections(collection, executor, clock, history, logger);
	}

	@Singleton
	@Named(COLLECTION_EXECUTOR)
	@Bean(preDestroy = "shutdown")
	public ExecutorService collectionExecutor() {
		return Executors.newSingleThreadExecutor(new CollectionThreads());
	}

	@Singleton
	public LastCollections lastCollections(CollectionHistory history, Collections collections) {
		return new LastCollections(history, collections);
	}

	@Singleton
	public LastRunStatus lastRunStatus(CollectionHistory history, Logger logger) {
		return LastRunStatus.startedFrom(history, logger);
	}

	@Singleton
	@Bean(preDestroy = "close")
	public SqliteDatabase sqliteDatabase(Configuration config, PreDatabaseConnectionHook hook, Logger logger) {
		return SqliteDatabase.open(config, hook, logger);
	}

	@Singleton
	public SqliteAtomicWrite sqliteAtomicWrite(SqliteDatabase database) {
		return new SqliteAtomicWrite(database);
	}

	@Singleton
	public BankDatabaseRepository bankDatabaseRepository(SqliteDatabase database) {
		return new BankDatabaseRepository(database);
	}

	@Singleton
	public StorageDatabaseRepository storageDatabaseRepository(SqliteDatabase database) {
		return new StorageDatabaseRepository(database);
	}

	@Singleton
	public ShownBlueprintMovementDatabaseRepository shownBlueprintMovementDatabaseRepository(SqliteDatabase database) {
		return new ShownBlueprintMovementDatabaseRepository(database, new MetaInformationDatabaseRepository(database));
	}

	@Singleton
	public StockReadingDatabaseRepository stockReadingDatabaseRepository(SqliteDatabase database) {
		return new StockReadingDatabaseRepository(database);
	}

	@Singleton
	public RestockThresholdDatabaseRepository restockThresholdDatabaseRepository(SqliteDatabase database) {
		return new RestockThresholdDatabaseRepository(database);
	}

	@Singleton
	public StockPageChoiceDatabaseRepository stockPageChoiceDatabaseRepository(SqliteDatabase database) {
		return new StockPageChoiceDatabaseRepository(database);
	}

	@Singleton
	public CollectionHistoryDatabaseRepository collectionHistoryDatabaseRepository(SqliteDatabase database) {
		return new CollectionHistoryDatabaseRepository(database);
	}

	@Singleton
	public ManageRestockThresholds manageRestockThresholds(StockReadings readings, RestockThresholds thresholds, StockPageChoices choices) {
		return new ManageRestockThresholds(readings, thresholds, choices);
	}

	@Singleton
	public ReadRestockWarnings readRestockWarnings(StockReadings readings, RestockThresholds thresholds) {
		return new ReadRestockWarnings(readings, thresholds);
	}

	@Singleton
	public MetaInformationDatabaseRepository metaInformationDatabaseRepository(SqliteDatabase database) {
		return new MetaInformationDatabaseRepository(database);
	}

	@Singleton
	public AccountDatabaseRepository accountDatabaseRepository(SqliteDatabase database) {
		return new AccountDatabaseRepository(database);
	}

	@Singleton
	public UsageRecordDatabaseRepository usageRecordDatabaseRepository(SqliteDatabase database) {
		return new UsageRecordDatabaseRepository(database);
	}

	@Singleton
	@Named(USAGE_WRITER)
	public ThreadFactory usageWriterThreads() {
		return Thread.ofPlatform().name(USAGE_WRITER).factory();
	}

	@Singleton
	public ThreadEnd threadEnd() {
		return Thread::join;
	}

	@Singleton
	@Bean(preDestroy = "close")
	public UsageRecordQueue usageRecordQueue(UsageRecordRepository repository, UsageWritingConfiguration configuration, @Named(USAGE_WRITER) ThreadFactory threads,
			ThreadEnd threadEnd, Logger logger) {
		UsageWriting writing = new UsageWriting(configuration.capacity(), configuration.batchSize(), configuration.closeBound());
		return UsageRecordQueue.start(repository, writing, threads, threadEnd, logger);
	}

	@Singleton
	public PasswordHasher passwordHasher(PasswordHashConfiguration configuration) {
		return new Argon2idPasswordHasher(configuration, new SecureRandom());
	}

	@Singleton
	public PasswordGenerator passwordGenerator() {
		return new RandomPasswordGenerator(new SecureRandom());
	}

	@Singleton
	public SignedLogins signedLogins(Clock clock) {
		return JwtLogins.withARandomKey(new SecureRandom(), clock);
	}

	@Singleton
	public CreateAccounts createAccounts(KnownAvatars knownAvatars, AccountRepository accounts, PasswordGenerator passwordGenerator, PasswordHasher passwordHasher, Logger logger) {
		return new CreateAccounts(knownAvatars, accounts, passwordGenerator, passwordHasher, logger);
	}

	@Singleton
	public LoginGenerations loginGenerations() {
		return new LoginGenerations();
	}

	@Singleton
	public LogOut logOut(Clock clock, UsageRecording usage) {
		return new LogOut(clock, usage);
	}

	@Singleton
	public ValidLogins validLogins(SignedLogins signedLogins, LoginGenerations generations, LogOut logOut) {
		return new ValidLogins(signedLogins, generations, logOut);
	}

	@Singleton
	public PasswordCheck passwordCheck(AccountRepository accounts, PasswordHasher passwordHasher, PasswordGenerator passwordGenerator) {
		return new PasswordCheck(accounts, passwordHasher, passwordHasher.hash(passwordGenerator.generate()));
	}

	@Singleton
	public LoginStart loginStart(AccountRepository accounts, SignedLogins signedLogins, LoginGenerations generations, Clock clock, UsageRecording usage) {
		return new LoginStart(accounts, signedLogins, generations, clock, usage);
	}

	@Singleton
	public RestingAccounts restingAccounts(BankRepository bankRepository, StorageRepository storageRepository) {
		return new RestingAccounts(bankRepository, storageRepository);
	}

	@Singleton
	public ListAccounts listAccounts(AccountRepository accounts, RestingAccounts restingAccounts) {
		return new ListAccounts(accounts, restingAccounts);
	}

	@Singleton
	public UsageFigures usageFigures(AccountRepository accounts, UsageRecordReader records, LostUsageRecords lost, Clock clock) {
		return new UsageFigures(accounts, records, lost, clock);
	}

	@Singleton
	public UsageReports usageReports(AccountRepository accounts, UsageRecording usage, Clock clock) {
		return new UsageReports(accounts, usage, clock);
	}

	@Singleton
	public UsageNotice usageNotice(UsageRecordReader reader, UsageRecordRepository repository, Clock clock) {
		return new UsageNotice(reader, repository, clock);
	}

	@Singleton
	public LogIn logIn(PasswordCheck passwordCheck, LoginStart loginStart, AdminKey adminKey, RestingAccounts restingAccounts) {
		return new LogIn(passwordCheck, loginStart, adminKey, restingAccounts);
	}

	@Singleton
	public AdminKey adminKey() {
		return AdminKey.drawn(new SecureRandom());
	}

	@Singleton
	public ChooseNewPassword chooseNewPassword(PasswordCheck passwordCheck, AccountRepository accounts, PasswordHasher passwordHasher, LoginStart loginStart,
			RestingAccounts restingAccounts) {
		return new ChooseNewPassword(passwordCheck, accounts, passwordHasher, new PasswordRule(), loginStart, restingAccounts);
	}

	@Singleton
	public ChangePassword changePassword(PasswordCheck passwordCheck, AccountRepository accounts, PasswordHasher passwordHasher, LoginGenerations generations,
			SignedLogins signedLogins) {
		return new ChangePassword(passwordCheck, accounts, passwordHasher, new PasswordRule(), generations, signedLogins);
	}

	@Singleton
	public ResetPassword resetPassword(AccountRepository accounts, PasswordGenerator passwordGenerator, PasswordHasher passwordHasher, LoginGenerations generations) {
		return new ResetPassword(accounts, passwordGenerator, passwordHasher, generations);
	}

	@Singleton
	public ChangeRole changeRole(AccountRepository accounts, LoginGenerations generations, Logger logger) {
		return new ChangeRole(accounts, generations, logger);
	}

	@Singleton
	public PreDatabaseConnectionHook preDatabaseConnectionHook() {
		return () -> {};
	}

	@Singleton
	public PostCollectionHook postCollectionHook() {
		return () -> {};
	}

	@Singleton
	public Clock clock() {
		return Clock.system(Constants.APP_ZONE);
	}

	@Singleton
	public Sleeper sleeper() {
		return Sleeper.SYSTEM_SLEEPER;
	}
}
