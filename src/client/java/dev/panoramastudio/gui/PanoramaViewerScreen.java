package dev.panoramastudio.gui;

import dev.panoramastudio.PanoramaStudioClient;
import dev.panoramastudio.data.PanoramaRecord;
import dev.panoramastudio.render.FileCubeMapTexture;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

public final class PanoramaViewerScreen extends Screen {
	private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
		.withLocale(Locale.getDefault())
		.withZone(ZoneId.systemDefault());

	private final Screen parent;
	private final Path captureFolder;
	private final PanoramaRecord record;
	private Identifier textureId;
	private CubeMap cubeMap;
	private Component error;
	private float yaw;
	private float pitch;
	private boolean looking;
	private boolean loading;
	private boolean active;
	private FileCubeMapTexture loadingTexture;

	public PanoramaViewerScreen(Screen parent, Path captureFolder, PanoramaRecord record) {
		super(Component.translatable("panorama_studio.viewer.title", record.name()));
		this.parent = parent;
		this.captureFolder = captureFolder;
		this.record = record;
	}

	@Override
	protected void init() {
		this.loadCubeMap();
		int buttonWidth = Math.min(150, (this.width - 30) / 2);
		int y = this.height - 28;
		this.addRenderableWidget(
			Button.builder(Component.translatable("panorama_studio.viewer.reset"), button -> {
				this.yaw = 0.0F;
				this.pitch = 0.0F;
			}).bounds(this.width / 2 - buttonWidth - 3, y, buttonWidth, 20).build()
		);
		this.addRenderableWidget(
			Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
				.bounds(this.width / 2 + 3, y, buttonWidth, 20)
				.build()
		);
	}

	private void loadCubeMap() {
		if (this.cubeMap != null || this.error != null || this.loading) {
			return;
		}
		this.textureId = Identifier.fromNamespaceAndPath(
			PanoramaStudioClient.MOD_ID,
			"viewer/" + Integer.toUnsignedString(this.record.id().hashCode(), 16)
		);
		FileCubeMapTexture texture = new FileCubeMapTexture(this.textureId, this.captureFolder);
		this.loading = true;
		this.loadingTexture = texture;
		CompletableFuture<TextureContents> future = CompletableFuture.supplyAsync(() -> {
			try {
				return texture.loadContents(this.minecraft.getResourceManager());
			} catch (Exception exception) {
				throw new CompletionException(exception);
			}
		}, Util.ioPool());
		future.whenComplete((contents, throwable) ->
			this.minecraft.execute(() -> this.completeCubeMapLoad(texture, contents, throwable))
		);
	}

