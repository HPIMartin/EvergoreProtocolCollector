package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Produces;

import dev.schoenberg.evergore.protocolParser.application.ReadRestockWarnings;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.RestockWarningsWire;

import static io.micronaut.http.MediaType.APPLICATION_JSON;

@Controller(StockWarningsController.PATH)
public class StockWarningsController {
	public static final String PATH = StockController.PATH + "/warnings";

	private final ReadRestockWarnings warnings;

	public StockWarningsController(ReadRestockWarnings warnings) {
		this.warnings = warnings;
	}

	@Get
	@Produces(APPLICATION_JSON)
	public RestockWarningsWire warnings() {
		return RestockWarningsWire.of(warnings.ofTheNewestStock());
	}
}
