package com.seniors.ravengardplus.client.bestiary;

import com.seniors.ravengardplus.client.bestiary.BestiaryCatalog.Creature;
import com.seniors.ravengardplus.client.bestiary.BestiaryCatalog.Type;
import com.mojang.blaze3d.platform.InputConstants;
import com.seniors.ravengardplus.client.mixin.GuiRenderStateAccessor;
import com.seniors.ravengardplus.client.VersionCompat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class BestiaryScreen extends BestiaryScreenBase {
	private static final int PAD = 12;
	private static final int GAP = 4;
	private static final int TILE = 24;
	private static final int STEP = TILE + GAP;
	private static final int COLUMNS = 6;
	private static final int ROWS = 5;
	private static final int GRID_WIDTH = COLUMNS * STEP - GAP;
	private static final int GRID_HEIGHT = ROWS * STEP - GAP;
	private static final int SCROLL_WIDTH = 2;
	private static final int LEFT_WIDTH = GAP + GRID_WIDTH + GAP + SCROLL_WIDTH + 2;
	private static final int WELL_HEIGHT = GAP + GRID_HEIGHT + GAP;
	private static final int TAB_HEIGHT = 16;
	private static final int PLATE_HEIGHT = 16;
	private static final int DIVIDER_GAP = 8;
	private static final int RIGHT_WIDTH = 136;
	private static final int STAGE_HEIGHT = TAB_HEIGHT + GAP + WELL_HEIGHT;
	private static final int WIDTH = PAD + LEFT_WIDTH + DIVIDER_GAP + 2 + DIVIDER_GAP + RIGHT_WIDTH + PAD;
	private static final int HEIGHT = PAD + STAGE_HEIGHT + GAP + PLATE_HEIGHT + PAD;
	private static final int PORTRAIT_SCALE = 6;
	private static final int RANK_SIZE = 6;
	private static final float MODEL_FILL = 0.9F;
	private static final float MODEL_TILT_SIN = (float) Math.sin(Math.toRadians(CreatureRenderer.TILT_DEGREES));
	private static final long MODEL_TURN_MILLIS = 12_000;
	// A three quarter view shows more of a creature than its front or side
	private static final float TILE_ANGLE = -30;

	private static final int TEXT = 0xFFE6E8F0;
	private static final int SECONDARY = 0xFFB6C1CC;
	private static final int MUTED = 0xFF7A7B8F;
	private static final int ACCENT = 0xFFFFCE47;
	private static final int DIVIDER_DARK = 0xFF19192B;
	private static final int DIVIDER_LIGHT = 0xFF3D3D51;
	private static final int SCROLL_TRACK = 0xFF26263A;
	private static final int SCROLL_THUMB = 0xFF7A7B8F;

	private static final Identifier FRAME = sprite("frame");
	private static final Identifier WELL = sprite("well");
	private static final Identifier TITLE = sprite("title");
	private static final Identifier TILE_NORMAL = sprite("tile");
	private static final Identifier TILE_HOVER = sprite("tile_hover");
	private static final Identifier TILE_SELECTED = sprite("tile_selected");
	private static final Identifier TILE_LOCKED = sprite("tile_locked");
	private static final Identifier TAB = sprite("tab");
	private static final Identifier TAB_SELECTED = sprite("tab_selected");
	private static final Identifier STAGE = sprite("stage");
	private static final Identifier UNKNOWN = sprite("unknown");
	private static final Identifier UNKNOWN_FOUND = sprite("unknown_found");
	private static final Identifier RANK_ELITE = sprite("rank_elite");
	private static final Identifier RANK_MINIBOSS = sprite("rank_miniboss");
	private static final Identifier RANK_BOSS = sprite("rank_boss");

	private static Filter lastFilter = Filter.ALL;
	private static String lastSelected;

	private List<Creature> shown = List.of();
	// The server's list can arrive after the screen opens, the grid is rebuilt when it does
	private List<Creature> source;
	private Filter filter = lastFilter;
	private Creature selected;
	private int gridScroll;
	// Tooltips stay hidden until the mouse leaves the spot where the grid last scrolled. Otherwise mods
	// that scroll tooltips with the wheel push the label off the screen.
	private double scrolledAtX = Double.NaN;
	private double scrolledAtY = Double.NaN;
	private int left;
	private int top;

	private enum Filter {
		ALL, MOBS, ELITES, BOSSES;

		boolean accepts(Creature creature) {
			return switch (this) {
				case ALL -> true;
				case MOBS -> creature.type() == Type.MOB;
				case ELITES -> creature.type() == Type.ELITE;
				case BOSSES -> creature.type() == Type.MINIBOSS || creature.type() == Type.BOSS;
			};
		}

		Component label() {
			return Component.translatable("ravengard-plus.bestiary.filter." + name().toLowerCase(java.util.Locale.ROOT));
		}
	}

	public BestiaryScreen() {
		super(Component.translatable("ravengard-plus.bestiary.title"));
	}

	@Override
	protected void init() {
		left = (width - WIDTH) / 2;
		top = (height - HEIGHT) / 2 + 4;
		BestiaryCatalog.reload(minecraft);
		Bestiary.refresh(false);
		applyFilter(filter);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		lastFilter = filter;
		lastSelected = selected == null ? null : selected.id();
		super.removed();
	}

	private void applyFilter(Filter next) {
		filter = next;
		source = Bestiary.creatures(minecraft);
		List<Creature> list = new ArrayList<>();
		for (Creature creature : Bestiary.creatures(minecraft)) {
			if (filter.accepts(creature)) {
				list.add(creature);
			}
		}
		shown = list;
		gridScroll = 0;
		String keep = selected != null ? selected.id() : lastSelected;
		selected = null;
		for (Creature creature : shown) {
			if (creature.id().equals(keep)) {
				select(creature);
			}
		}
		if (selected == null) {
			select(shown.stream().filter(Bestiary::isFound).findFirst().orElse(shown.isEmpty() ? null : shown.getFirst()));
		}
		scrollToSelected();
	}

	private void select(Creature creature) {
		selected = creature;
	}

	private void scrollToSelected() {
		int index = shown.indexOf(selected);
		if (index < 0) {
			return;
		}
		int rowTop = index / COLUMNS * STEP;
		if (rowTop < gridScroll) {
			gridScroll = rowTop;
		} else if (rowTop + TILE > gridScroll + GRID_HEIGHT) {
			gridScroll = rowTop + TILE - GRID_HEIGHT;
		}
		gridScroll = Math.clamp(gridScroll, 0, maxGridScroll());
	}

	@Override
	protected void extractScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		VersionCompat.blitSprite(graphics, FRAME, left, top, WIDTH, HEIGHT);

		int titleWidth = font.width(title) + 24;
		VersionCompat.blitSprite(graphics, TITLE, left + (WIDTH - titleWidth) / 2, top - 8, titleWidth, 16);
		graphics.centeredText(font, title, left + WIDTH / 2, top - 4, TEXT);

		if (Bestiary.creatures(minecraft) != source) {
			applyFilter(filter);
		}
		if (Bestiary.creatures(minecraft).isEmpty()) {
			Component message = Component.translatable(Bestiary.isLoaded() ? "ravengard-plus.bestiary.empty" : "ravengard-plus.bestiary.missing");
			List<FormattedCharSequence> lines = font.split(message, WIDTH - PAD * 4);
			int y = top + (HEIGHT - lines.size() * font.lineHeight) / 2;
			for (FormattedCharSequence line : lines) {
				graphics.centeredText(font, line, left + WIDTH / 2, y, MUTED);
				y += font.lineHeight;
			}
			return;
		}

		drawTabs(graphics, mouseX, mouseY);
		drawGrid(graphics, mouseX, mouseY);
		drawFooter(graphics);

		int dividerX = left + PAD + LEFT_WIDTH + DIVIDER_GAP;
		graphics.fill(dividerX, top + PAD, dividerX + 1, top + HEIGHT - PAD, DIVIDER_DARK);
		graphics.fill(dividerX + 1, top + PAD, dividerX + 2, top + HEIGHT - PAD, DIVIDER_LIGHT);

		if (selected != null) {
			drawDetails(graphics);
		}
	}

	private void drawTabs(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int x = left + PAD;
		int y = top + PAD;
		for (Filter tab : Filter.values()) {
			int tabWidth = tabWidth(tab);
			boolean active = tab == filter;
			VersionCompat.blitSprite(graphics, active ? TAB_SELECTED : TAB, x, y, tabWidth, TAB_HEIGHT);
			boolean hovered = inside(mouseX, mouseY, x, y, tabWidth, TAB_HEIGHT);
			graphics.text(font, tab.label(), x + 6, y + 4, active ? ACCENT : hovered ? TEXT : SECONDARY, false);
			x += tabWidth + GAP;
		}
	}

	private void drawGrid(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		VersionCompat.blitSprite(graphics, WELL, left + PAD, wellY(), LEFT_WIDTH, WELL_HEIGHT);
		int gridX = gridX();
		int gridY = gridY();

		ScreenRectangle gridScissor = new ScreenRectangle(gridX, gridY, GRID_WIDTH, GRID_HEIGHT);
		graphics.enableScissor(gridX, gridY, gridX + GRID_WIDTH, gridY + GRID_HEIGHT);
		Creature hovered = null;
		boolean overGrid = inside(mouseX, mouseY, gridX, gridY, GRID_WIDTH, GRID_HEIGHT);
		for (int index = 0; index < shown.size(); index++) {
			Creature creature = shown.get(index);
			int x = gridX + index % COLUMNS * STEP;
			int y = gridY + index / COLUMNS * STEP - gridScroll;
			if (y + TILE < gridY || y > gridY + GRID_HEIGHT) {
				continue;
			}
			boolean found = Bestiary.isFound(creature);
			boolean hover = overGrid && inside(mouseX, mouseY, x, y, TILE, TILE);
			if (hover) {
				hovered = creature;
			}
			Identifier tile = creature == selected ? TILE_SELECTED : !found ? TILE_LOCKED : hover ? TILE_HOVER : TILE_NORMAL;
			VersionCompat.blitSprite(graphics, tile, x, y, TILE, TILE);
			Bestiary.Entry entry = Bestiary.entry(creature);
			if (entry != null && !entry.composition().parts().isEmpty()) {
				drawModel(graphics, entry.composition(), !found, TILE_ANGLE, x + 2, y + 2, x + TILE - 2, y + TILE - 2, gridScissor);
			} else {
				VersionCompat.blitSprite(graphics, found ? UNKNOWN_FOUND : UNKNOWN, x + 4, y + 4, 16, 16);
			}
			Identifier rank = rank(creature.type());
			if (rank != null) {
				VersionCompat.blitSprite(graphics, rank, x + TILE - 2 - RANK_SIZE, y + 2, RANK_SIZE, RANK_SIZE);
			}
		}
		graphics.disableScissor();

		int maxScroll = maxGridScroll();
		if (maxScroll > 0) {
			int trackX = gridX + GRID_WIDTH + GAP;
			graphics.fill(trackX, gridY, trackX + SCROLL_WIDTH, gridY + GRID_HEIGHT, SCROLL_TRACK);
			int thumb = Math.max(12, GRID_HEIGHT * GRID_HEIGHT / (GRID_HEIGHT + maxScroll));
			int thumbY = gridY + (GRID_HEIGHT - thumb) * gridScroll / maxScroll;
			graphics.fill(trackX, thumbY, trackX + SCROLL_WIDTH, thumbY + thumb, SCROLL_THUMB);
		}

		if (mouseX != (int) scrolledAtX || mouseY != (int) scrolledAtY) {
			scrolledAtX = Double.NaN;
			scrolledAtY = Double.NaN;
		}
		if (hovered != null && Double.isNaN(scrolledAtX)) {
			graphics.setTooltipForNextFrame(font, Bestiary.isFound(hovered)
					? Component.literal(Bestiary.name(hovered))
					: Component.translatable("ravengard-plus.bestiary.not_found"), mouseX, mouseY);
		}
	}

	private void drawFooter(GuiGraphicsExtractor graphics) {
		List<Creature> all = Bestiary.creatures(minecraft);
		long found = all.stream().filter(Bestiary::isFound).count();
		graphics.text(font, Component.translatable("ravengard-plus.bestiary.progress", found, all.size()),
				left + PAD, plateY() + 4, MUTED, false);
	}

	private void drawDetails(GuiGraphicsExtractor graphics) {
		int x = rightX();
		int stageY = top + PAD;
		boolean found = Bestiary.isFound(selected);
		VersionCompat.blitSprite(graphics, STAGE, x, stageY, RIGHT_WIDTH, STAGE_HEIGHT);

		Bestiary.Entry entry = Bestiary.entry(selected);
		if (entry != null && !entry.composition().parts().isEmpty()) {
			float angle = System.currentTimeMillis() % MODEL_TURN_MILLIS * 360F / MODEL_TURN_MILLIS;
			drawModel(graphics, entry.composition(), !found, angle, x + GAP, stageY + GAP, x + RIGHT_WIDTH - GAP, stageY + STAGE_HEIGHT - GAP, null);
		} else {
			graphics.pose().pushMatrix();
			graphics.pose().translate(x + RIGHT_WIDTH / 2, stageY + STAGE_HEIGHT / 2 - 6);
			graphics.pose().scale(PORTRAIT_SCALE, PORTRAIT_SCALE);
			VersionCompat.blitSprite(graphics, found ? UNKNOWN_FOUND : UNKNOWN, -8, -8, 16, 16);
			graphics.pose().popMatrix();
		}

		Component name = found ? Component.literal(Bestiary.name(selected)) : Component.translatable("ravengard-plus.bestiary.unknown_name");
		int plateWidth = Math.min(RIGHT_WIDTH, font.width(name) + 24);
		VersionCompat.blitSprite(graphics, TITLE, x + (RIGHT_WIDTH - plateWidth) / 2, plateY(), plateWidth, PLATE_HEIGHT);
		graphics.centeredText(font, name, x + RIGHT_WIDTH / 2, plateY() + 4, found ? TEXT : SECONDARY);
	}

	private static void drawModel(GuiGraphicsExtractor graphics, Composition composition, boolean silhouette, float angle,
								  int x0, int y0, int x1, int y1, @Nullable ScreenRectangle scissor) {
		Composition.Bounds bounds = composition.bounds();
		// The tilt shows the top of the model, which adds part of its depth to the height
		float height = bounds.height() + 2 * bounds.radius() * MODEL_TILT_SIN;
		float scale = MODEL_FILL * Math.min((x1 - x0) / (2 * bounds.radius()), (y1 - y0) / height);
		((GuiRenderStateAccessor) graphics).ravengardPlus$getGuiRenderState()
				.addPicturesInPictureState(new CreatureRenderState(composition, angle, silhouette, x0, y0, x1, y1, scale, scissor));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// Minecraft 26.3 renumbered the mouse buttons, so left isn't always 0
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int mouseX = (int) event.x();
			int mouseY = (int) event.y();
			int x = left + PAD;
			for (Filter tab : Filter.values()) {
				int tabWidth = tabWidth(tab);
				if (inside(mouseX, mouseY, x, top + PAD, tabWidth, TAB_HEIGHT)) {
					if (tab != filter) {
						applyFilter(tab);
					}
					return true;
				}
				x += tabWidth + GAP;
			}
			if (inside(mouseX, mouseY, gridX(), gridY(), GRID_WIDTH, GRID_HEIGHT)) {
				int column = (mouseX - gridX()) / STEP;
				int row = (mouseY - gridY() + gridScroll) / STEP;
				int index = row * COLUMNS + column;
				boolean onTile = (mouseX - gridX()) % STEP < TILE && (mouseY - gridY() + gridScroll) % STEP < TILE;
				if (onTile && column < COLUMNS && index < shown.size()) {
					select(shown.get(index));
				}
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		if (inside((int) mouseX, (int) mouseY, left + PAD, wellY(), LEFT_WIDTH, WELL_HEIGHT)) {
			gridScroll = Math.clamp(gridScroll - (int) Math.round(vertical * STEP), 0, maxGridScroll());
			scrolledAtX = (int) mouseX;
			scrolledAtY = (int) mouseY;
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (Bestiary.key() != null && Bestiary.key().matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	private int maxGridScroll() {
		int rows = (shown.size() + COLUMNS - 1) / COLUMNS;
		return Math.max(0, rows * STEP - GAP - GRID_HEIGHT);
	}

	private int tabWidth(Filter tab) {
		return font.width(tab.label()) + 12;
	}

	private int wellY() {
		return top + PAD + TAB_HEIGHT + GAP;
	}

	private int gridX() {
		return left + PAD + GAP;
	}

	private int gridY() {
		return wellY() + GAP;
	}

	private int plateY() {
		return top + PAD + STAGE_HEIGHT + GAP;
	}

	private int rightX() {
		return left + PAD + LEFT_WIDTH + DIVIDER_GAP + 2 + DIVIDER_GAP;
	}

	private static Identifier rank(Type type) {
		return switch (type) {
			case MOB -> null;
			case ELITE -> RANK_ELITE;
			case MINIBOSS -> RANK_MINIBOSS;
			case BOSS -> RANK_BOSS;
		};
	}

	private static boolean inside(int mouseX, int mouseY, int x, int y, int width, int height) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	private static Identifier sprite(String name) {
		return Identifier.fromNamespaceAndPath("ravengard-plus", "bestiary/" + name);
	}
}
