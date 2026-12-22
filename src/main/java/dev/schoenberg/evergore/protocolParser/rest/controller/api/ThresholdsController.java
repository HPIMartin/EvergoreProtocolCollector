package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.util.Optional;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Consumes;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.annotation.Put;

import dev.schoenberg.evergore.protocolParser.application.ChoiceOutcome;
import dev.schoenberg.evergore.protocolParser.application.ManageRestockThresholds;
import dev.schoenberg.evergore.protocolParser.application.ThresholdOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageChoice;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.Refusal;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.ShownRequest;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.ThresholdRequest;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.ThresholdsWire;

import static io.micronaut.http.MediaType.APPLICATION_JSON;

@Controller(ThresholdsController.PATH)
public class ThresholdsController {
	public static final String PATH = "/api/v1/thresholds";

	private final ManageRestockThresholds thresholds;

	public ThresholdsController(ManageRestockThresholds thresholds) {
		this.thresholds = thresholds;
	}

	@Get
	@Produces(APPLICATION_JSON)
	public ThresholdsWire thresholds() {
		return ThresholdsWire.of(thresholds.offer());
	}

	@Put
	@Consumes(APPLICATION_JSON)
	@Produces(APPLICATION_JSON)
	public HttpResponse<?> set(@Body @Nullable ThresholdRequest body) {
		Optional<StockItem> item = body == null ? Optional.empty() : body.stockItem();
		if (item.isEmpty()) {
			return HttpResponse.badRequest();
		}
		if (body.removes()) {
			return answerTo(thresholds.remove(item.get()));
		}
		Optional<Integer> threshold = body.wholeThreshold();
		if (threshold.isEmpty()) {
			return HttpResponse.badRequest(Refusal.NOT_A_THRESHOLD);
		}
		return answerTo(thresholds.set(new RestockThreshold(item.get(), threshold.get())));
	}

	@Put("/shown")
	@Consumes(APPLICATION_JSON)
	@Produces(APPLICATION_JSON)
	public HttpResponse<?> choose(@Body @Nullable ShownRequest body) {
		Optional<StockPageChoice> choice = body == null ? Optional.empty() : body.choice();
		if (choice.isEmpty()) {
			return HttpResponse.badRequest();
		}
		return thresholds.choose(choice.get()) == ChoiceOutcome.TAKEN ? HttpResponse.noContent() : HttpResponse.badRequest(Refusal.ITEM_NOT_IN_STOCK);
	}

	private static HttpResponse<?> answerTo(ThresholdOutcome outcome) {
		return outcome == ThresholdOutcome.TAKEN ? HttpResponse.noContent() : HttpResponse.badRequest(Refusal.ITEM_NOT_OFFERED);
	}
}
