package dev.panoramastudio.render;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Loads Panorama Studio's six external cube-face files into Minecraft's native
 * cubemap texture layout.
 */
public final class FileCubeMapTexture extends CubeMapTexture {
	private static final int[] LAYER_FACE_ORDER = {1, 3, 5, 4, 0, 2};
	private final Path captureFolder;
	private volatile boolean disposed;
	private boolean applying;

	public FileCubeMapTexture(Identifier identifier, Path captureFolder) {
		super(identifier);
		this.captureFolder = captureFolder;
	}

	@Override
	public TextureContents loadContents(ResourceManager resourceManager) throws IOException {
		NativeImage strip = null;
		try {
			if (this.disposed) {
				return TextureContents.createMissing();
			}
			int faceWidth = -1;
			int faceHeight = -1;
			for (int layer = 0; layer < LAYER_FACE_ORDER.length; layer++) {
				if (this.disposed) {
					return TextureContents.createMissing();
				}
				Path facePath = this.captureFolder.resolve("face_" + LAYER_FACE_ORDER[layer] + ".png");
				if (!Files.isRegularFile(facePath)) {
					throw new IOException("Missing panorama face: " + facePath.getFileName());
				}
				try (InputStream input = Files.newInputStream(facePath); NativeImage face = NativeImage.read(input)) {
					if (this.disposed) {
						return TextureContents.createMissing();
					}
					if (layer == 0) {
						faceWidth = face.getWidth();
						faceHeight = face.getHeight();
						if (faceWidth <= 0 || faceWidth != faceHeight) {
							throw new IOException("Panorama faces must be non-empty square images");
						}
						strip = new NativeImage(faceWidth, faceHeight * LAYER_FACE_ORDER.length, false);
					} else if (face.getWidth() != faceWidth || face.getHeight() != faceHeight) {
						throw new IOException("Panorama faces have different dimensions");
					}
					face.copyRect(strip, 0, 0, 0, layer * faceHeight, faceWidth, faceHeight, false, true);
				}
			}
			if (this.disposed) {
				return TextureContents.createMissing();
			}

			TextureContents contents = new TextureContents(
				strip,
				new TextureMetadataSection(true, false, MipmapStrategy.MEAN, 0.0F)
			);
			strip = null;
			return contents;
		} finally {
			if (strip != null) {
				strip.close();
			}
		}
	}

	@Override
	public void apply(TextureContents contents) {
		if (this.disposed) {
			contents.close();
			return;
		}
		this.applying = true;
		try {
			super.apply(contents);
		} finally {
			this.applying = false;
		}
	}

	@Override
	public void close() {
		if (!this.applying) {
			this.disposed = true;
		}
		super.close();
	}
}
