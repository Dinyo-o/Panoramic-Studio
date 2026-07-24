package dev.panoramastudio.pack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class ResourcePackArchive {
	private ResourcePackArchive() {
	}

	static Path nextAvailable(Path parent, String requestedBase) throws IOException {
		Files.createDirectories(parent);
		String stem = requestedBase.toLowerCase(Locale.ROOT).endsWith(".zip")
			? requestedBase.substring(0, requestedBase.length() - 4)
			: requestedBase;
		if (stem.isBlank()) {
			stem = "panorama";
		}
		Path candidate = parent.resolve(stem + ".zip");
		int suffix = 2;
		while (Files.exists(candidate)) {
			candidate = parent.resolve(stem + "_" + suffix++ + ".zip");
		}
		return candidate;
	}

	static void write(Path sourceFolder, Path destination) throws IOException {
		try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(destination), StandardCharsets.UTF_8);
			Stream<Path> paths = Files.walk(sourceFolder)) {
			for (Path path : paths.filter(Files::isRegularFile).sorted().toList()) {
				String entryName = sourceFolder.relativize(path).toString().replace('\\', '/');
				ZipEntry entry = new ZipEntry(entryName);
				entry.setTime(Files.getLastModifiedTime(path).toMillis());
				zip.putNextEntry(entry);
				Files.copy(path, zip);
				zip.closeEntry();
			}
		}
	}
}
