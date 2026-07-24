package dev.panoramastudio.data;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Filesystem operations for captures stored inside the Panorama Studio library.
 */
public final class PanoramaFiles {
	private PanoramaFiles() {
	}

	/**
	 * Permanently deletes one direct child of the capture-library root.
	 *
	 * <p>The direct-child requirement prevents a malformed record from deleting
	 * the library itself, a nested arbitrary path, or anything outside it.
	 * Symbolic links are deleted as links and are never followed.</p>
	 */
	public static void deleteCaptureFolder(Path root, Path captureFolder) throws IOException {
		Path safeRoot = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
		Path safeFolder = Objects.requireNonNull(captureFolder, "captureFolder").toAbsolutePath().normalize();
		if (!safeFolder.startsWith(safeRoot) || !Objects.equals(safeFolder.getParent(), safeRoot)) {
			throw new IOException("Invalid panorama folder");
		}
		if (!Files.exists(safeFolder, LinkOption.NOFOLLOW_LINKS)) {
			throw new IOException("The panorama folder no longer exists");
		}

		List<Path> paths;
		try (Stream<Path> stream = Files.walk(safeFolder)) {
			paths = stream.sorted(Comparator.reverseOrder()).toList();
		}
		for (Path path : paths) {
			Files.deleteIfExists(path);
		}
	}
}
