package dev.schoenberg.evergore.protocolParser.database.stock;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.stmt.SelectArg;

import dev.schoenberg.evergore.protocolParser.application.StockPageChoices;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageChoice;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;

public class StockPageChoiceDatabaseRepository implements StockPageChoices {
	private static final String ID_COLUMN = "id";
	private static final String ITEM_COLUMN = "item";
	private static final String QUALITY_COLUMN = "quality";
	private static final String VARIANT_COLUMN = "variant";

	private final SqliteDatabase database;

	public StockPageChoiceDatabaseRepository(SqliteDatabase database) {
		this.database = database;
	}

	@Override
	public List<StockPageChoice> all() {
		Dao<StockPageChoiceEntry, String> choices = database.dao(StockPageChoiceEntry.class);
		return silentThrow(() -> choices.queryBuilder().orderBy(ID_COLUMN, true).query()).stream().map(StockPageChoiceDatabaseRepository::choiceOf).toList();
	}

	@Override
	public void choose(StockPageChoice choice) {
		Dao<StockPageChoiceEntry, String> choices = database.dao(StockPageChoiceEntry.class);
		database.inTransaction(() -> {
			Optional<StockPageChoiceEntry> held = heldFor(choices, choice.item());
			if (held.isPresent()) {
				held.get().shown = choice.shown();
				return choices.update(held.get());
			}
			return choices.create(entryOf(choice));
		});
	}

	private static Optional<StockPageChoiceEntry> heldFor(Dao<StockPageChoiceEntry, String> choices, StockItem item) throws SQLException {
		return choices
				.queryBuilder()
				.where()
				.eq(ITEM_COLUMN, new SelectArg(item.item()))
				.and()
				.eq(QUALITY_COLUMN, new SelectArg(ItemKeyColumns.qualityColumn(item.quality())))
				.and()
				.eq(VARIANT_COLUMN, new SelectArg(ItemKeyColumns.variantColumn(item.variant())))
				.query()
				.stream()
				.findFirst();
	}

	private static StockPageChoiceEntry entryOf(StockPageChoice choice) {
		StockItem item = choice.item();
		return new StockPageChoiceEntry(item.item(), ItemKeyColumns.qualityColumn(item.quality()), ItemKeyColumns.variantColumn(item.variant()), choice.shown());
	}

	private static StockPageChoice choiceOf(StockPageChoiceEntry entry) {
		return new StockPageChoice(new StockItem(entry.item, ItemKeyColumns.qualityOf(entry.quality), ItemKeyColumns.variantOf(entry.variant)), entry.shown);
	}
}
