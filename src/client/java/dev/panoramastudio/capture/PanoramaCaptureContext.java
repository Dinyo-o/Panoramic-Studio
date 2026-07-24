package dev.panoramastudio.capture;

/**
 * Short-lived render context shared with optional renderer compatibility
 * mixins. It is active only while the six cube faces are being rendered, not
 * while their PNG files are being written or stitched.
 */
public final class PanoramaCaptureContext {
	public static final long INACTIVE_RENDER_TOKEN = Long.MIN_VALUE;
	private static long nextSessionId;
	private static long nextRenderToken;
	private static long activeSessionId;
	private static volatile long activeRenderToken = INACTIVE_RENDER_TOKEN;
	private static volatile float activeFieldOfView = Float.NaN;

	private PanoramaCaptureContext() {
	}

	public static synchronized Session begin(float fieldOfView) {
		if (!Float.isFinite(fieldOfView) || fieldOfView < 90.0F || fieldOfView >= 180.0F) {
			throw new IllegalArgumentException("Invalid panorama field of view: " + fieldOfView);
		}
		if (activeSessionId != 0L) {
			throw new IllegalStateException("A panorama render context is already active");
		}

		long sessionId = ++nextSessionId;
		activeSessionId = sessionId;
		activeRenderToken = INACTIVE_RENDER_TOKEN;
		activeFieldOfView = fieldOfView;
		return new Session(sessionId);
	}

	public static long currentRenderToken() {
		return activeRenderToken;
	}

	public static float currentFieldOfView() {
		return activeFieldOfView;
	}

	public static final class Session implements AutoCloseable {
		private final long sessionId;
		private boolean closed;

		private Session(long sessionId) {
			this.sessionId = sessionId;
		}

		public void beginRenderPass() {
			synchronized (PanoramaCaptureContext.class) {
				if (this.closed || activeSessionId != this.sessionId) {
					throw new IllegalStateException("The panorama render context is no longer active");
				}
				activeRenderToken = ++nextRenderToken;
			}
		}

		@Override
		public void close() {
			synchronized (PanoramaCaptureContext.class) {
				if (this.closed) {
					return;
				}
				this.closed = true;
				if (activeSessionId == this.sessionId) {
					activeSessionId = 0L;
					activeRenderToken = INACTIVE_RENDER_TOKEN;
					activeFieldOfView = Float.NaN;
				}
			}
		}
	}
}
