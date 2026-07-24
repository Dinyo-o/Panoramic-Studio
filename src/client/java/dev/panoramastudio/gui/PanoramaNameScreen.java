package dev.panoramastudio.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public final class PanoramaNameScreen extends Screen {
	@FunctionalInterface
	public interface SubmitAction {
		void submit(String value) throws Exception;
	}

	private final Screen parent;
	private final Component prompt;
	private final String initialValue;
	private final Component submitLabel;
	private final SubmitAction action;
	private EditBox nameField;
	private Button submitButton;
	private Component error;

	public PanoramaNameScreen(
		Screen parent,
		Component title,
		Component prompt,
		String initialValue,
		Component submitLabel,
		SubmitAction action
	) {
		super(title);
		this.parent = parent;
		this.prompt = prompt;
		this.initialValue = initialValue;
		this.submitLabel = submitLabel;
		this.action = action;
	}

	@Override
	protected void init() {
		int width = Math.min(360, this.width - 32);
		int x = (this.width - width) / 2;
		int y = this.height / 2 - 28;
		this.nameField = this.addRenderableWidget(new EditBox(this.font, x, y, width, 20, this.prompt));
		this.nameField.setMaxLength(80);
		this.nameField.setValue(this.initialValue);
		this.nameField.setResponder(value -> this.submitButton.active = !value.isBlank());
		this.submitButton = this.addRenderableWidget(
			Button.builder(this.submitLabel, button -> this.submit()).bounds(x, y + 32, (width - 8) / 2, 20).build()
		);
		this.submitButton.active = !this.nameField.getValue().isBlank();
		this.addRenderableWidget(
			Button.builder(CommonComponents.GUI_CANCEL, button -> this.onClose())
				.bounds(x + (width + 8) / 2, y + 32, (width - 8) / 2, 20)
				.build()
		);
		this.setInitialFocus(this.nameField);
	}

	private void submit() {
		try {
			this.action.submit(this.nameField.getValue().strip());
			this.minecraft.setScreen(this.parent);
		} catch (Exception exception) {
			this.error = Component.literal(exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage());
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
		graphics.drawCenteredString(this.font, this.prompt, this.width / 2, top + 31, 0xFFB9C8D3);
		if (this.error != null) {
			String errorText = this.error.getString();
			int errorWidth = Math.max(1, panelWidth - 16);
			int errorY = top + 118;
			graphics.drawCenteredString(this.font, this.fitText(errorText, errorWidth), this.width / 2, errorY, 0xFFFF7777);
			if (this.font.width(errorText) > errorWidth && mouseY >= errorY - 2 && mouseY < errorY + 11) {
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
