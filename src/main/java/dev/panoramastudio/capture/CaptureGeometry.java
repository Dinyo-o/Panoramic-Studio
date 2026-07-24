package dev.panoramastudio.capture;

/**
 * Capture dimensions for a 90-degree cube face with a small overscan border.
 *
 * <p>The renderer sees a wider field of view so screen-space shader effects have
 * real samples beyond every saved edge. The center is cropped back to an exact
 * 90-degree projection before the face is written.</p>
 */
public record CaptureGeometry(
	int faceSize,
	int supersampling,
	int renderSize,
	int readbackSize,
	int cropSize,
	float fieldOfView
) {
	public static final int MAX_RENDER_SIZE = 4096;
	private static final int OVERSCAN_NUMERATOR = 9;
	private static final int OVERSCAN_DENOMINATOR = 8;

	public static CaptureGeometry calculate(int faceSize, int supersampling) {
		if (faceSize <= 0) {
			throw new IllegalArgumentException("Face size must be positive");
		}
		if (supersampling <= 0) {
			throw new IllegalArgumentException("Supersampling must be positive");
		}
		if ((long)faceSize * supersampling > MAX_RENDER_SIZE) {
			throw new IllegalArgumentException("Capture exceeds the maximum render size");
		}

		int desiredReadbackSize = Math.ceilDiv(faceSize * OVERSCAN_NUMERATOR, OVERSCAN_DENOMINATOR);
		if (((desiredReadbackSize - faceSize) & 1) != 0) {
			desiredReadbackSize++;
		}
		int readbackSize = Math.min(desiredReadbackSize, MAX_RENDER_SIZE / supersampling);
		int cropSize;
		if (readbackSize == desiredReadbackSize) {
			cropSize = faceSize;
		} else {
			cropSize = readbackSize * OVERSCAN_DENOMINATOR / OVERSCAN_NUMERATOR;
			if (((readbackSize - cropSize) & 1) != 0) {
				cropSize--;
			}
		}

		if (cropSize <= 0 || cropSize > readbackSize) {
			throw new IllegalStateException("Could not calculate a valid panorama crop");
		}

		float fieldOfView = (float)Math.toDegrees(2.0 * Math.atan((double)readbackSize / cropSize));
		return new CaptureGeometry(
			faceSize,
			supersampling,
			readbackSize * supersampling,
			readbackSize,
			cropSize,
			fieldOfView
		);
	}
}
