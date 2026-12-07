package dev.schoenberg.evergore.protocolParser;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import io.micronaut.context.ApplicationContext;
import io.micronaut.context.annotation.Context;
import io.micronaut.context.env.Environment;
import io.micronaut.context.event.ApplicationEventListener;
import io.micronaut.context.event.ShutdownEvent;
import io.micronaut.core.annotation.AnnotationMetadata;
import io.micronaut.inject.ExecutableMethod;

@Context
class ClosedContextRelease implements ApplicationEventListener<ShutdownEvent> {
	private static final String CHANGED = "Micronaut changed its executable methods; check whether the closed-context release is still needed";
	private static final String DEFINITION = "io.micronaut.context.AbstractExecutableMethodsDefinition";
	private static final Class<?> METHOD = type(DEFINITION + "$DispatchedExecutableMethod");
	private static final Class<?> REFERENCE = type(DEFINITION + "$MethodReference");
	private static final Class<?> WRAPPER = type(DEFINITION + "$MethodAnnotationMetadata");
	private static final Field METADATA = field(METHOD, "annotationMetadata");
	private static final Field METHOD_REFERENCE = field(METHOD, "methodReference");
	private static final Field DECLARED_METADATA = field(REFERENCE, "annotationMetadata");
	private static final Field ENVIRONMENT = field(WRAPPER, "environment");
	private static final Constructor<?> WRAP = wrap();

	private final ApplicationContext context;

	ClosedContextRelease(ApplicationContext context) {
		this.context = context;
	}

	@Override
	public void onApplicationEvent(ShutdownEvent event) {
		context.getAllBeanDefinitions().forEach(definition -> definition.getExecutableMethods().forEach(ClosedContextRelease::release));
	}

	private static void release(ExecutableMethod<?, ?> method) {
		if (!METHOD.isInstance(method)) {
			return;
		}
		try {
			Object wrapper = METADATA.get(method);
			if (WRAPPER.isInstance(wrapper)) {
				Object declared = DECLARED_METADATA.get(METHOD_REFERENCE.get(method));
				METADATA.set(method, WRAP.newInstance(declared, ENVIRONMENT.get(wrapper)));
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Cannot release the closed context from " + method, e);
		}
	}

	private static Class<?> type(String name) {
		try {
			return Class.forName(name);
		} catch (ClassNotFoundException e) {
			throw new IllegalStateException(CHANGED, e);
		}
	}

	private static Field field(Class<?> owner, String name) {
		try {
			return accessible(owner.getDeclaredField(name));
		} catch (NoSuchFieldException e) {
			throw new IllegalStateException(CHANGED, e);
		}
	}

	private static Constructor<?> wrap() {
		try {
			return accessible(WRAPPER.getDeclaredConstructor(AnnotationMetadata.class, Environment.class));
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException(CHANGED, e);
		}
	}

	private static <T extends AccessibleObject> T accessible(T member) {
		member.setAccessible(true);
		return member;
	}
}
