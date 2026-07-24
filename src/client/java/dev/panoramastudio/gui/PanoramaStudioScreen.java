package dev.panoramastudio.gui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.panoramastudio.PanoramaStudioClient;
import dev.panoramastudio.capture.PanoramaCaptureService;
import dev.panoramastudio.data.PanoramaFilters;
import dev.panoramastudio.data.PanoramaLibrary;
import dev.panoramastudio.data.PanoramaRecord;
import dev.panoramastudio.pack.ResourcePackExporter;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletionException;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

public final class PanoramaStudioScreen extends Screen {
	private static final int MAX_PAGE_SIZE = 5;
	private static final int CONTENT_TOP = 42;
	private static final String OVERWORLD = "minecraft:overworld";
	private static final String NETHER = "minecraft:the_nether";
	private static final String END = "minecraft:the_end";
	private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
		.withLocale(Locale.getDefault())
		.withZone(ZoneId.systemDefault());

	private final Screen parent;
	private final String preferredSelection;
	private PanoramaLibrary library;
	private List<PanoramaRecord> allRecords = List.of();
	private List<PanoramaRecord> records = List.of();
	private PanoramaFilters.Mode filterMode = PanoramaFilters.Mode.DATE;
	private boolean newestFirst = true;
	private String dimensionFilter;
	private String serverFilter;
	private int selectedIndex = -1;
	private int page;
	private Identifier previewId;
	private String previewRecordId;
	private int previewWidth;
	private int previewHeight;
	private Component status;
	private boolean rebuildScheduled;
	private boolean captureStateInitialized;
	private boolean captureWasBusy;

	public PanoramaStudioScreen(Screen parent) {
		this(parent, null);
	}

	public PanoramaStudioScreen(Screen parent, String preferredSelection) {
		super(Component.translatable("panorama_studio.title"));
		this.parent = parent;
		this.preferredSelection = preferredSelection;
	}

