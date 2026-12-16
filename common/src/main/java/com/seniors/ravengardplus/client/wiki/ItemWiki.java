package com.seniors.ravengardplus.client.wiki;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import com.seniors.ravengardplus.client.Ravengard;
import com.seniors.ravengardplus.client.ScreenCompat;
import com.seniors.ravengardplus.client.telemetry.Telemetry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class ItemWiki {
	private static final Logger LOGGER = LogUtils.getLogger();
	// New items reach the server as players find them, so the list is fetched again after a while
	private static final long REFRESH_MILLIS = 10 * 60 * 1000;
	private static final long RETRY_MILLIS = 60 * 1000;
	// The server turns away a player's fetches closer together than this
	private static final long COOLDOWN_MILLIS = 60 * 1000;

	private static KeyMapping key;
	private static boolean openRequested;
	private static boolean loading;
	private static boolean loaded;
	private static boolean failed;
	private static long nextRefresh;
	private static long lastFetch = -COOLDOWN_MILLIS;
	// A player found an item the server didn't have yet
	private static boolean stale;
	private static List<WikiItem> items = List.of();
	private static final Map<UUID, String> names = new HashMap<>();
	private static final Set<UUID> askedNames = new HashSet<>();

	// finder is null when the player sent anonymously
	public record Find(ItemStack stack, @Nullable UUID finder, Instant firstSeen, List<Stat> stats) {
	}

	// "+1% Damage" is damage, 1 and a percentage. label is the lore's own words, for stats the mod doesn't know yet.
	public record Stat(String type, String label, double amount, boolean percentage) {
	}

	public record WikiItem(Find item, List<String> classes, List<String> tags, List<Find> variants, @Nullable Blueprint blueprint) {
	}

	public record Blueprint(@Nullable UUID finder, List<Material> materials) {
	}

	// amount is null when the line has none. text is the line as the blueprint shows it, like the price in crowns.
	public record Material(String label, @Nullable String amount, String text) {
	}

	private ItemWiki() {
	}

	public static void setKey(KeyMapping mapping) {
		key = mapping;
	}

	public static KeyMapping key() {
		return key;
	}

	// Commands run while the chat screen is still open, so the wiki opens on the next tick instead
	public static void requestOpen() {
		openRequested = true;
	}

	public static List<WikiItem> items() {
		return items;
	}

	public static boolean isLoaded() {
		return loaded;
	}

	public static boolean hasFailed() {
		return failed && !loaded;
	}

	public static @Nullable String playerName(UUID id) {
		if (askedNames.add(id)) {
			Minecraft client = Minecraft.getInstance();
			CompletableFuture.supplyAsync(() -> client.services().profileResolver().fetchById(id).map(GameProfile::name).orElse(""))
					.exceptionally(error -> "")
					.thenAccept(name -> client.execute(() -> names.put(id, name)));
		}
		return names.get(id);
	}

	public static boolean isLoading() {
		return loading;
	}

	public static long cooldownMillis() {
		return Math.max(0, lastFetch + COOLDOWN_MILLIS - System.currentTimeMillis());
	}

	public static void markStale() {
		stale = true;
	}

	public static void refresh() {
		if (System.currentTimeMillis() >= nextRefresh) {
			fetch();
		}
	}

	public static void fetch() {
		if (loading || cooldownMillis() > 0) {
			return;
		}
		loading = true;
		stale = false;
		lastFetch = System.currentTimeMillis();
		Telemetry.post("/v1/items/wiki", new JsonObject(), result -> {
			loading = false;
			Minecraft client = Minecraft.getInstance();
			// Item components refer to the world's registries, so they're read while in one
			if (result == null || client.level == null) {
				failed = true;
				nextRefresh = System.currentTimeMillis() + RETRY_MILLIS;
				LOGGER.info("Ravengard Plus couldn't load the item wiki");
				return;
			}
			RegistryOps<JsonElement> ops = client.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
			List<WikiItem> parsed = new ArrayList<>();
			for (JsonElement element : result.getAsJsonArray("items")) {
				try {
					JsonObject json = element.getAsJsonObject();
					Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(json.get("id").getAsString()));
					List<Find> variants = new ArrayList<>();
					for (JsonElement variant : json.getAsJsonArray("variants")) {
						variants.add(find(item, variant.getAsJsonObject(), ops));
					}
					parsed.add(new WikiItem(find(item, json, ops), strings(json.getAsJsonArray("classes")),
							strings(json.getAsJsonArray("tags")), byVaryingStats(variants), blueprint(json.get("blueprint"))));
				} catch (RuntimeException e) {
					LOGGER.info("Ravengard Plus skipped an item wiki entry: {}", e.toString());
				}
			}
			items = List.copyOf(parsed);
			loaded = true;
			failed = false;
			nextRefresh = System.currentTimeMillis() + REFRESH_MILLIS;
		});
	}

	// Reforging rolls some stats, like a weapon's damage, and leaves the rest alone, so variants are ordered by the
	// stats that differ between them, in lore order and highest first. Ties keep the order they were first seen in.
	private static List<Find> byVaryingStats(List<Find> variants) {
		if (variants.size() < 2) {
			return List.copyOf(variants);
		}
		Comparator<Find> order = null;
		Set<String> compared = new HashSet<>();
		for (Stat stat : variants.getFirst().stats()) {
			String type = stat.type();
			if (!compared.add(type) || variants.stream().allMatch(variant -> amount(variant, type) == stat.amount())) {
				continue;
			}
			Comparator<Find> byStat = Comparator.comparingDouble((Find variant) -> amount(variant, type)).reversed();
			order = order == null ? byStat : order.thenComparing(byStat);
		}
		return order == null ? List.copyOf(variants) : variants.stream().sorted(order).toList();
	}

	private static double amount(Find find, String type) {
		return find.stats().stream().filter(stat -> stat.type().equals(type)).mapToDouble(Stat::amount)
				.findFirst().orElse(Double.NEGATIVE_INFINITY);
	}

	// Servers from before blueprints don't send the field
	private static @Nullable Blueprint blueprint(@Nullable JsonElement element) {
		if (element == null || element.isJsonNull()) {
			return null;
		}
		JsonObject json = element.getAsJsonObject();
		List<Material> materials = new ArrayList<>();
		for (JsonElement entry : json.getAsJsonArray("materials")) {
			JsonObject material = entry.getAsJsonObject();
			JsonElement amount = material.get("amount");
			materials.add(new Material(material.get("label").getAsString(),
					amount.isJsonNull() ? null : amount.getAsBigDecimal().stripTrailingZeros().toPlainString(), material.get("text").getAsString()));
		}
		return new Blueprint(finder(json), List.copyOf(materials));
	}

	private static @Nullable UUID finder(JsonObject json) {
		return json.get("finder").isJsonNull() ? null : UUID.fromString(json.get("finder").getAsString());
	}

	private static Find find(Item item, JsonObject json, RegistryOps<JsonElement> ops) {
		return new Find(stack(item, json.get("components"), ops), finder(json), Instant.parse(json.get("firstSeenAt").getAsString()),
				stats(json.get("stats")));
	}

	// Servers from before stats don't send the field
	private static List<Stat> stats(@Nullable JsonElement element) {
		if (element == null || !element.isJsonArray()) {
			return List.of();
		}
		List<Stat> stats = new ArrayList<>();
		for (JsonElement entry : element.getAsJsonArray()) {
			JsonObject stat = entry.getAsJsonObject();
			stats.add(new Stat(stat.get("type").getAsString(), stat.get("label").getAsString(), stat.get("amount").getAsDouble(),
					stat.get("operation").getAsString().equals("percentage")));
		}
		return List.copyOf(stats);
	}

	private static ItemStack stack(Item item, JsonElement components, RegistryOps<JsonElement> ops) {
		DataComponentPatch patch = DataComponentPatch.CODEC.parse(ops, components)
				.resultOrPartial(error -> LOGGER.debug("Ravengard Plus skipped part of an item: {}", error))
				.orElse(DataComponentPatch.EMPTY);
		return new ItemStack(item.builtInRegistryHolder(), 1, patch);
	}

	private static List<String> strings(JsonArray array) {
		List<String> list = new ArrayList<>();
		array.forEach(element -> list.add(element.getAsString()));
		return List.copyOf(list);
	}

	public static void tick(Minecraft client) {
		// Players who never opened the wiki don't need it again
		if (stale && loaded && client.level != null) {
			fetch();
		}
		if (key != null) {
			while (key.consumeClick()) {
				openRequested = true;
			}
		}
		if (!openRequested) {
			return;
		}
		openRequested = false;
		if (client.player != null && !Ravengard.inside()) {
			client.player.sendSystemMessage(Component.translatable("ravengard-plus.wiki.unavailable").withStyle(ChatFormatting.GRAY));
		} else if (client.player != null && !(ScreenCompat.get(client) instanceof ItemWikiScreen)) {
			ScreenCompat.set(client, new ItemWikiScreen());
		}
	}
}
