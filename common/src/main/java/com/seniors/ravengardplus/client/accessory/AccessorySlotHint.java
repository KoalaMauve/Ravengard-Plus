package com.seniors.ravengardplus.client.accessory;

import com.seniors.ravengardplus.client.GuiQuads;
import com.seniors.ravengardplus.client.Ravengard;
import com.seniors.ravengardplus.client.config.RavengardConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

// An empty slot draws no item for the item overlays to hook into, so this draws with the screen's labels instead
public final class AccessorySlotHint {
	private static final int TINT_ALPHA = 0x50000000;
	private static final int OUTLINE_ALPHA = 0xFF000000;

	private AccessorySlotHint() {
	}

	// Coordinates are the screen's own, like the slots'
	public static void draw(GuiGraphicsExtractor graphics, AbstractContainerMenu menu) {
		RavengardConfig config = RavengardConfig.HANDLER.instance();
		Minecraft client = Minecraft.getInstance();
		if (!config.accessorySlotHintEnabled || client.player == null || !Ravengard.inside()) {
			return;
		}
		int target = AccessoryUpgradeDetector.accessorySlot(menu.getCarried());
		// A worse accessory isn't pointed at, so a hurried click doesn't swap out the better one
		if (target < 0 || !AccessoryUpgradeDetector.beatsEquipped(client.player.getInventory(), menu.getCarried(), target)) {
			return;
		}
		for (Slot slot : menu.slots) {
			if (slot.container == client.player.getInventory() && slot.getContainerSlot() == target) {
				int color = config.accessoryUpgradeColor.getRGB() & 0x00FFFFFF;
				GuiQuads.fill(graphics, slot.x, slot.y, slot.x + 16, slot.y + 16, color | TINT_ALPHA);
				// One pixel outside the slot, so an equipped item drawn on top can't hide it
				GuiQuads.outline(graphics, slot.x - 1, slot.y - 1, 18, 18, color | OUTLINE_ALPHA);
				return;
			}
		}
	}
}
