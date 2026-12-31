package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Supplier;

import org.openqa.selenium.WebDriver;
import org.openqa.selenium.bidi.module.Script;
import org.openqa.selenium.bidi.script.EvaluateResult;
import org.openqa.selenium.bidi.script.EvaluateResultSuccess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

public class ShiftedClock {
	private static final Duration CLOCK_TOLERANCE = Duration.ofMinutes(1);
	private static final String SHIFTED_CLOCK = "() => { const shift = %d - Date.now(); const RealDate = Date;"
			+ " class ScenarioDate extends RealDate { constructor(...parts) { if (parts.length === 0) { super(RealDate.now() + shift) } else { super(...parts) } }"
			+ " static now() { return RealDate.now() + shift } } globalThis.Date = ScenarioDate }";

	private final Supplier<WebDriver> openedDriver;
	private Instant clock;
	private String clockScript;

	ShiftedClock(Supplier<WebDriver> openedDriver) {
		this.openedDriver = openedDriver;
	}

	public void reads(Instant instant) {
		clock = instant;
		if (openedDriver.get() != null) {
			forget();
			shift();
		}
	}

	void shiftIfRead() {
		if (clock != null) {
			shift();
		}
	}

	void forget() {
		if (clockScript != null) {
			scripts().removePreloadScript(clockScript);
			clockScript = null;
		}
	}

	void assertIsShown() {
		if (clock == null) {
			return;
		}
		EvaluateResult evaluated = scripts().evaluateFunctionInBrowsingContext(openedDriver.get().getWindowHandle(), "Date.now()", false, Optional.empty());
		long browserNow = numberIn(evaluated).orElseThrow(() -> new AssertionError("The browser answered no number for Date.now(): " + evaluated.getResultType()));

		assertThat(browserNow).as("the member's browser reads the scenario's clock").isCloseTo(clock.toEpochMilli(), within(CLOCK_TOLERANCE.toMillis()));
	}

	private void shift() {
		clockScript = scripts().addPreloadScript(SHIFTED_CLOCK.formatted(clock.toEpochMilli()));
	}

	private Script scripts() {
		return new Script(openedDriver.get());
	}

	private static Optional<Long> numberIn(EvaluateResult evaluated) {
		return evaluated instanceof EvaluateResultSuccess success ? success.getResult().getValue().map(ShiftedClock::asNumber) : Optional.empty();
	}

	private static Long asNumber(Object value) {
		return value instanceof Number now ? now.longValue() : null;
	}
}
