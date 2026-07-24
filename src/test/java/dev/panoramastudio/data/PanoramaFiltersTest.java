package dev.panoramastudio.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class PanoramaFiltersTest {
	private final PanoramaRecord oldest = record("old", "2026-01-01T00:00:00Z", "Alpha", "minecraft:overworld");
	private final PanoramaRecord middle = record("middle", "2026-02-01T00:00:00Z", "Beta", "minecraft:the_nether");
	private final PanoramaRecord newest = record("new", "2026-03-01T00:00:00Z", "Alpha", "example:moon");
	private final List<PanoramaRecord> records = List.of(this.middle, this.newest, this.oldest);

	@Test
	void sortsDateInEitherDirection() {
		assertEquals(
			List.of("new", "middle", "old"),
			ids(PanoramaFilters.apply(this.records, PanoramaFilters.Mode.DATE, true, null, null))
		);
		assertEquals(
			List.of("old", "middle", "new"),
			ids(PanoramaFilters.apply(this.records, PanoramaFilters.Mode.DATE, false, null, null))
		);
	}

	@Test
	void filtersDimensionAndKeepsNewestFirst() {
		assertEquals(
			List.of("middle"),
			ids(PanoramaFilters.apply(this.records, PanoramaFilters.Mode.DIMENSION, true, "minecraft:the_nether", null))
		);
		assertEquals(
			List.of("new"),
			ids(PanoramaFilters.apply(this.records, PanoramaFilters.Mode.DIMENSION, true, "example:moon", null))
		);
	}

	@Test
	void filtersServerAndHandlesNoMatches() {
		assertEquals(
			List.of("new", "old"),
			ids(PanoramaFilters.apply(this.records, PanoramaFilters.Mode.SERVER, true, null, "Alpha"))
		);
		assertEquals(
			List.of(),
			PanoramaFilters.apply(this.records, PanoramaFilters.Mode.SERVER, true, null, "Missing")
		);
	}

	private static PanoramaRecord record(String id, String capturedAt, String server, String dimension) {
		return new PanoramaRecord(
			id,
			id,
			capturedAt,
			server,
			dimension,
			new PanoramaMetadata.Position(0.0, 64.0, 0.0),
			1024,
			id
		);
	}

	private static List<String> ids(List<PanoramaRecord> records) {
		return records.stream().map(PanoramaRecord::id).toList();
	}
}
