package dev.panoramastudio.compat;

import dev.panoramastudio.PanoramaStudioClient;
import java.lang.reflect.Field;

/**
 * Fail-soft bridge for Iris's per-frame uniform cache.
 *
 * <p>Panorama Studio renders all six directions inside one Iris system frame so
 * shader clocks stay frozen. Iris normally uploads camera-dependent PER_FRAME
 * uniforms only once in that frame, however, so each panorama render pass asks
 * the current ProgramUniforms instance to refresh. This also lets a configured
 * warm-up pass settle previous-frame matrices for its saved face. No Iris class
 * is linked here and an Iris internal change merely disables this optimization.</p>
 */
public final class IrisProgramUniformsCompat {
	private static volatile Class<?> cachedClass;
	private static volatile Field cachedLastFrame;
	private static volatile boolean disabled;

	private IrisProgramUniformsCompat() {
	}

	public static void forcePerFrameRefresh(Object programUniforms) {
		if (disabled) {
			return;
		}

		try {
			Field field = findLastFrame(programUniforms.getClass());
			field.setInt(programUniforms, Integer.MIN_VALUE);
		} catch (Throwable throwable) {
			disabled = true;
			PanoramaStudioClient.LOGGER.warn(
				"Iris changed its per-frame uniform cache; continuing panorama capture without the optional per-face refresh",
				throwable
			);
		}
	}

	private static Field findLastFrame(Class<?> runtimeClass) throws NoSuchFieldException {
		Field field = cachedLastFrame;
		if (field != null && cachedClass == runtimeClass) {
			return field;
		}

		synchronized (IrisProgramUniformsCompat.class) {
			field = cachedLastFrame;
			if (field != null && cachedClass == runtimeClass) {
				return field;
			}

			Class<?> type = runtimeClass;
			while (type != null) {
				try {
					field = type.getDeclaredField("lastFrame");
					if (field.getType() != int.class || !field.trySetAccessible()) {
						throw new NoSuchFieldException("Iris ProgramUniforms.lastFrame is not an accessible int");
					}
					cachedClass = runtimeClass;
					cachedLastFrame = field;
					return field;
				} catch (NoSuchFieldException ignored) {
					type = type.getSuperclass();
				}
			}
		}

		throw new NoSuchFieldException("Iris ProgramUniforms.lastFrame");
	}
}
