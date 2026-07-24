package dev.panoramastudio.image;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Objects;

/**
 * Converts a six-face cubemap into a 2:1 equirectangular image.
 *
 * <p>Faces are ordered front, right, back, left, up, and down. All faces must be
 * non-null square images with the same dimensions. The output is four face widths
 * wide and two face widths tall.</p>
 */
public final class CubemapStitcher {
	public static final int FACE_COUNT = 6;

	private static final int FRONT = 0;
	private static final int RIGHT = 1;
	private static final int BACK = 2;
	private static final int LEFT = 3;
	private static final int UP = 4;
	private static final int DOWN = 5;

	private CubemapStitcher() {
	}

	/**
	 * Stitches faces ordered front, right, back, left, up, and down.
	 *
	 * @param faces the six cubemap faces
	 * @return a new ARGB equirectangular image
	 */
	public static BufferedImage stitch(List<BufferedImage> faces) {
		Objects.requireNonNull(faces, "faces");
		return stitch(faces.toArray(BufferedImage[]::new));
	}

	/**
	 * Stitches faces ordered front, right, back, left, up, and down.
	 *
	 * @param faces the six cubemap faces
	 * @return a new ARGB equirectangular image
	 */
	public static BufferedImage stitch(BufferedImage... faces) {
		int faceSize = validateFaces(faces);
		int outputWidth = Math.multiplyExact(faceSize, 4);
		int outputHeight = Math.multiplyExact(faceSize, 2);
		BufferedImage output = new BufferedImage(outputWidth, outputHeight, BufferedImage.TYPE_INT_ARGB);

		for (int y = 0; y < outputHeight; y++) {
			double latitude = Math.PI * (0.5 - ((y + 0.5) / outputHeight));
			double cosLatitude = Math.cos(latitude);
			double directionY = Math.sin(latitude);

			for (int x = 0; x < outputWidth; x++) {
				double longitude = (2.0 * Math.PI * ((x + 0.5) / outputWidth)) - Math.PI;
				double directionX = Math.sin(longitude) * cosLatitude;
				double directionZ = Math.cos(longitude) * cosLatitude;
				FaceCoordinate coordinate = project(directionX, directionY, directionZ);
				output.setRGB(x, y, sampleBilinear(
					faces[coordinate.face()],
					coordinate.u(),
					coordinate.v()
				));
			}
		}

		return output;
	}

	private static int validateFaces(BufferedImage[] faces) {
		Objects.requireNonNull(faces, "faces");
		if (faces.length != FACE_COUNT) {
			throw new IllegalArgumentException("Expected exactly six cubemap faces, got " + faces.length);
		}

		int faceSize = -1;
		for (int index = 0; index < faces.length; index++) {
			BufferedImage face = Objects.requireNonNull(faces[index], "faces[" + index + "]");
			if (face.getWidth() != face.getHeight()) {
				throw new IllegalArgumentException("Cubemap face " + index + " is not square");
			}
			if (faceSize == -1) {
				faceSize = face.getWidth();
			} else if (face.getWidth() != faceSize) {
				throw new IllegalArgumentException("All cubemap faces must have the same dimensions");
			}
		}

		if (faceSize <= 0) {
			throw new IllegalArgumentException("Cubemap faces must not be empty");
		}
		return faceSize;
	}

	private static FaceCoordinate project(double x, double y, double z) {
		double absoluteX = Math.abs(x);
		double absoluteY = Math.abs(y);
		double absoluteZ = Math.abs(z);

		if (absoluteX >= absoluteY && absoluteX >= absoluteZ) {
			if (x >= 0.0) {
				return new FaceCoordinate(RIGHT, -z / absoluteX, -y / absoluteX);
			}
			return new FaceCoordinate(LEFT, z / absoluteX, -y / absoluteX);
		}

		if (absoluteY >= absoluteX && absoluteY >= absoluteZ) {
			if (y >= 0.0) {
				return new FaceCoordinate(UP, x / absoluteY, z / absoluteY);
			}
			return new FaceCoordinate(DOWN, x / absoluteY, -z / absoluteY);
		}

		if (z >= 0.0) {
			return new FaceCoordinate(FRONT, x / absoluteZ, -y / absoluteZ);
		}
		return new FaceCoordinate(BACK, -x / absoluteZ, -y / absoluteZ);
	}

	private static int sampleBilinear(BufferedImage image, double normalizedU, double normalizedV) {
		double pixelX = clamp((normalizedU + 1.0) * 0.5, 0.0, 1.0) * (image.getWidth() - 1);
		double pixelY = clamp((normalizedV + 1.0) * 0.5, 0.0, 1.0) * (image.getHeight() - 1);

		int x0 = (int) Math.floor(pixelX);
		int y0 = (int) Math.floor(pixelY);
		int x1 = Math.min(x0 + 1, image.getWidth() - 1);
		int y1 = Math.min(y0 + 1, image.getHeight() - 1);
		double xWeight = pixelX - x0;
		double yWeight = pixelY - y0;

		int topLeft = image.getRGB(x0, y0);
		int topRight = image.getRGB(x1, y0);
		int bottomLeft = image.getRGB(x0, y1);
		int bottomRight = image.getRGB(x1, y1);

		int alpha = interpolateChannel(topLeft, topRight, bottomLeft, bottomRight, 24, xWeight, yWeight);
		int red = interpolateChannel(topLeft, topRight, bottomLeft, bottomRight, 16, xWeight, yWeight);
		int green = interpolateChannel(topLeft, topRight, bottomLeft, bottomRight, 8, xWeight, yWeight);
		int blue = interpolateChannel(topLeft, topRight, bottomLeft, bottomRight, 0, xWeight, yWeight);
		return (alpha << 24) | (red << 16) | (green << 8) | blue;
	}

	private static int interpolateChannel(
		int topLeft,
		int topRight,
		int bottomLeft,
		int bottomRight,
		int shift,
		double xWeight,
		double yWeight
	) {
		double inverseX = 1.0 - xWeight;
		double inverseY = 1.0 - yWeight;
		double value = (((topLeft >>> shift) & 0xff) * inverseX * inverseY)
			+ (((topRight >>> shift) & 0xff) * xWeight * inverseY)
			+ (((bottomLeft >>> shift) & 0xff) * inverseX * yWeight)
			+ (((bottomRight >>> shift) & 0xff) * xWeight * yWeight);
		return (int) Math.round(value);
	}

	private static double clamp(double value, double minimum, double maximum) {
		return Math.max(minimum, Math.min(maximum, value));
	}

	private record FaceCoordinate(int face, double u, double v) {
	}
}
