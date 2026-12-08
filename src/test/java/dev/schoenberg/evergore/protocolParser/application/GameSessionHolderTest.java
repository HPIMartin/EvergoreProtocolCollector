package dev.schoenberg.evergore.protocolParser.application;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessionFailed;
import dev.schoenberg.evergore.protocolParser.dataExtraction.RecordingGameSession;

import static org.assertj.core.api.Assertions.assertThat;

class GameSessionHolderTest {
	private final LoggerSpy logger = new LoggerSpy();
	private final AtomicInteger opened = new AtomicInteger();
	private RecordingGameSession session;
	private RuntimeException openFailure;
	private GameSessionHolder tested;

	@BeforeEach
	void setup() {
		session = new RecordingGameSession();
		tested = new GameSessionHolder(() -> {
			opened.incrementAndGet();
			if (openFailure != null) {
				throw openFailure;
			}
			return session;
		}, logger);
	}

	@Test
	void holdsNoSessionBeforeOneIsOpened() {
		Optional<GameSession> current = tested.current();

		assertThat(current).isEmpty();
		assertThat(opened).hasValue(0);
	}

	@Test
	void handsOutTheSessionItOpened() {
		tested.open();

		Optional<GameSession> current = tested.current();

		assertThat(current).containsSame(session);
		assertThat(opened).hasValue(1);
	}

	@Test
	void holdsNoSessionWhenItCouldNotBeOpenedAndSaysWhyOnOneQuotedLine() {
		openFailure = new GameSessionFailed("\"Login refused\\u000aINFO forged line\"");

		tested.open();

		Optional<GameSession> current = tested.current();
		assertThat(current).isEmpty();
		assertThat(logger.warnMessages())
				.containsExactly("No game session was opened, so the protocols are not read and the stock reading signs in on its own: \"Login refused\\u000aINFO forged line\"");
	}

	@Test
	void closesTheSessionItHoldsOnceAndHoldsNoneAfterwards() {
		tested.open();

		tested.close();

		Optional<GameSession> current = tested.current();
		assertThat(session.closed()).isEqualTo(1);
		assertThat(current).isEmpty();
	}

	@Test
	void closesNothingWhenNoSessionWasOpened() {
		openFailure = new GameSessionFailed("\"refused\"");
		tested.open();

		tested.close();

		assertThat(session.closed()).isZero();
		assertThat(logger.errorMessages()).isEmpty();
	}

	@Test
	void closesASessionOnlyOnceHoweverOftenItIsAskedTo() {
		tested.open();

		tested.close();
		tested.close();

		assertThat(session.closed()).isEqualTo(1);
	}

	@Test
	void logsAFailedCloseAndHoldsNoSessionAfterwards() {
		RuntimeException closeFailure = new RuntimeException("quit failed");
		session.failingToClose(closeFailure);
		tested.open();

		tested.close();

		Optional<GameSession> current = tested.current();
		assertThat(current).isEmpty();
		assertThat(logger.errorMessages()).containsExactly("Failed to close the game session");
		assertThat(logger.errorThrowables()).containsExactly(closeFailure);
	}

	@Test
	void closesTheSessionItStillHoldsBeforeItOpensAnother() {
		tested.open();
		RecordingGameSession first = session;
		RecordingGameSession second = new RecordingGameSession();
		session = second;

		tested.open();

		Optional<GameSession> current = tested.current();
		assertThat(first.closed()).isEqualTo(1);
		assertThat(second.closed()).isZero();
		assertThat(current).containsSame(second);
	}

	@Test
	void opensAFreshSessionAfterTheOldOneWasClosed() {
		tested.open();
		tested.close();
		RecordingGameSession fresh = new RecordingGameSession();
		session = fresh;

		tested.open();

		Optional<GameSession> current = tested.current();
		assertThat(current).containsSame(fresh);
	}
}
