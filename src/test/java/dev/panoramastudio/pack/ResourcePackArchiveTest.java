package dev.panoramastudio.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ResourcePackArchiveTest {
	@TempDir
	Path temporary;

	@Test
	void createsMinecraftPackZipWithRootMetadataAndNestedTextures() throws Exception {
		Path source = Files.createDirectory(this.temporary.resolve("contents"));
		Files.writeString(source.resolve("pack.mcmeta"), "{\"pack\":{}}", StandardCharsets.UTF_8);
		Path panorama = Files.createDirectories(source.resolve("assets/minecraft/textures/gui/title/background"));
		Files.write(panorama.resolve("panorama_0.png"), new byte[] {1, 2, 3});
		Path output = this.temporary.resolve("My Panorama.zip");

		ResourcePackArchive.write(source, output);

		try (ZipFile zip = new ZipFile(output.toFile(), StandardCharsets.UTF_8)) {
			assertNotNull(zip.getEntry("pack.mcmeta"));
			assertNotNull(zip.getEntry("assets/minecraft/textures/gui/title/background/panorama_0.png"));
			assertEquals(
				"{\"pack\":{}}",
				new String(zip.getInputStream(zip.getEntry("pack.mcmeta")).readAllBytes(), StandardCharsets.UTF_8)
			);
		}
	}

	@Test
	void addsZipExtensionOnceAndUsesCollisionSuffix() throws Exception {
		assertEquals(
			"My Panorama.zip",
			ResourcePackArchive.nextAvailable(this.temporary, "My Panorama").getFileName().toString()
		);
		Files.createFile(this.temporary.resolve("My Panorama.zip"));
		assertEquals(
			"My Panorama_2.zip",
			ResourcePackArchive.nextAvailable(this.temporary, "My Panorama.zip").getFileName().toString()
		);
	}
}
