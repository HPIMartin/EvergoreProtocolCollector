package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;

import dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocols;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock.Row;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

public class StockSteps {
	private final GameStock stock;
	private final GameProtocols protocols;

	public StockSteps(GameStock stock, GameProtocols protocols) {
		this.stock = stock;
		this.protocols = protocols;
	}

	@Given("(after that collection )the game's {stockStorage} holds:")
	public void theGameStorageHolds(Storage storage, DataTable rows) {
		stock.holds(storage, rows.asMaps().stream().map(StockSteps::rowOf).toList());
	}

	@Given("(after that collection )the game's {stockStorage} holds nothing")
	public void theGameStorageHoldsNothing(Storage storage) {
		stock.holds(storage, List.of());
	}

	@Given("(after that collection )the game's Gildenkasse holds {int} Gold")
	public void theGameGildenkasseHolds(int gold) {
		stock.gildenkasseHolds(gold);
	}

	@Given("the game's protocols cannot be read")
	public void theGameProtocolsCannotBeRead() {
		protocols.cutOff();
	}

	private static Row rowOf(Map<String, String> cells) {
		Row row = Row.of(cell(cells, "Gegenstand"), cell(cells, "Qualität"), cell(cells, "Variante"), Integer.parseInt(cell(cells, "Menge")));
		Optional<String> owner = Optional.of(cell(cells, "Besitzer")).filter(name -> !name.isBlank());
		Optional<String> access = Optional.of(cell(cells, "Zugriff")).filter(mark -> !mark.isBlank());
		return owner.isPresent() && access.isPresent() ? row.ownedBy(owner.get(), access.get()) : row;
	}

	private static String cell(Map<String, String> cells, String column) {
		return Optional.ofNullable(cells.get(column)).orElse("");
	}
}
