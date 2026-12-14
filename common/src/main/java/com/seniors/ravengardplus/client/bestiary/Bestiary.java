package com.seniors.ravengardplus.client.bestiary;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.seniors.ravengardplus.client.HudCompat;
import com.seniors.ravengardplus.client.ScreenCompat;
import com.seniors.ravengardplus.client.bestiary.BestiaryCatalog.Creature;
import com.seniors.ravengardplus.client.bestiary.BestiaryCatalog.Type;
import com.seniors.ravengardplus.client.config.RavengardConfig;
import com.seniors.ravengardplus.client.minimap.MinimapReader;
import com.seniors.ravengardplus.client.mixin.BossHealthOverlayAccessor;
import com.seniors.ravengardplus.client.mixin.TextDisplayAccessor;
import com.seniors.ravengardplus.client.telemetry.Telemetry;
import com.seniors.ravengardplus.client.telemetry.UploadQueue;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class Bestiary {
	public static final boolean ENABLED = true;
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String NAMESPACE = "hypixel_ravengard";
	private static final double SIGHT_RANGE = 32;
	// Parts that ride nothing join the nearest group of the same creature within this many blocks
	private static final double GROUP_RANGE = 3;
	private static final double NAME_RANGE = 4;
	private static final long REFRESH_MILLIS = 5 * 60 * 1000;
	private static final long RETRY_MILLIS = 60 * 1000;
	// After finding a creature that isn't approved yet the list is checked more often, so an approval shows up quickly
	private static final long PENDING_REFRESH_MILLIS = 30 * 1000;
	private static final long PENDING_WINDOW_MILLIS = 30 * 60 * 1000;
	// Each clip uploads up to a few hundred kilobytes, so only a couple record at once
	private static final int MAX_RECORDINGS = 2;
	// Projectiles and attack effects use entity models too
	private static final Set<String> IGNORED = Set.of("fire_spirit_projectile", "wraith_boss_projectile", "wraith_proj_basic",
			"wraith_proj_wail", "oculus_beam", "goblin_scythe", "killer_plant_root");

	private static KeyMapping key;
	private static boolean openRequested;
	private static Map<String, Entry> entries = Map.of();
	private static List<Creature> creatures = List.of();
	private static boolean loaded;
	private static boolean loading;
	private static long nextRefresh;
	private static long pendingUntil;
	// Creature and structure pairs already sent this session, the server keeps everything else
	private static final Set<String> sighted = new HashSet<>();
	private static long pausedUntil;
	private static final List<Recording> recordings = new ArrayList<>();

	public record Entry(String id, String name, Composition composition, int finders, boolean found, boolean firstFinder) {
	}

	private record Group(String folder, Entity root, List<Display.ItemDisplay> parts) {
	}

	private record Names(String own, List<String> all) {
	}


	private Bestiary() {
	}

	public static void setKey(KeyMapping mapping) {
		key = mapping;
	}

	public static KeyMapping key() {
		return key;
	}

	// Commands run while the chat screen is still open, so the bestiary opens on the next tick instead
	public static void requestOpen() {
		openRequested = true;
	}

	public static boolean isLoaded() {
		return loaded;
	}

	public static Entry entry(Creature creature) {
		Entry any = null;
		for (String model : creature.models()) {
			Entry entry = entries.get(model);
			if (entry != null && entry.found()) {
				return entry;
			}
			if (any == null) {
				any = entry;
			}
		}
		return any;
	}

	public static boolean isFound(Creature creature) {
		Entry entry = entry(creature);
		return entry != null && entry.found();
	}

	public static String name(Creature creature) {
		Entry entry = entry(creature);
		return entry != null && entry.name() != null ? entry.name() : creature.name();
	}

	// Only what the server approved exists here, the catalog just adds the type of creatures it knows
	public static List<Creature> creatures(Minecraft client) {
		return creatures;
	}

	private static void setEntries(Minecraft client, Map<String, Entry> next) {
		List<Creature> list = new ArrayList<>();
		for (Entry entry : next.values()) {
			Creature known = BestiaryCatalog.forModel(client, entry.id());
			list.add(new Creature(entry.id(), prettify(entry.id()), known != null ? known.type() : guessType(entry.id()),
					"head", "", "", List.of(), List.of(), List.of(entry.id())));
		}
		entries = next;
		creatures = List.copyOf(list);
	}

	public static void refresh(boolean force) {
		if (loading || !force && System.currentTimeMillis() < nextRefresh) {
			return;
		}
		loading = true;
		Telemetry.fetchBestiary(creatures -> {
			loading = false;
			if (creatures == null) {
				nextRefresh = System.currentTimeMillis() + RETRY_MILLIS;
				LOGGER.info("Ravengard Plus couldn't load the bestiary");
				return;
			}
			Map<String, Entry> parsed = new LinkedHashMap<>();
			for (JsonElement element : creatures) {
				try {
					JsonObject json = element.getAsJsonObject();
					String id = json.get("id").getAsString();
					Composition composition = json.get("parts").isJsonNull() ? Composition.EMPTY
							: Composition.fromJson(json.getAsJsonArray("parts"), json.getAsJsonArray("pose"));
					parsed.put(id, new Entry(id, json.get("name").isJsonNull() ? null : json.get("name").getAsString(),
							composition, json.get("finders").getAsInt(),
							json.get("found").getAsBoolean(), json.get("firstFinder").getAsBoolean()));
				} catch (RuntimeException e) {
					LOGGER.info("Ravengard Plus skipped a bestiary entry: {}", e.toString());
				}
			}
			// Creatures approved since the last load were announced to nobody, since they weren't in the bestiary yet
			Minecraft client = Minecraft.getInstance();
			if (loaded) {
				for (Entry entry : parsed.values()) {
					Entry old = entries.get(entry.id());
					if (entry.found() && (old == null || !old.found())) {
						announce(client, entry.name() != null ? entry.name() : prettify(entry.id()), entry.firstFinder());
					}
				}
			}
			setEntries(client, parsed);
			loaded = true;
			long now = System.currentTimeMillis();
			nextRefresh = now + (now < pendingUntil ? PENDING_REFRESH_MILLIS : REFRESH_MILLIS);
		});
	}

	public static void tick(Minecraft client) {
		if (key != null) {
			while (key.consumeClick()) {
				openRequested = true;
			}
		}
		if (openRequested) {
			openRequested = false;
			if (client.player != null && !serverPackLoaded(client)) {
				client.player.sendSystemMessage(Component.translatable("ravengard-plus.bestiary.unavailable").withStyle(ChatFormatting.GRAY));
			} else if (client.player != null && !(ScreenCompat.get(client) instanceof BestiaryScreen)) {
				ScreenCompat.set(client, new BestiaryScreen());
			}
		}
		// Polls even outside a match, the approval may come after the player left it
		if (client.level != null && System.currentTimeMillis() < pendingUntil) {
			refresh(false);
		}
		if (client.level == null) {
			recordings.clear();
		} else {
			for (Iterator<Recording> iterator = recordings.iterator(); iterator.hasNext(); ) {
				Recording recording = iterator.next();
				if (!recording.tick()) {
					iterator.remove();
					upload(recording);
				}
			}
		}
		scan(client);
	}

	private static void upload(Recording recording) {
		JsonObject body = recording.body();
		if (body != null) {
			UploadQueue.send("/v1/bestiary/clip", body, result -> {
				if (result == null) {
					LOGGER.info("Ravengard Plus couldn't upload a clip of {}", body.get("creature").getAsString());
				}
			});
		}
	}

	private static void scan(Minecraft client) {
		if (client.level == null || client.player == null || !MinimapReader.current().inGame() || !inMatch(client)
				|| System.currentTimeMillis() < pausedUntil) {
			return;
		}
		refresh(false);
		for (Group group : groups(client)) {
			Composition.Shape shape = Composition.shape(group.parts());
			if (shape.displays().isEmpty() || sighted.contains(group.folder() + "|" + shape.hash())
					|| Composition.damaged(shape) || !visible(client, group)) {
				continue;
			}
			sight(client, group, shape);
		}
	}

	// Ravengard's own textures come from the server, so without its pack the player isn't in Ravengard
	public static boolean serverPackLoaded(Minecraft client) {
		for (Pack pack : client.getResourcePackRepository().getSelectedPacks()) {
			if (pack.location().source() == PackSource.SERVER) {
				return true;
			}
		}
		return false;
	}

	// The hub lists the players around in the tab, a match shows only the map there
	private static boolean inMatch(Minecraft client) {
		ClientPacketListener connection = client.getConnection();
		return connection != null && connection.getListedOnlinePlayers().isEmpty();
	}

	private static List<Group> groups(Minecraft client) {
		List<Group> groups = new ArrayList<>();
		double range = SIGHT_RANGE * SIGHT_RANGE;
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof Display.ItemDisplay display) || entity.distanceToSqr(client.player) > range) {
				continue;
			}
			String folder = folder(display);
			if (folder == null || IGNORED.contains(folder)) {
				continue;
			}
			Entity root = display.getRootVehicle() == display ? null : display.getRootVehicle();
			Group match = null;
			for (Group group : groups) {
				if (!group.folder().equals(folder)) {
					continue;
				}
				boolean sameRoot = root != null && group.root() == root;
				boolean nearby = root == null && group.root() == null
						&& group.parts().getFirst().distanceToSqr(display) < GROUP_RANGE * GROUP_RANGE;
				if (sameRoot || nearby) {
					match = group;
					break;
				}
			}
			if (match == null) {
				match = new Group(folder, root, new ArrayList<>());
				groups.add(match);
			}
			match.parts().add(display);
		}
		return groups;
	}

	private static String folder(Display.ItemDisplay display) {
		Identifier model = Composition.model(display);
		if (model == null || !model.getNamespace().equals(NAMESPACE) || !model.getPath().startsWith("entity/")) {
			return null;
		}
		String[] path = model.getPath().split("/");
		return path.length > 2 ? path[1] : null;
	}

	private static boolean visible(Minecraft client, Group group) {
		for (Display.ItemDisplay part : group.parts()) {
			if (client.player.hasLineOfSight(part)) {
				return true;
			}
		}
		return false;
	}

	// The sighting itself is a few bytes. Parts and clips only go up when the server says it lacks them.
	private static void sight(Minecraft client, Group group, Composition.Shape shape) {
		String key = group.folder() + "|" + shape.hash();
		sighted.add(key);
		Names names = names(client, group);
		String ownName = names.own();
		// Captured now, the creature may be gone when the answer arrives
		JsonArray parts = Composition.partsJson(shape);
		JsonArray pose = Composition.poseJson(shape);
		JsonObject meta = meta(client, group, names.all());
		JsonObject body = new JsonObject();
		body.addProperty("creature", group.folder());
		body.addProperty("structure", shape.hash());
		if (ownName != null) {
			body.addProperty("name", ownName.length() > 64 ? ownName.substring(0, 64) : ownName);
		}
		UploadQueue.send("/v1/bestiary/sight", body, result -> {
			if (result == null) {
				sighted.remove(key);
				pausedUntil = System.currentTimeMillis() + RETRY_MILLIS;
				LOGGER.info("Ravengard Plus couldn't record {} in the bestiary", group.folder());
				return;
			}
			boolean first = result.get("first").getAsBoolean();
			boolean wantVariant = result.get("wantVariant").getAsBoolean();
			LOGGER.info("Ravengard Plus sighted {} with {} parts, new variant: {}", group.folder(), shape.displays().size(), wantVariant);
			// An unapproved creature stays out of the bestiary, the next load announces it once it's approved
			Entry old = entries.get(group.folder());
			boolean isNew = result.get("isNew").getAsBoolean();
			if (!result.get("approved").getAsBoolean()) {
				pendingUntil = System.currentTimeMillis() + PENDING_WINDOW_MILLIS;
				nextRefresh = Math.min(nextRefresh, System.currentTimeMillis() + PENDING_REFRESH_MILLIS);
			}
			if (result.get("approved").getAsBoolean() && old == null && !isNew) {
				// Found before it was approved, so the server's list has the name and first finder to announce it with
				refresh(true);
			} else if (result.get("approved").getAsBoolean()) {
				Composition composition = old != null && !old.composition().parts().isEmpty() ? old.composition() : Composition.fromJson(parts, pose);
				String name = old != null && old.name() != null ? old.name() : ownName;
				Map<String, Entry> updated = new LinkedHashMap<>(entries);
				updated.put(group.folder(), new Entry(group.folder(), name, composition,
						old == null ? 1 : old.finders() + (old.found() ? 0 : 1), true, first || old != null && old.firstFinder()));
				setEntries(client, updated);
				if (isNew) {
					announce(client, name != null ? name : prettify(group.folder()), first);
				}
			}
			if (wantVariant) {
				JsonObject variant = new JsonObject();
				variant.addProperty("creature", group.folder());
				variant.addProperty("structure", shape.hash());
				variant.add("parts", parts);
				variant.add("pose", pose);
				variant.add("meta", meta);
				UploadQueue.send("/v1/bestiary/variant", variant, stored -> {
					if (stored == null) {
						LOGGER.info("Ravengard Plus couldn't upload the parts of {}", group.folder());
					}
				});
			}
			boolean alive = shape.displays().stream().noneMatch(Entity::isRemoved);
			if (result.get("wantClip").getAsBoolean() && alive && recordings.size() < MAX_RECORDINGS) {
				recordings.add(new Recording(group.folder(), shape));
			}
		});
	}

	// Texts on the creature itself come first and are the only ones used as its name. Nearby ones are kept
	// for study, since how Ravengard names creatures is still unknown. Anything on or naming a player is left out.
	private static Names names(Minecraft client, Group group) {
		List<String> names = new ArrayList<>();
		String own = null;
		List<Entity> candidates = new ArrayList<>();
		if (group.root() != null) {
			candidates.add(group.root());
			group.root().getIndirectPassengers().forEach(candidates::add);
		}
		int ownCandidates = candidates.size();
		Display.ItemDisplay seed = group.parts().getFirst();
		candidates.addAll(client.level.getEntities(seed, seed.getBoundingBox().inflate(NAME_RANGE),
				entity -> entity instanceof Display.TextDisplay || entity.getCustomName() != null));
		Set<String> players = new HashSet<>();
		for (Player player : client.level.players()) {
			players.add(player.getGameProfile().name());
		}
		for (int index = 0; index < candidates.size(); index++) {
			Entity entity = candidates.get(index);
			if (entity instanceof Player || entity.getRootVehicle() instanceof Player) {
				continue;
			}
			String text = null;
			if (entity.getCustomName() != null) {
				text = entity.getCustomName().getString();
			} else if (entity instanceof Display.TextDisplay display) {
				text = ((TextDisplayAccessor) display).ravengardPlus$getText().getString();
			}
			String clean = text == null ? "" : ChatFormatting.stripFormatting(text).lines().findFirst().orElse("").strip();
			boolean namesPlayer = players.stream().anyMatch(clean::contains);
			if (clean.isEmpty() || namesPlayer) {
				continue;
			}
			if (own == null && index < ownCandidates) {
				own = clean;
			}
			if (!names.contains(clean)) {
				names.add(clean);
			}
		}
		return new Names(own, names);
	}

	// Raw context kept on the server to work out how creatures are built and named
	private static JsonObject meta(Minecraft client, Group group, List<String> names) {
		JsonObject meta = new JsonObject();
		meta.addProperty("riding", group.root() != null);
		if (group.root() != null) {
			meta.addProperty("rootType", group.root().getType().toShortString());
			JsonArray passengers = new JsonArray();
			for (Entity passenger : group.root().getIndirectPassengers()) {
				passengers.add(passenger.getType().toShortString());
			}
			meta.add("passengers", passengers);
		}
		JsonArray texts = new JsonArray();
		names.forEach(texts::add);
		meta.add("texts", texts);
		JsonArray bars = new JsonArray();
		for (LerpingBossEvent event : ((BossHealthOverlayAccessor) HudCompat.bossOverlay(client)).ravengardPlus$getEvents().values()) {
			bars.add(ChatFormatting.stripFormatting(event.getName().getString()));
		}
		meta.add("bossBars", bars);
		return meta;
	}

	private static void announce(Minecraft client, String name, boolean first) {
		if (!RavengardConfig.HANDLER.instance().bestiaryMessages || key == null || client.player == null) {
			return;
		}
		client.player.sendSystemMessage(Component.translatable(first ? "ravengard-plus.bestiary.found_first" : "ravengard-plus.bestiary.found",
				Component.literal(name).withStyle(ChatFormatting.WHITE),
				key.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY));
	}

	private static Type guessType(String id) {
		if (id.contains("boss")) {
			return Type.BOSS;
		}
		return id.endsWith("_elite") ? Type.ELITE : Type.MOB;
	}

	private static String prettify(String id) {
		StringBuilder name = new StringBuilder();
		for (String word : id.split("_")) {
			if (!word.isEmpty()) {
				name.append(name.isEmpty() ? "" : " ").append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
			}
		}
		return name.toString();
	}
}