	private void completeCubeMapLoad(FileCubeMapTexture texture, TextureContents loadedContents, Throwable failure) {
		if (this.loadingTexture != texture) {
			if (loadedContents != null) {
				loadedContents.close();
			}
			texture.close();
			return;
		}
		TextureContents contents = loadedContents;
		boolean registered = false;
		try {
			if (!this.active || this.minecraft.screen != this) {
				return;
			}
			if (failure != null) {
				throw failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
			}
			if (contents == null) {
				throw new IllegalStateException("Panorama texture loading returned no image");
			}
			TextureContents applying = contents;
			contents = null;
			texture.apply(applying);
			this.minecraft.getTextureManager().register(this.textureId, texture);
			registered = true;
			this.cubeMap = new CubeMap(this.textureId);
		} catch (Throwable exception) {
			this.error = Component.translatable(
				"panorama_studio.viewer.failed",
				exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage()
			);
			PanoramaStudioClient.LOGGER.warn("Could not open panorama viewer", exception);
		} finally {
			this.loading = false;
			this.loadingTexture = null;
			if (contents != null) {
				contents.close();
			}
			if (this.cubeMap == null && registered && this.textureId != null) {
				this.minecraft.getTextureManager().release(this.textureId);
			} else if (!registered) {
				texture.close();
			}
		}
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		// The cubemap is the background. Avoid queuing the normal blurred menu layer over it.
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		if (this.cubeMap != null) {
			this.cubeMap.render(this.minecraft, this.pitch, -this.yaw);
		} else {
			graphics.fill(0, 0, this.width, this.height, 0xFF080A0F);
		}

		graphics.fill(0, 0, this.width, 42, 0xB8000000);
		graphics.fill(0, this.height - 52, this.width, this.height, 0xB8000000);
		int textWidth = Math.max(1, this.width - 24);
		String name = this.record.name();
		String details = this.record.server()
			+ " · "
			+ friendlyDimension(this.record.dimension())
			+ " · "
			+ DISPLAY_TIME.format(Instant.parse(this.record.capturedAt()));
		String fittedName = this.fitText(name, textWidth);
		String fittedDetails = this.fitText(details, textWidth);
		graphics.drawCenteredString(this.font, fittedName, this.width / 2, 8, 0xFFFFFFFF);
		graphics.drawCenteredString(this.font, fittedDetails, this.width / 2, 22, 0xFFD1E8F7);
		if (
			mouseY < 42
				&& (this.font.width(name) > textWidth || this.font.width(details) > textWidth)
		) {
			graphics.setComponentTooltipForNextFrame(
				this.font,
				List.of(Component.literal(name), Component.literal(details)),
				mouseX,
				mouseY
			);
		}
		if (this.error != null) {
			String errorText = this.error.getString();
			String fittedError = this.fitText(errorText, textWidth);
			graphics.drawCenteredString(this.font, fittedError, this.width / 2, this.height / 2, 0xFFFF7777);
			if (
				this.font.width(errorText) > textWidth
					&& mouseY >= this.height / 2 - 2
					&& mouseY < this.height / 2 + 11
			) {
				graphics.setTooltipForNextFrame(this.error, mouseX, mouseY);
			}
		} else if (this.loading) {
			graphics.drawCenteredString(
				this.font,
				Component.translatable("panorama_studio.viewer.loading"),
				this.width / 2,
				this.height / 2,
				0xFFFFFFFF
			);
		} else {
			graphics.drawCenteredString(
				this.font,
				Component.translatable("panorama_studio.viewer.hint"),
				this.width / 2,
				this.height - 46,
				0xFFFFFFFF
			);
		}
		super.render(graphics, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		if (event.button() == 0 && this.cubeMap != null) {
			this.looking = true;
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (this.looking && event.button() == 0) {
			this.yaw = Mth.wrapDegrees(this.yaw + (float)deltaX * 0.3F);
			this.pitch = Mth.clamp(this.pitch + (float)deltaY * 0.3F, -89.0F, 89.0F);
			return true;
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (event.button() == 0 && this.looking) {
			this.looking = false;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public void added() {
		this.active = true;
	}

	@Override
	public void removed() {
		this.active = false;
		FileCubeMapTexture pendingTexture = this.loadingTexture;
		this.loadingTexture = null;
		this.loading = false;
		if (pendingTexture != null) {
			pendingTexture.close();
		}
		if (this.cubeMap != null) {
			this.cubeMap.close();
			this.cubeMap = null;
		}
		if (this.textureId != null) {
			this.minecraft.getTextureManager().release(this.textureId);
			this.textureId = null;
		}
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}

	private static String friendlyDimension(String dimension) {
		return switch (dimension) {
			case "minecraft:overworld" -> "Overworld";
			case "minecraft:the_nether" -> "Nether";
			case "minecraft:the_end" -> "The End";
			default -> dimension;
		};
	}

	private String fitText(String value, int maximumWidth) {
		if (this.font.width(value) <= maximumWidth) {
			return value;
		}
		String ellipsis = "…";
		if (this.font.width(ellipsis) > maximumWidth) {
			return "";
		}
		return this.font.plainSubstrByWidth(value, Math.max(0, maximumWidth - this.font.width(ellipsis))) + ellipsis;
	}
}