	@Override
	protected void init() {
		String selectedId = this.selected() == null ? this.preferredSelection : this.selected().id();
		if (this.library == null) {
			this.library = new PanoramaLibrary(this.minecraft);
			this.allRecords = this.library.load();
		}
		if (!this.captureStateInitialized) {
			this.captureWasBusy = PanoramaCaptureService.getInstance().isBusy();
			this.captureStateInitialized = true;
		}
		this.applyFilters(selectedId);
		this.loadPreview();

		int contentBottom = actionAreaTop() - 12;
		int left = 18;
		int listWidth = listWidth();
		int rowWidth = listWidth - 20;
		int rowX = left + 10;
		int filterY = CONTENT_TOP + 8;

		Component contextLabel = this.contextFilterLabel();
		int contextWidth = Math.min(rowWidth - 72, Math.max(54, this.font.width(contextLabel) + 20));
		int modeWidth = rowWidth - contextWidth - 6;
		this.addRenderableWidget(
			Button.builder(this.filterModeLabel(), button -> {
				String selected = this.selected() == null ? null : this.selected().id();
				this.filterMode = nextFilterMode(this.filterMode);
				this.page = 0;
				this.applyFilters(selected);
				this.scheduleWidgetRebuild();
			}).bounds(rowX, filterY, modeWidth, 20).build()
		);
		String contextText = this.font.plainSubstrByWidth(contextLabel.getString(), contextWidth - 12);
		Button context = Button.builder(Component.literal(contextText), button -> this.advanceContextFilter())
			.bounds(rowX + modeWidth + 6, filterY, contextWidth, 20)
			.build();
		if (!contextText.equals(contextLabel.getString())) {
			context.setTooltip(Tooltip.create(contextLabel));
		}
		this.addRenderableWidget(context);

		int pageSize = pageSize();
		int rowsY = CONTENT_TOP + 38;
		for (int slot = 0; slot < pageSize; slot++) {
			int recordIndex = this.page * pageSize + slot;
			if (recordIndex >= this.records.size()) {
				break;
			}
			PanoramaRecord record = this.records.get(recordIndex);
			String text = this.font.plainSubstrByWidth((recordIndex == this.selectedIndex ? "▶ " : "") + record.name(), rowWidth - 16);
			this.addRenderableWidget(
				Button.builder(Component.literal(text), button -> this.select(recordIndex))
					.bounds(rowX, rowsY + slot * 24, rowWidth, 20)
					.build()
			);
		}

		int pageY = Math.min(contentBottom - 24, rowsY + pageSize * 24 + 4);
		Button previous = this.addRenderableWidget(
			Button.builder(Component.literal("◀"), button -> {
				this.page--;
				this.selectedIndex = Math.min(this.records.size() - 1, this.page * pageSize());
				this.scheduleWidgetRebuild();
			}).bounds(rowX, pageY, (rowWidth - 8) / 2, 20).build()
		);
		previous.active = this.page > 0;
		Button next = this.addRenderableWidget(
			Button.builder(Component.literal("▶"), button -> {
				this.page++;
				this.selectedIndex = this.page * pageSize();
				this.scheduleWidgetRebuild();
			}).bounds(rowX + (rowWidth + 8) / 2, pageY, (rowWidth - 8) / 2, 20).build()
		);
		next.active = this.page + 1 < pageCount();

		Bounds bounds = actionBounds(0);
		Button capture = this.addRenderableWidget(
			Button.builder(Component.translatable("panorama_studio.gallery.capture"), button -> this.capture())
				.bounds(bounds.x(), bounds.y(), bounds.width(), 20)
				.build()
		);
		capture.active = this.minecraft.level != null && !PanoramaCaptureService.getInstance().isBusy();
		bounds = actionBounds(1);
		Button rename = this.addRenderableWidget(
			Button.builder(Component.translatable("panorama_studio.gallery.rename"), button -> this.rename())
				.bounds(bounds.x(), bounds.y(), bounds.width(), 20)
				.build()
		);
		rename.active = this.selected() != null;
		bounds = actionBounds(2);
		Button pack = this.addRenderableWidget(
			Button.builder(Component.translatable("panorama_studio.gallery.make_pack"), button -> this.makePack())
				.bounds(bounds.x(), bounds.y(), bounds.width(), 20)
				.build()
		);
		pack.active = this.selected() != null;
		bounds = actionBounds(3);
		this.addRenderableWidget(
			Button.builder(Component.translatable("panorama_studio.gallery.open_folder"), button -> Util.getPlatform().openPath(this.library.root()))
				.bounds(bounds.x(), bounds.y(), bounds.width(), 20)
				.build()
		);
		bounds = actionBounds(4);
		this.addRenderableWidget(
			Button.builder(Component.translatable("panorama_studio.gallery.settings"), button -> this.minecraft.setScreen(new PanoramaSettingsScreen(this)))
				.bounds(bounds.x(), bounds.y(), bounds.width(), 20)
				.build()
		);
		Bounds deleteBounds = deleteBounds();
		Button delete = this.addRenderableWidget(
			Button.builder(Component.translatable("panorama_studio.gallery.delete"), button -> this.delete())
				.bounds(deleteBounds.x(), deleteBounds.y(), deleteBounds.width(), deleteBounds.height())
				.tooltip(Tooltip.create(Component.translatable("panorama_studio.gallery.delete.tooltip")))
				.build()
		);
		delete.active = this.selected() != null;
		bounds = actionBounds(5);
		this.addRenderableWidget(
			Button.builder(CommonComponents.GUI_DONE, button -> this.onClose()).bounds(bounds.x(), bounds.y(), bounds.width(), 20).build()
		);
	}

	private void reloadRecords(String selectedId) {
		this.allRecords = this.library.load();
		this.applyFilters(selectedId);
	}

	private void applyFilters(String selectedId) {
		this.records = PanoramaFilters.apply(
			this.allRecords,
			this.filterMode,
			this.newestFirst,
			this.dimensionFilter,
			this.serverFilter
		);
		this.selectedIndex = findRecord(selectedId);
		this.page = Math.clamp(this.selectedIndex < 0 ? 0 : this.selectedIndex / pageSize(), 0, Math.max(0, pageCount() - 1));
	}

