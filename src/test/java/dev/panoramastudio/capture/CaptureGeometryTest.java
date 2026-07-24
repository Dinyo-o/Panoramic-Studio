package dev.panoramastudio.capture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CaptureGeometryTest {
	@Test
	void addsOverscanWhenThereIsRenderHeadroom() {
		CaptureGeometry geometry = CaptureGeometry.calculate(1024, 2);

		assertEquals(2304, geometry.renderSize());
		assertEquals(1152, geometry.readbackSize());
		assertEquals(1024, geometry.cropSize());
		assertTrue(geometry.fieldOfView() > 96.0F && geometry.fieldOfView() < 97.0F);
		assertExactNinetyDegreeCenterProjection(geometry);
	}

	@Test
	void preservesTheRenderCapAndTradesOnlyExcessSupersampling() {
		CaptureGeometry geometry = CaptureGeometry.calculate(2048, 2);

		assertEquals(CaptureGeometry.MAX_RENDER_SIZE, geometry.renderSize());
		assertEquals(2048, geometry.readbackSize());
		assertEquals(1820, geometry.cropSize());
		assertTrue(geometry.fieldOfView() > 96.0F && geometry.fieldOfView() < 97.0F);
		assertExactNinetyDegreeCenterProjection(geometry);
	}

	@Test
	void keepsAFullResolutionCenterCropAtOneTimesSupersampling() {
		CaptureGeometry geometry = CaptureGeometry.calculate(2048, 1);

		assertEquals(2304, geometry.renderSize());
		assertEquals(2304, geometry.readbackSize());
		assertEquals(2048, geometry.cropSize());
	}

	@Test
	void rejectsDimensionsBeyondTheRenderCap() {
		assertThrows(IllegalArgumentException.class, () -> CaptureGeometry.calculate(2048, 4));
	}

	@Test
	void keepsTheCenterCropSymmetricalForOddCustomSizes() {
		CaptureGeometry geometry = CaptureGeometry.calculate(513, 1);

		assertEquals(0, (geometry.readbackSize() - geometry.cropSize()) % 2);
		assertExactNinetyDegreeCenterProjection(geometry);
	}

	private static void assertExactNinetyDegreeCenterProjection(CaptureGeometry geometry) {
		double centerHalfWidth = geometry.cropSize() / 2.0;
		double renderHalfWidth = geometry.readbackSize() / 2.0;
		double edgeTangent = centerHalfWidth / renderHalfWidth
			* Math.tan(Math.toRadians(geometry.fieldOfView() / 2.0));
		assertEquals(1.0, edgeTangent, 0.000001);
	}
}
