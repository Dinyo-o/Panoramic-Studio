package dev.panoramastudio.data;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class PanoramaFilters {
	private static final Comparator<PanoramaRecord> CAPTURE_TIME = Comparator.comparing(record -> Instant.parse(record.capturedAt()));

	private PanoramaFilters() {
	}

	public static List<PanoramaRecord> apply(
		List<PanoramaRecord> records,
		Mode mode,
		boolean newestFirst,
		String dimension,
		String server
	) {
		List<PanoramaRecord> filtered = new ArrayList<>(records);
		if (mode == Mode.DIMENSION && dimension != null) {
			filtered.removeIf(record -> !record.dimension().equals(dimension));
		} else if (mode == Mode.SERVER && server != null) {
			filtered.removeIf(record -> !record.server().equals(server));
		}

		Comparator<PanoramaRecord> comparator = CAPTURE_TIME;
		if (mode != Mode.DATE || newestFirst) {
			comparator = comparator.reversed();
		}
		filtered.sort(comparator);
		return List.copyOf(filtered);
	}

	public enum Mode {
		DATE,
		DIMENSION,
		SERVER
	}
}
