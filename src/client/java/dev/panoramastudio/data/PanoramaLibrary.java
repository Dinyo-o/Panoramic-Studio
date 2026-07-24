package dev.panoramastudio.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.panoramastudio.PanoramaStudioClient;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;

public final class PanoramaLibrary {
	public static final String METADATA_FILE = "metadata.json";
	public static final String PREVIEW_FILE = "preview.png";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path root;

	public PanoramaLibrary(Minecraft minecraft) {
		this(minecraft.gameDirectory.toPath().resolve("screenshots").resolve("panorama_studio"));
	}

	public PanoramaLibrary(Path root) {
		this.root = root.toAbsolutePath().normalize();
	}

	public Path root() {
		return this.root;
	}

	public Path createCaptureFolder(String id) throws IOException {
		Files.createDirectories(this.root);
		Path folder = this.root.resolve(PathNames.sanitizeFileName(id)).normalize();
		if (!folder.getParent().equals(this.root)) {
			throw new IOException("Invalid capture folder");
		}
		return Files.createDirectory(folder);
	}

	public List<PanoramaRecord> load() {
		if (!Files.isDirectory(this.root)) {
			return List.of();
		}
		List<PanoramaRecord> records = new ArrayList<>();
		try (Stream<Path> children = Files.list(this.root)) {
			children.filter(Files::isDirectory).forEach(folder -> read(folder).ifPresent(records::add));
		} catch (IOException exception) {
			PanoramaStudioClient.LOGGER.warn("Could not scan the panorama library", exception);
		}
		records.sort(Comparator.comparing(PanoramaRecord::capturedAt).reversed());
		return List.copyOf(records);
	}

	public void write(Path folder, PanoramaMetadata metadata) throws IOException {
		Files.createDirectories(folder);
		try (Writer writer = Files.newBufferedWriter(folder.resolve(METADATA_FILE), StandardCharsets.UTF_8)) {
			GSON.toJson(metadata, writer);
		}
	}

	public PanoramaRecord rename(PanoramaRecord record, String requestedName) throws IOException {
		String name = requestedName == null ? "" : requestedName.strip();
		if (name.isBlank()) {
			throw new IOException("The panorama name cannot be empty");
		}
		if (name.length() > 80) {
			name = name.substring(0, 80);
		}
		PanoramaMetadata old = record.metadata();
		PanoramaMetadata renamed = new PanoramaMetadata(
			old.id(),
			name,
			old.capturedAt(),
			old.server(),
			old.dimension(),
			old.position(),
			old.faceSize()
		);
		write(folder(record), renamed);
		return new PanoramaRecord(renamed, record.folder());
	}

	public void delete(PanoramaRecord record) throws IOException {
		PanoramaFiles.deleteCaptureFolder(this.root, folder(record));
	}

	public Path folder(PanoramaRecord record) throws IOException {
		Path folder = this.root.resolve(record.folder()).normalize();
		if (!folder.startsWith(this.root) || !folder.getParent().equals(this.root)) {
			throw new IOException("Panorama path escapes the library");
		}
		return folder;
	}

	public Path preview(PanoramaRecord record) throws IOException {
		return folder(record).resolve(PREVIEW_FILE);
	}

	private java.util.Optional<PanoramaRecord> read(Path folder) {
		Path metadataPath = folder.resolve(METADATA_FILE);
		if (!Files.isRegularFile(metadataPath)) {
			return java.util.Optional.empty();
		}
		try (Reader reader = Files.newBufferedReader(metadataPath, StandardCharsets.UTF_8)) {
			PanoramaMetadata metadata = GSON.fromJson(reader, PanoramaMetadata.class);
			if (metadata == null) {
				return java.util.Optional.empty();
			}
			return java.util.Optional.of(new PanoramaRecord(metadata, folder.getFileName().toString()));
		} catch (Exception exception) {
			PanoramaStudioClient.LOGGER.warn("Skipping invalid panorama metadata at {}", metadataPath, exception);
			return java.util.Optional.empty();
		}
	}
}
