package dev.panoramastudio;

import com.mojang.blaze3d.platform.InputConstants;
import dev.panoramastudio.capture.PanoramaCaptureService;
import dev.panoramastudio.data.PanoramaRecord;
import dev.panoramastudio.gui.PanoramaStudioScreen;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PanoramaStudioClient implements ClientModInitializer {
	public static final String MOD_ID = "panorama_studio";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static KeyMapping openGalleryKey;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "general"));
		openGalleryKey = KeyBindingHelper.registerKeyBinding(
			new KeyMapping("key.panorama_studio.open_gallery", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, category)
		);
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			while (openGalleryKey.consumeClick()) {
				minecraft.setScreen(new PanoramaStudioScreen(minecraft.screen));
			}
		});
		LOGGER.info("Panorama Studio initialized");
	}

	public static void requestCapture(
		Minecraft minecraft,
		Consumer<PanoramaRecord> onSuccess,
		Consumer<Throwable> onFailure
	) {
		if (minecraft.player == null || minecraft.level == null) {
			onFailure.accept(new IllegalStateException("Join a world before taking a panorama"));
			return;
		}
		if (PanoramaCaptureService.getInstance().isBusy()) {
			minecraft.player.displayClientMessage(Component.translatable("panorama_studio.capture.busy"), false);
			onFailure.accept(new IllegalStateException("A panorama is already being processed"));
			return;
		}
		minecraft.player.displayClientMessage(Component.translatable("panorama_studio.capture.started"), false);
		PanoramaCaptureService.getInstance().capture(minecraft).whenComplete((record, throwable) -> minecraft.execute(() -> {
			if (throwable != null) {
				Throwable cause = throwable instanceof CompletionException && throwable.getCause() != null ? throwable.getCause() : throwable;
				String message = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
				if (minecraft.player != null) {
					minecraft.player.displayClientMessage(Component.translatable("panorama_studio.capture.failed", message), false);
				}
				onFailure.accept(cause);
				return;
			}
			if (minecraft.player != null) {
				minecraft.player.displayClientMessage(Component.translatable("panorama_studio.capture.success", record.name()), false);
			}
			onSuccess.accept(record);
		}));
	}
}
