package com.seniors.ravengardplus.client.telemetry;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import com.seniors.ravengardplus.client.Ravengard;
import com.seniors.ravengardplus.client.ScreenCompat;
import com.seniors.ravengardplus.client.wiki.ItemWiki;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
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
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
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

// Items, level rewards, salvage results and boss portals go to the server once each: their data is hashed, the server says which hashes it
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
	private static final Identifier REWARDS_BUTTON = Identifier.parse("hypixel_ravengard:ui/menu/button/levelling_rewards");
	private static final Identifier DEFAULT_FONT = Identifier.withDefaultNamespace("font/default.json");
	private static final String CUSTOM_DATA = "minecraft:custom_data";
	private static final String ITEM_MODEL = "minecraft:item_model";
	private static final String GREYED = "_greyed";
	private static final String BLOCKS_ATTACKS = "minecraft:blocks_attacks";
	private static final String SKYBLOCK_MODELS = "hypixel_skyblock";
	private static final String LORE = "minecraft:lore";
	private static final String BLUEPRINT = "Blueprint";
	private static final String COST = "Cost:";
	// Lines a blueprint shows after its recipe, for the player looking at it
	private static final Set<String> RECIPE_END = Set.of("Not enough materials!", "Click to craft!", "WARNING!");
	// A shop's price, which some classes get for free
	private static final List<String> SHOP_PRICES = List.of("Click to buy for ", "Click to get for ");
	private static final String WARNING = "WARNING!";
	private static final String CLASS_WARNING = "Your class cannot use this item!";
	// The server trims with the same pattern, so the lore hashes the same on both sides
	private static final Pattern MATERIAL = Pattern.compile("^(.+?) *\\((?:[0-9,]+/)?([0-9,]+)\\)");
	// Hashes the server confirmed are kept between sessions. The game is in beta and changes items most weeks, and an
	// item deleted on the server should come back, so they are forgotten after a week
	private static final long KNOWN_DAYS = 7;
	private static final long SAVE_MILLIS = 30 * 1000;
	private static final Pattern CLASS_ICON = Pattern.compile("hypixel_ravengard:font/tags/([a-z]+)-icon\\.png");

	private static final Tracker items = new Tracker("items");
	private static final Tracker rewards = new Tracker("rewards");
	private static final Tracker salvage = new Tracker("salvage");
	private static final Tracker portals = new Tracker("portals");
	private static int ticks;

	private static final class Tracker {
		private final String kind;
		private final Path file;
		private final Map<String, Long> known = new HashMap<>();
		private final Map<String, String> waiting = new LinkedHashMap<>();
		private boolean checking;
		private boolean loaded;
		private boolean dirty;
		private long pausedUntil;
		private long nextSave;

		private Tracker(String kind) {
			this.kind = kind;
			this.file = Telemetry.dataDirectory().resolve("known-" + kind + ".txt");
		}
	}

	private ItemCatalog() {
	}

	public static void tick(Minecraft client) {
		if (client.player == null || client.level == null || ++ticks % SCAN_INTERVAL != 0 || !Ravengard.inside()) {
			return;
		}
		load(items);
		load(rewards);
		load(salvage);
		load(portals);
		RegistryOps<JsonElement> ops = client.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
		Inventory inventory = client.player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			offer(items, itemData(inventory.getItem(slot), ops));
		}
		if (ScreenCompat.get(client) instanceof AbstractContainerScreen<?> screen) {
			offer(items, itemData(screen.getMenu().getCarried(), ops));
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
		check(salvage);
		check(portals);
		save(items);
		save(rewards);
		save(salvage);
		save(portals);
	}

	public static void offerSalvage(String itemId, Map<String, Integer> materials) {
		JsonArray list = new JsonArray();
		materials.forEach((label, amount) -> {
			JsonObject material = new JsonObject();
			material.addProperty("label", label);
			material.addProperty("amount", amount);
			list.add(material);
		});
		JsonObject data = new JsonObject();
		data.addProperty("id", itemId);
		data.add("materials", list);
		offer(salvage, canonical(data).toString());
	}

	private static void load(Tracker tracker) {
		if (tracker.loaded) {
			return;
		}
		tracker.loaded = true;
		long today = LocalDate.now().toEpochDay();
		try {
			if (!Files.exists(tracker.file)) {
				return;
			}
			for (String line : Files.readAllLines(tracker.file)) {
				String[] parts = line.split(" ");
				if (parts.length == 2 && today - Long.parseLong(parts[1]) < KNOWN_DAYS) {
					tracker.known.put(parts[0], Long.parseLong(parts[1]));
				}
			}
		} catch (IOException | NumberFormatException e) {
			LOGGER.info("Ravengard Plus couldn't read its known {}: {}", tracker.kind, e.toString());
		}
	}

	private static void save(Tracker tracker) {
		long now = System.currentTimeMillis();
		if (!tracker.dirty || now < tracker.nextSave) {
			return;
		}
		tracker.dirty = false;
		tracker.nextSave = now + SAVE_MILLIS;
		StringBuilder content = new StringBuilder();
		tracker.known.forEach((hash, day) -> content.append(hash).append(' ').append(day).append('\n'));
		Telemetry.runInBackground(() -> {
			try {
				Telemetry.writeAtomically(tracker.file, content.toString());
			} catch (IOException e) {
				LOGGER.info("Ravengard Plus couldn't save its known {}: {}", tracker.kind, e.toString());
			}
		});
	}

	// Only what the server set on the stack, the rest is the same for every stack of that item
	private static String itemData(ItemStack stack, RegistryOps<JsonElement> ops) {
		if (stack.isEmpty() || stack.getComponentsPatch().isEmpty() || Ravengard.isMenuItem(stack)) {
			return null;
		}
		Map<String, JsonElement> components = new TreeMap<>();
		for (TypedDataComponent<?> component : stack.getComponentsPatch().split().added()) {
			String key = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(component.type()).toString();
			JsonElement value = component.encodeValue(ops).result().map(encoded -> sameItem(key, encoded)).orElse(null);
			if (value != null && !isEmpty(value)) {
				components.put(key, value);
			}
		}
		ItemLore lore = stack.get(DataComponents.LORE);
		List<Component> shown = lore == null ? null : shownLore(lore.lines());
		if (shown != null && shown != lore.lines() && components.containsKey(LORE)) {
			JsonElement encoded = new TypedDataComponent<>(DataComponents.LORE, new ItemLore(shown)).encodeValue(ops).result().orElse(null);
			if (encoded == null || isEmpty(encoded)) {
				components.remove(LORE);
			} else {
				components.put(LORE, encoded);
			}
		}
		// The server doesn't keep these, so they aren't sent
		JsonElement ownModel = components.get(ITEM_MODEL);
		if (components.isEmpty() || (ownModel == null ? !stack.is(Items.BEDROCK) : ownModel.getAsString().startsWith(SKYBLOCK_MODELS))) {
			return null;
		}
		JsonObject data = new JsonObject();
		data.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
		JsonObject encoded = new JsonObject();
		components.forEach(encoded::add);
		data.add("components", encoded);
		return canonical(data).toString();
	}

	// Each stack carries its own uuid, a player of another class sees the item with a greyed model, and the same
	// item comes with and without blocks_attacks. None of them makes a different item, so they're left out, and the
	// hash matches the one the server already has.
	private static JsonElement sameItem(String key, JsonElement value) {
		if (key.equals(BLOCKS_ATTACKS)) {
			return null;
		}
		if (key.equals(CUSTOM_DATA) && value.isJsonObject()) {
			JsonObject data = value.getAsJsonObject().deepCopy();
			data.remove("uuid");
			return data;
		}
		if (key.equals(ITEM_MODEL) && value.isJsonPrimitive() && value.getAsString().endsWith(GREYED)) {
			String model = value.getAsString();
			return new JsonPrimitive(model.substring(0, model.length() - GREYED.length()));
		}
		return value;
	}

	// A shop adds its price below the lore, and players of another class get a warning there. A blueprint shows how
	// much of each material the player holds, whether it's enough, and colors both to match, so its material lines
	// become plain text with only the amount needed. The server trims older mods' uploads the same way.
	private static List<Component> shownLore(List<Component> lore) {
		int end = lore.size();
		while (true) {
			int last = lastText(lore, end);
			String text = last < 0 ? "" : text(lore.get(last));
			if (SHOP_PRICES.stream().anyMatch(text::startsWith)) {
				end = last;
			} else if (last > 0 && text.equals(CLASS_WARNING) && text(lore.get(last - 1)).equals(WARNING)) {
				end = last - 1;
			} else {
				break;
			}
		}
		List<Component> lines = end == lore.size() ? lore : lore.subList(0, lastText(lore, end) + 1);
		int cost = lines.stream().map(ItemCatalog::text).toList().indexOf(COST);
		if (!lines.isEmpty() && text(lines.getFirst()).equals(BLUEPRINT) && cost >= 0) {
			List<Component> trimmed = new ArrayList<>(lines.subList(0, cost + 1));
			for (Component line : lines.subList(cost + 1, lines.size())) {
				String text = text(line);
				if (text.isEmpty() || RECIPE_END.contains(text)) {
					break;
				}
				Matcher material = MATERIAL.matcher(text);
				trimmed.add(Component.literal(material.lookingAt() ? material.group(1) + " (" + material.group(2) + ")" : text));
			}
			lines = trimmed;
		}
		return lines == lore ? lore : List.copyOf(lines);
	}

	private static int lastText(List<Component> lines, int end) {
		int last = end - 1;
		while (last >= 0 && text(lines.get(last)).isEmpty()) {
			last--;
		}
		return last;
	}

	private static String text(Component line) {
		return line.getString().strip();
	}

	// The class icon comes before the player's name, either in the tab entry's own text or in the team prefix the
	// tab and nametag use without one. Servers can list made-up entries in the tab, so entries showing the player's
	// name count too, after the player's own. Which glyph is which class comes from the pack's font, so new classes
	// or moved glyphs need no update here.
	// Positions are rounded so the same portal hashes the same on every visit
	public static void offerPortal(String dimension, String model, Vec3 position) {
		JsonObject data = new JsonObject();
		data.addProperty("dimension", dimension);
		data.addProperty("model", model);
		data.addProperty("x", Math.round(position.x * 100) / 100.0);
		data.addProperty("y", Math.round(position.y * 100) / 100.0);
		data.addProperty("z", Math.round(position.z * 100) / 100.0);
		offer(portals, canonical(data).toString());
	}

	public static String playerClass(Minecraft client) {
		Map<Integer, String> icons = classIcons(client);
		List<Component> names = new ArrayList<>();
		names.add(client.player.getDisplayName());
		List<Component> mentions = new ArrayList<>();
		ClientPacketListener connection = client.getConnection();
		if (connection != null) {
			String ownName = client.player.getGameProfile().name();
			for (PlayerInfo info : connection.getOnlinePlayers()) {
				Component team = PlayerTeam.formatNameForTeam(info.getTeam(), Component.literal(info.getProfile().name()));
				Component shown = info.getTabListDisplayName() == null ? team : info.getTabListDisplayName();
				if (info.getProfile().id().equals(client.player.getUUID())) {
					names.add(shown);
					names.add(team);
				} else if (shown.getString().contains(ownName)) {
					mentions.add(shown);
				}
			}
		}
		names.addAll(mentions);
		for (Component name : names) {
			String playerClass = name.getString().codePoints().mapToObj(icons::get).filter(Objects::nonNull).findFirst().orElse(null);
			if (playerClass != null) {
				return playerClass;
			}
		}
		return null;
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
		if (!tracker.known.containsKey(hash)) {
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
			long today = LocalDate.now().toEpochDay();
			batch.keySet().forEach(hash -> tracker.known.put(hash, today));
			tracker.dirty = true;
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
				tracker.dirty = true;
				LOGGER.info("Ravengard Plus couldn't upload {} {}", sent.size(), tracker.kind);
			} else if (tracker == items && result.has("stored") && result.get("stored").getAsInt() > 0) {
				ItemWiki.markStale();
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
