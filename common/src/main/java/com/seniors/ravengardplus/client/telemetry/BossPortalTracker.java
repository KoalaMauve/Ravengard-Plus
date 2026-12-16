package com.seniors.ravengardplus.client.telemetry;

import com.seniors.ravengardplus.client.Ravengard;
import com.seniors.ravengardplus.client.ScreenCompat;
import com.seniors.ravengardplus.client.ping.PingContext;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;

// Each map's boss portals stand in the same place every game, so a right click on one reports the map and its
// position, to be matched with the boss behind it later
public final class BossPortalTracker {
	private static boolean wasDown;

	private BossPortalTracker() {
	}

	public static void tick(Minecraft client) {
		boolean down = client.options.keyUse.isDown();
		boolean pressed = down && !wasDown;
		wasDown = down;
		if (!pressed || client.player == null || client.level == null || !Ravengard.inside() || ScreenCompat.get(client) != null
				|| !(client.hitResult instanceof EntityHitResult hit)) {
			return;
		}
		Entity target = hit.getEntity();
		String model = PingContext.bossPortalModel(client, target);
		if (model != null) {
			ItemCatalog.offerPortal(client.level.dimension().identifier().toString(), model, target.position());
		}
	}
}
