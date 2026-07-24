package dev.panoramastudio.gui;

import dev.panoramastudio.capture.CaptureGeometry;
import dev.panoramastudio.config.ConfigManager;
import dev.panoramastudio.config.PanoramaConfig;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public final class PanoramaSettingsScreen extends Screen {
	private final Screen parent;
	private boolean rebuildScheduled;

	public PanoramaSettingsScreen(Screen parent) {
		super(Component.translatable("panorama_studio.settings.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		PanoramaConfig config = ConfigManager.get();
		int panelWidth = Math.min(360, this.width - 32);
		int x = (this.width - panelWidth) / 2;
		int top = panelTop();
		int y = top + 46;

		this.addRenderableWidget(
			CycleButton.builder(value -> Component.literal(value + " × " + value), config.faceResolution)
				.withValues(List.of(512, 1024, 2048))
				.withTooltip(value -> Tooltip.create(Component.translatable("panorama_studio.settings.resolution.tooltip", value)))
				.create(x, y, panelWidth, 20, Component.translatable("panorama_studio.settings.resolution"), (button, value) -> {
					config.faceResolution = value;
					config.validate();
					this.scheduleWidgetRebuild();
				})
		);
		this.addRenderableWidget(
			CycleButton.builder(value -> Component.literal(value + "×"), config.supersampling)
				.withValues(List.of(1, 2, 4))
				.withTooltip(value -> Tooltip.create(Component.translatable("panorama_studio.settings.supersampling.tooltip", value)))
				.create(x, y + 24, panelWidth, 20, Component.translatable("panorama_studio.settings.supersampling"), (button, value) -> {
					config.supersampling = value;
					config.validate();
					this.scheduleWidgetRebuild();
				})
		);
		this.addRenderableWidget(
			CycleButton.builder(value -> Component.literal(Integer.toString(value)), config.warmupFramesPerFace)
				.withValues(List.of(0, 1, 2, 3))
				.withTooltip(value -> Tooltip.create(Component.translatable("panorama_studio.settings.warmup.tooltip", value)))
				.create(x, y + 48, panelWidth, 20, Component.translatable("panorama_studio.settings.warmup"), (button, value) -> config.warmupFramesPerFace = value)
		);
		this.addRenderableWidget(
			CycleButton.onOffBuilder(config.autoEnableResourcePacks)
				.withTooltip(value -> Tooltip.create(Component.translatable(
					value ? "panorama_studio.settings.auto_enable.tooltip.on" : "panorama_studio.settings.auto_enable.tooltip.off"
				)))
				.create(
					x,
					y + 72,
					panelWidth,
					20,
					Component.translatable("panorama_studio.settings.auto_enable"),
					(button, value) -> config.autoEnableResourcePacks = value
				)
		);
		this.addRenderableWidget(
			Button.builder(
					Component.translatable("panorama_studio.settings.keybinds"),
					button -> this.minecraft.setScreen(new KeyBindsScreen(this, this.minecraft.options))
				)
				.tooltip(Tooltip.create(Component.translatable("panorama_studio.settings.keybinds.tooltip")))
				.bounds(x, y + 104, panelWidth, 20)
				.build()
		);
		this.addRenderableWidget(
			Button.builder(CommonComponents.GUI_DONE, button -> this.onClose()).bounds(x, y + 136, panelWidth, 20).build()
		);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		int panelWidth = Math.min(392, this.width - 16);
		int left = (this.width - panelWidth) / 2;
		int top = panelTop();
		PanoramaConfig config = ConfigManager.get();
		int renderSize = CaptureGeometry.calculate(config.faceResolution, config.supersampling).renderSize();
		graphics.fill(left, top, left + panelWidth, top + 204, 0xB0181B24);
		graphics.renderOutline(left, top, panelWidth, 204, 0xFF4B90C8);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 12, 0xFFFFFFFF);
		graphics.drawCenteredString(
			this.font,
			Component.translatable("panorama_studio.settings.render_size", renderSize),
			this.width / 2,
			top + 25,
			0xFF9CC8E8
		);
		super.render(graphics, mouseX, mouseY, delta);
	}

	private int panelTop() {
		return Math.max(16, (this.height - 204) / 2);
	}

	private void scheduleWidgetRebuild() {
		if (this.rebuildScheduled) {
			return;
		}
		this.rebuildScheduled = true;
		this.minecraft.schedule(() -> {
			this.rebuildScheduled = false;
			if (this.minecraft.screen == this) {
				this.rebuildWidgets();
			}
		});
	}

	@Override
	public void onClose() {
		ConfigManager.save();
		this.minecraft.setScreen(this.parent);
	}
}