	private void advanceContextFilter() {
		String selectedId = this.selected() == null ? null : this.selected().id();
		switch (this.filterMode) {
			case DATE -> this.newestFirst = !this.newestFirst;
			case DIMENSION -> this.dimensionFilter = nextValue(this.dimensionFilter, dimensionOptions());
			case SERVER -> this.serverFilter = nextValue(this.serverFilter, serverOptions());
		}
		this.page = 0;
		this.applyFilters(selectedId);
		this.scheduleWidgetRebuild();
	}

	private List<String> dimensionOptions() {
		List<String> options = new ArrayList<>();
		options.add(null);
		options.add(OVERWORLD);
		options.add(NETHER);
		options.add(END);
		this.allRecords.stream()
			.map(PanoramaRecord::dimension)
			.distinct()
			.sorted()
			.filter(dimension -> !options.contains(dimension))
			.forEach(options::add);
		return options;
	}

	private List<String> serverOptions() {
		List<String> options = new ArrayList<>();
		options.add(null);
		this.allRecords.stream()
			.map(PanoramaRecord::server)
			.distinct()
			.sorted(String.CASE_INSENSITIVE_ORDER)
			.forEach(options::add);
		return options;
	}

	private static String nextValue(String current, List<String> options) {
		int index = options.indexOf(current);
		return options.get((index + 1) % options.size());
	}

	private Component contextFilterLabel() {
		return switch (this.filterMode) {
			case DATE -> Component.translatable(
				this.newestFirst ? "panorama_studio.filter.date.newest" : "panorama_studio.filter.date.oldest"
			);
			case DIMENSION -> this.dimensionFilter == null
				? Component.translatable("panorama_studio.filter.dimension.all")
				: Component.literal(friendlyDimension(this.dimensionFilter));
			case SERVER -> this.serverFilter == null
				? Component.translatable("panorama_studio.filter.server.all")
				: Component.literal(this.serverFilter);
		};
	}

	private void select(int index) {
		this.selectedIndex = index;
		this.status = null;
		this.scheduleWidgetRebuild();
	}

	private void capture() {
		this.status = Component.translatable("panorama_studio.capture.started");
		PanoramaStudioClient.requestCapture(this.minecraft, record -> {
			this.captureWasBusy = false;
			this.status = Component.translatable("panorama_studio.capture.success", record.name());
			this.filterMode = PanoramaFilters.Mode.DATE;
			this.newestFirst = true;
			this.reloadRecords(record.id());
			if (this.minecraft.screen == this) {
				this.scheduleWidgetRebuild();
			}
		}, throwable -> {
			this.captureWasBusy = false;
			String message = throwable.getMessage() == null ? throwable.getClass().getSimpleName() : throwable.getMessage();
			this.status = Component.translatable("panorama_studio.capture.failed", message);
			if (this.minecraft.screen == this) {
				this.scheduleWidgetRebuild();
			}
		});
		this.scheduleWidgetRebuild();
	}

