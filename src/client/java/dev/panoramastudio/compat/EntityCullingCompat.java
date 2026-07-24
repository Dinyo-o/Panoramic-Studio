package dev.panoramastudio.compat;

import dev.panoramastudio.PanoramaStudioClient;
import java.lang.reflect.Field;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Entity Culling has no public capture API. Its two documented config fields
 * are toggled in memory for the six synchronous renders and restored without
 * writing its config file. Every reflection failure degrades to a no-op.
 */
public final class EntityCullingCompat {
	private EntityCullingCompat() {
	}

	public static Session suspend() {
		if (!FabricLoader.getInstance().isModLoaded("entityculling")) {
			return Session.NO_OP;
		}
		Object config = null;
		Field entities = null;
		Field blockEntities = null;
		boolean oldEntities = false;
		boolean oldBlockEntities = false;
		boolean entitiesChanged = false;
		boolean blockEntitiesChanged = false;
		try {
			Class<?> modClass = Class.forName("dev.tr7zw.entityculling.EntityCullingModBase");
			Object instance = findField(modClass, "instance").get(null);
			if (instance == null) {
				return Session.NO_OP;
			}
			Field configField = findField(modClass, "config");
			config = configField.get(instance);
			entities = findField(config.getClass(), "skipEntityCulling");
			blockEntities = findField(config.getClass(), "skipBlockEntityCulling");
			oldEntities = entities.getBoolean(config);
			oldBlockEntities = blockEntities.getBoolean(config);
			entities.setBoolean(config, true);
			entitiesChanged = true;
			blockEntities.setBoolean(config, true);
			blockEntitiesChanged = true;
			return new Session(config, entities, blockEntities, oldEntities, oldBlockEntities);
		} catch (Throwable throwable) {
			restoreField(config, blockEntities, oldBlockEntities, blockEntitiesChanged, "block-entity");
			restoreField(config, entities, oldEntities, entitiesChanged, "entity");
			PanoramaStudioClient.LOGGER.debug("Entity Culling capture compatibility is unavailable", throwable);
			return Session.NO_OP;
		}
	}

	private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
		for (Class<?> current = type; current != null; current = current.getSuperclass()) {
			try {
				Field field = current.getDeclaredField(name);
				if (!field.trySetAccessible()) {
					throw new NoSuchFieldException("Cannot access " + current.getName() + "." + name);
				}
				return field;
			} catch (NoSuchFieldException ignored) {
			}
		}
		throw new NoSuchFieldException(name);
	}

	private static void restoreField(Object config, Field field, boolean value, boolean changed, String label) {
		if (!changed || config == null || field == null) {
			return;
		}
		try {
			field.setBoolean(config, value);
		} catch (Throwable throwable) {
			PanoramaStudioClient.LOGGER.warn("Could not restore Entity Culling's {} setting", label, throwable);
		}
	}

	public static final class Session implements AutoCloseable {
		private static final Session NO_OP = new Session(null, null, null, false, false);
		private final Object config;
		private final Field entities;
		private final Field blockEntities;
		private final boolean oldEntities;
		private final boolean oldBlockEntities;

		private Session(Object config, Field entities, Field blockEntities, boolean oldEntities, boolean oldBlockEntities) {
			this.config = config;
			this.entities = entities;
			this.blockEntities = blockEntities;
			this.oldEntities = oldEntities;
			this.oldBlockEntities = oldBlockEntities;
		}

		@Override
		public void close() {
			if (this.config == null) {
				return;
			}
			restoreField(this.config, this.entities, this.oldEntities, true, "entity");
			restoreField(this.config, this.blockEntities, this.oldBlockEntities, true, "block-entity");
		}
	}
}
