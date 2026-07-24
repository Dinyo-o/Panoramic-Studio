package dev.panoramastudio.mixin.client;

import dev.panoramastudio.capture.PanoramaCaptureContext;
import dev.panoramastudio.compat.IrisProgramUniformsCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.gl.program.ProgramUniforms", remap = false)
public abstract class IrisProgramUniformsMixin {
	@Unique
	private long panoramaStudio$lastRenderToken = PanoramaCaptureContext.INACTIVE_RENDER_TOKEN;

	@Inject(method = "update", at = @At("HEAD"), require = 0, remap = false)
	private void panoramaStudio$refreshPerRenderUniforms(CallbackInfo callback) {
		long renderToken = PanoramaCaptureContext.currentRenderToken();
		if (renderToken == PanoramaCaptureContext.INACTIVE_RENDER_TOKEN
			|| renderToken == this.panoramaStudio$lastRenderToken) {
			return;
		}

		this.panoramaStudio$lastRenderToken = renderToken;
		IrisProgramUniformsCompat.forcePerFrameRefresh(this);
	}
}
