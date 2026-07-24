package dev.panoramastudio.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class PanoramaDeleteScreen extends Screen {
	@FunctionalInterface
	public interface ConfirmAction {
		void confirm() throws Exception;
	}

	private final Screen parent;
	private final Component prompt;
	private final ConfirmAction action;
	private Component error;

	public PanoramaDeleteScreen(Screen parent, String panoramaName, ConfirmAction action) {
		super(Component.translatable("panorama_studio.delete.title"));
		this.parent = parent;
		this.prompt = Component.translatable("panorama_studio.delete.prompt", panoramaName);
		this.action = action;
	}

	@Override
	protected void init() {
		int width = Math.min(360, this.width - 32);
		int x = (this.width - width) / 2;
		int y = this.height / 2 + 4;
		this.addRenderableWidget(
			Button.builder(Component.translatable("panorama_studio.delete.back"), button -> this.onClose())
				.bounds(x, y, (width - 8) / 2, 20)
				.build()
		);
		this.addRenderableWidget(
			Button.builder(Component.translatable("panorama_studio.delete.confirm"), button -> this.confirm())
				.bounds(x + (width + 8) / 2, y, (width - 8) / 2, 20)
				.build()
		);
	}

	private void confirm() {
		try {
			this.action.confirm();
			this.minecraft.setScreen(this.parent);
		} catch (Exception exception) {
			this.error = Component.literal(
				exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage()
			);
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		int panelWidth = Math.min(400, this.width - 16);
		int left = (this.width - panelWidth) / 2;
		int top = this.height / 2 - 78;
		graphics.fill(left, top, left + panelWidth, top + 142, 0xD0181B24);
		graphics.renderOutline(left, top, panelWidth, 142, 0xFF4B90C8);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 14, 0xFFFFFFFF);

		int textWidth = Math.max(1, panelWidth - 24);
		String promptText = this.prompt.getString();
		graphics.drawCenteredString(this.font, this.fitText(promptText, textWidth), this.width / 2, top + 35, 0xFFFFFFFF);
		if (this.font.width(promptText) > textWidth && mouseY >= top + 33 && mouseY < top + 46) {
			graphics.setTooltipForNextFrame(this.prompt, mouseX, mouseY);
		}
		graphics.drawCenteredString(
			this.font,
			Component.translatable("panorama_studio.delete.warning"),
			this.width / 2,
			top + 53,
			0xFFB9C8D3
		);
		graphics.drawCenteredString(
			this.font,
			Component.translatable("panorama_studio.delete.pack_warning"),
			this.width / 2,
			top + 66,
			0xFFB9C8D3
		);

		if (this.error != null) {
			String errorText = this.error.getString();
			int errorY = top + 118;
			graphics.drawCenteredString(this.font, this.fitText(errorText, textWidth), this.width / 2, errorY, 0xFFFF7777);
			if (this.font.width(errorText) > textWidth && mouseY >= errorY - 2 && mouseY < errorY + 11) {
				graphics.setTooltipForNextFrame(this.error, mouseX, mouseY);
			}
		}
		super.render(graphics, mouseX, mouseY, delta);
	}

	private String fitText(String value, int maximumWidth) {
		if (this.font.width(value) <= maximumWidth) {
			return value;
		}
		String ellipsis = "…";
		if (this.font.width(ellipsis) > maximumWidth) {
			return "";
		}
		return this.font.plainSubstrByWidth(value, maximumWidth - this.font.width(ellipsis)) + ellipsis;
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}
}
