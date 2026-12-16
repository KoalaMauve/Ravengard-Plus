package com.seniors.ravengardplus.client.salvage;

import com.seniors.ravengardplus.client.Ravengard;
import com.seniors.ravengardplus.client.ScreenCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// The salvage button's lore lists what every item in the menu gives together, so what an added item gives is how
// much the list grew. The server updates the slots and the button in separate packets, and with lag one list update
// can cover several added items, so a change is only read once both the items and the list moved on.
public final class SalvageDetector {
	private static final Identifier SALVAGE_BUTTON = Identifier.parse("hypixel_ravengard:ui/menu/button/salvage");
	private static final String RECEIVE = "You will receive:";
	// " - Silver Ingot (1)"
	private static final Pattern MATERIAL = Pattern.compile("^- *(.+?) *\\(([0-9,]+)\\)$");

	private static AbstractContainerMenu menu;
	private static List<String> items = List.of();
	private static Map<String, Integer> materials = Map.of();

	private SalvageDetector() {
	}

	public static void tick(Minecraft client) {
		Screen screen = ScreenCompat.get(client);
		if (client.player == null || !Ravengard.inside() || !Ravengard.isSalvagingMenu(screen)) {
			menu = null;
			return;
		}
		AbstractContainerMenu current = ((AbstractContainerScreen<?>) screen).getMenu();
		ItemStack button = null;
		List<String> ids = new ArrayList<>();
		for (Slot slot : current.slots) {
			if (slot.container == client.player.getInventory()) {
				continue;
			}
			ItemStack stack = slot.getItem();
			if (SALVAGE_BUTTON.equals(stack.get(DataComponents.ITEM_MODEL))) {
				button = stack;
			} else if (!Ravengard.isMenuItem(stack)) {
				String id = SalvageAdvisor.itemId(stack);
				if (id != null) {
					ids.add(id);
				}
			}
		}
		if (button == null) {
			return;
		}
		Map<String, Integer> shown = shownMaterials(button);
		if (menu != current) {
			menu = current;
			items = ids;
			materials = shown;
			return;
		}
		if (!sameItems(ids, items) && !shown.equals(materials)) {
			List<String> added = without(ids, items);
			// Taking items out shrinks the list by what they give, which isn't worth untangling
			if (without(items, ids).isEmpty()) {
				learn(added, grown(shown, materials));
			}
			items = ids;
			materials = shown;
		}
	}

	// With several items added at once, the ones already known are taken out, and the rest belongs to the only
	// unknown one. Two unknown items can't be told apart.
	private static void learn(List<String> added, Map<String, Integer> growth) {
		String unknown = added.size() == 1 ? added.getFirst() : null;
		if (added.size() > 1) {
			for (String id : added) {
				Map<String, Integer> known = SalvageAdvisor.known(id);
				if (known == null) {
					if (unknown != null) {
						return;
					}
					unknown = id;
				} else {
					known.forEach((label, amount) -> growth.merge(label, -amount, Integer::sum));
				}
			}
		}
		growth.values().removeIf(amount -> amount == 0);
		// Anything left below zero means a known result no longer matches, so nothing can be read from it
		if (unknown == null || growth.isEmpty() || growth.values().stream().anyMatch(amount -> amount < 0)) {
			return;
		}
		SalvageAdvisor.learn(unknown, growth);
	}

	private static Map<String, Integer> shownMaterials(ItemStack button) {
		Map<String, Integer> shown = new TreeMap<>();
		ItemLore lore = button.get(DataComponents.LORE);
		if (lore == null) {
			return shown;
		}
		boolean listing = false;
		for (Component line : lore.lines()) {
			String text = line.getString().strip();
			if (!listing) {
				listing = text.equals(RECEIVE);
				continue;
			}
			Matcher material = MATERIAL.matcher(text);
			if (!material.matches()) {
				break;
			}
			shown.merge(material.group(1), Integer.parseInt(material.group(2).replace(",", "")), Integer::sum);
		}
		return shown;
	}

	private static Map<String, Integer> grown(Map<String, Integer> now, Map<String, Integer> before) {
		Map<String, Integer> growth = new TreeMap<>(now);
		before.forEach((label, amount) -> growth.merge(label, -amount, Integer::sum));
		return growth;
	}

	private static boolean sameItems(List<String> first, List<String> second) {
		return first.size() == second.size() && without(first, second).isEmpty();
	}

	private static List<String> without(List<String> first, List<String> second) {
		Map<String, Integer> counts = new HashMap<>();
		second.forEach(id -> counts.merge(id, 1, Integer::sum));
		List<String> left = new ArrayList<>();
		for (String id : first) {
			if (counts.merge(id, -1, Integer::sum) < 0) {
				left.add(id);
			}
		}
		return left;
	}
}
