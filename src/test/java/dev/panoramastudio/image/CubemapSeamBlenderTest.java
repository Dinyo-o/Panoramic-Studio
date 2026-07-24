package dev.panoramastudio.image;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class CubemapSeamBlenderTest {
	private static final int SIZE = 7;
	private static final int LAST = SIZE - 1;

	@Test
	void makesAllTwelveEdgePairsIdenticalWithTheRequiredOrientation() {
		BufferedImage[] faces = patternedFaces();
		CubemapSeamBlender.blend(faces);

		for (int index = 1; index < LAST; index++) {
			int reverse = LAST - index;
			assertPair(faces, 0, 0, index, 3, LAST, index);
			assertPair(faces, 0, LAST, index, 1, 0, index);
			assertPair(faces, 0, index, 0, 4, index, LAST);
			assertPair(faces, 0, index, LAST, 5, index, 0);
			assertPair(faces, 1, LAST, index, 2, 0, index);
			assertPair(faces, 1, index, 0, 4, LAST, reverse);
			assertPair(faces, 1, index, LAST, 5, LAST, index);
			assertPair(faces, 2, LAST, index, 3, 0, index);
			assertPair(faces, 2, index, 0, 4, reverse, 0);
			assertPair(faces, 2, index, LAST, 5, reverse, LAST);
			assertPair(faces, 3, index, 0, 4, 0, index);
			assertPair(faces, 3, index, LAST, 5, 0, reverse);
		}
	}

	@Test
	void makesEveryThreeFaceCornerIdentical() {
		BufferedImage[] faces = patternedFaces();
		CubemapSeamBlender.blend(faces);

		assertTriple(faces, point(0, LAST, 0), point(1, 0, 0), point(4, LAST, LAST));
		assertTriple(faces, point(0, 0, 0), point(3, LAST, 0), point(4, 0, LAST));
		assertTriple(faces, point(0, LAST, LAST), point(1, 0, LAST), point(5, LAST, 0));
		assertTriple(faces, point(0, 0, LAST), point(3, LAST, LAST), point(5, 0, 0));
		assertTriple(faces, point(2, 0, 0), point(1, LAST, 0), point(4, LAST, 0));
		assertTriple(faces, point(2, LAST, 0), point(3, 0, 0), point(4, 0, 0));
		assertTriple(faces, point(2, 0, LAST), point(1, LAST, LAST), point(5, LAST, LAST));
		assertTriple(faces, point(2, LAST, LAST), point(3, 0, LAST), point(5, 0, LAST));
	}

	@Test
	void leavesInteriorPixelsUntouched() {
		BufferedImage[] faces = patternedFaces();
		int[] centers = new int[faces.length];
		for (int face = 0; face < faces.length; face++) {
			centers[face] = faces[face].getRGB(SIZE / 2, SIZE / 2);
		}

		CubemapSeamBlender.blend(faces);

		for (int face = 0; face < faces.length; face++) {
			assertEquals(centers[face], faces[face].getRGB(SIZE / 2, SIZE / 2));
		}
	}

	private static BufferedImage[] patternedFaces() {
		BufferedImage[] faces = new BufferedImage[CubemapStitcher.FACE_COUNT];
		for (int face = 0; face < faces.length; face++) {
			faces[face] = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < SIZE; y++) {
				for (int x = 0; x < SIZE; x++) {
					int red = face * 32 + x;
					int green = face * 24 + y;
					int blue = face * 16 + x + y;
					faces[face].setRGB(x, y, 0xff000000 | (red << 16) | (green << 8) | blue);
				}
			}
		}
		return faces;
	}

	private static void assertPair(
		BufferedImage[] faces,
		int firstFace,
		int firstX,
		int firstY,
		int secondFace,
		int secondX,
		int secondY
	) {
		assertEquals(faces[firstFace].getRGB(firstX, firstY), faces[secondFace].getRGB(secondX, secondY));
	}

	private static void assertTriple(BufferedImage[] faces, Point first, Point second, Point third) {
		int expected = faces[first.face()].getRGB(first.x(), first.y());
		assertEquals(expected, faces[second.face()].getRGB(second.x(), second.y()));
		assertEquals(expected, faces[third.face()].getRGB(third.x(), third.y()));
	}

	private static Point point(int face, int x, int y) {
		return new Point(face, x, y);
	}

	private record Point(int face, int x, int y) {
	}
}
