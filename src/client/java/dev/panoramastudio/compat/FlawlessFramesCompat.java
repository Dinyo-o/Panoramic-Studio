package dev.panoramastudio.compat;

import dev.panoramastudio.PanoramaStudioClient;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * FREX's dependency-free "flawless frames" handshake. Sodium, Bobby, and Voxy
 * discover this Fabric entrypoint and provide their own capture-quality toggle.
 */
public final class FlawlessFramesCompat implements Consumer<Function<String, Consumer<Boolean>>> {
	private static final List<Consumer<Boolean>> TOGGLES = new CopyOnWriteArrayList<>();
	private static volatile boolean active;

	@Override
	public void accept(Function<String, Consumer<Boolean>> provider) {
		Consumer<Boolean> toggle = provider.apply(PanoramaStudioClient.MOD_ID);
		if (toggle != null) {
			TOGGLES.add(toggle);
			if (active) {
				toggle.accept(true);
			}
		}
	}

	public static void setActive(boolean enabled) {
		active = enabled;
		for (Consumer<Boolean> toggle : TOGGLES) {
			try {
				toggle.accept(enabled);
			} catch (Throwable throwable) {
				PanoramaStudioClient.LOGGER.warn("A renderer rejected the flawless-frames capture toggle", throwable);
			}
		}
	}
}
