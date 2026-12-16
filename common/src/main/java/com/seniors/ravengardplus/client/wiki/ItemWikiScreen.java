package com.seniors.ravengardplus.client.wiki;

import com.mojang.blaze3d.platform.InputConstants;
import com.seniors.ravengardplus.client.VersionCompat;
import com.seniors.ravengardplus.client.bestiary.BestiaryScreenBase;
import com.seniors.ravengardplus.client.wiki.ItemWiki.Blueprint;
import com.seniors.ravengardplus.client.wiki.ItemWiki.Find;
import com.seniors.ravengardplus.client.wiki.ItemWiki.Material;
import com.seniors.ravengardplus.client.wiki.ItemWiki.Stat;
import com.seniors.ravengardplus.client.wiki.ItemWiki.WikiItem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;

// Shares the bestiary's frame, sprites and colors, so both read as one guide
public class ItemWikiScreen extends BestiaryScreenBase {
	private static final int PAD = 12;
	private static final int GAP = 4;
	private static final int TILE = 24;
	private static final int STEP = TILE + GAP;
	private static final int ITEM = 16;
	private static final int COLUMNS = 14;
	private static final int ROWS = 5;
	private static final int GRID_WIDTH = COLUMNS * STEP - GAP;
	private static final int GRID_HEIGHT = ROWS * STEP - GAP;
	private static final int SCROLL_WIDTH = 2;
	private static final int WELL_WIDTH = GAP + GRID_WIDTH + GAP + SCROLL_WIDTH + 2;
	private static final int WELL_HEIGHT = GAP + GRID_HEIGHT + GAP;
	private static final int BAR_HEIGHT = 16;
	private static final int FOOTER_HEIGHT = 16;
	private static final int WIDTH = PAD + WELL_WIDTH + PAD;
	private static final int HEIGHT = PAD + BAR_HEIGHT + GAP + WELL_HEIGHT + GAP + FOOTER_HEIGHT + PAD;
	private static final int CONTENT_HEIGHT = WELL_HEIGHT + GAP + FOOTER_HEIGHT;

	private static final int OPTION_HEIGHT = 12;
	private static final int VISIBLE_OPTIONS = 10;
	private static final int SEARCH_WIDTH = 100;
	private static final int ORDER_WIDTH = BAR_HEIGHT;
	private static final int MAX_QUERY = 32;
	private static final long CARET_BLINK_MILLIS = 500;

