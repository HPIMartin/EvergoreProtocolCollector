package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;

import jakarta.annotation.PreDestroy;
import jakarta.inject.Singleton;

import io.micronaut.context.annotation.Requires;
import io.micronaut.context.event.BeanCreatedEvent;
import io.micronaut.context.event.BeanCreatedEventListener;

@Singleton
@Requires(property = JobCreationHeldUntilTheClose.HOLD_THE_JOB_UNTIL_THE_CLOSE)
class JobCreationHeldUntilTheClose implements BeanCreatedEventListener<EvergoreDataCollectorJob> {
	static final String HOLD_THE_JOB_UNTIL_THE_CLOSE = "test.hold-the-job-until-the-close";

	private final CountDownLatch destroyed = new CountDownLatch(1);
	private final List<Thread> heldThreads = new CopyOnWriteArrayList<>();

	@Override
	public EvergoreDataCollectorJob onCreated(BeanCreatedEvent<EvergoreDataCollectorJob> event) {
		heldThreads.add(Thread.currentThread());
		awaitTheDestroyPass();
		return event.getBean();
	}

	@PreDestroy
	void releaseTheHeldCreations() {
		destroyed.countDown();
	}

	List<Thread> heldThreads() {
		return List.copyOf(heldThreads);
	}

	private void awaitTheDestroyPass() {
		try {
			destroyed.await();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
