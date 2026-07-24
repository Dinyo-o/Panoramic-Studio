package dev.panoramastudio.pack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.panoramastudio.PanoramaStudioClient;
import dev.panoramastudio.config.ConfigManager;
import dev.panoramastudio.data.PanoramaRecord;
import dev.panoramastudio.data.PathNames;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.util.Util;

public final class ResourcePackExporter {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String GENERATED_MARKER = "panorama_studio.generated";

	private ResourcePackExporter() {
	}

	public static CompletableFuture<Path> export(Minecraft minecraft, Path captureFolder, PanoramaRecord record, String requestedName) {
		String displayName = requestedName == null || requestedName.isBlank() ? "My Panorama" : requestedName.strip();
		Path resourcePackDirectory = minecraft.getResourcePackDirectory();
		boolean autoEnable = ConfigManager.get().autoEnableResourcePacks;
		return CompletableFuture.supplyAsync(() -> {
			try {
				return exportFiles(resourcePackDirectory, captureFolder, record, displayName);
			} catch (IOException exception) {
				throw new CompletionException(exception);
			}
		}, Util.ioPool()).thenComposeAsync(finalPack -> {
			if (!autoEnable) {
				return CompletableFuture.completedFuture(finalPack);
			}
			try {
				return enable(minecraft, finalPack.getFileName().toString()).thenApply(ignored -> finalPack);
			} catch (IOException exception) {
				return CompletableFuture.failedFuture(exception);
			}
		}, minecraft);
	}

	private static Path exportFiles(Path resourcePackDirectory, Path captureFolder, PanoramaRecord record, String displayName) throws IOException {
		String fileBase = PathNames.sanitizeFileName(displayName);
		Path finalPack = ResourcePackArchive.nextAvailable(resourcePackDirectory, fileBase);
		String temporarySuffix = ".tmp-" + UUID.randomUUID().toString().substring(0, 8);
		Path packFolder = finalPack.resolveSibling("." + finalPack.getFileName() + temporarySuffix + "-contents");
		Path temporaryZip = finalPack.resolveSibling("." + finalPack.getFileName() + temporarySuffix);
		boolean published = false;
		try {
			Path panoramaFolder = packFolder.resolve("assets/minecraft/textures/gui/title/background");
			Files.createDirectories(panoramaFolder);

			for (int face = 0; face < 6; face++) {
				Path source = captureFolder.resolve("face_" + face + ".png");
				if (!Files.isRegularFile(source)) {
					throw new IOException("Missing captured cube face: " + source.getFileName());
				}
				Files.copy(source, panoramaFolder.resolve("panorama_" + face + ".png"), StandardCopyOption.COPY_ATTRIBUTES);
			}

			writeMetadata(packFolder, displayName, record);
			writePackIcon(captureFolder.resolve("preview.png"), packFolder.resolve("pack.png"));
			ResourcePackArchive.write(packFolder, temporaryZip);
			publish(temporaryZip, finalPack);
			published = true;
		} finally {
			deleteTemporary(packFolder);
			if (!published) {
				deleteTemporaryFile(temporaryZip);
			}
		}
		return finalPack;
	}

	private static void writeMetadata(Path packFolder, String displayName, PanoramaRecord record) throws IOException {
		JsonObject pack = new JsonObject();
		JsonObject description = new JsonObject();
		String source = record.server().isBlank() ? "an unknown world" : record.server();
		description.addProperty(
			"text",
			displayName + " — captured in " + friendlyDimension(record.dimension()) + " on " + source + ". Made with Panorama Studio."
		);
		pack.add("description", description);
		pack.add("min_format", version(75, 0));
		pack.add("max_format", version(75, 0));
		pack.addProperty("pack_format", 75);
		JsonObject root = new JsonObject();
		root.add("pack", pack);

		try (Writer writer = Files.newBufferedWriter(packFolder.resolve("pack.mcmeta"), StandardCharsets.UTF_8)) {
			GSON.toJson(root, writer);
		}
		Files.writeString(packFolder.resolve(GENERATED_MARKER), "Panorama Studio 1\n", StandardCharsets.UTF_8);
	}

	private static JsonArray version(int major, int minor) {
		JsonArray value = new JsonArray();
		value.add(major);
		value.add(minor);
		return value;
	}