	private static final int VARIANT_COLUMNS = 5;
	private static final int VARIANT_ROWS = 2;
	private static final int LEFT_WIDTH = GAP + VARIANT_COLUMNS * STEP - GAP + GAP;
	private static final int STAGE_HEIGHT = 88;
	private static final int SUBTITLE_HEIGHT = 12;
	private static final int DIVIDER_GAP = 8;
	private static final int LORE_X = LEFT_WIDTH + DIVIDER_GAP + 2 + DIVIDER_GAP;
	private static final int LORE_WIDTH = WELL_WIDTH - LORE_X;
	private static final int LORE_PAD = 8;
	private static final int LORE_LINE = 10;
	private static final int FACTS_GAP = 8;
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault());
	private static final float ITEM_SCALE = 4;
	private static final long GROW_MILLIS = 150;

	private static final int TEXT = 0xFFE6E8F0;
	private static final int SECONDARY = 0xFFB6C1CC;
	private static final int MUTED = 0xFF7A7B8F;
	private static final int ACCENT = 0xFFFFCE47;
	private static final int DIVIDER_DARK = 0xFF19192B;
	private static final int DIVIDER_LIGHT = 0xFF3D3D51;
	private static final int SCROLL_TRACK = 0xFF26263A;
	private static final int SCROLL_THUMB = 0xFF7A7B8F;
	private static final int OPTION_HOVER = 0xFF26263A;
	// The game's blue, which blueprints use for their "Blueprint" line
	private static final int BLUEPRINT = 0xFF5555FF;
	// The pack's craft button model covers part of a menu, so the game draws it away from the slot. The mod's own
	// model shows the same hammer from the pack's texture at item size.
	private static final ItemStack CRAFT = craftIcon();

	private static final Identifier FRAME = sprite("frame");
	private static final Identifier WELL = sprite("well");
	private static final Identifier TITLE = sprite("title");
	private static final Identifier TILE_NORMAL = sprite("tile");
	private static final Identifier TILE_HOVER = sprite("tile_hover");
	private static final Identifier TILE_SELECTED = sprite("tile_selected");
	private static final Identifier TAB = sprite("tab");
	private static final Identifier TAB_SELECTED = sprite("tab_selected");

	// Filter value for the items without any, the ones every class can use or that have no category
	private static final String NONE = "";
	private static final List<String> RARITIES = List.of("common", "uncommon", "rare", "epic", "legendary");

	private static @Nullable String lastClass;
	private static @Nullable String lastRarity;
	private static @Nullable String lastTag;
	private static @Nullable String lastSort;
	private static boolean lastDescending;
	private static String lastQuery = "";

	private List<WikiItem> source;
	private List<WikiItem> shown = List.of();
	private List<Option> classOptions = List.of();
	private List<Option> rarityOptions = List.of();
	private List<Option> tagOptions = List.of();
	private List<Option> sortOptions = List.of();
	private @Nullable String classFilter = lastClass;
	private @Nullable String rarityFilter = lastRarity;
	private @Nullable String tagFilter = lastTag;
	// A stat's key, or null to keep the server's order by name
	private @Nullable String sort = lastSort;
	private boolean descending = lastDescending;
	private String query = lastQuery;
	private boolean searching;
	private @Nullable Dropdown dropdown;
	private int dropdownScroll;
	private int gridScroll;
	private @Nullable WikiItem selected;
	private @Nullable Find shownFind;
	private List<FormattedCharSequence> lore = List.of();
	private int loreScroll;
	private int variantScroll;
	private long openedAt;
	private int left;
	private int top;

	private enum Dropdown {
		CLASS, RARITY, TAG, SORT
	}

	private record Option(@Nullable String value, Component label) {
	}

	public ItemWikiScreen() {
		super(Component.translatable("ravengard-plus.wiki.title"));
	}

	@Override
	protected void init() {
		left = (width - WIDTH) / 2;
		top = (height - HEIGHT) / 2 + 4;
		ItemWiki.refresh();
		rebuild();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		lastClass = classFilter;
		lastRarity = rarityFilter;
		lastTag = tagFilter;
		lastSort = sort;
		lastDescending = descending;
		lastQuery = query;
		super.removed();
	}

	// Runs again when the server's list arrives after the screen opened
	private void rebuild() {
		source = ItemWiki.items();
		classOptions = options(WikiItem::classes, Comparator.naturalOrder(), "ravengard-plus.wiki.class.none");
		rarityOptions = options(ItemWikiScreen::rarities, Comparator.comparingInt(RARITIES::indexOf), "ravengard-plus.wiki.rarity.none");
		tagOptions = options(ItemWikiScreen::categories, Comparator.naturalOrder(), "ravengard-plus.wiki.category.none");
		sortOptions = sortOptions();
		classFilter = known(classOptions, classFilter);
		rarityFilter = known(rarityOptions, rarityFilter);
		tagFilter = known(tagOptions, tagFilter);
		sort = known(sortOptions, sort);
		applyFilters();
	}

	private static @Nullable String known(List<Option> options, @Nullable String value) {
		return options.stream().anyMatch(option -> Objects.equals(option.value(), value)) ? value : null;
	}

	private static List<String> rarities(WikiItem item) {
		return item.tags().stream().filter(RARITIES::contains).toList();
	}

	private static List<String> categories(WikiItem item) {
		return item.tags().stream().filter(tag -> !RARITIES.contains(tag)).toList();
	}

	// Flat and percentage bonuses to the same stat don't add up, so each is its own option
	private List<Option> sortOptions() {
		Map<String, Component> stats = new TreeMap<>();
		for (WikiItem item : source) {
			for (Stat stat : item.item().stats()) {
				stats.putIfAbsent(statKey(stat), Component.literal(stat.percentage() ? stat.label() + " %" : stat.label()));
			}
		}
		List<Option> options = new ArrayList<>();
		options.add(new Option(null, Component.translatable("ravengard-plus.wiki.sort.name")));
		stats.forEach((key, label) -> options.add(new Option(key, label)));
		return List.copyOf(options);
	}

	private static String statKey(Stat stat) {
		return stat.percentage() ? stat.type() + "%" : stat.type();
	}

	private static double statValue(WikiItem item, String key) {
		double total = Double.NaN;
		for (Stat stat : item.item().stats()) {
			if (statKey(stat).equals(key)) {
				total = Double.isNaN(total) ? stat.amount() : total + stat.amount();
			}
		}
		return total;
	}

	private List<Option> options(Function<WikiItem, List<String>> values, Comparator<String> order, String noneKey) {
		Set<String> found = new TreeSet<>(order);
		boolean none = false;
		for (WikiItem item : source) {
			found.addAll(values.apply(item));
			none |= values.apply(item).isEmpty();
		}
		List<Option> options = new ArrayList<>();
		options.add(new Option(null, Component.translatable("ravengard-plus.wiki.all")));
		found.forEach(value -> options.add(new Option(value, Component.literal(label(value)))));
		if (none) {
			options.add(new Option(NONE, Component.translatable(noneKey)));
		}
		return List.copyOf(options);
	}

	private void applyFilters() {
		String needle = query.strip().toLowerCase(Locale.ROOT);
		List<WikiItem> list = new ArrayList<>();
		for (WikiItem item : source) {
			if (matches(item.classes(), classFilter) && matches(rarities(item), rarityFilter) && matches(categories(item), tagFilter)
					&& item.item().stack().getHoverName().getString().toLowerCase(Locale.ROOT).contains(needle)
					&& (sort == null || !Double.isNaN(statValue(item, sort)))) {
				list.add(item);
			}
		}
		if (sort != null) {
			String key = sort;
			Comparator<WikiItem> order = Comparator.comparingDouble(item -> statValue(item, key));
			// Items with the same value stay in name order either way
			list.sort(descending ? order.reversed() : order);
		} else if (descending) {
			Collections.reverse(list);
		}
		shown = list;
		gridScroll = Math.clamp(gridScroll, 0, maxGridScroll());
	}

	private static boolean matches(List<String> values, @Nullable String filter) {
		return filter == null || (filter.equals(NONE) ? values.isEmpty() : values.contains(filter));
	}

	private void open(WikiItem item) {
		selected = item;
		variantScroll = 0;
		openedAt = System.currentTimeMillis();
		show(item.item());
	}

	private void show(Find find) {
		shownFind = find;
		loreScroll = 0;
		List<FormattedCharSequence> lines = new ArrayList<>();
		for (Component line : Screen.getTooltipFromItem(minecraft, find.stack())) {
			lines.addAll(font.split(line, LORE_WIDTH - 2 * LORE_PAD - SCROLL_WIDTH - GAP));
		}
		lore = List.copyOf(lines);
	}

	@Override
	protected void extractScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		VersionCompat.blitSprite(graphics, FRAME, left, top, WIDTH, HEIGHT);
		int titleWidth = font.width(title) + 24;
		VersionCompat.blitSprite(graphics, TITLE, left + (WIDTH - titleWidth) / 2, top - 8, titleWidth, 16);
		graphics.centeredText(font, title, left + WIDTH / 2, top - 4, TEXT);

		if (ItemWiki.items() != source) {
			rebuild();
		}
		if (source.isEmpty()) {
			String key = ItemWiki.isLoaded() ? "ravengard-plus.wiki.empty"
					: ItemWiki.hasFailed() ? "ravengard-plus.wiki.missing" : "ravengard-plus.wiki.loading";
			List<FormattedCharSequence> lines = font.split(Component.translatable(key), WIDTH - PAD * 4);
			int y = top + (HEIGHT - lines.size() * font.lineHeight) / 2;
			for (FormattedCharSequence line : lines) {
				graphics.centeredText(font, line, left + WIDTH / 2, y, MUTED);
				y += font.lineHeight;
			}
			return;
		}

		if (selected == null) {
			drawBrowser(graphics, mouseX, mouseY);
		} else {
			drawDetails(graphics, mouseX, mouseY);
		}
	}

	private void drawBrowser(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		boolean idle = dropdown == null;
		for (Dropdown which : Dropdown.values()) {
			drawButton(graphics, which, mouseX, mouseY);
		}
		drawSearch(graphics);
		boolean orderHovered = idle && inside(mouseX, mouseY, orderX(), footerY(), ORDER_WIDTH, BAR_HEIGHT);
		VersionCompat.blitSprite(graphics, TAB, orderX(), footerY(), ORDER_WIDTH, BAR_HEIGHT);
		graphics.centeredText(font, Component.literal(descending ? "\u25BC" : "\u25B2"), orderX() + ORDER_WIDTH / 2, footerY() + 4,
				orderHovered ? TEXT : SECONDARY);

		VersionCompat.blitSprite(graphics, WELL, left + PAD, wellY(), WELL_WIDTH, WELL_HEIGHT);
		int gridX = gridX();
		int gridY = gridY();
		WikiItem hovered = null;
		if (shown.isEmpty()) {
			graphics.centeredText(font, Component.translatable("ravengard-plus.wiki.no_match"), left + WIDTH / 2,
					gridY + (GRID_HEIGHT - font.lineHeight) / 2, MUTED);
		}
		graphics.enableScissor(gridX, gridY, gridX + GRID_WIDTH, gridY + GRID_HEIGHT);
		boolean overGrid = idle && inside(mouseX, mouseY, gridX, gridY, GRID_WIDTH, GRID_HEIGHT);
		for (int index = 0; index < shown.size(); index++) {
			int x = gridX + index % COLUMNS * STEP;
			int y = gridY + index / COLUMNS * STEP - gridScroll;
			if (y + TILE < gridY || y > gridY + GRID_HEIGHT) {
				continue;
			}
			boolean hover = overGrid && inside(mouseX, mouseY, x, y, TILE, TILE);
			if (hover) {
				hovered = shown.get(index);
			}
			VersionCompat.blitSprite(graphics, hover ? TILE_HOVER : TILE_NORMAL, x, y, TILE, TILE);
			graphics.item(shown.get(index).item().stack(), x + (TILE - ITEM) / 2, y + (TILE - ITEM) / 2);
		}
		graphics.disableScissor();
		drawScrollbar(graphics, gridX + GRID_WIDTH + GAP, gridY, GRID_HEIGHT, gridScroll, maxGridScroll());

		graphics.text(font, Component.translatable(shown.size() == 1 ? "ravengard-plus.wiki.count.one" : "ravengard-plus.wiki.count", shown.size()), left + PAD,
				footerY() + 4, MUTED, false);
		boolean canRefresh = !ItemWiki.isLoading() && ItemWiki.cooldownMillis() == 0;
		boolean refreshHovered = idle && canRefresh && inside(mouseX, mouseY, refreshX(), footerY(), refreshWidth(), BAR_HEIGHT);
		VersionCompat.blitSprite(graphics, TAB, refreshX(), footerY(), refreshWidth(), BAR_HEIGHT);
		graphics.text(font, refreshLabel(), refreshX() + 6, footerY() + 4, refreshHovered ? TEXT : canRefresh ? SECONDARY : MUTED, false);

		if (hovered != null) {
			graphics.setTooltipForNextFrame(font, hovered.item().stack(), mouseX, mouseY);
		} else if (orderHovered) {
			graphics.setTooltipForNextFrame(font, List.of(Component.translatable(descending ? "ravengard-plus.wiki.descending" : "ravengard-plus.wiki.ascending")),
					Optional.empty(), mouseX, mouseY);
		}
		if (dropdown != null) {
			drawDropdown(graphics, mouseX, mouseY);
		}
	}

	private void drawButton(GuiGraphicsExtractor graphics, Dropdown which, int mouseX, int mouseY) {
		int x = buttonX(which);
		int y = buttonY(which);
		int buttonWidth = buttonWidth(which);
		boolean active = dropdown == which;
		boolean filtered = value(which) != null;
		VersionCompat.blitSprite(graphics, active ? TAB_SELECTED : TAB, x, y, buttonWidth, BAR_HEIGHT);
		boolean hovered = dropdown == null && inside(mouseX, mouseY, x, y, buttonWidth, BAR_HEIGHT);
		graphics.text(font, buttonLabel(which), x + 6, y + 4, active || filtered ? ACCENT : hovered ? TEXT : SECONDARY, false);
	}

	// Shows the end of a long query, where the player is typing
	private void drawSearch(GuiGraphicsExtractor graphics) {
		VersionCompat.blitSprite(graphics, WELL, searchX(), barY(), SEARCH_WIDTH, BAR_HEIGHT);
		if (query.isEmpty() && !searching) {
			graphics.text(font, Component.translatable("ravengard-plus.wiki.search"), searchX() + 6, barY() + 4, MUTED, false);
			return;
		}
		String visible = query;
		while (!visible.isEmpty() && font.width(visible + "_") > SEARCH_WIDTH - 12) {
			visible = visible.substring(visible.offsetByCodePoints(0, 1));
		}
		boolean caret = searching && System.currentTimeMillis() / CARET_BLINK_MILLIS % 2 == 0;
		graphics.text(font, Component.literal(caret ? visible + "_" : visible), searchX() + 6, barY() + 4, TEXT, false);
	}

	private void drawDropdown(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		// Drawn over the grid's items, which would otherwise show through the list
		graphics.nextStratum();
		List<Option> options = dropdownOptions();
		@Nullable String current = value(dropdown);
		int x = buttonX(dropdown);
		int y = dropdownY();
		int listWidth = dropdownWidth();
		int rows = Math.min(options.size(), VISIBLE_OPTIONS);
		VersionCompat.blitSprite(graphics, WELL, x, y, listWidth, rows * OPTION_HEIGHT + GAP);
		for (int row = 0; row < rows; row++) {
			Option option = options.get(row + dropdownScroll);
			int rowY = y + 2 + row * OPTION_HEIGHT;
			boolean hover = inside(mouseX, mouseY, x + 2, rowY, listWidth - 4, OPTION_HEIGHT);
			if (hover) {
				graphics.fill(x + 2, rowY, x + listWidth - 2, rowY + OPTION_HEIGHT, OPTION_HOVER);
			}
			int color = Objects.equals(option.value(), current) ? ACCENT : hover ? TEXT : SECONDARY;
			graphics.text(font, option.label(), x + 6, rowY + 2, color, false);
		}
		drawScrollbar(graphics, x + listWidth - 2 - SCROLL_WIDTH, y + 2, rows * OPTION_HEIGHT, dropdownScroll * OPTION_HEIGHT,
				(options.size() - rows) * OPTION_HEIGHT);
	}

	private void drawDetails(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		Component back = Component.translatable("ravengard-plus.wiki.back");
		int backWidth = font.width(back) + 12;
		boolean backHovered = inside(mouseX, mouseY, left + PAD, barY(), backWidth, BAR_HEIGHT);
		VersionCompat.blitSprite(graphics, TAB, left + PAD, barY(), backWidth, BAR_HEIGHT);
		graphics.text(font, back, left + PAD + 6, barY() + 4, backHovered ? TEXT : SECONDARY, false);

		int x = left + PAD;
		int y = wellY();
		VersionCompat.blitSprite(graphics, WELL, x, y, LEFT_WIDTH, STAGE_HEIGHT);
		float progress = Math.min(1F, (System.currentTimeMillis() - openedAt) / (float) GROW_MILLIS);
		float scale = 1 + (ITEM_SCALE - 1) * (1 - (1 - progress) * (1 - progress) * (1 - progress));
		graphics.pose().pushMatrix();
		graphics.pose().translate(x + LEFT_WIDTH / 2F, y + STAGE_HEIGHT / 2F);
		graphics.pose().scale(scale, scale);
		graphics.item(shownFind.stack(), -ITEM / 2, -ITEM / 2);
		graphics.pose().popMatrix();

		graphics.text(font, Component.translatable("ravengard-plus.wiki.variants"), x, subtitleY(), SECONDARY, false);
		List<Find> variants = selected.variants();
		ItemStack hovered = null;
		if (variants.isEmpty()) {
			graphics.text(font, Component.translatable("ravengard-plus.wiki.variants.none"), x, variantsY() + 4, MUTED, false);
		}
		for (int index = variantScroll * VARIANT_COLUMNS; index < variants.size() && index < (variantScroll + VARIANT_ROWS) * VARIANT_COLUMNS; index++) {
			int slot = index - variantScroll * VARIANT_COLUMNS;
			int tileX = variantsX() + slot % VARIANT_COLUMNS * STEP;
			int tileY = variantsY() + slot / VARIANT_COLUMNS * STEP;
			Find variant = variants.get(index);
			boolean hover = inside(mouseX, mouseY, tileX, tileY, TILE, TILE);
			if (hover) {
				hovered = variant.stack();
			}
			VersionCompat.blitSprite(graphics, variant == shownFind ? TILE_SELECTED : hover ? TILE_HOVER : TILE_NORMAL, tileX, tileY, TILE, TILE);
			graphics.item(variant.stack(), tileX + (TILE - ITEM) / 2, tileY + (TILE - ITEM) / 2);
		}
		drawScrollbar(graphics, x + LEFT_WIDTH - SCROLL_WIDTH, variantsY(), VARIANT_ROWS * STEP - GAP, variantScroll * STEP,
				maxVariantScroll() * STEP);

		int dividerX = x + LEFT_WIDTH + DIVIDER_GAP;
		graphics.fill(dividerX, y, dividerX + 1, y + CONTENT_HEIGHT, DIVIDER_DARK);
		graphics.fill(dividerX + 1, y, dividerX + 2, y + CONTENT_HEIGHT, DIVIDER_LIGHT);

		int loreX = x + LORE_X;
		VersionCompat.blitSprite(graphics, WELL, loreX, y, LORE_WIDTH, CONTENT_HEIGHT);
		int loreLines = loreLines();
		for (int line = 0; line < loreLines && line + loreScroll < lore.size(); line++) {
			graphics.text(font, lore.get(line + loreScroll), loreX + LORE_PAD, y + LORE_PAD + line * LORE_LINE, TEXT, true);
		}
		drawScrollbar(graphics, loreX + LORE_WIDTH - LORE_PAD + 2 - SCROLL_WIDTH, y + LORE_PAD, loreLines * LORE_LINE, loreScroll * LORE_LINE,
				maxLoreScroll() * LORE_LINE);

		int factsY = factsY();
		graphics.fill(loreX + LORE_PAD, factsY - 5, loreX + LORE_WIDTH - LORE_PAD, factsY - 4, DIVIDER_LIGHT);
		graphics.text(font, Component.translatable("ravengard-plus.wiki.found_by", fact(finderName(shownFind.finder()))), loreX + LORE_PAD, factsY,
				MUTED, false);
		graphics.text(font, Component.translatable("ravengard-plus.wiki.first_seen", fact(Component.literal(DATE.format(shownFind.firstSeen())))),
				loreX + LORE_PAD, factsY + LORE_LINE, MUTED, false);
		Blueprint blueprint = selected.blueprint();
		if (blueprint != null) {
			graphics.text(font, Component.translatable("ravengard-plus.wiki.blueprint_found_by", fact(finderName(blueprint.finder()))),
					loreX + LORE_PAD, factsY + 2 * LORE_LINE, BLUEPRINT, false);
			int craftX = craftX();
			int craftY = craftY();
			graphics.item(CRAFT, craftX, craftY);
			if (inside(mouseX, mouseY, craftX, craftY, ITEM, ITEM)) {
				graphics.setTooltipForNextFrame(font, materials(blueprint), Optional.empty(), mouseX, mouseY);
			}
		}

		if (hovered != null) {
			graphics.setTooltipForNextFrame(font, hovered, mouseX, mouseY);
		}
	}

	private static ItemStack craftIcon() {
		ItemStack stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("ravengard-plus", "craft"));
		return stack;
	}

	private static List<Component> materials(Blueprint blueprint) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.translatable("ravengard-plus.wiki.materials"));
		for (Material material : blueprint.materials()) {
			lines.add(material.amount() == null || material.label().equalsIgnoreCase("crowns") ? price(material.text())
					: Component.translatable("ravengard-plus.wiki.material", material.label(),
							Component.literal(material.amount()).withStyle(ChatFormatting.GRAY)).withStyle(ChatFormatting.WHITE));
		}
		return lines;
	}

	// Like "👑20 Crowns". The crown icon keeps its own colors, as on the blueprint.
	private static Component price(String text) {
		int digit = 0;
		while (digit < text.length() && !Character.isDigit(text.charAt(digit))) {
			digit++;
		}
		return Component.empty().append(Component.literal(text.substring(0, digit)).withStyle(ChatFormatting.WHITE))
				.append(Component.literal(text.substring(digit)).withColor(ACCENT));
	}

	private Component finderName(@Nullable UUID finder) {
		if (finder == null) {
			return Component.translatable("ravengard-plus.wiki.anonymous");
		}
		String name = ItemWiki.playerName(finder);
		return name == null ? Component.literal("...")
				: name.isEmpty() ? Component.translatable("ravengard-plus.wiki.unknown_player") : Component.literal(name);
	}

	private static Component fact(Component value) {
		return value.copy().withColor(SECONDARY);
	}

	private static void drawScrollbar(GuiGraphicsExtractor graphics, int x, int y, int height, int scroll, int maxScroll) {
		if (maxScroll <= 0) {
			return;
		}
		graphics.fill(x, y, x + SCROLL_WIDTH, y + height, SCROLL_TRACK);
		int thumb = Math.max(12, height * height / (height + maxScroll));
		int thumbY = y + (height - thumb) * scroll / maxScroll;
		graphics.fill(x, thumbY, x + SCROLL_WIDTH, thumbY + thumb, SCROLL_THUMB);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// Minecraft 26.3 renumbered the mouse buttons, so left isn't always 0
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || source.isEmpty()) {
			return super.mouseClicked(event, doubleClick);
		}
		int mouseX = (int) event.x();
		int mouseY = (int) event.y();
		if (selected != null) {
			clickDetails(mouseX, mouseY);
			return true;
		}
		setSearching(dropdown == null && inside(mouseX, mouseY, searchX(), barY(), SEARCH_WIDTH, BAR_HEIGHT));
		if (searching) {
			return true;
		}
		if (dropdown != null) {
			List<Option> options = dropdownOptions();
			int row = (mouseY - dropdownY() - 2) / OPTION_HEIGHT;
			int rows = Math.min(options.size(), VISIBLE_OPTIONS);
			if (inside(mouseX, mouseY, buttonX(dropdown), dropdownY() + 2, dropdownWidth(), rows * OPTION_HEIGHT)) {
				select(dropdown, options.get(row + dropdownScroll).value());
			}
			Dropdown closed = dropdown;
			dropdown = null;
			for (Dropdown other : Dropdown.values()) {
				if (other != closed && inside(mouseX, mouseY, buttonX(other), buttonY(other), buttonWidth(other), BAR_HEIGHT)) {
					dropdown = other;
					dropdownScroll = 0;
				}
			}
			return true;
		}
		for (Dropdown which : Dropdown.values()) {
			if (inside(mouseX, mouseY, buttonX(which), buttonY(which), buttonWidth(which), BAR_HEIGHT)) {
				dropdown = which;
				dropdownScroll = 0;
				return true;
			}
		}
		if (inside(mouseX, mouseY, refreshX(), footerY(), refreshWidth(), BAR_HEIGHT)) {
			ItemWiki.fetch();
			return true;
		}
		if (inside(mouseX, mouseY, orderX(), footerY(), ORDER_WIDTH, BAR_HEIGHT)) {
			descending = !descending;
			gridScroll = 0;
			applyFilters();
			return true;
		}
		if (inside(mouseX, mouseY, gridX(), gridY(), GRID_WIDTH, GRID_HEIGHT)) {
			int column = (mouseX - gridX()) / STEP;
			int index = (mouseY - gridY() + gridScroll) / STEP * COLUMNS + column;
			boolean onTile = (mouseX - gridX()) % STEP < TILE && (mouseY - gridY() + gridScroll) % STEP < TILE;
			if (onTile && column < COLUMNS && index < shown.size()) {
				open(shown.get(index));
			}
		}
		return true;
	}

	private void select(Dropdown which, @Nullable String value) {
		switch (which) {
			case CLASS -> classFilter = value;
			case RARITY -> rarityFilter = value;
			case TAG -> tagFilter = value;
			case SORT -> {
				sort = value;
				// The best items for a stat are the ones with the most of it
				descending = value != null;
			}
		}
		gridScroll = 0;
		applyFilters();
	}

	private void clickDetails(int mouseX, int mouseY) {
		Component back = Component.translatable("ravengard-plus.wiki.back");
		if (inside(mouseX, mouseY, left + PAD, barY(), font.width(back) + 12, BAR_HEIGHT)) {
			selected = null;
			return;
		}
		if (!inside(mouseX, mouseY, variantsX(), variantsY(), VARIANT_COLUMNS * STEP - GAP, VARIANT_ROWS * STEP - GAP)) {
			return;
		}
		int column = (mouseX - variantsX()) / STEP;
		int index = ((mouseY - variantsY()) / STEP + variantScroll) * VARIANT_COLUMNS + column;
		boolean onTile = (mouseX - variantsX()) % STEP < TILE && (mouseY - variantsY()) % STEP < TILE;
		if (onTile && index < selected.variants().size()) {
			Find variant = selected.variants().get(index);
			show(variant == shownFind ? selected.item() : variant);
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int x = (int) mouseX;
		int y = (int) mouseY;
		int steps = (int) Math.round(vertical);
		if (selected != null) {
			if (inside(x, y, left + PAD + LORE_X, wellY(), LORE_WIDTH, CONTENT_HEIGHT)) {
				loreScroll = Math.clamp(loreScroll - steps * 3, 0, maxLoreScroll());
			} else if (inside(x, y, left + PAD, variantsY(), LEFT_WIDTH, VARIANT_ROWS * STEP)) {
				variantScroll = Math.clamp(variantScroll - steps, 0, maxVariantScroll());
			}
			return true;
		}
		if (dropdown != null) {
			int rows = Math.min(dropdownOptions().size(), VISIBLE_OPTIONS);
			dropdownScroll = Math.clamp(dropdownScroll - steps, 0, dropdownOptions().size() - rows);
			return true;
		}
		if (inside(x, y, left + PAD, wellY(), WELL_WIDTH, WELL_HEIGHT)) {
			gridScroll = Math.clamp(gridScroll - steps * STEP, 0, maxGridScroll());
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// Typed letters go to the search, even the one that closes the wiki
		if (searching) {
			if (event.key() == InputConstants.KEY_ESCAPE || event.key() == InputConstants.KEY_RETURN
					|| event.key() == InputConstants.KEY_NUMPADENTER) {
				setSearching(false);
			} else if (event.key() == InputConstants.KEY_BACKSPACE && !query.isEmpty()) {
				search(query.substring(0, query.offsetByCodePoints(query.length(), -1)));
			}
			return true;
		}
		if (ItemWiki.key() != null && ItemWiki.key().matches(event)) {
			onClose();
			return true;
		}
		if (event.key() == InputConstants.KEY_ESCAPE && (dropdown != null || selected != null)) {
			if (dropdown != null) {
				dropdown = null;
			} else {
				selected = null;
			}
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (!searching) {
			return super.charTyped(event);
		}
		if (event.isAllowedChatCharacter() && query.codePointCount(0, query.length()) < MAX_QUERY) {
			search(query + event.codepointAsString());
		}
		return true;
	}

	// The window only sends typed characters while a focused field has started text input
	private void setSearching(boolean searching) {
		this.searching = searching;
		minecraft.onTextInputFocusChange(this, searching);
	}

	private void search(String text) {
		query = text;
		gridScroll = 0;
		applyFilters();
	}

	private List<Option> dropdownOptions() {
		return options(dropdown);
	}

	private List<Option> options(Dropdown which) {
		return switch (which) {
			case CLASS -> classOptions;
			case RARITY -> rarityOptions;
			case TAG -> tagOptions;
			case SORT -> sortOptions;
		};
	}

	private @Nullable String value(Dropdown which) {
		return switch (which) {
			case CLASS -> classFilter;
			case RARITY -> rarityFilter;
			case TAG -> tagFilter;
			case SORT -> sort;
		};
	}

	private Component buttonLabel(Dropdown which) {
		@Nullable String current = value(which);
		Component value = options(which).stream().filter(option -> Objects.equals(option.value(), current)).findFirst()
				.map(Option::label).orElse(Component.translatable("ravengard-plus.wiki.all"));
		String key = switch (which) {
			case CLASS -> "ravengard-plus.wiki.class";
			case RARITY -> "ravengard-plus.wiki.rarity";
			case TAG -> "ravengard-plus.wiki.category";
			case SORT -> "ravengard-plus.wiki.sort";
		};
		return Component.translatable(key, value);
	}

	private int buttonWidth(Dropdown which) {
		return font.width(buttonLabel(which)) + 12;
	}

	private int buttonX(Dropdown which) {
		return switch (which) {
			case CLASS -> left + PAD;
			case RARITY -> buttonX(Dropdown.CLASS) + buttonWidth(Dropdown.CLASS) + GAP;
			case TAG -> buttonX(Dropdown.RARITY) + buttonWidth(Dropdown.RARITY) + GAP;
			case SORT -> orderX() - GAP - buttonWidth(Dropdown.SORT);
		};
	}

	private Component refreshLabel() {
		long cooldown = ItemWiki.cooldownMillis();
		if (ItemWiki.isLoading()) {
			return Component.translatable("ravengard-plus.wiki.refreshing");
		}
		return cooldown > 0 ? Component.translatable("ravengard-plus.wiki.refresh.cooldown", (cooldown + 999) / 1000)
				: Component.translatable("ravengard-plus.wiki.refresh");
	}

	// The label's width changes with the countdown, so the button grows left of the sort instead of moving it
	private int refreshWidth() {
		return font.width(refreshLabel()) + 12;
	}

	private int refreshX() {
		return buttonX(Dropdown.SORT) - GAP - refreshWidth();
	}

	private int buttonY(Dropdown which) {
		return which == Dropdown.SORT ? footerY() : barY();
	}

	private int searchX() {
		return left + PAD + WELL_WIDTH - SEARCH_WIDTH;
	}

	private int orderX() {
		return left + PAD + WELL_WIDTH - ORDER_WIDTH;
	}

	private int footerY() {
		return wellY() + WELL_HEIGHT + GAP;
	}

	private int dropdownWidth() {
		int widest = dropdownOptions().stream().mapToInt(option -> font.width(option.label())).max().orElse(0);
		return Math.max(buttonWidth(dropdown), widest + 12 + SCROLL_WIDTH + GAP);
	}

	// The sort's list opens upward from the footer, so it stays inside the frame
	private int dropdownY() {
		if (dropdown == Dropdown.SORT) {
			return footerY() - 2 - Math.min(sortOptions.size(), VISIBLE_OPTIONS) * OPTION_HEIGHT - GAP;
		}
		return barY() + BAR_HEIGHT + 2;
	}

	private int maxGridScroll() {
		int rows = (shown.size() + COLUMNS - 1) / COLUMNS;
		return Math.max(0, rows * STEP - GAP - GRID_HEIGHT);
	}

	private int maxVariantScroll() {
		int rows = selected == null ? 0 : (selected.variants().size() + VARIANT_COLUMNS - 1) / VARIANT_COLUMNS;
		return Math.max(0, rows - VARIANT_ROWS);
	}

	private int maxLoreScroll() {
		return Math.max(0, lore.size() - loreLines());
	}

	// Who found the item and when sit under its lore, then who found its blueprint, with the recipe's icon above them
	private int factLines() {
		return selected != null && selected.blueprint() != null ? 3 : 2;
	}

	private int factsY() {
		return wellY() + CONTENT_HEIGHT - LORE_PAD - factLines() * LORE_LINE;
	}

	private int loreLines() {
		int bottom = selected == null || selected.blueprint() == null ? factsY() - FACTS_GAP : craftY() - GAP;
		return (bottom - wellY() - LORE_PAD) / LORE_LINE;
	}

	private int craftX() {
		return left + PAD + LORE_X + LORE_WIDTH - LORE_PAD - ITEM;
	}

	private int craftY() {
		return factsY() - FACTS_GAP - ITEM;
	}

	private int barY() {
		return top + PAD;
	}

	private int wellY() {
		return barY() + BAR_HEIGHT + GAP;
	}

	private int gridX() {
		return left + PAD + GAP;
	}

	private int gridY() {
		return wellY() + GAP;
	}

	private int variantsX() {
		return left + PAD + GAP;
	}

	private int variantsY() {
		return subtitleY() + SUBTITLE_HEIGHT;
	}

	private int subtitleY() {
		return wellY() + STAGE_HEIGHT + 8;
	}

	private static String label(String name) {
		String words = name.replace('_', ' ');
		return words.isEmpty() ? words : words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
	}

	private static boolean inside(int mouseX, int mouseY, int x, int y, int width, int height) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	private static Identifier sprite(String name) {
		return Identifier.fromNamespaceAndPath("ravengard-plus", "bestiary/" + name);
	}
}
