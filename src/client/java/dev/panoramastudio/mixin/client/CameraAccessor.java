package dev.panoramastudio.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Camera.class)
public interface CameraAccessor {
	@Invoker("setRotation")
	void panoramaStudio$setRotation(float yRot, float xRot);

	@Invoker("setPosition")
	void panoramaStudio$setPosition(Vec3 position);
}
