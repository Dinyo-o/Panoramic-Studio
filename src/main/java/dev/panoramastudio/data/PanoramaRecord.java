package dev.panoramastudio.data;

import java.util.Objects;

/**
 * A flat, Gson-friendly panorama index entry, including its portable folder name.
 */
public record PanoramaRecord(
	String id,
	String name,
	String capturedAt,
	String server,
	String dimension,
	PanoramaMetadata.Position position,
	int faceSize,
	String folder
) {
	public PanoramaRecord {
		PanoramaMetadata validated = new PanoramaMetadata(
			id,
			name,
			capturedAt,
			server,
			dimension,
			position,
			faceSize
		);
		id = validated.id();
		name = validated.name();
		capturedAt = validated.capturedAt();
		server = validated.server();
		dimension = validated.dimension();
		position = validated.position();
		folder = requireFolder(folder);
	}

	public PanoramaRecord(PanoramaMetadata metadata, String folder) {
		this(
			Objects.requireNonNull(metadata, "metadata").id(),
			metadata.name(),
			metadata.capturedAt(),
			metadata.server(),
			metadata.dimension(),
			metadata.position(),
			metadata.faceSize(),
			folder
		);
	}

	public PanoramaMetadata metadata() {
		return new PanoramaMetadata(id, name, capturedAt, server, dimension, position, faceSize);
	}

	private static String requireFolder(String value) {
		Objects.requireNonNull(value, "folder");
		if (value.isBlank()) {
			throw new IllegalArgumentException("folder must not be blank");
		}
		return value;
	}
}
