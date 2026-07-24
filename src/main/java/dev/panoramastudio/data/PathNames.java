package dev.panoramastudio.data;

import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Cross-platform file and directory name sanitization.
 */
public final class PathNames {
	private static final int MAX_CODE_POINTS = 96;
	private static final String FALLBACK_NAME = "panorama";
	private static final String INVALID_CHARACTERS = "<>:\"/\\|?*";
	private static final Set<String> WINDOWS_RESERVED_NAMES = Set.of(
		"CON", "PRN", "AUX", "NUL",
		"COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
		"LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
	);

	private PathNames() {
	}

	/**
	 * Produces a single safe path segment on Windows and macOS.
	 */
	public static String sanitizeFileName(String requestedName) {
		if (requestedName == null) {
			return FALLBACK_NAME;
		}

		String normalized = Normalizer.normalize(requestedName, Normalizer.Form.NFKC).strip();
		StringBuilder sanitized = new StringBuilder(normalized.length());
		boolean previousReplacement = false;
		boolean pendingWhitespace = false;

		for (int offset = 0; offset < normalized.length();) {
			int codePoint = normalized.codePointAt(offset);
			offset += Character.charCount(codePoint);

			if (isInvalid(codePoint)) {
				if (!previousReplacement && !sanitized.isEmpty()) {
					sanitized.append('_');
				}
				previousReplacement = true;
				pendingWhitespace = false;
				continue;
			}

			if (Character.isWhitespace(codePoint)) {
				pendingWhitespace = !sanitized.isEmpty();
				continue;
			}

			if (codePoint == '.' && sanitized.isEmpty()) {
				continue;
			}
			if (pendingWhitespace && !previousReplacement) {
				sanitized.append(' ');
			}
			sanitized.appendCodePoint(codePoint);
			previousReplacement = false;
			pendingWhitespace = false;
		}

		String result = trimUnsafeEdges(sanitized.toString());
		result = limitCodePoints(result, MAX_CODE_POINTS);
		result = trimUnsafeEdges(result);
		if (result.isEmpty() || result.equals(".") || result.equals("..")) {
			return FALLBACK_NAME;
		}

		String stem = result;
		int dot = stem.indexOf('.');
		if (dot >= 0) {
			stem = stem.substring(0, dot);
		}
		if (WINDOWS_RESERVED_NAMES.contains(stem.toUpperCase(Locale.ROOT))) {
			result = "_" + result;
		}
		return result;
	}

	/**
	 * Alias that reads naturally when sanitizing a user-visible panorama name.
	 */
	public static String sanitizeName(String requestedName) {
		return sanitizeFileName(requestedName);
	}

	/**
	 * Resolves a sanitized direct child without allowing path traversal.
	 */
	public static Path safeResolve(Path parent, String requestedName) {
		Objects.requireNonNull(parent, "parent");
		Path normalizedParent = parent.toAbsolutePath().normalize();
		Path resolved = normalizedParent.resolve(sanitizeFileName(requestedName)).normalize();
		if (!resolved.startsWith(normalizedParent)) {
			throw new IllegalArgumentException("Resolved path escapes its parent");
		}
		return resolved;
	}

	private static boolean isInvalid(int codePoint) {
		return Character.isISOControl(codePoint)
			|| codePoint == 0
			|| INVALID_CHARACTERS.indexOf(codePoint) >= 0;
	}

	private static String trimUnsafeEdges(String value) {
		int start = 0;
		int end = value.length();
		while (start < end && isUnsafeEdge(value.charAt(start))) {
			start++;
		}
		while (end > start && isUnsafeEdge(value.charAt(end - 1))) {
			end--;
		}
		return value.substring(start, end);
	}

	private static boolean isUnsafeEdge(char character) {
		return character == ' ' || character == '.';
	}

	private static String limitCodePoints(String value, int maximum) {
		int count = value.codePointCount(0, value.length());
		if (count <= maximum) {
			return value;
		}
		return value.substring(0, value.offsetByCodePoints(0, maximum));
	}
}
