package dev.panoramastudio.data;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PanoramaMetadataTest {
	@Test
	void rejectsMalformedCaptureTimestamp() {
		assertThrows(
			IllegalArgumentException.class,
			() -> new PanoramaMetadata(
				"capture",
				"Capture",
				"not-a-timestamp",
				"World",
				"minecraft:overworld",
				new PanoramaMetadata.Position(0.0, 64.0, 0.0),
				1024
			)
		);
	}
}
