package dev.schoenberg.evergore.protocolParser.domain;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category;
import dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Ingredient;
import dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Recipe.Published;
import dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Recipe.Unread;

import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.BOLZEN;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.BANDAGEN;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.BAUTEILE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.EDELSTEINE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.HANDWERKSMATERIAL;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.JAGDBEUTEN;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.LEICHTE_RUESTUNG_LEDER;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.LEICHTE_RUESTUNG_STOFF;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.LEICHTE_SCHILDE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.MUNITION_ARMBRUESTE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.MUNITION_BOEGEN;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.MUNITION_MAGIESTAEBE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.ROHSTOFFE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.SCHWERER_SCHILDE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.SCHWERE_RUESTUNG_METALL;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Category.VERARBEITETE_ROHSTOFFE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.EISENBARREN;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.GRANIT;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.JAGDBOLZEN;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.JAGDPFEILE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.KRISTALL;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.KUPFERERZ;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.MAGIEESSENZ;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.MAGIESPLITTER;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.MAGISCHE_AETHERBINDE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.MARMOR;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.OBSIDIAN_PIKE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.PANZERBRECHER;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.PFEILE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Recipe.NOT_CRAFTABLE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.Recipe.UNKNOWN_RECIPE;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.SCHIEFER;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.SMARAGD_PIKE_2H;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.STEINBRECHER;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.STERNENESSENZ;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.STERNENSTAUB;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.UEBUNGSSTUECK_KUPFERSCHWERT;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.UNDEFINED;
import static dev.schoenberg.evergore.protocolParser.domain.ExactGolds.gold;
import static java.util.Arrays.stream;
import static java.util.stream.Collectors.toSet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EvergoreItemTest {
	private static final String PRACTICE_PIECE = "Übungsstück-";
	private static final Pattern GEM_PREFIX = Pattern.compile("^(Achat|Diamant|Jade|Jaspis|Kristall|Lapis|Obsidian|Onyx|Perlmutt|Pyrit|Quarz|Rubin|Saphir|Smaragd|Topas)-");
	private static final Set<Category> ARMOUR = Set.of(LEICHTE_RUESTUNG_LEDER, LEICHTE_RUESTUNG_STOFF, SCHWERE_RUESTUNG_METALL, LEICHTE_SCHILDE, SCHWERER_SCHILDE);
	private static final List<EvergoreItem> RAW_STONES = List.of(MARMOR, GRANIT, SCHIEFER);
	private static final Set<Category> DONATED_CATEGORIES = Set.of(ROHSTOFFE, JAGDBEUTEN, EDELSTEINE);
	private static final Set<Category> NON_EQUIPMENT_CATEGORIES = Set
			.of(ROHSTOFFE, JAGDBEUTEN, EDELSTEINE, HANDWERKSMATERIAL, VERARBEITETE_ROHSTOFFE, BANDAGEN, BAUTEILE, MUNITION_BOEGEN, MUNITION_ARMBRUESTE, MUNITION_MAGIESTAEBE);
	private static final Set<String> TRADER_GOODS = Set
			.of("Schmiedeöl", "Bogensalbe", "Harz", "Zwirn", "Steinkohle", "Nähgarn", "Lederfett", "Magiesplitter", "Federn", "Salz", "Mörtel", "Schleifstein", "Elbenhaar",
					"Wattierung", "Granitharz", "Glaszwirn", "Drachenzunder", "Schutzpolster", "Ledernieten", "Phasenkraut", "Pfeilharz", "Kristallat", "Edelmörtel", "Griffband",
					"Nieten", "Vulkandraht", "Beschläge", "Erdenblut", "Drachinschneiden");
	private static final Set<String> AMMUNITION_THE_GAMES_TRADER_SELLS = Set.of("Pfeile", "Bolzen", "Magieessenz");

	@Test
	void pricesEveryPieceOfEquipmentInWholeHundreds() {
		List<EvergoreItem> equipment = stream(EvergoreItem.values()).filter(item -> !NON_EQUIPMENT_CATEGORIES.contains(item.category)).toList();

		assertThat(equipment).isNotEmpty().allSatisfy(item -> assertThat(item.marketValue % 100).as("the price of %s", item.ingameName).isZero());
	}

	@Test
	void everyItemCostsSixtyPercentOfItsMarketValueWhenWithdrawn() {
		for (EvergoreItem item : EvergoreItem.values()) {
			ExactGold cost = item.getWithdrawalValue();

			assertThat(cost).as("withdrawal value of %s", item.name()).isEqualTo(new ExactGold(item.marketValue * 600L));
		}
	}

	@Test
	void depositingMinedRawMaterialCreditsNothing() {
		ExactGold credited = KUPFERERZ.getStorageValue();

		assertThat(credited).isEqualTo(ExactGold.NOTHING);
	}

	@Test
	void depositingHuntLootCreditsNothing() {
		ExactGold credited = STERNENSTAUB.getStorageValue();

		assertThat(credited).isEqualTo(ExactGold.NOTHING);
	}

	@Test
	void depositingGemsCreditsNothing() {
		ExactGold credited = KRISTALL.getStorageValue();

		assertThat(credited).isEqualTo(ExactGold.NOTHING);
	}

	@Test
	void depositingGoodsBoughtAtTheMarketStallCreditsTheirFullMarketValue() {
		ExactGold credited = MAGIESPLITTER.getStorageValue();

		assertThat(credited).isEqualTo(gold("60"));
	}

	@Test
	void depositingTheAmmunitionTheGamesTraderSellsCreditsItsFullMarketValue() {
		for (EvergoreItem ammunition : List.of(PFEILE, BOLZEN, MAGIEESSENZ)) {
			ExactGold credited = ammunition.getStorageValue();

			assertThat(credited).as("credit of %s", ammunition.name()).isEqualTo(ExactGold.ofWholeGold(ammunition.marketValue));
		}
	}

	@Test
	void depositingAmmunitionThatCanOnlyBeCraftedCreditsSixtyPercentOfItsMarketValue() {
		for (EvergoreItem ammunition : List.of(JAGDPFEILE, JAGDBOLZEN, STERNENESSENZ)) {
			ExactGold credited = ammunition.getStorageValue();

			assertThat(credited).as("credit of %s", ammunition.name()).isEqualTo(new ExactGold(ammunition.marketValue * 600L));
		}
	}

	@Test
	void depositingCraftedGoodsCreditsSixtyPercentOfTheirMarketValue() {
		ExactGold credited = MAGISCHE_AETHERBINDE.getStorageValue();

		assertThat(credited).isEqualTo(gold("154.2"));
	}

	@Test
	void depositingProcessedRawMaterialCreditsSixtyPercentOfItsMarketValue() {
		ExactGold credited = EISENBARREN.getStorageValue();

		assertThat(credited).isEqualTo(gold("72"));
	}

	@Test
	void everyCategorySitsInTheCreditTierItsOriginPutsItIn() {
		for (Category category : Category.values()) {
			int placement = category.placementPercent;

			assertThat(placement).as("placement of %s", category.name()).isEqualTo(expectedPlacementOf(category));
		}
	}

	@Test
	void onlyTheGoodsBoughtAtTheMarketStallAndTheAmmunitionTheGamesTraderSellsAreCreditedInFull() {
		Set<String> creditedInFull = stream(EvergoreItem.values()).filter(item -> item.placementPercent() == 100).map(item -> item.ingameName).collect(toSet());

		assertThat(creditedInFull).containsExactlyInAnyOrderElementsOf(Stream.concat(TRADER_GOODS.stream(), AMMUNITION_THE_GAMES_TRADER_SELLS.stream()).toList());
	}

	@Test
	void theUnknownItemFallbackCannotEarnACreditOfItsOwn() {
		int placement = UNDEFINED.category.placementPercent;

		assertThat(placement).isZero();
	}

	@Test
	void theGuildsArrowExampleGainsTwoHundredFiftyEightGoldWithTheArrowsCreditedInFull() {
		ExactGold gain = valueGainOfCrafting(PFEILE);

		assertThat(gain).isEqualTo(gold("258"));
	}

	@Test
	void theGuildsArrowExampleTakesItsIngredientsFromTheStorageForOneHundredFortySeven() {
		ExactGold ingredientCost = withdrawalCostOfIngredientsOf(PFEILE);

		assertThat(ingredientCost).isEqualTo(gold("147"));
	}

	@Test
	void smeltingIronBarsGainsOneHundredTwentyGold() {
		ExactGold gain = valueGainOfCrafting(EISENBARREN);

		assertThat(gain).isEqualTo(gold("120"));
	}

	@Test
	void whatIngredientsCostDoesNotDependOnTheCreditTierTheySitIn() {
		ExactGold ingredientCost = withdrawalCostOfIngredientsOf(EISENBARREN);

		assertThat(ingredientCost).isEqualTo(new ExactGold(600 * ingredientMarketValueOf(EISENBARREN)));
	}

	@Test
	void aCraftingGainIsSixtyPercentOfTheMarginBetweenProductAndIngredientsForAProductCreditedAtSixtyPercent() {
		ExactGold gain = valueGainOfCrafting(EISENBARREN);

		assertThat(gain).isEqualTo(new ExactGold(600 * (EISENBARREN.marketValue * amountOf(EISENBARREN) - ingredientMarketValueOf(EISENBARREN))));
	}

	@Test
	void takingACraftedGoodOutAndPuttingItBackIsNeutral() {
		ExactGold roundTrip = MAGISCHE_AETHERBINDE.getStorageValue().minus(MAGISCHE_AETHERBINDE.getWithdrawalValue());

		assertThat(roundTrip).isEqualTo(ExactGold.NOTHING);
	}

	@Test
	void takingHuntLootOutAndPuttingItBackCostsWhatTheWithdrawalCost() {
		ExactGold roundTrip = STERNENSTAUB.getStorageValue().minus(STERNENSTAUB.getWithdrawalValue());

		assertThat(roundTrip).isEqualTo(gold("-72"));
	}

	@Test
	void takingTraderGoodsOutAndPuttingThemBackEarnsFortyPercentOfTheirMarketValue() {
		ExactGold roundTrip = MAGIESPLITTER.getStorageValue().minus(MAGIESPLITTER.getWithdrawalValue());

		assertThat(roundTrip).isEqualTo(gold("24"));
	}

	@Test
	void pricesEveryAmmunitionTypeAtTheGoldTheGuildStorageListsPerPiece() {
		Map<String, Integer> pricePerAmmunition = new TreeMap<>();
		for (EvergoreItem ammunition : List.of(STEINBRECHER, JAGDPFEILE, PANZERBRECHER)) {
			pricePerAmmunition.put(ammunition.ingameName, ammunition.marketValue);
		}

		assertThat(pricePerAmmunition).containsExactlyInAnyOrderEntriesOf(Map.of("Steinbrecher", 44, "Jagdpfeile", 5, "Panzerbrecher", 11));
	}

	@Test
	void onlyDeliberatelyWorthlessGearIsCataloguedAtZero() {
		List<EvergoreItem> worthless = stream(EvergoreItem.values()).filter(item -> item.marketValue == 0).toList();

		assertThat(worthless).hasSize(60);
		assertThat(worthless).allMatch(item -> item.ingameName.equals("undefined") || isDeliberatelyWorthless(item));
	}

	@Test
	void aPracticePieceCostsTheApprenticeExactlyWhatWithdrawingItsMaterialCharges() {
		ExactGold valueGain = valueGainOfCrafting(UEBUNGSSTUECK_KUPFERSCHWERT);

		assertThat(valueGain).isEqualTo(gold("-120"));
	}

	@Test
	void everyPracticePieceYieldsASinglePiece() {
		List<String> yieldingMoreThanOne = practicePieces().filter(item -> amountOf(item) != 1).map(item -> item.ingameName).toList();

		assertThat(yieldingMoreThanOne).isEmpty();
	}

	@Test
	void everyPracticePieceIsTrainedOnMaterialItsOwnCraftAlsoUses() {
		List<String> trainedOnForeignMaterial = practicePieces()
				.flatMap(piece -> ingredientsOf(piece)
						.stream()
						.filter(ingredient -> !materialUsedBy(piece.category).contains(ingredient.item))
						.map(ingredient -> piece.ingameName + " consumes " + ingredient.item.ingameName))
				.toList();

		assertThat(trainedOnForeignMaterial).isEmpty();
	}

	@Test
	void aCatalogEntryAnswersItsIngameNameAndEverySecondSpellingItCarries() {
		assertThat(OBSIDIAN_PIKE.allNames()).containsExactly("Obsidian-Pike", "Obsidian-Pike [2H]");
		assertThat(SMARAGD_PIKE_2H.allNames()).containsExactly("Smaragd-Pike [2H]", "Smaragd-Pike");
		assertThat(PFEILE.allNames()).containsExactly("Pfeile");
	}

	@Test
	void everyGemForgedWeaponOfOneGemAndOneCategoryCarriesOneAndTheSamePrice() {
		Map<String, Set<Integer>> pricesPerGroup = new TreeMap<>();
		for (EvergoreItem item : EvergoreItem.values()) {
			if (GEM_PREFIX.matcher(item.ingameName).find() && !ARMOUR.contains(item.category)) {
				pricesPerGroup
						.computeIfAbsent(GEM_PREFIX.matcher(item.ingameName).results().findFirst().orElseThrow().group(1) + "/" + item.category, _ -> new TreeSet<>())
						.add(item.marketValue);
			}
		}

		assertThat(pricesPerGroup).hasSize(58);
		assertThat(pricesPerGroup).allSatisfy((group, prices) -> assertThat(prices).as(group).hasSize(1));
	}

	@Test
	void onlyTheDeliberatelyWorthlessAreCraftableForNothing() {
		List<String> craftableAndFree = stream(EvergoreItem.values())
				.filter(item -> !ingredientsOf(item).isEmpty() && item.marketValue == 0)
				.filter(item -> !isDeliberatelyWorthless(item))
				.map(item -> item.ingameName)
				.toList();

		assertThat(craftableAndFree).isEmpty();
	}

	@Test
	void noItemWhoseValueReflectsItsInputsIsWorthLessThanTheIngredientsItsRecipeConsumes() {
		List<String> pricedBelowTheirIngredients = stream(EvergoreItem.values())
				.filter(item -> !ingredientsOf(item).isEmpty())
				.filter(item -> !isDeliberatelyWorthless(item))
				.filter(item -> item.marketValue * amountOf(item) < ingredientMarketValueOf(item))
				.map(item -> item.ingameName)
				.toList();

		assertThat(pricedBelowTheirIngredients).isEmpty();
	}

	@Test
	void aCatalogueEntryEitherNamesWhatItConsumesOrSaysWhyItCannot() {
		List<String> craftableFromNothing = stream(EvergoreItem.values())
				.filter(item -> item.recipe instanceof Published published && published.ingredients.isEmpty())
				.map(item -> item.ingameName)
				.toList();

		assertThat(craftableFromNothing).isEmpty();
	}

	@Test
	void everyGemForgedEntrySaysItsRecipeIsUnreadRatherThanAbsent() {
		List<String> claimingTheGameCraftsThemNowhere = stream(EvergoreItem.values())
				.filter(item -> GEM_PREFIX.matcher(item.ingameName).find())
				.filter(item -> !(item.recipe instanceof Unread))
				.map(item -> item.ingameName)
				.toList();

		assertThat(claimingTheGameCraftsThemNowhere).isEmpty();
	}

	@Test
	void aRecipeCannotBeRewrittenByWhoeverReadsIt() {
		List<Ingredient> ingredients = ingredientsOf(PFEILE);

		assertThatThrownBy(() -> ingredients.set(0, new Ingredient(9999, MARMOR))).isInstanceOf(UnsupportedOperationException.class);
	}

	@Test
	void noEntryOutsideTheGemFamiliesClaimsItsRecipeIsMerelyUnread() {
		List<String> unreadButNotGemForged = stream(EvergoreItem.values())
				.filter(item -> item.recipe instanceof Unread)
				.filter(item -> !GEM_PREFIX.matcher(item.ingameName).find())
				.map(item -> item.ingameName)
				.toList();

		assertThat(unreadButNotGemForged).isEmpty();
	}

	@Test
	void theTwoRecipeSentinelsAreTypesOfTheirOwn() {
		assertThat(NOT_CRAFTABLE.getClass()).isNotEqualTo(UNKNOWN_RECIPE.getClass());
	}

	@Test
	void aRecipeSentinelIsNotEqualToTheOther() {
		assertThat(NOT_CRAFTABLE).isNotEqualTo(UNKNOWN_RECIPE);
	}

	@Test
	void theCatalogLeavesNinetyEightRecipesUnread() {
		long unread = stream(EvergoreItem.values()).filter(item -> item.recipe instanceof Unread).count();

		assertThat(unread).isEqualTo(98);
	}

	@Test
	void nothingTheValueGuardsExcludeCarriesAPriceOfItsOwn() {
		List<String> excludedButPriced = stream(EvergoreItem.values())
				.filter(EvergoreItemTest::isDeliberatelyWorthless)
				.filter(item -> item.marketValue != 0)
				.map(item -> item.ingameName)
				.toList();

		assertThat(excludedButPriced).isEmpty();
	}

	@Test
	void everyPracticePieceNamesTheMaterialItIsTrainedOn() {
		List<String> withoutIngredients = practicePieces().filter(item -> ingredientsOf(item).isEmpty()).map(item -> item.ingameName).toList();

		assertThat(withoutIngredients).isEmpty();
	}

	@Test
	void theCatalogStillHoldsEveryProductionChainItRecorded() {
		long craftables = stream(EvergoreItem.values()).filter(item -> !ingredientsOf(item).isEmpty()).count();

		assertThat(craftables).isEqualTo(424);
	}

	@Test
	void everyCraftableIsCreditedAtLeastWhatItsWithdrawalCharges() {
		List<String> creditedBelowTheirCost = stream(EvergoreItem.values())
				.filter(item -> !ingredientsOf(item).isEmpty() && item.category.placementPercent < item.category.withdrawalPercent)
				.map(item -> item.ingameName)
				.toList();

		assertThat(creditedBelowTheirCost).isEmpty();
	}

	@Test
	void onlyGatheredGoodsSitInACategoryThatCreditsADepositNothing() {
		List<String> craftedButUncredited = stream(EvergoreItem.values())
				.filter(item -> item.category.placementPercent == 0 && !ingredientsOf(item).isEmpty())
				.map(item -> item.ingameName)
				.toList();

		assertThat(craftedButUncredited).isEmpty();
	}

	@Test
	void noTwoCatalogEntriesClaimTheSameName() {
		List<String> everyName = stream(EvergoreItem.values()).flatMap(item -> item.allNames().stream()).toList();

		assertThat(everyName).doesNotHaveDuplicates();
	}

	@Test
	void theRawStonesCarryTheNameTheGameUses() {
		List<String> names = RAW_STONES.stream().map(item -> item.ingameName).toList();

		assertThat(names).containsExactly("Marmor", "Granit", "Schiefer");
	}

	@Test
	void theRawStonesKeepThePriceTheWikiTableRecords() {
		List<Integer> marketValues = RAW_STONES.stream().map(item -> item.marketValue).toList();

		assertThat(marketValues).containsExactly(120, 90, 60);
	}

	private static Stream<EvergoreItem> practicePieces() {
		return stream(EvergoreItem.values()).filter(item -> item.ingameName.startsWith(PRACTICE_PIECE));
	}

	private static Set<EvergoreItem> materialUsedBy(Category craft) {
		return stream(EvergoreItem.values())
				.filter(item -> item.category == craft && !item.ingameName.startsWith(PRACTICE_PIECE))
				.flatMap(item -> ingredientsOf(item).stream())
				.map(ingredient -> ingredient.item)
				.collect(toSet());
	}

	private static boolean isDeliberatelyWorthless(EvergoreItem item) {
		return item.ingameName.startsWith(PRACTICE_PIECE) || item.ingameName.startsWith("Mystisch");
	}

	private static ExactGold valueGainOfCrafting(EvergoreItem product) {
		return product.getStorageValue().times(amountOf(product)).minus(withdrawalCostOfIngredientsOf(product));
	}

	private static ExactGold withdrawalCostOfIngredientsOf(EvergoreItem product) {
		return ingredientsOf(product).stream().map(ingredient -> ingredient.item.getWithdrawalValue().times(ingredient.amount)).reduce(ExactGold.NOTHING, ExactGold::plus);
	}

	private static long ingredientMarketValueOf(EvergoreItem product) {
		return ingredientsOf(product).stream().mapToLong(ingredient -> (long) ingredient.amount * ingredient.item.marketValue).sum();
	}

	private static int amountOf(EvergoreItem item) {
		return item.recipe instanceof Published published ? published.amount : 1;
	}

	private static List<Ingredient> ingredientsOf(EvergoreItem item) {
		return item.recipe instanceof Published published ? published.ingredients : List.of();
	}

	private static int expectedPlacementOf(Category category) {
		if (DONATED_CATEGORIES.contains(category)) {
			return 0;
		}
		return category == HANDWERKSMATERIAL ? 100 : 60;
	}
}
