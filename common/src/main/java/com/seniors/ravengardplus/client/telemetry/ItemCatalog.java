package com.seniors.ravengardplus.client.telemetry;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import com.seniors.ravengardplus.client.ScreenCompat;
import com.seniors.ravengardplus.client.bestiary.Bestiary;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Items and level rewards go to the server once each: their data is hashed, the server says which hashes it
// lacks, and only those are uploaded
public final class ItemCatalog {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final int SCAN_INTERVAL = 20;
	// The server's limits per request and per entry
	private static final int MAX_CHECK = 64;
	private static final int MAX_UPLOAD = 16;
	private static final int MAX_DATA = 32 * 1024;
	// Bounds memory while the server can't be reached
	private static final int MAX_WAITING = 512;
	private static final long RETRY_MILLIS = 60 * 1000;
	// Menu buttons and icons use models under this path, they aren't items a player can have
	private static final String UI_MODELS = "hypixel_ravengard:ui/";
	private static final Identifier REWARDS_BUTTON = Identifier.parse("hypixel_ravengard:ui/menu/button/levelling_rewards");
	private static final Identifier DEFAULT_FONT = Identifier.withDefaultNamespace("font/default.json");
	private static final Pattern CLASS_ICON = Pattern.compile("hypixel_ravengard:font/tags/([a-z]+)-icon\\.png");

	private static final Tracker items = new Tracker("items");
	private static final Tracker rewards = new Tracker("rewards");
	private static int ticks;

	private static final class Tracker {
		private final String kind;
		// Answered by the server this session, either it had them or they were uploaded
		private final Set<String> known = new HashSet<>();
		private final Map<String, String> waiting = new LinkedHashMap<>();
		private boolean checking;
		private long pausedUntil;

		private Tracker(String kind) {
			this.kind = kind;
		}
	}

	private ItemCatalog() {
	}

