package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Optional;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.http.exceptions.HttpStatusException;

import dev.schoenberg.evergore.protocolParser.application.LastRunStatus;
import dev.schoenberg.evergore.protocolParser.application.StockPageChoices;
import dev.schoenberg.evergore.protocolParser.application.StockReadings;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageShowing;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;
import dev.schoenberg.evergore.protocolParser.exceptions.NoElementFound;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.StockFailureWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.StockMomentsWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.StockWire;

import static io.micronaut.http.HttpStatus.BAD_REQUEST;
import static io.micronaut.http.MediaType.APPLICATION_JSON;

@Controller(StockController.PATH)
public class StockController {
	public static final String PATH = "/api/v1/stock";
	private static final Instant EARLIEST_MOMENT = Instant.ofEpochMilli(Long.MIN_VALUE);
	private static final Instant LATEST_MOMENT = Instant.ofEpochMilli(Long.MAX_VALUE);

	private final StockReadings readings;
	private final LastRunStatus lastRunStatus;
	private final StockPageChoices choices;

	public StockController(StockReadings readings, LastRunStatus lastRunStatus, StockPageChoices choices) {
		this.readings = readings;
		this.lastRunStatus = lastRunStatus;
		this.choices = choices;
	}

	@Get
	@Produces(APPLICATION_JSON)
	public StockWire stock(@QueryValue("at") Optional<String> at) {
		Optional<StockReading> found = at.map(this::startedAt).orElseGet(readings::newest);
		StockPageShowing showing = StockPageShowing.of(choices.all());
		return found.map(reading -> StockWire.of(reading, showing)).orElseThrow(() -> new NoElementFound("the stock asked for"));
	}

	@Get("/moments")
	@Produces(APPLICATION_JSON)
	public StockMomentsWire moments() {
		return new StockMomentsWire(readings.moments());
	}

	@Get("/last-failure")
	@Produces(APPLICATION_JSON)
	public StockFailureWire lastFailure() {
		return new StockFailureWire(lastRunStatus.snapshot().lastStockReadingFailure().orElse(null));
	}

	private Optional<StockReading> startedAt(String moment) {
		Instant started = instantOf(moment);
		return readings.at(started).filter(reading -> reading.readAt().equals(started));
	}

	private static Instant instantOf(String moment) {
		try {
			Instant parsed = Instant.parse(moment);
			if (parsed.isBefore(EARLIEST_MOMENT) || parsed.isAfter(LATEST_MOMENT)) {
				throw momentCannotBeRead();
			}
			return parsed;
		} catch (DateTimeParseException e) {
			throw momentCannotBeRead();
		}
	}

	private static HttpStatusException momentCannotBeRead() {
		return new HttpStatusException(BAD_REQUEST, "The moment cannot be read");
	}
}
