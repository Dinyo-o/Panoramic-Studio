package dev.panoramastudio.mixin.client;

import dev.panoramastudio.capture.PanoramaCaptureContext;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererFovMixin {
	@Inject(method = "getFov", at = @At("HEAD"), cancellable = true)
	private void panoramaStudio$useOverscanFov(
		Camera camera,
		float partialTick,
		boolean useFovSetting,
		CallbackInfoReturnable<Float> callback
	) {
		float fieldOfView = PanoramaCaptureContext.currentFieldOfView();
		if (Float.isFinite(fieldOfView)) {
			callback.setReturnValue(fieldOfView);
		}
	}
}
