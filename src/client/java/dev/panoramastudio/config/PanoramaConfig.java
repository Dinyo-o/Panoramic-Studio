package dev.panoramastudio.config;

public final class PanoramaConfig {
	public int faceResolution = 1024;
	public int supersampling = 2;
	public int warmupFramesPerFace = 1;
	public boolean autoEnableResourcePacks = true;

	public void validate() {
		faceResolution = switch (faceResolution) {
			case 512, 1024, 2048 -> faceResolution;
			default -> 1024;
		};
		supersampling = switch (supersampling) {
			case 1, 2, 4 -> supersampling;
			default -> 2;
		};
		while (faceResolution * supersampling > 4096 && supersampling > 1) {
			supersampling /= 2;
		}
		warmupFramesPerFace = Math.clamp(warmupFramesPerFace, 0, 3);
	}
}
