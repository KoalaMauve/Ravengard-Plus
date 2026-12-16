package com.seniors.ravengardplus.client.salvage;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.seniors.ravengardplus.client.Ravengard;
import com.seniors.ravengardplus.client.ScreenCompat;
import com.seniors.ravengardplus.client.config.RavengardConfig;
import com.seniors.ravengardplus.client.item.LoreValueParser;
import com.seniors.ravengardplus.client.telemetry.ItemCatalog;
import com.seniors.ravengardplus.client.telemetry.Telemetry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

public final class SalvageAdvisor {
	private static final Logger LOGGER = LogUtils.getLogger();
	// Players keep reporting new results and recipes, so they're fetched again after a while
	private static final long REFRESH_MILLIS = 10 * 60 * 1000;
	private static final long RETRY_MILLIS = 60 * 1000;
	// Reading the class means reading the pack's fonts, and the class rarely changes
	private static final int CLASS_INTERVAL = 200;
	private static final String NO_ID = "";
	// Item ids are read once per custom data instead of copying its tag on every frame
	private static final Cache<CustomData, String> IDS = CacheBuilder.newBuilder().maximumSize(1024).weakKeys().build();

	private static final Map<String, Map<String, Integer>> results = new HashMap<>();
	// What this player saw, shown at once without waiting for the server
	private static final Map<String, Map<String, Integer>> learned = new HashMap<>();
	private static final Map<String, Use> uses = new HashMap<>();
	// Null values mark items that get no mark
	private static final Map<String, Status> statuses = new HashMap<>();
	private static String playerClass;
	private static boolean loading;
	private static long nextRefresh;
	private static int ticks;

	public enum Status {
		USEFUL("useful", "✓", 0xFF55FF55, 0x5030D050, ChatFormatting.GREEN),
		MIXED("mixed", "~", 0xFFFFFF55, 0x50FFD030, ChatFormatting.YELLOW),
		USELESS("useless", "✗", 0xFFFF5555, 0x50FF3030, ChatFormatting.RED),
		NO_USE("no_use", "•", 0xFFAAAAAA, 0x50808080, ChatFormatting.GRAY),
		UNKNOWN("unknown", "?", 0xFFFFFFFF, 0, ChatFormatting.DARK_GRAY);

		private final String key;
		private final String symbol;
		private final int symbolColor;
		private final int tint;
		private final ChatFormatting tooltipColor;

		Status(String key, String symbol, int symbolColor, int tint, ChatFormatting tooltipColor) {
			this.key = key;
			this.symbol = symbol;
			this.symbolColor = symbolColor;
			this.tint = tint;
			this.tooltipColor = tooltipColor;
		}

		public String symbol() {
			return symbol;
		}

		public int symbolColor() {
			return symbolColor;
		}

		public int tint() {
			return tint;
		}
	}

	private record Use(boolean anyClass, Set<String> classes) {
	}

	private SalvageAdvisor() {
	}

	public static void tick(Minecraft client) {
		if (client.player == null || !Ravengard.inside()) {
			return;
		}
		if (ticks++ % CLASS_INTERVAL == 0) {
			String detected = ItemCatalog.playerClass(client);
			if (!Objects.equals(detected, playerClass)) {
				playerClass = detected;
				statuses.clear();
			}
		}
		refresh();
	}

