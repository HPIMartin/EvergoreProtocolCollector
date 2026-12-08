package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Produces;

import dev.schoenberg.evergore.protocolParser.application.StockReadings;
import dev.schoenberg.evergore.protocolParser.exceptions.NoElementFound;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.StockMomentsWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.StockWire;

import static io.micronaut.http.MediaType.APPLICATION_JSON;

@Controller(StockController.PATH)
public class StockController {
	public static final String PATH = "/api/v1/stock";

	private final StockReadings readings;

	public StockController(StockReadings readings) {
		this.readings = readings;
	}

	@Get
	@Produces(APPLICATION_JSON)
	public StockWire newest() {
		return readings.newest().map(StockWire::of).orElseThrow(() -> new NoElementFound("the newest stock"));
	}

	@Get("/moments")
	@Produces(APPLICATION_JSON)
	public StockMomentsWire moments() {
		return new StockMomentsWire(readings.moments());
	}
}