	@Override
	public void tick() {
		boolean busy = PanoramaCaptureService.getInstance().isBusy();
		if (this.captureWasBusy && !busy) {
			String selectedId = this.selected() == null ? null : this.selected().id();
			this.reloadRecords(selectedId);
			this.scheduleWidgetRebuild();
		}
		this.captureWasBusy = busy;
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

	private void rename() {
		PanoramaRecord record = this.selected();
		if (record == null) {
			return;
		}
		this.minecraft.setScreen(
			new PanoramaNameScreen(
				this,
				Component.translatable("panorama_studio.rename.title"),
				Component.translatable("panorama_studio.rename.prompt"),
				record.name(),
				Component.translatable("panorama_studio.rename.action"),
				value -> {
					PanoramaRecord renamed = this.library.rename(record, value);
					this.reloadRecords(renamed.id());
					this.status = Component.translatable("panorama_studio.rename.success");
				}
			)
		);
	}

	private void delete() {
		PanoramaRecord record = this.selected();
		if (record == null) {
			return;
		}
		this.minecraft.setScreen(
			new PanoramaDeleteScreen(this, record.name(), () -> {
				this.library.delete(record);
				this.reloadRecords(null);
				this.status = Component.translatable("panorama_studio.delete.success", record.name());
			})
		);
	}

	private void makePack() {
		PanoramaRecord record = this.selected();
		if (record == null) {
			return;
		}
		this.minecraft.setScreen(
			new PanoramaNameScreen(
				this,
				Component.translatable("panorama_studio.pack.title"),
				Component.translatable("panorama_studio.pack.prompt"),
				record.name(),
				Component.translatable("panorama_studio.pack.action"),
				value -> {
					this.status = Component.translatable("panorama_studio.pack.creating");
					ResourcePackExporter.export(this.minecraft, this.library.folder(record), record, value)
						.whenComplete((output, throwable) -> this.minecraft.execute(() -> {
							if (throwable == null) {
								this.status = Component.translatable("panorama_studio.pack.success", output.getFileName().toString());
							} else {
								Throwable cause = throwable instanceof CompletionException && throwable.getCause() != null
									? throwable.getCause()
									: throwable;
								String message = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
								this.status = Component.translatable("panorama_studio.pack.failed", message);
							}
						}));
				}
			)
		);
	}

	private void loadPreview() {
		PanoramaRecord record = this.selected();
		if (record == null) {
			this.releasePreview();
			return;
		}
		if (this.previewId != null && record.id().equals(this.previewRecordId)) {
			return;
		}
		this.releasePreview();
		try {
			Identifier id = Identifier.fromNamespaceAndPath(
				PanoramaStudioClient.MOD_ID,
				"preview/" + Integer.toUnsignedString(record.id().hashCode(), 16)
			);
			Path path = this.library.preview(record);
			try (InputStream input = Files.newInputStream(path)) {
				NativeImage image = NativeImage.read(input);
				try {
					this.previewWidth = image.getWidth();
					this.previewHeight = image.getHeight();
					DynamicTexture texture = new DynamicTexture(() -> "Panorama Studio preview", image);
					image = null;
					try {
						this.minecraft.getTextureManager().register(id, texture);
						this.previewId = id;
						this.previewRecordId = record.id();
					} catch (RuntimeException | Error throwable) {
						texture.close();
						throw throwable;
					}
				} finally {
					if (image != null) {
						image.close();
					}
				}
			}
		} catch (Exception exception) {
			PanoramaStudioClient.LOGGER.warn("Could not load panorama preview", exception);
			this.previewId = null;
			this.previewWidth = 0;
			this.previewHeight = 0;
		}
	}

	private void releasePreview() {
		if (this.previewId != null) {
			this.minecraft.getTextureManager().release(this.previewId);
			this.previewId = null;
		}
		this.previewRecordId = null;
		this.previewWidth = 0;
		this.previewHeight = 0;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		int contentBottom = actionAreaTop() - 6;
		int left = 18;
		int listWidth = listWidth();
		int previewLeft = left + listWidth + 10;
		int previewRight = this.width - 18;

		graphics.fill(left, CONTENT_TOP, left + listWidth, contentBottom, 0xB0181B24);
		graphics.renderOutline(left, CONTENT_TOP, listWidth, contentBottom - CONTENT_TOP, 0xFF365F7B);
		graphics.fill(previewLeft, CONTENT_TOP, previewRight, contentBottom, 0xB0181B24);
		graphics.renderOutline(previewLeft, CONTENT_TOP, previewRight - previewLeft, contentBottom - CONTENT_TOP, 0xFF4B90C8);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 18, 0xFFFFFFFF);
		Component count = this.records.size() == this.allRecords.size()
			? Component.translatable("panorama_studio.gallery.count", this.allRecords.size())
			: Component.translatable("panorama_studio.gallery.filtered_count", this.records.size(), this.allRecords.size());
		graphics.drawString(this.font, count, left + 10, CONTENT_TOP - 13, 0xFF9CC8E8);

		PanoramaRecord record = this.selected();
		if (record == null) {
			Component emptyMessage = Component.translatable(
				this.allRecords.isEmpty() ? "panorama_studio.gallery.empty" : "panorama_studio.gallery.no_matches"
			);
			int messageWidth = Math.max(1, previewRight - previewLeft - 16);
			graphics.drawCenteredString(
				this.font,
				this.fitText(emptyMessage.getString(), messageWidth),
				(previewLeft + previewRight) / 2,
				(CONTENT_TOP + contentBottom) / 2,
				0xFFB9C8D3
			);
		} else {
			Bounds image = previewBounds();
			if (this.previewId != null && this.previewWidth > 0 && this.previewHeight > 0) {
				graphics.blit(
					RenderPipelines.GUI_TEXTURED,
					this.previewId,
					image.x(),
					image.y(),
					0.0F,
					0.0F,
					image.width(),
					image.height(),
					this.previewWidth,
					this.previewHeight,
					this.previewWidth,
					this.previewHeight
				);
			} else {
				graphics.fill(image.x(), image.y(), image.x() + image.width(), image.y() + image.height(), 0xFF0D1016);
			}
			graphics.renderOutline(image.x(), image.y(), image.width(), image.height(), 0xFF6EB6E6);
			int infoY = image.y() + image.height() + 10;
			int infoWidth = Math.max(1, previewRight - previewLeft - 24);
			String name = record.name();
			String capturedAt = DISPLAY_TIME.format(Instant.parse(record.capturedAt()));
			String source = record.server() + " · " + friendlyDimension(record.dimension());
			String position = String.format(
				Locale.ROOT,
				"%.1f, %.1f, %.1f · %d px faces",
				record.position().x(),
				record.position().y(),
				record.position().z(),
				record.faceSize()
			);
			graphics.drawString(this.font, this.fitText(name, infoWidth), previewLeft + 12, infoY, 0xFFFFFFFF);
			graphics.drawString(this.font, this.fitText(capturedAt, infoWidth), previewLeft + 12, infoY + 13, 0xFFB9C8D3);
			graphics.drawString(this.font, this.fitText(source, infoWidth), previewLeft + 12, infoY + 26, 0xFF9CC8E8);
			graphics.drawString(this.font, this.fitText(position, infoWidth), previewLeft + 12, infoY + 39, 0xFF9CC8E8);
			boolean metadataTruncated = this.font.width(name) > infoWidth
				|| this.font.width(capturedAt) > infoWidth
				|| this.font.width(source) > infoWidth
				|| this.font.width(position) > infoWidth;
			if (
				metadataTruncated
					&& mouseX >= previewLeft + 8
					&& mouseX < previewRight - 8
					&& mouseY >= infoY - 3
					&& mouseY < infoY + 52
			) {
				graphics.setComponentTooltipForNextFrame(
					this.font,
					List.of(
						Component.literal(name),
						Component.literal(capturedAt),
						Component.literal(source),
						Component.literal(position)
					),
					mouseX,
					mouseY
				);
			}
			if (image.contains(mouseX, mouseY)) {
				graphics.setTooltipForNextFrame(Component.translatable("panorama_studio.gallery.open_viewer"), mouseX, mouseY);
			}
		}
		if (this.status != null) {
			String statusText = this.status.getString();
			Bounds deleteBounds = deleteBounds();
			int statusLeft = 18;
			int statusRight = Math.max(statusLeft + 1, deleteBounds.x() - 8);
			int statusWidth = statusRight - statusLeft;
			int statusX = statusLeft + statusWidth / 2;
			int statusY = deleteBounds.y() + 6;
			graphics.drawCenteredString(this.font, this.fitText(statusText, statusWidth), statusX, statusY, 0xFF8FD694);
			if (
				this.font.width(statusText) > statusWidth
					&& mouseY >= statusY - 2
					&& mouseY < statusY + 11
			) {
				graphics.setTooltipForNextFrame(this.status, mouseX, mouseY);
			}
		}
		super.render(graphics, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		PanoramaRecord record = this.selected();
		if (event.button() == 0 && record != null && previewBounds().contains(event.x(), event.y())) {
			try {
				this.minecraft.setScreen(new PanoramaViewerScreen(this, this.library.folder(record), record));
			} catch (Exception exception) {
				this.status = Component.literal(
					exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage()
				);
			}
			return true;
		}
		return false;
	}

	@Override
	public void removed() {
		this.releasePreview();
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}

	private PanoramaRecord selected() {
		return this.selectedIndex >= 0 && this.selectedIndex < this.records.size() ? this.records.get(this.selectedIndex) : null;
	}

	private int findRecord(String id) {
		if (id != null) {
			for (int i = 0; i < this.records.size(); i++) {
				if (this.records.get(i).id().equals(id)) {
					return i;
				}
			}
		}
		return this.records.isEmpty() ? -1 : 0;
	}

	private int pageSize() {
		int contentBottom = actionAreaTop() - 12;
		return Math.clamp((contentBottom - (CONTENT_TOP + 38) - 28) / 24, 1, MAX_PAGE_SIZE);
	}

	private int pageCount() {
		int pageSize = pageSize();
		return Math.max(1, (this.records.size() + pageSize - 1) / pageSize);
	}

	private int listWidth() {
		return Math.min(280, Math.max(180, this.width / 3));
	}

	private Bounds previewBounds() {
		int contentBottom = actionAreaTop() - 6;
		int previewLeft = 28 + listWidth();
		int previewRight = this.width - 18;
		int innerWidth = Math.max(1, previewRight - previewLeft - 24);
		int maximumHeight = Math.max(1, contentBottom - CONTENT_TOP - 92);
		int imageWidth = Math.max(1, Math.min(innerWidth, maximumHeight * 2));
		int imageHeight = Math.max(1, imageWidth / 2);
		return new Bounds(previewLeft + (previewRight - previewLeft - imageWidth) / 2, CONTENT_TOP + 15, imageWidth, imageHeight);
	}

	private int actionAreaTop() {
		return this.width < 720 ? this.height - 62 : this.height - 38;
	}

	private Bounds actionBounds(int index) {
		int columns = this.width < 720 ? 3 : 6;
		int gap = 6;
		int available = this.width - 36;
		int buttonWidth = Math.max(48, (available - gap * (columns - 1)) / columns);
		int row = index / columns;
		int column = index % columns;
		return new Bounds(18 + column * (buttonWidth + gap), actionAreaTop() + row * 24, buttonWidth, 20);
	}

	private Bounds deleteBounds() {
		Bounds done = actionBounds(5);
		return new Bounds(done.x(), actionAreaTop() - 28, done.width(), 20);
	}

	private static String friendlyDimension(String dimension) {
		return switch (dimension) {
			case OVERWORLD -> "Overworld";
			case NETHER -> "Nether";
			case END -> "The End";
			default -> dimension;
		};
	}

	private static PanoramaFilters.Mode nextFilterMode(PanoramaFilters.Mode mode) {
		PanoramaFilters.Mode[] values = PanoramaFilters.Mode.values();
		return values[(mode.ordinal() + 1) % values.length];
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

	private Component filterModeLabel() {
		return Component.translatable(switch (this.filterMode) {
			case DATE -> "panorama_studio.filter.mode.date";
			case DIMENSION -> "panorama_studio.filter.mode.dimension";
			case SERVER -> "panorama_studio.filter.mode.server";
		});
	}

	private record Bounds(int x, int y, int width, int height) {
		private boolean contains(double mouseX, double mouseY) {
			return mouseX >= this.x && mouseX < this.x + this.width && mouseY >= this.y && mouseY < this.y + this.height;
		}
	}
}
