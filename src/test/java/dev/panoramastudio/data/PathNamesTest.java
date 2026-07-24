package dev.panoramastudio.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class PathNamesTest {
	@Test
	void sanitizesCharactersInvalidOnWindowsAndMacOs() {
		assertEquals("My_Panorama_2026", PathNames.sanitizeName("  My: Panorama / 2026.  "));
		assertEquals("My Title Panorama", PathNames.sanitizeFileName("My Title Panorama"));
		assertEquals("_CON", PathNames.sanitizeFileName("CON"));
		assertEquals("panorama", PathNames.sanitizeFileName("../"));
		assertEquals("panorama", PathNames.sanitizeFileName(null));
	}

	@Test
	void safeResolveAlwaysReturnsADirectChild() {
		Path parent = Path.of("captures").toAbsolutePath().normalize();
		Path result = PathNames.safeResolve(parent, "../../outside\\pack:name");

		assertEquals(parent, result.getParent());
		assertTrue(result.startsWith(parent));
		assertEquals("outside_pack_name", result.getFileName().toString());
	}
}
