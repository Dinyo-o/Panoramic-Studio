package dev.panoramastudio.data;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PanoramaFilesTest {
	@TempDir
	Path temporary;

	@Test
	void deletesOnlyTheSelectedCaptureFolder() throws IOException {
		Path library = Files.createDirectory(this.temporary.resolve("panoramas"));
		Path capture = Files.createDirectory(library.resolve("capture-one"));
		Path nested = Files.createDirectories(capture.resolve("nested"));
		Files.writeString(nested.resolve("face.png"), "capture");
		Path generatedPack = Files.writeString(this.temporary.resolve("My Panorama.zip"), "resource pack");
		Path otherCapture = Files.createDirectory(library.resolve("capture-two"));

		PanoramaFiles.deleteCaptureFolder(library, capture);

		assertFalse(Files.exists(capture));
		assertTrue(Files.isRegularFile(generatedPack));
		assertTrue(Files.isDirectory(otherCapture));
	}

	@Test
	void rejectsTheLibraryRootAndPathsOutsideIt() throws IOException {
		Path library = Files.createDirectory(this.temporary.resolve("panoramas"));
		Path outside = Files.createDirectory(this.temporary.resolve("outside"));

		assertThrows(IOException.class, () -> PanoramaFiles.deleteCaptureFolder(library, library));
		assertThrows(IOException.class, () -> PanoramaFiles.deleteCaptureFolder(library, outside));
	}
}
