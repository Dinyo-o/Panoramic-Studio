package dev.panoramastudio.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.panoramastudio.PanoramaStudioClient;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("panorama_studio.json");
	private static PanoramaConfig config = load();

	private ConfigManager() {
	}

	public static PanoramaConfig get() {
		return config;
	}

	public static void save() {
		config.validate();
		try {
			Files.createDirectories(PATH.getParent());
			try (Writer writer = Files.newBufferedWriter(PATH, StandardCharsets.UTF_8)) {
				GSON.toJson(config, writer);
			}
		} catch (IOException exception) {
			PanoramaStudioClient.LOGGER.error("Could not save Panorama Studio config", exception);
		}
	}

	private static PanoramaConfig load() {
		if (Files.isRegularFile(PATH)) {
			try (Reader reader = Files.newBufferedReader(PATH, StandardCharsets.UTF_8)) {
				PanoramaConfig loaded = GSON.fromJson(reader, PanoramaConfig.class);
				if (loaded != null) {
					loaded.validate();
					return loaded;
				}
			} catch (Exception exception) {
				PanoramaStudioClient.LOGGER.warn("Could not read Panorama Studio config; using defaults", exception);
			}
		}
		PanoramaConfig defaults = new PanoramaConfig();
		defaults.validate();
		return defaults;
	}
}
