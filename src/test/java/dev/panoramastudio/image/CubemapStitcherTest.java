package dev.panoramastudio.image;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class CubemapStitcherTest {
	private static final int FACE_SIZE = 16;

	@Test
	void createsFourByTwoFaceEquirectangularImage() {
		BufferedImage output = CubemapStitcher.stitch(solidFaces());

		assertEquals(FACE_SIZE * 4, output.getWidth());
		assertEquals(FACE_SIZE * 2, output.getHeight());
		assertEquals(BufferedImage.TYPE_INT_ARGB, output.getType());
	}

	@Test
	void mapsCardinalDirectionsAndPolesToTheirFaces() {
		BufferedImage output = CubemapStitcher.stitch(solidFaces());
		int equator = output.getHeight() / 2;

		assertColor(Color.BLUE, output, 0, equator); // back, at the longitude seam
		assertColor(Color.YELLOW, output, output.getWidth() / 4, equator); // left
		assertColor(Color.RED, output, output.getWidth() / 2, equator); // front
		assertColor(Color.GREEN, output, output.getWidth() * 3 / 4, equator); // right
		assertColor(Color.CYAN, output, output.getWidth() / 2, 0); // up
		assertColor(Color.MAGENTA, output, output.getWidth() / 2, output.getHeight() - 1); // down
	}

	@Test
	void rejectsMismatchedOrNonSquareFaces() {
		BufferedImage[] faces = solidFaces();
		faces[2] = new BufferedImage(FACE_SIZE, FACE_SIZE - 1, BufferedImage.TYPE_INT_ARGB);

		assertThrows(IllegalArgumentException.class, () -> CubemapStitcher.stitch(faces));
	}

	private static BufferedImage[] solidFaces() {
		return new BufferedImage[] {
			solid(Color.RED),
			solid(Color.GREEN),
			solid(Color.BLUE),
			solid(Color.YELLOW),
			solid(Color.CYAN),
			solid(Color.MAGENTA)
		};
	}

	private static BufferedImage solid(Color color) {
		BufferedImage image = new BufferedImage(FACE_SIZE, FACE_SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			graphics.setColor(color);
			graphics.fillRect(0, 0, FACE_SIZE, FACE_SIZE);
		} finally {
			graphics.dispose();
		}
		return image;
	}

	private static void assertColor(Color expected, BufferedImage image, int x, int y) {
		assertEquals(expected.getRGB(), image.getRGB(x, y));
	}
}