	private static void refresh() {
		if (loading || System.currentTimeMillis() < nextRefresh) {
			return;
		}
		loading = true;
		Telemetry.post("/v1/salvage/catalog", new JsonObject(), result -> {
			loading = false;
			if (result == null) {
				nextRefresh = System.currentTimeMillis() + RETRY_MILLIS;
				LOGGER.info("Ravengard Plus couldn't load salvage results");
				return;
			}
			try {
				Map<String, Map<String, Integer>> parsedResults = new HashMap<>();
				for (JsonElement element : result.getAsJsonArray("results")) {
					JsonObject entry = element.getAsJsonObject();
					parsedResults.put(entry.get("id").getAsString(), materials(entry));
				}
				Map<String, Use> parsedUses = new HashMap<>();
				for (JsonElement element : result.getAsJsonArray("materials")) {
					JsonObject entry = element.getAsJsonObject();
					Set<String> classes = new HashSet<>();
					entry.getAsJsonArray("classes").forEach(name -> classes.add(name.getAsString()));
					parsedUses.put(entry.get("label").getAsString().toLowerCase(Locale.ROOT),
							new Use(entry.get("anyClass").getAsBoolean(), Set.copyOf(classes)));
				}
				results.clear();
				results.putAll(parsedResults);
				uses.clear();
				uses.putAll(parsedUses);
				statuses.clear();
				nextRefresh = System.currentTimeMillis() + REFRESH_MILLIS;
			} catch (RuntimeException e) {
				nextRefresh = System.currentTimeMillis() + RETRY_MILLIS;
				LOGGER.info("Ravengard Plus couldn't read salvage results: {}", e.toString());
			}
		});
	}

	private static Map<String, Integer> materials(JsonObject entry) {
		Map<String, Integer> materials = new TreeMap<>();
		for (JsonElement element : entry.getAsJsonArray("materials")) {
			JsonObject material = element.getAsJsonObject();
			materials.put(material.get("label").getAsString(), material.get("amount").getAsInt());
		}
		return materials;
	}

	static void learn(String itemId, Map<String, Integer> materials) {
		learned.put(itemId, materials);
		statuses.remove(itemId);
		ItemCatalog.offerSalvage(itemId, materials);
	}

	static Map<String, Integer> known(String itemId) {
		Map<String, Integer> own = learned.get(itemId);
		return own != null ? own : results.get(itemId);
	}

	public static Status status(ItemStack stack) {
		if (playerClass == null || !RavengardConfig.HANDLER.instance().salvageMarkEnabled || !Ravengard.inside()
				|| !Ravengard.isSalvagingMenu(ScreenCompat.get(Minecraft.getInstance()))
				|| Ravengard.isMenuItem(stack) || LoreValueParser.find(stack, "Crown") < 0) {
			return null;
		}
		String id = itemId(stack);
		if (id == null) {
			return null;
		}
		Status status = statuses.get(id);
		if (status == null && !statuses.containsKey(id)) {
			status = evaluate(id, stack);
			statuses.put(id, status);
		}
		return status;
	}

	// Null for recipe materials: they're what salvaging gives, not something to salvage
	private static Status evaluate(String itemId, ItemStack stack) {
		Component name = stack.get(DataComponents.CUSTOM_NAME);
		if (name != null && uses.containsKey(name.getString().strip().toLowerCase(Locale.ROOT))) {
			return null;
		}
		Map<String, Integer> materials = known(itemId);
		if (materials == null) {
			return Status.UNKNOWN;
		}
		boolean forClass = false;
		boolean forOthers = false;
		for (String label : materials.keySet()) {
			Use use = uses.get(label.toLowerCase(Locale.ROOT));
			if (use == null) {
				continue;
			}
			if (use.anyClass() || use.classes().contains(playerClass)) {
				forClass = true;
			} else {
				forOthers = true;
			}
		}
		if (forClass && forOthers) {
			return Status.MIXED;
		}
		return forClass ? Status.USEFUL : forOthers ? Status.USELESS : Status.NO_USE;
	}

	static String itemId(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null) {
			return null;
		}
		String id = IDS.getIfPresent(data);
		if (id == null) {
			id = data.copyTag().getStringOr("id", NO_ID);
			IDS.put(data, id);
		}
		return id.isEmpty() ? null : id;
	}

	public static void appendTooltip(ItemStack stack, List<Component> lines) {
		Status status = status(stack);
		if (status != null) {
			lines.add(Component.translatable("ravengard-plus.salvage." + status.key).withStyle(status.tooltipColor));
		}
	}
}
