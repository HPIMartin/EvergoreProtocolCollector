package dev.schoenberg.evergore.protocolParser;

import java.util.concurrent.ExecutorService;

import jakarta.inject.Singleton;

import io.micronaut.context.ApplicationContext;
import io.micronaut.context.event.ApplicationEventListener;
import io.micronaut.context.event.ShutdownEvent;
import io.micronaut.inject.qualifiers.Qualifiers;
import io.micronaut.scheduling.TaskExecutors;

@Singleton
class ScheduledJobRelease implements ApplicationEventListener<ShutdownEvent> {
	private final ApplicationContext context;

	ScheduledJobRelease(ApplicationContext context) {
		this.context = context;
	}

	@Override
	public void onApplicationEvent(ShutdownEvent event) {
		context.getActiveBeanRegistrations(Qualifiers.<Object>byName(TaskExecutors.SCHEDULED)).forEach(registration -> {
			if (registration.getBean() instanceof ExecutorService executor) {
				executor.shutdownNow();
			}
		});
	}
}
