package dev.schoenberg.evergore.protocolParser.acceptance.service;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

import jakarta.inject.Singleton;

import io.micronaut.context.annotation.Requires;
import io.micronaut.context.event.BeanCreatedEvent;
import io.micronaut.context.event.BeanCreatedEventListener;

import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionStall;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionStall.At;
import dev.schoenberg.evergore.protocolParser.acceptance.world.LedgerFaults;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationRepository;

@Singleton
@Requires(env = AcceptanceEnvironment.NAME)
class WithheldFigures implements BeanCreatedEventListener<MetaInformationRepository> {
	private static final String FIRST_CALL_OF_A_RECOMPUTE = "snapshot";

	private final LedgerFaults faults;
	private final CollectionStall stall;

	WithheldFigures(LedgerFaults faults, CollectionStall stall) {
		this.faults = faults;
		this.stall = stall;
	}

	@Override
	public MetaInformationRepository onCreated(BeanCreatedEvent<MetaInformationRepository> event) {
		MetaInformationRepository guarded = faults.guardFigures(MetaInformationRepository.class, event.getBean());
		return MetaInformationRepository.class
				.cast(Proxy.newProxyInstance(MetaInformationRepository.class.getClassLoader(), new Class<?>[]{MetaInformationRepository.class}, (proxy, method, arguments) -> {
					if (faults.collecting() && method.getName().equals(FIRST_CALL_OF_A_RECOMPUTE)) {
						stall.reach(At.RECOMPUTE);
					}
					try {
						return method.invoke(guarded, arguments);
					} catch (InvocationTargetException e) {
						throw e.getCause();
					}
				}));
	}
}
