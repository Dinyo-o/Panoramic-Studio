package dev.panoramastudio.data;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Objects;

/**
 * Portable capture metadata. Strings are used for identifiers and timestamps so
 * Gson can serialize this record without custom type adapters.
 *
 * @param id unique panorama identifier
 * @param name user-visible panorama name
 * @param capturedAt ISO-8601 capture timestamp
 * @param server server display name or single-player world label
 * @param dimension Minecraft dimension identifier
 * @param position rendered camera position at capture time
 * @param faceSize width and height of each square cubemap face
 */
public record PanoramaMetadata(
	String id,
	String name,
	String capturedAt,
	String server,
	String dimension,
	Position position,
	int faceSize
) {
	public PanoramaMetadata {
		id = requireText(id, "id");
		name = requireText(name, "name");
		capturedAt = requireText(capturedAt, "capturedAt");
		try {
			Instant.parse(capturedAt);
		} catch (DateTimeParseException exception) {
			throw new IllegalArgumentException("capturedAt must be an ISO-8601 instant", exception);
		}
		server = Objects.requireNonNull(server, "server");
		dimension = requireText(dimension, "dimension");
		position = Objects.requireNonNull(position, "position");
		if (faceSize <= 0) {
			throw new IllegalArgumentException("faceSize must be positive");
		}
	}

	private static String requireText(String value, String field) {
		Objects.requireNonNull(value, field);
		if (value.isBlank()) {
			throw new IllegalArgumentException(field + " must not be blank");
		}
		return value;
	}

	/**
	 * A precise, Gson-friendly world position.
	 */
	public record Position(double x, double y, double z) {
		public Position {
			if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
				throw new IllegalArgumentException("Position coordinates must be finite");
			}
		}
	}
}
