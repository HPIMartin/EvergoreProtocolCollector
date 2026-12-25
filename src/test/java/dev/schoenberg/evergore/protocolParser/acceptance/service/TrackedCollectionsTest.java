package dev.schoenberg.evergore.protocolParser.acceptance.service;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionStall;
import dev.schoenberg.evergore.protocolParser.acceptance.world.LedgerFaults;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class TrackedCollectionsTest {
	private final LedgerFaults faults = new LedgerFaults();
	private final CollectionStall stall = new CollectionStall();
	private final TrackedCollections tested = new TrackedCollections(faults, stall);

	@AfterEach
	void stop() {
		tested.shutdownNow();
	}

	@Test
	void waitsForTheCollectionsItWasGivenToFinish() throws InterruptedException {
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch go = new CountDownLatch(1);
		AtomicBoolean finished = new AtomicBoolean();
		tested.execute(() -> {
			started.countDown();
			awaitUninterruptibly(go);
			finished.set(true);
		});
		started.await();
		Thread awaiting = Thread.ofPlatform().start(tested::awaitFinished);
		awaitWaitingOrDone(awaiting);
		boolean returnedWhileHeld = awaiting.getState() == Thread.State.TERMINATED;
		boolean finishedWhileHeld = finished.get();

		go.countDown();
		awaiting.join();
		tested.awaitFinished();

		assertThat(returnedWhileHeld).isFalse();
		assertThat(finishedWhileHeld).isFalse();
		assertThat(finished.get()).isTrue();
	}

	@Test
	void runsACollectionWhereSavingTheFiguresCanBeRefused() {
		faults.refuseToSaveFigures();
		Figures figures = faults.guardFigures(Figures.class, () -> "saved");
		AtomicReference<Throwable> failure = new AtomicReference<>();
		tested.execute(() -> failure.set(catchThrowable(figures::save)));

		tested.awaitFinished();

		assertThat(failure.get()).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void tellsTheStallThatACollectionEndedWithoutReachingItsArmedStep() throws InterruptedException {
		stall.arm(CollectionStall.At.STOCK);
		tested.execute(() -> {});
		tested.awaitFinished();
		AtomicReference<Throwable> failure = new AtomicReference<>();

		Thread.State waitingForTheStep = stateOfTheWaitForTheArmedStep(failure);

		assertThat(waitingForTheStep).isEqualTo(Thread.State.TERMINATED);
		assertThat(failure.get()).isInstanceOf(AssertionError.class).hasMessageContaining("ended without reaching");
	}

	@Test
	void tellsTheStallThatACollectionEndedAlsoWhereItFailed() throws InterruptedException {
		stall.arm(CollectionStall.At.STOCK);
		tested.execute(() -> {
			throw new IllegalStateException("the collection failed");
		});
		tested.awaitEnded();
		AtomicReference<Throwable> failure = new AtomicReference<>();

		Thread.State waitingForTheStep = stateOfTheWaitForTheArmedStep(failure);

		assertThat(waitingForTheStep).isEqualTo(Thread.State.TERMINATED);
		assertThat(failure.get()).isInstanceOf(AssertionError.class).hasMessageContaining("ended without reaching");
	}

	@Test
	void awaitsTheEndOfACollectionThatFailedWithoutFailingItself() {
		tested.execute(() -> {
			throw new IllegalStateException("the collection failed");
		});

		Throwable awaited = catchThrowable(tested::awaitEnded);

		assertThat(awaited).isNull();
	}

	@Test
	void waitsForTheEndOfTheCollectionsItWasGivenWithoutAnyBound() throws InterruptedException {
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch go = new CountDownLatch(1);
		tested.execute(() -> {
			started.countDown();
			awaitUninterruptibly(go);
		});
		started.await();
		Thread awaiting = Thread.ofPlatform().start(tested::awaitEnded);
		awaitWaitingOrDone(awaiting);
		Thread.State whileHeld = awaiting.getState();

		go.countDown();
		awaiting.join();

		assertThat(whileHeld).isEqualTo(Thread.State.WAITING);
	}

	private Thread.State stateOfTheWaitForTheArmedStep(AtomicReference<Throwable> failure) throws InterruptedException {
		Thread waiting = Thread.ofPlatform().start(() -> failure.set(catchThrowable(stall::awaitReached)));
		awaitWaitingOrDone(waiting);
		Thread.State state = waiting.getState();
		stall.collectionEnded();
		waiting.join();
		return state;
	}

	private interface Figures {
		String save();
	}

	private static void awaitWaitingOrDone(Thread thread) {
		while (thread.getState() != Thread.State.WAITING && thread.getState() != Thread.State.TERMINATED) {
			Thread.onSpinWait();
		}
	}

	private static void awaitUninterruptibly(CountDownLatch latch) {
		try {
			latch.await();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
