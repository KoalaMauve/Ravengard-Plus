package com.seniors.ravengardplus.client.armor;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.seniors.ravengardplus.client.VersionCompat;
import com.seniors.ravengardplus.client.config.RavengardConfig;
import com.seniors.ravengardplus.client.item.LoreValueParser;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Worn armor and the accessories in inventory slots 9 to 12 add flat Defense, and some necklaces raise the total by a
// percentage. Percentages add up and apply to the flat sum.
public final class DefenseTotal {
	private static final String LABEL = "Defense";
	private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
	private static final int FIRST_ACCESSORY = 9;
	private static final int LAST_ACCESSORY = 12;
	// "+4% Defense"
	private static final Pattern PERCENTAGE = Pattern.compile("([+-]?[0-9]+(?:\\.[0-9]+)?)% +Defense\\b");
	private static final Cache<ItemLore, Double> PERCENTAGES = CacheBuilder.newBuilder().maximumSize(256).weakKeys().build();

	private DefenseTotal() {
	}

	// Draws right-aligned to rightX
	public static void draw(GuiGraphicsExtractor graphics, Font font, LocalPlayer player, int rightX, int y) {
		RavengardConfig config = RavengardConfig.HANDLER.instance();
		if (!config.defenseTotalEnabled) {
			return;
		}
		double flat = 0;
		double percentage = 0;
		ItemStack iconSource = null;
		List<ItemStack> worn = new ArrayList<>();
		ARMOR.forEach(slot -> worn.add(player.getItemBySlot(slot)));
		for (int slot = FIRST_ACCESSORY; slot <= LAST_ACCESSORY; slot++) {
			worn.add(player.getInventory().getItem(slot));
		}
		for (ItemStack stack : worn) {
			double defense = LoreValueParser.find(stack, LABEL);
			if (defense > 0) {
				flat += defense;
				if (iconSource == null) {
					iconSource = stack;
				}
			}
			percentage += percentage(stack);
		}
		if (flat <= 0) {
			return;
		}

		String total = BigDecimal.valueOf(flat * (1 + percentage / 100)).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
		Component icon = config.defenseTotalShowIcon ? icon(iconSource) : null;
		int color = config.defenseTotalColor.getRGB();
		int drawX = rightX - font.width(total) - (icon == null ? 0 : font.width(icon));
		if (icon != null) {
			graphics.text(font, icon, drawX, y, color, true);
			drawX += font.width(icon);
		}
		graphics.text(font, total, drawX, y, color, true);
	}

	private static double percentage(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) {
			return 0;
		}
		Double cached = PERCENTAGES.getIfPresent(lore);
		if (cached != null) {
			return cached;
		}
		double sum = 0;
		for (Component line : lore.lines()) {
			Matcher matcher = PERCENTAGE.matcher(line.getString());
			if (matcher.find()) {
				sum += Double.parseDouble(matcher.group(1));
			}
		}
		PERCENTAGES.put(lore, sum);
		return sum;
	}

	// The shield is a glyph of the pack's own font, so it's drawn with the font the lore gives it
	private static Component icon(ItemStack stack) {
		LoreValueParser.Display display = LoreValueParser.findDisplay(stack, LABEL);
		ItemLore lore = stack.get(DataComponents.LORE);
		if (display == null || display.glyph().isEmpty() || lore == null) {
			return null;
		}
		for (Component line : lore.lines()) {
			Optional<Style> style = VersionCompat.visit(line,
					(Style part, String text) -> text.contains(display.glyph()) ? Optional.of(part) : Optional.empty(), Style.EMPTY);
			if (style.isPresent()) {
				return Component.literal(display.glyph()).withStyle(Style.EMPTY.withFont(style.get().getFont()));
			}
		}
		return null;
	}
}
