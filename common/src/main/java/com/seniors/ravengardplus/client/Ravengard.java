package com.seniors.ravengardplus.client;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;

import java.util.List;

public final class Ravengard {
	private static final String NAMESPACE = "hypixel_ravengard";
	private static final int REQUIRED_TEXTURES = 2;
	private static final int CHECK_INTERVAL = 20;
	private static boolean inside;
	private static List<String> confirmedPacks = List.of();
	private static int ticks;

	private Ravengard() {
	}

	// Render and input hooks ask every frame, so this runs once a tick, and the textures are only read again when
	// the server's packs change. The selected packs change before the resources reload, so the check repeats until
	// the reload lands.
	public static void tick(Minecraft client) {
		List<String> serverPacks = client.level == null ? List.of() : serverPacks(client);
		if (serverPacks.isEmpty()) {
			inside = false;
			confirmedPacks = List.of();
			return;
		}
		if (serverPacks.equals(confirmedPacks)) {
			inside = true;
			return;
		}
		inside = false;
		if (ticks++ % CHECK_INTERVAL == 0 && hasRavengardTextures(client)) {
			confirmedPacks = serverPacks;
			inside = true;
		}
	}

	public static boolean inside() {
		return inside;
	}

	private static List<String> serverPacks(Minecraft client) {
		return client.getResourcePackRepository().getSelectedPacks().stream()
				.filter(pack -> pack.location().source() == PackSource.SERVER)
				.map(Pack::getId)
				.toList();
	}

	// Any server can send a pack, Ravengard's is the one with Hypixel's Ravengard textures
	private static boolean hasRavengardTextures(Minecraft client) {
		int[] found = {0};
		try {
			client.getResourceManager().listPacks()
					.filter(pack -> pack.location().source() == PackSource.SERVER)
					.forEach((PackResources pack) -> pack.listResources(PackType.CLIENT_RESOURCES, NAMESPACE, "textures", (id, resource) -> found[0]++));
		} catch (RuntimeException e) {
			return false;
		}
		return found[0] >= REQUIRED_TEXTURES;
	}
}