	public static void tick(Minecraft client) {
		if (client.player == null || client.level == null || ++ticks % SCAN_INTERVAL != 0 || !Bestiary.serverPackLoaded(client)) {
			return;
		}
		RegistryOps<JsonElement> ops = client.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
		Inventory inventory = client.player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			offer(items, itemData(inventory.getItem(slot), ops));
		}
		if (ScreenCompat.get(client) instanceof AbstractContainerScreen<?> screen) {
			List<Slot> slots = screen.getMenu().slots;
			boolean rewardsMenu = slots.stream().anyMatch(slot -> REWARDS_BUTTON.equals(slot.getItem().get(DataComponents.ITEM_MODEL)));
			String playerClass = rewardsMenu ? playerClass(client) : null;
			for (Slot slot : slots) {
				ItemStack stack = slot.getItem();
				if (!rewardsMenu) {
					offer(items, itemData(stack, ops));
				} else if (stack.is(Items.CHEST_MINECART)) {
					offer(rewards, rewardData(stack, playerClass, ops));
				}
			}
		}
		check(items);
		check(rewards);
	}

	// Only what the server set on the stack, the rest is the same for every stack of that item
	private static String itemData(ItemStack stack, RegistryOps<JsonElement> ops) {
		if (stack.isEmpty() || stack.getComponentsPatch().isEmpty()) {
			return null;
		}
		Identifier model = stack.get(DataComponents.ITEM_MODEL);
		if (model != null && model.toString().startsWith(UI_MODELS)) {
			return null;
		}
		Map<String, JsonElement> components = new TreeMap<>();
		for (TypedDataComponent<?> component : stack.getComponentsPatch().split().added()) {
			JsonElement value = component.encodeValue(ops).result().orElse(null);
			if (value != null && !isEmpty(value)) {
				components.put(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(component.type()).toString(), value);
			}
		}
		if (components.isEmpty()) {
			return null;
		}
		JsonObject data = new JsonObject();
		data.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
		JsonObject encoded = new JsonObject();
		components.forEach(encoded::add);
		data.add("components", encoded);
		return canonical(data).toString();
	}

	// The tab puts the player's class icon before their name. Which glyph is which class comes from the
	// pack's font, so new classes or moved glyphs need no update here.
	private static String playerClass(Minecraft client) {
		PlayerInfo info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(client.player.getUUID());
		Component shown = info == null ? null : info.getTabListDisplayName();
		if (shown == null) {
			return null;
		}
		Map<Integer, String> icons = classIcons(client);
		return shown.getString().codePoints().mapToObj(icons::get).filter(Objects::nonNull).findFirst().orElse(null);
	}

	private static Map<Integer, String> classIcons(Minecraft client) {
		Map<Integer, String> icons = new HashMap<>();
		for (Resource resource : client.getResourceManager().getResourceStack(DEFAULT_FONT)) {
			try (Reader reader = resource.openAsReader()) {
				for (JsonElement element : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("providers")) {
					JsonObject provider = element.getAsJsonObject();
					Matcher icon = CLASS_ICON.matcher(provider.has("file") ? provider.get("file").getAsString() : "");
					if (!icon.matches() || !provider.has("chars")) {
						continue;
					}
					for (JsonElement row : provider.getAsJsonArray("chars")) {
						row.getAsString().codePoints().filter(c -> c != 0).forEach(c -> icons.put(c, icon.group(1)));
					}
				}
			} catch (IOException | RuntimeException e) {
				LOGGER.debug("Ravengard Plus skipped a font while looking for class icons: {}", e.toString());
			}
		}
		return icons;
	}

	// The lore says what the reward gives, the server splits it into lines to link with items later.
	// Rewards differ per class, so the class is part of the data and of its hash.
	private static String rewardData(ItemStack stack, String playerClass, RegistryOps<JsonElement> ops) {
		JsonElement lore = encode(stack, DataComponents.LORE, ops);
		if (lore == null || isEmpty(lore)) {
			return null;
		}
		JsonObject data = new JsonObject();
		JsonElement name = encode(stack, DataComponents.CUSTOM_NAME, ops);
		if (name != null) {
			data.add("name", name);
		}
		data.add("lore", lore);
		if (playerClass != null) {
			data.addProperty("playerClass", playerClass);
		}
		return canonical(data).toString();
	}

	private static <T> JsonElement encode(ItemStack stack, DataComponentType<T> type, RegistryOps<JsonElement> ops) {
		T value = stack.get(type);
		return value == null ? null : new TypedDataComponent<>(type, value).encodeValue(ops).result().orElse(null);
	}

	// Present but holding nothing, like an attack animation of {}
	private static boolean isEmpty(JsonElement value) {
		return value.isJsonNull()
				|| value.isJsonObject() && value.getAsJsonObject().isEmpty()
				|| value.isJsonArray() && value.getAsJsonArray().isEmpty()
				|| value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && value.getAsString().isEmpty();
	}

	// Key order follows the codecs and maps, which isn't stable, so keys are sorted before hashing
	private static JsonElement canonical(JsonElement value) {
		if (value.isJsonObject()) {
			JsonObject sorted = new JsonObject();
			new TreeMap<>(value.getAsJsonObject().asMap()).forEach((key, child) -> sorted.add(key, canonical(child)));
			return sorted;
		}
		if (value.isJsonArray()) {
			JsonArray array = new JsonArray();
			value.getAsJsonArray().forEach(child -> array.add(canonical(child)));
			return array;
		}
		return value;
	}

	private static void offer(Tracker tracker, String data) {
		if (data == null || data.length() > MAX_DATA || tracker.waiting.size() >= MAX_WAITING) {
			return;
		}
		String hash = sha256(data);
		if (!tracker.known.contains(hash)) {
			tracker.waiting.putIfAbsent(hash, data);
		}
	}

	private static void check(Tracker tracker) {
		if (tracker.checking || tracker.waiting.isEmpty() || System.currentTimeMillis() < tracker.pausedUntil) {
			return;
		}
		Map<String, String> batch = new LinkedHashMap<>();
		for (Iterator<Map.Entry<String, String>> iterator = tracker.waiting.entrySet().iterator(); iterator.hasNext() && batch.size() < MAX_CHECK; ) {
			Map.Entry<String, String> entry = iterator.next();
			batch.put(entry.getKey(), entry.getValue());
			iterator.remove();
		}
		JsonArray hashes = new JsonArray();
		batch.keySet().forEach(hashes::add);
		JsonObject body = new JsonObject();
		body.add("hashes", hashes);
		tracker.checking = true;
		UploadQueue.send("/v1/" + tracker.kind + "/check", body, result -> {
			tracker.checking = false;
			if (result == null) {
				batch.forEach(tracker.waiting::putIfAbsent);
				tracker.pausedUntil = System.currentTimeMillis() + RETRY_MILLIS;
				return;
			}
			tracker.known.addAll(batch.keySet());
			List<String> missing = new ArrayList<>();
			result.getAsJsonArray("missing").forEach(hash -> missing.add(hash.getAsString()));
			for (int start = 0; start < missing.size(); start += MAX_UPLOAD) {
				upload(tracker, missing.subList(start, Math.min(start + MAX_UPLOAD, missing.size())), batch);
			}
		});
	}

	private static void upload(Tracker tracker, List<String> hashes, Map<String, String> batch) {
		JsonArray entries = new JsonArray();
		for (String hash : hashes) {
			JsonObject entry = new JsonObject();
			entry.addProperty("hash", hash);
			entry.add("data", new JsonPrimitive(batch.get(hash)));
			entries.add(entry);
		}
		JsonObject body = new JsonObject();
		body.add("entries", entries);
		List<String> sent = List.copyOf(hashes);
		UploadQueue.send("/v1/" + tracker.kind + "/upload", body, result -> {
			if (result == null) {
				// Forgotten, so the next scan that sees them asks again
				sent.forEach(tracker.known::remove);
				LOGGER.info("Ravengard Plus couldn't upload {} {}", sent.size(), tracker.kind);
			}
		});
	}

	private static String sha256(String data) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(data.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
