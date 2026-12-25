package dev.schoenberg.evergore.protocolParser.acceptance.world;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionStall.At;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class CollectionStallTest {
	private final CollectionStall tested = new CollectionStall();

	@Test
	void holdsACollectionThatReachesTheArmedStepUntilItIsReleased() throws InterruptedException {
		tested.arm(At.RECOMPUTE);
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Thread reaching = Thread.ofPlatform().start(() -> failure.set(catchThrowable(() -> tested.reach(At.RECOMPUTE))));
		tested.awaitReached();
		awaitWaitingOrDone(reaching);
		Thread.State whileHeld = reaching.getState();

		tested.release();
		reaching.join();

		assertThat(whileHeld).isEqualTo(Thread.State.WAITING);
		assertThat(failure.get()).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void failsTheHeldCollectionOnceItIsReleasedInsteadOfLettingItGoOn() throws InterruptedException {
		tested.arm(At.PROTOCOLS);
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Thread reaching = Thread.ofPlatform().start(() -> failure.set(catchThrowable(() -> tested.reach(At.PROTOCOLS))));
		tested.awaitReached();

		tested.release();
		reaching.join();

		assertThat(failure.get()).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void holdsThroughAnInterruptOfTheHeldThread() throws InterruptedException {
		tested.arm(At.STOCK);
		Thread reaching = Thread.ofPlatform().start(() -> catchThrowable(() -> tested.reach(At.STOCK)));
		tested.awaitReached();
		awaitWaitingOrDone(reaching);
		reaching.interrupt();
		awaitTaken(reaching);
		awaitWaitingOrDone(reaching);
		Thread.State afterTheInterrupt = reaching.getState();

		tested.release();
		reaching.join();

		assertThat(afterTheInterrupt).isEqualTo(Thread.State.WAITING);
	}

	@Test
	void letsAStepPassThatIsNotTheArmedOne() {
		tested.arm(At.STOCK);

		Throwable failure = catchThrowable(() -> tested.reach(At.PROTOCOLS));

		assertThat(failure).isNull();
	}

	@Test
	void holdsOnlyTheFirstCollectionToReachTheArmedStep() throws InterruptedException {
		tested.arm(At.PROTOCOLS);
		Thread first = Thread.ofPlatform().start(() -> catchThrowable(() -> tested.reach(At.PROTOCOLS)));
		tested.awaitReached();
		Thread second = Thread.ofPlatform().start(() -> tested.reach(At.PROTOCOLS));
		awaitWaitingOrDone(second);
		Thread.State secondAfterReaching = second.getState();

		tested.release();
		first.join();
		second.join();

		assertThat(secondAfterReaching).isEqualTo(Thread.State.TERMINATED);
	}

	@Test
	void failsTheWaitForAStepNoCollectionReachedOnceACollectionEnded() throws InterruptedException {
		tested.arm(At.RECOMPUTE);
		tested.collectionEnded();
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Thread waiting = Thread.ofPlatform().start(() -> failure.set(catchThrowable(tested::awaitReached)));
		awaitWaitingOrDone(waiting);
		Thread.State whileWaiting = waiting.getState();

		tested.collectionEnded();
		waiting.join();

		assertThat(whileWaiting).isEqualTo(Thread.State.TERMINATED);
		assertThat(failure.get()).isInstanceOf(AssertionError.class).hasMessageContaining("ended without reaching").hasMessageContaining(At.RECOMPUTE.name());
	}

	@Test
	void releasesEveryCollectionHeldAtAnArmedStepAlsoOnceAnotherStepIsArmed() throws InterruptedException {
		tested.arm(At.PROTOCOLS);
		AtomicReference<Throwable> earlierFailure = new AtomicReference<>();
		AtomicReference<Throwable> laterFailure = new AtomicReference<>();
		Thread earlier = Thread.ofPlatform().start(() -> earlierFailure.set(catchThrowable(() -> tested.reach(At.PROTOCOLS))));
		tested.awaitReached();
		tested.arm(At.STOCK);
		Thread later = Thread.ofPlatform().start(() -> laterFailure.set(catchThrowable(() -> tested.reach(At.STOCK))));
		tested.awaitReached();

		tested.release();
		earlier.join();
		later.join();

		assertThat(earlierFailure.get()).isInstanceOf(IllegalStateException.class);
		assertThat(laterFailure.get()).isInstanceOf(IllegalStateException.class);
	}

	private static void awaitWaitingOrDone(Thread thread) {
		Thread.State state = thread.getState();
		while (state != Thread.State.WAITING && state != Thread.State.TIMED_WAITING && state != Thread.State.TERMINATED) {
			Thread.onSpinWait();
			state = thread.getState();
		}
	}

	private static void awaitTaken(Thread interrupted) {
		while (interrupted.isInterrupted() && interrupted.isAlive()) {
			Thread.onSpinWait();
		}
	}
}
