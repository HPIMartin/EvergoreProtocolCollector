package dev.schoenberg.evergore.protocolParser.database.account;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.application.CreateAccounts;
import dev.schoenberg.evergore.protocolParser.application.PasswordGenerator;
import dev.schoenberg.evergore.protocolParser.application.PasswordHasher;
import dev.schoenberg.evergore.protocolParser.businessLogic.KnownAvatars;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Account;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepositoryStub;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepositoryStub;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

class AccountCreationOnTheDatabaseTest {
	private static final String FRESH_DB_PATH = "build/tmp/test/accountCreationOnTheDatabaseTest.sqlite";

	private final BankRepositoryStub bankRepo = new BankRepositoryStub();
	private final LoggerSpy logger = new LoggerSpy();
	private SqliteDatabase database;
	private AccountDatabaseRepository accounts;
	private CreateAccounts tested;

	@BeforeEach
	void openAFreshDatabase() {
		silentThrow(() -> Files.deleteIfExists(Paths.get(FRESH_DB_PATH)));
		database = SqliteDatabase.open(new Configuration() {
			@Override
			public String getDatabasePath() {
				return FRESH_DB_PATH;
			}
		}, () -> {}, new LoggerSpy());
		accounts = new AccountDatabaseRepository(database);
		PasswordGenerator generator = () -> "Generated-1!";
		PasswordHasher hasher = new PasswordHasher() {
			@Override
			public String hash(String password) {
				return "hashed:" + password;
			}

			@Override
			public boolean verify(String password, String encoded) {
				return encoded.equals(hash(password));
			}
		};
		tested = new CreateAccounts(new KnownAvatars(bankRepo, new StorageRepositoryStub()), accounts, generator, hasher, logger);
	}

	@AfterEach
	void closeTheDatabase() {
		database.close();
	}

	@Test
	void givesAnAvatarWhoseNameHoldsANulCharacterAnAccountFoundByItsKeyAndKeepsTheAccountOfTheNameWithoutIt() {
		bankRepo.seedAvatars(List.of("Aurora", "Aurora\0"));

		tested.forEveryKnownAvatar();

		Optional<String> withTheNul = accounts.findByNameKey("aurora\0").map(Account::avatar);
		Optional<String> withoutIt = accounts.findByNameKey("aurora").map(Account::avatar);
		assertThat(withTheNul).contains("Aurora\0");
		assertThat(withoutIt).contains("Aurora");
		assertThat(logger.errorMessages()).isEmpty();
	}
}
