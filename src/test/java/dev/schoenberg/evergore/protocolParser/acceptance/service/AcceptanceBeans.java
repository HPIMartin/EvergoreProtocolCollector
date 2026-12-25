package dev.schoenberg.evergore.protocolParser.acceptance.service;

import java.time.Clock;
import java.util.concurrent.ExecutorService;

import jakarta.inject.Named;
import jakarta.inject.Singleton;

import io.micronaut.context.annotation.Bean;
import io.micronaut.context.annotation.Factory;
import io.micronaut.context.annotation.Replaces;
import io.micronaut.context.annotation.Requires;

import dev.schoenberg.evergore.protocolParser.ApplicationFactory;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionStall;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionStall.At;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocols;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock;
import dev.schoenberg.evergore.protocolParser.acceptance.world.LedgerFaults;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ScenarioTime;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessions;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PageSource;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPageSource;
import dev.schoenberg.evergore.protocolParser.dataExtraction.website.SeleniumGameSessions;
import dev.schoenberg.evergore.protocolParser.dataExtraction.website.SeleniumPageSource;
import dev.schoenberg.evergore.protocolParser.dataExtraction.website.SeleniumStockPageSource;

@Factory
@Requires(env = AcceptanceEnvironment.NAME)
class AcceptanceBeans {
	@Singleton
	@Replaces(bean = Clock.class, factory = ApplicationFactory.class)
	Clock clock(ScenarioTime time) {
		return time.clock();
	}

	@Singleton
	@Named("collections")
	@Replaces(bean = ExecutorService.class, named = "collections", factory = ApplicationFactory.class)
	@Bean(preDestroy = "shutdownNow")
	TrackedCollections collectionExecutor(LedgerFaults faults, CollectionStall stall) {
		return new TrackedCollections(faults, stall);
	}

	@Singleton
	@Replaces(SeleniumPageSource.class)
	PageSource pageSource(GameProtocols protocols, ScenarioTime time, CollectionStall stall) {
		return handedIn -> {
			stall.reach(At.PROTOCOLS);
			try {
				return protocols.pageContents();
			} finally {
				time.passes(protocols.readingTakes());
			}
		};
	}

	@Singleton
	@Replaces(SeleniumGameSessions.class)
	GameSessions gameSessions() {
		return StandInGameSession::new;
	}

	@Singleton
	@Replaces(SeleniumStockPageSource.class)
	StockPageSource stockPageSource(GameStock stock, ScenarioTime time, CollectionStall stall) {
		return handedIn -> {
			stall.reach(At.STOCK);
			time.passes(stock.readingTakes());
			return stock.pages();
		};
	}

	private static final class StandInGameSession implements GameSession {
		@Override
		public String pageText(String page) {
			throw new IllegalStateException("The acceptance scenarios serve their pages from the world, not from a session");
		}

		@Override
		public boolean usable() {
			return true;
		}

		@Override
		public void close() {}
	}
}
