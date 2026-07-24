package dev.panoramastudio.capture;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import dev.panoramastudio.PanoramaStudioClient;
import dev.panoramastudio.config.ConfigManager;
import dev.panoramastudio.config.PanoramaConfig;
import dev.panoramastudio.compat.FlawlessFramesCompat;
import dev.panoramastudio.compat.EntityCullingCompat;
import dev.panoramastudio.data.PanoramaLibrary;
import dev.panoramastudio.data.PanoramaMetadata;
import dev.panoramastudio.data.PanoramaRecord;
import dev.panoramastudio.image.CubemapSeamBlender;
import dev.panoramastudio.image.CubemapStitcher;
import dev.panoramastudio.mixin.client.CameraAccessor;
import dev.panoramastudio.mixin.client.GameRendererAccessor;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PanoramicScreenshotParameters;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class PanoramaCaptureService {
	private static final DateTimeFormatter DEFAULT_NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss", Locale.ROOT).withZone(ZoneId.systemDefault());
	private static final PanoramaCaptureService INSTANCE = new PanoramaCaptureService();
	private final AtomicBoolean busy = new AtomicBoolean();

	private PanoramaCaptureService() {
	}

	public static PanoramaCaptureService getInstance() {
		return INSTANCE;
	}

	public boolean isBusy() {
		return this.busy.get();
	}

	public CompletableFuture<PanoramaRecord> capture(Minecraft minecraft) {
		if (minecraft.player == null || minecraft.level == null) {
			return CompletableFuture.failedFuture(new IllegalStateException("Join a world before taking a panorama"));
		}
		if (!this.busy.compareAndSet(false, true)) {
			return CompletableFuture.failedFuture(new IllegalStateException("A panorama is already being processed"));
		}

		PanoramaConfig config = ConfigManager.get();
		config.validate();
		PanoramaLibrary library = new PanoramaLibrary(minecraft);
		Instant capturedAt = Instant.now();
		String id = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)
			.withZone(ZoneId.systemDefault())
			.format(capturedAt) + "-" + UUID.randomUUID().toString().substring(0, 8);

		try {
			Path folder = library.createCaptureFolder(id);
			minecraft.gameRenderer.updateCamera(DeltaTracker.ONE);
			Vec3 cameraPosition = minecraft.gameRenderer.getMainCamera().position();
			PanoramaMetadata metadata = captureMetadata(
				minecraft,
				id,
				capturedAt,
				config.faceResolution,
				cameraPosition
			);
			int warmupFrames = FabricLoader.getInstance().isModLoaded("iris")
				? Math.max(1, config.warmupFramesPerFace)
				: config.warmupFramesPerFace;
			CaptureSettings settings = new CaptureSettings(config.faceResolution, config.supersampling, warmupFrames);
			return renderFaces(minecraft, folder, settings)
				.thenApplyAsync(ignored -> finishCapture(library, folder, metadata), Util.ioPool())
				.whenComplete((record, throwable) -> {
					this.busy.set(false);
					if (throwable != null) {
						PanoramaStudioClient.LOGGER.error("Panorama capture failed", throwable);
					}
				});
		} catch (Throwable throwable) {
			this.busy.set(false);
			return CompletableFuture.failedFuture(throwable);
		}
	}

	private CompletableFuture<Void> renderFaces(Minecraft minecraft, Path folder, CaptureSettings settings) {
		CaptureSequence sequence = new CaptureSequence(minecraft, folder, settings);
		sequence.start();
		return sequence.completion;
	}

	private static void restoreState(
		Minecraft minecraft,
		GameRenderer renderer,
		RenderTarget target,
		int windowWidth,
		int windowHeight,
		int targetWidth,
		int targetHeight,
		boolean blockOutline,
		PanoramicScreenshotParameters panoramicParameters,
		Camera camera,
		Vec3 cameraPosition,
		float cameraYaw,
		float cameraPitch
	) {
		try {
			renderer.setPanoramicScreenshotParameters(panoramicParameters);
		} catch (Throwable throwable) {
			PanoramaStudioClient.LOGGER.error("Could not restore panorama render parameters", throwable);
		}
		try {
			renderer.setRenderBlockOutline(blockOutline);
		} catch (Throwable throwable) {
			PanoramaStudioClient.LOGGER.error("Could not restore the block outline setting", throwable);
		}
		try {
			minecraft.getWindow().setWidth(windowWidth);
			minecraft.getWindow().setHeight(windowHeight);
		} catch (Throwable throwable) {
			PanoramaStudioClient.LOGGER.error("Could not restore the window render dimensions", throwable);
		}
		try {
			target.resize(targetWidth, targetHeight);
		} catch (Throwable throwable) {
			PanoramaStudioClient.LOGGER.error("Could not restore the main render target", throwable);
		}
		try {
			((CameraAccessor)camera).panoramaStudio$setPosition(cameraPosition);
			((CameraAccessor)camera).panoramaStudio$setRotation(cameraYaw, cameraPitch);
		} catch (Throwable throwable) {
			PanoramaStudioClient.LOGGER.error("Could not restore the render camera", throwable);
		}
		if (minecraft.player != null && minecraft.level != null) {
			try {
				renderer.updateCamera(DeltaTracker.ONE);
			} catch (Throwable throwable) {
				PanoramaStudioClient.LOGGER.error("Could not restore the render camera", throwable);
			}
		}
	}

	private PanoramaRecord finishCapture(PanoramaLibrary library, Path folder, PanoramaMetadata metadata) {
		try {
			BufferedImage[] faces = new BufferedImage[6];
			for (int face = 0; face < faces.length; face++) {
				faces[face] = ImageIO.read(folder.resolve("face_" + face + ".png").toFile());
				if (faces[face] == null) {
					throw new IOException("Could not decode cube face " + face);
				}
			}
			CubemapSeamBlender.blend(faces);
			for (int face = 0; face < faces.length; face++) {
				if (!ImageIO.write(faces[face], "PNG", folder.resolve("face_" + face + ".png").toFile())) {
					throw new IOException("No PNG writer is available");
				}
				if (faces[face].getWidth() > 1024) {
					faces[face] = resize(faces[face], 1024);
				}
			}
			BufferedImage preview = CubemapStitcher.stitch(faces);
			if (!ImageIO.write(preview, "PNG", folder.resolve(PanoramaLibrary.PREVIEW_FILE).toFile())) {
				throw new IOException("No PNG writer is available");
			}
			library.write(folder, metadata);
			return new PanoramaRecord(metadata, folder.getFileName().toString());
		} catch (IOException exception) {
			throw new java.io.UncheckedIOException(exception);
		}
	}

	private static BufferedImage resize(BufferedImage source, int size) {
		BufferedImage resized = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = resized.createGraphics();
		try {
			graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			graphics.drawImage(source, 0, 0, size, size, null);
		} finally {
			graphics.dispose();
		}
		return resized;
	}

	private static PanoramaMetadata captureMetadata(
		Minecraft minecraft,
		String id,
		Instant capturedAt,
		int faceSize,
		Vec3 cameraPosition
	) {
		return new PanoramaMetadata(
			id,
			"Panorama " + DEFAULT_NAME.format(capturedAt),
			capturedAt.toString(),
			sourceLabel(minecraft),
			minecraft.level.dimension().identifier().toString(),
			new PanoramaMetadata.Position(cameraPosition.x, cameraPosition.y, cameraPosition.z),
			faceSize
		);
	}

	private static String sourceLabel(Minecraft minecraft) {
		if (minecraft.isLocalServer()) {
			if (minecraft.getSingleplayerServer() != null) {
				String worldName = minecraft.getSingleplayerServer().getWorldData().getLevelName();
				if (worldName != null && !worldName.isBlank()) {
					return "Singleplayer — " + worldName;
				}
			}
			return "Singleplayer";
		}
		ServerData serverData = minecraft.getCurrentServer();
		if (serverData == null) {
			return "Unknown server";
		}
		return serverData.name == null || serverData.name.isBlank() ? serverData.ip : serverData.name;
	}

	private record CaptureSettings(int faceResolution, int supersampling, int warmupFramesPerFace) {
	}

	private static final class CaptureSequence {
		private static final int FACE_COUNT = 6;
		private final Minecraft minecraft;
		private final Path folder;
		private final CaptureSettings settings;
		private final CompletableFuture<Void> completion = new CompletableFuture<>();
		private final CompletableFuture<Void>[] writes;

		private GameRenderer renderer;
		private Camera camera;
		private RenderTarget target;
		private ClientLevel level;
		private CaptureGeometry geometry;
		private Vec3 basePosition;
		private float baseYaw;
		private Vector3f baseForward;
		private FaceState renderState;
		private PanoramaCaptureContext.Session captureContext;
		private EntityCullingCompat.Session entityCulling;
		private boolean compatibilityActive;
		private int queuedFaces;

		@SuppressWarnings("unchecked")
		private CaptureSequence(Minecraft minecraft, Path folder, CaptureSettings settings) {
			this.minecraft = minecraft;
			this.folder = folder;
			this.settings = settings;
			this.writes = (CompletableFuture<Void>[])new CompletableFuture<?>[FACE_COUNT];
			for (int face = 0; face < FACE_COUNT; face++) {
				this.writes[face] = new CompletableFuture<>();
			}
		}

		private void start() {
			Throwable renderingFailure = null;
			try {
				this.prepare();
				this.captureAllFaces();
			} catch (Throwable throwable) {
				renderingFailure = throwable;
			} finally {
				try {
					this.restoreRenderState();
				} finally {
					this.closeCaptureScope();
				}
			}
			this.finishAfterWrites(renderingFailure);
		}

		private void prepare() {
			this.renderer = this.minecraft.gameRenderer;
			this.camera = this.renderer.getMainCamera();
			this.target = this.minecraft.getMainRenderTarget();
			this.level = this.minecraft.level;
			this.geometry = CaptureGeometry.calculate(this.settings.faceResolution, this.settings.supersampling);
			this.renderer.updateCamera(DeltaTracker.ONE);
			this.basePosition = this.camera.position();
			this.baseYaw = this.camera.yRot();
			this.baseForward = new Vector3f(this.camera.forwardVector());
			this.renderState = new FaceState(
				this.minecraft.getWindow().getWidth(),
				this.minecraft.getWindow().getHeight(),
				this.target.width,
				this.target.height,
				((GameRendererAccessor)this.renderer).panoramaStudio$getRenderBlockOutline(),
				this.renderer.getPanoramicScreenshotParameters(),
				this.camera.position(),
				this.camera.yRot(),
				this.camera.xRot()
			);

			this.captureContext = PanoramaCaptureContext.begin(this.geometry.fieldOfView());
			this.compatibilityActive = true;
			this.entityCulling = EntityCullingCompat.suspend();
			FlawlessFramesCompat.setActive(true);

			this.renderer.setRenderBlockOutline(false);
			this.renderer.setPanoramicScreenshotParameters(new PanoramicScreenshotParameters(this.baseForward));
			this.minecraft.getWindow().setWidth(this.geometry.renderSize());
			this.minecraft.getWindow().setHeight(this.geometry.renderSize());
			this.target.resize(this.geometry.renderSize(), this.geometry.renderSize());
		}

		private void captureAllFaces() {
			/*
			 * Deliberately do not wait for a readback callback or schedule the
			 * next face. Each Screenshot call queues an independent GPU copy, so
			 * this loop reaches all six directions before Minecraft can run a
			 * client tick or apply another world packet.
			 */
			for (int face = 0; face < FACE_COUNT; face++) {
				if (this.minecraft.player == null || this.minecraft.level != this.level) {
					throw new IllegalStateException("The world changed during panorama capture");
				}

				this.pointCameraAtFace(face);
				for (int pass = 0; pass <= this.settings.warmupFramesPerFace; pass++) {
					this.captureContext.beginRenderPass();
					this.renderer.renderLevel(DeltaTracker.ONE);
				}

				int capturedFace = face;
				Screenshot.takeScreenshot(
					this.target,
					this.settings.supersampling,
					image -> this.onReadback(capturedFace, image)
				);
				this.queuedFaces = face + 1;
			}
		}

		private void pointCameraAtFace(int face) {
			CameraAccessor cameraAccessor = (CameraAccessor)this.camera;
			cameraAccessor.panoramaStudio$setPosition(this.basePosition);
			float yaw = switch (face) {
				case 1 -> this.baseYaw + 90.0F;
				case 2 -> this.baseYaw + 180.0F;
				case 3 -> this.baseYaw - 90.0F;
				default -> this.baseYaw;
			};
			float pitch = face == 4 ? -90.0F : face == 5 ? 90.0F : 0.0F;
			cameraAccessor.panoramaStudio$setRotation(yaw, pitch);
		}

		private void onReadback(int face, NativeImage image) {
			CompletableFuture<Void> write;
			try {
				write = CompletableFuture.runAsync(() -> this.writeFace(face, image), Util.ioPool());
			} catch (Throwable throwable) {
				try {
					image.close();
				} catch (Throwable closeFailure) {
					if (closeFailure != throwable) {
						throwable.addSuppressed(closeFailure);
					}
				} finally {
					this.writes[face].completeExceptionally(throwable);
				}
				return;
			}

			write.whenComplete((ignored, throwable) -> {
				if (throwable == null) {
					this.writes[face].complete(null);
				} else {
					this.writes[face].completeExceptionally(unwrap(throwable));
				}
			});
		}

		private void writeFace(int face, NativeImage image) {
			Path output = this.folder.resolve("face_" + face + ".png");
			try (image) {
				if (image.getWidth() != this.geometry.readbackSize() || image.getHeight() != this.geometry.readbackSize()) {
					throw new IllegalStateException(
						"Unexpected panorama readback size: " + image.getWidth() + "x" + image.getHeight()
					);
				}

				if (this.geometry.cropSize() == this.geometry.faceSize()
					&& this.geometry.readbackSize() == this.geometry.faceSize()) {
					image.writeToFile(output);
					return;
				}

				int cropOffset = (this.geometry.readbackSize() - this.geometry.cropSize()) / 2;
				try (NativeImage cropped = new NativeImage(this.geometry.faceSize(), this.geometry.faceSize(), false)) {
					image.resizeSubRectTo(
						cropOffset,
						cropOffset,
						this.geometry.cropSize(),
						this.geometry.cropSize(),
						cropped
					);
					cropped.writeToFile(output);
				}
			} catch (IOException exception) {
				throw new CompletionException(exception);
			}
		}

		private void restoreRenderState() {
			if (this.renderState == null) {
				return;
			}
			restoreState(
				this.minecraft,
				this.renderer,
				this.target,
				this.renderState.windowWidth(),
				this.renderState.windowHeight(),
				this.renderState.targetWidth(),
				this.renderState.targetHeight(),
				this.renderState.blockOutline(),
				this.renderState.panoramicParameters(),
				this.camera,
				this.renderState.cameraPosition(),
				this.renderState.cameraYaw(),
				this.renderState.cameraPitch()
			);
			this.renderState = null;
		}

		private void closeCaptureScope() {
			try {
				if (this.captureContext != null) {
					this.captureContext.close();
				}
			} catch (Throwable throwable) {
				PanoramaStudioClient.LOGGER.error("Could not close the panorama render context", throwable);
			} finally {
				this.captureContext = null;
			}

			if (!this.compatibilityActive) {
				return;
			}
			this.compatibilityActive = false;
			try {
				if (this.entityCulling != null) {
					this.entityCulling.close();
				}
			} catch (Throwable throwable) {
				PanoramaStudioClient.LOGGER.error("Could not restore Entity Culling after panorama capture", throwable);
			} finally {
				this.entityCulling = null;
				FlawlessFramesCompat.setActive(false);
			}
		}

		private void finishAfterWrites(Throwable renderingFailure) {
			for (int face = this.queuedFaces; face < FACE_COUNT; face++) {
				this.writes[face].complete(null);
			}

			CompletableFuture.allOf(this.writes).whenComplete((ignored, ignoredFailure) -> {
				Throwable failure = renderingFailure;
				for (CompletableFuture<Void> write : this.writes) {
					try {
						write.join();
					} catch (CompletionException exception) {
						Throwable writeFailure = unwrap(exception);
						if (failure == null) {
							failure = writeFailure;
						} else if (failure != writeFailure) {
							failure.addSuppressed(writeFailure);
						}
					}
				}

				if (failure == null) {
					this.completion.complete(null);
				} else {
					this.completion.completeExceptionally(failure);
				}
			});
		}

		private static Throwable unwrap(Throwable throwable) {
			Throwable current = throwable;
			while ((current instanceof CompletionException || current instanceof java.util.concurrent.ExecutionException)
				&& current.getCause() != null) {
				current = current.getCause();
			}
			return current;
		}

		private record FaceState(
			int windowWidth,
			int windowHeight,
			int targetWidth,
			int targetHeight,
			boolean blockOutline,
			PanoramicScreenshotParameters panoramicParameters,
			Vec3 cameraPosition,
			float cameraYaw,
			float cameraPitch
		) {
		}
	}
}