	private static void writePackIcon(Path preview, Path destination) {
		if (!Files.isRegularFile(preview)) {
			return;
		}
		try {
			BufferedImage source = ImageIO.read(preview.toFile());
			if (source == null) {
				return;
			}
			int side = Math.min(source.getWidth(), source.getHeight());
			int x = (source.getWidth() - side) / 2;
			int y = (source.getHeight() - side) / 2;
			BufferedImage icon = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
			Graphics2D graphics = icon.createGraphics();
			graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			graphics.drawImage(source, 0, 0, 128, 128, x, y, x + side, y + side, null);
			graphics.dispose();
			ImageIO.write(icon, "PNG", destination.toFile());
		} catch (IOException ignored) {
			// A pack icon is optional; the six panorama faces and metadata are the pack.
		}
	}

	private static CompletableFuture<Void> enable(Minecraft minecraft, String folderName) throws IOException {
		PackRepository repository = minecraft.getResourcePackRepository();
		Set<String> before = new HashSet<>(repository.getAvailableIds());
		List<String> previousSelection = repository.getSelectedPacks().stream().map(Pack::getId).toList();
		repository.reload();
		String expected = "file/" + folderName;
		String id = repository.getAvailableIds()
			.stream()
			.filter(candidate -> !before.contains(candidate))
			.filter(candidate -> candidate.equals(expected))
			.findFirst()
			.orElse(expected);
		if (!repository.isAvailable(id)) {
			throw new IOException("Minecraft did not discover the generated resource pack");
		}

		List<String> selected = repository.getSelectedPacks().stream()
			.filter(pack -> !isGenerated(pack))
			.map(Pack::getId)
			.collect(java.util.stream.Collectors.toCollection(ArrayList::new));
		repository.setSelected(selected);
		if (!repository.addPack(id)) {
			throw new IOException("Minecraft could not enable the generated resource pack");
		}
		return saveSelectionAndReload(minecraft, repository).orTimeout(120L, TimeUnit.SECONDS).whenComplete((ignored, throwable) -> {
			if (throwable != null) {
				minecraft.schedule(() -> {
					repository.setSelected(previousSelection);
					minecraft.options.updateResourcePacks(repository);
				});
			}
		});
	}

	private static CompletableFuture<Void> saveSelectionAndReload(Minecraft minecraft, PackRepository repository) {
		minecraft.options.resourcePacks.clear();
		minecraft.options.incompatibleResourcePacks.clear();
		for (Pack pack : repository.getSelectedPacks()) {
			if (pack.isFixedPosition()) {
				continue;
			}
			minecraft.options.resourcePacks.add(pack.getId());
			if (!pack.getCompatibility().isCompatible()) {
				minecraft.options.incompatibleResourcePacks.add(pack.getId());
			}
		}
		minecraft.options.save();
		return minecraft.reloadResourcePacks();
	}

	private static boolean isGenerated(Pack pack) {
		try (PackResources resources = pack.open()) {
			return resources.getRootResource(GENERATED_MARKER) != null;
		} catch (Exception exception) {
			PanoramaStudioClient.LOGGER.debug("Could not inspect resource pack {}", pack.getId(), exception);
			return false;
		}
	}

	private static void publish(Path temporary, Path destination) throws IOException {
		try {
			Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException exception) {
			Files.move(temporary, destination);
		}
	}

	private static void deleteTemporary(Path temporary) {
		if (!Files.exists(temporary)) {
			return;
		}
		try {
			List<Path> paths;
			try (Stream<Path> stream = Files.walk(temporary)) {
				paths = stream.sorted(Comparator.reverseOrder()).toList();
			}
			for (Path path : paths) {
				Files.deleteIfExists(path);
			}
		} catch (IOException exception) {
			PanoramaStudioClient.LOGGER.warn("Could not clean up temporary resource-pack folder {}", temporary, exception);
		}
	}

	private static void deleteTemporaryFile(Path temporary) {
		try {
			Files.deleteIfExists(temporary);
		} catch (IOException exception) {
			PanoramaStudioClient.LOGGER.warn("Could not clean up temporary resource-pack ZIP {}", temporary, exception);
		}
	}

	private static String friendlyDimension(String dimension) {
		return switch (dimension) {
			case "minecraft:overworld" -> "the Overworld";
			case "minecraft:the_nether" -> "the Nether";
			case "minecraft:the_end" -> "the End";
			default -> dimension;
		};
	}
}
