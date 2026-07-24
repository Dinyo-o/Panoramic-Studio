package dev.panoramastudio.image;

import java.awt.image.BufferedImage;
import java.util.Objects;

/**
 * Reconciles the outer texels shared by adjacent cubemap faces.
 *
 * <p>Overscan gives screen-space effects enough source pixels, but two shader
 * projections can still round their final edge color differently. Making each
 * edge pair (and each three-face corner) identical removes that last hairline
 * without changing any interior pixel.</p>
 */
public final class CubemapSeamBlender {
	private static final int FRONT = 0;
	private static final int RIGHT = 1;
	private static final int BACK = 2;
	private static final int LEFT = 3;
	private static final int UP = 4;
	private static final int DOWN = 5;

	private CubemapSeamBlender() {
	}

	public static void blend(BufferedImage... faces) {
		int size = validate(faces);
		int last = size - 1;

		blendEdge(faces, FRONT, Edge.LEFT, LEFT, Edge.RIGHT, false, last);
		blendEdge(faces, FRONT, Edge.RIGHT, RIGHT, Edge.LEFT, false, last);
		blendEdge(faces, FRONT, Edge.TOP, UP, Edge.BOTTOM, false, last);
		blendEdge(faces, FRONT, Edge.BOTTOM, DOWN, Edge.TOP, false, last);
		blendEdge(faces, RIGHT, Edge.RIGHT, BACK, Edge.LEFT, false, last);
		blendEdge(faces, RIGHT, Edge.TOP, UP, Edge.RIGHT, true, last);
		blendEdge(faces, RIGHT, Edge.BOTTOM, DOWN, Edge.RIGHT, false, last);
		blendEdge(faces, BACK, Edge.RIGHT, LEFT, Edge.LEFT, false, last);
		blendEdge(faces, BACK, Edge.TOP, UP, Edge.TOP, true, last);
		blendEdge(faces, BACK, Edge.BOTTOM, DOWN, Edge.BOTTOM, true, last);
		blendEdge(faces, LEFT, Edge.TOP, UP, Edge.LEFT, false, last);
		blendEdge(faces, LEFT, Edge.BOTTOM, DOWN, Edge.LEFT, true, last);

		blendCorner(faces, point(FRONT, last, 0), point(RIGHT, 0, 0), point(UP, last, last));
		blendCorner(faces, point(FRONT, 0, 0), point(LEFT, last, 0), point(UP, 0, last));
		blendCorner(faces, point(FRONT, last, last), point(RIGHT, 0, last), point(DOWN, last, 0));
		blendCorner(faces, point(FRONT, 0, last), point(LEFT, last, last), point(DOWN, 0, 0));
		blendCorner(faces, point(BACK, 0, 0), point(RIGHT, last, 0), point(UP, last, 0));
		blendCorner(faces, point(BACK, last, 0), point(LEFT, 0, 0), point(UP, 0, 0));
		blendCorner(faces, point(BACK, 0, last), point(RIGHT, last, last), point(DOWN, last, last));
		blendCorner(faces, point(BACK, last, last), point(LEFT, 0, last), point(DOWN, 0, last));
	}

	private static void blendEdge(
		BufferedImage[] faces,
		int firstFace,
		Edge firstEdge,
		int secondFace,
		Edge secondEdge,
		boolean reversed,
		int last
	) {
		for (int index = 1; index < last; index++) {
			Point first = firstEdge.point(firstFace, index, last);
			Point second = secondEdge.point(secondFace, reversed ? last - index : index, last);
			int color = average(
				faces[first.face()].getRGB(first.x(), first.y()),
				faces[second.face()].getRGB(second.x(), second.y())
			);
			faces[first.face()].setRGB(first.x(), first.y(), color);
			faces[second.face()].setRGB(second.x(), second.y(), color);
		}
	}

	private static void blendCorner(BufferedImage[] faces, Point first, Point second, Point third) {
		int color = average(
			faces[first.face()].getRGB(first.x(), first.y()),
			faces[second.face()].getRGB(second.x(), second.y()),
			faces[third.face()].getRGB(third.x(), third.y())
		);
		faces[first.face()].setRGB(first.x(), first.y(), color);
		faces[second.face()].setRGB(second.x(), second.y(), color);
		faces[third.face()].setRGB(third.x(), third.y(), color);
	}

	private static int average(int... colors) {
		int alpha = 0;
		int red = 0;
		int green = 0;
		int blue = 0;
		for (int color : colors) {
			alpha += color >>> 24;
			red += (color >>> 16) & 0xff;
			green += (color >>> 8) & 0xff;
			blue += color & 0xff;
		}
		int rounding = colors.length / 2;
		return ((alpha + rounding) / colors.length << 24)
			| ((red + rounding) / colors.length << 16)
			| ((green + rounding) / colors.length << 8)
			| ((blue + rounding) / colors.length);
	}

	private static Point point(int face, int x, int y) {
		return new Point(face, x, y);
	}

	private static int validate(BufferedImage[] faces) {
		Objects.requireNonNull(faces, "faces");
		if (faces.length != CubemapStitcher.FACE_COUNT) {
			throw new IllegalArgumentException("Expected exactly six cubemap faces, got " + faces.length);
		}

		int size = -1;
		for (int face = 0; face < faces.length; face++) {
			BufferedImage image = Objects.requireNonNull(faces[face], "faces[" + face + "]");
			if (image.getWidth() != image.getHeight()) {
				throw new IllegalArgumentException("Cubemap face " + face + " is not square");
			}
			if (size < 0) {
				size = image.getWidth();
			} else if (size != image.getWidth()) {
				throw new IllegalArgumentException("All cubemap faces must have the same dimensions");
			}
		}
		if (size < 2) {
			throw new IllegalArgumentException("Cubemap faces must be at least 2 × 2");
		}
		return size;
	}

	private enum Edge {
		LEFT {
			@Override
			Point point(int face, int index, int last) {
				return new Point(face, 0, index);
			}
		},
		RIGHT {
			@Override
			Point point(int face, int index, int last) {
				return new Point(face, last, index);
			}
		},
		TOP {
			@Override
			Point point(int face, int index, int last) {
				return new Point(face, index, 0);
			}
		},
		BOTTOM {
			@Override
			Point point(int face, int index, int last) {
				return new Point(face, index, last);
			}
		};

		abstract Point point(int face, int index, int last);
	}

	private record Point(int face, int x, int y) {
	}
}
