package dev.schoenberg.evergore.protocolParser.acceptance.world;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

public class CollectionStall {
	private static final String STOPPED = "The acceptance scenario stopped the service this collection ran in";

	public enum At {
		PROTOCOLS,
		RECOMPUTE,
		STOCK
	}

	private final AtomicReference<Hold> armed = new AtomicReference<>();
	private final List<Hold> holds = new CopyOnWriteArrayList<>();
	private volatile Hold current;

	public void arm(At step) {
		Hold hold = new Hold(step);
		holds.add(hold);
		current = hold;
		armed.set(hold);
	}

	public void reach(At step) {
		Hold hold = armed.get();
		if (hold != null && hold.step == step && armed.compareAndSet(hold, null)) {
			hold.hold();
		}
	}

	public void awaitReached() {
		Hold hold = current;
		if (hold == null) {
			throw new AssertionError("No step of a collection is armed, so no collection can be waiting at it");
		}
		hold.awaitReached();
	}

	public void collectionEnded() {
		Hold hold = current;
		if (hold != null) {
			hold.settle();
		}
	}

	public void release() {
		armed.set(null);
		holds.forEach(Hold::release);
	}

	private static final class Hold {
		private final At step;
		private final CountDownLatch reached = new CountDownLatch(1);
		private final CountDownLatch settled = new CountDownLatch(1);
		private final CountDownLatch released = new CountDownLatch(1);

		private Hold(At step) {
			this.step = step;
		}

		void hold() {
			reached.countDown();
			settled.countDown();
			awaitUninterruptibly(released);
			throw new IllegalStateException(STOPPED);
		}

		void settle() {
			settled.countDown();
		}

		void awaitReached() {
			try {
				settled.await();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException("Interrupted while waiting for a collection to reach " + step, e);
			}
			if (reached.getCount() > 0) {
				throw new AssertionError("The collection ended without reaching the step " + step);
			}
		}

		void release() {
			released.countDown();
		}

		private static void awaitUninterruptibly(CountDownLatch latch) {
			while (latch.getCount() > 0) {
				try {
					latch.await();
				} catch (InterruptedException ignored) {
					continue;
				}
			}
		}
	}
}
