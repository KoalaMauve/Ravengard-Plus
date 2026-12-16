package com.seniors.ravengardplus.client.item;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.seniors.ravengardplus.client.Ravengard;
import com.seniors.ravengardplus.client.ScreenCompat;
import com.seniors.ravengardplus.client.VersionCompat;
import com.seniors.ravengardplus.client.config.RavengardConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.List;

public final class BlockedItems {
	private static final Cache<CustomData, String> UUIDS = CacheBuilder.newBuilder().maximumSize(1024).weakKeys().build();
	private static final String NO_UUID = "";

	private static KeyMapping key;

	private BlockedItems() {
	}

	public static void setKey(KeyMapping mapping) {
		key = mapping;
	}

	public static boolean handleKey(KeyEvent event, Slot hovered) {
		if (!available() || !key.matches(event) || hovered == null || !hovered.hasItem() || Ravengard.isMenuItem(hovered.getItem())) {
			return false;
		}
		toggle(hovered.getItem());
		return true;
	}

	// Runs before vanilla reads the drop key in the same tick, so the clicks taken here never reach it
	public static void tick(Minecraft client) {
		if (key == null) {
			return;
		}
		boolean pressed = false;
		while (key.consumeClick()) {
			pressed = true;
		}
		if (client.player == null || !available()) {
			return;
		}
		ItemStack selected = client.player.getMainHandItem();
		if (pressed && !selected.isEmpty() && !Ravengard.isMenuItem(selected)) {
			client.player.sendSystemMessage(Component.translatable(toggle(selected)
					? "ravengard-plus.blocked_item.blocked_chat"
					: "ravengard-plus.blocked_item.unblocked_chat", selected.getHoverName()));
		}
		if (!isBlocked(selected)) {
			return;
		}
		boolean dropped = false;
		while (client.options.keyDrop.consumeClick()) {
			dropped = true;
		}
		if (dropped) {
			refuse(client);
		}
	}

	// A click outside the window drops the carried item; throwing drops the hovered slot's item
	public static boolean refusesInput(AbstractContainerMenu menu, int slotNum, ContainerInput input) {
		if (!available()) {
			return false;
		}
		ItemStack stack;
		if (slotNum == AbstractContainerMenu.SLOT_CLICKED_OUTSIDE && (input == ContainerInput.PICKUP || input == ContainerInput.THROW)) {
			stack = menu.getCarried();
		} else if (input == ContainerInput.THROW && slotNum >= 0 && slotNum < menu.slots.size()) {
			stack = menu.slots.get(slotNum).getItem();
		} else {
			return false;
		}
		if (!isBlocked(stack)) {
			return false;
		}
		refuse(Minecraft.getInstance());
		return true;
	}

	public static void appendTooltip(ItemStack stack, List<Component> lines) {
		if (!available() || stack.isEmpty() || Ravengard.isMenuItem(stack)
				|| !(ScreenCompat.get(Minecraft.getInstance()) instanceof AbstractContainerScreen<?>)) {
			return;
		}
		Component keyName = key.getTranslatedKeyMessage();
		lines.add(isBlocked(stack)
				? Component.translatable("ravengard-plus.blocked_item.blocked", keyName).withStyle(ChatFormatting.RED)
				: Component.translatable("ravengard-plus.blocked_item.hint", keyName).withStyle(ChatFormatting.DARK_GRAY));
	}

	public static boolean isBlocked(ItemStack stack) {
		List<String> blocked = RavengardConfig.HANDLER.instance().blockedItems;
		return !blocked.isEmpty() && !stack.isEmpty() && Ravengard.inside() && blocked.contains(id(stack));
	}

	public static void playSound(String soundId, int volume) {
		Identifier identifier = Identifier.tryParse(soundId);
		if (identifier == null) {
			return;
		}
		BuiltInRegistries.SOUND_EVENT.get(identifier).ifPresent(sound ->
				Minecraft.getInstance().getSoundManager().play(VersionCompat.uiSound(sound, volume / 100.0F))
		);
	}

	private static boolean toggle(ItemStack stack) {
		List<String> blocked = RavengardConfig.HANDLER.instance().blockedItems;
		String id = id(stack);
		boolean nowBlocked = !blocked.remove(id);
		if (nowBlocked) {
			blocked.add(id);
		}
		RavengardConfig.HANDLER.save();
		return nowBlocked;
	}

	private static void refuse(Minecraft client) {
		RavengardConfig config = RavengardConfig.HANDLER.instance();
		if (client.player != null) {
			client.player.sendSystemMessage(Component.translatable("ravengard-plus.blocked_item.refused").withStyle(ChatFormatting.RED));
		}
		playSound(config.blockedItemSound, config.blockedItemSoundVolume);
	}

	private static boolean available() {
		return key != null && Ravengard.inside();
	}

	// Each stack carries its own uuid, so blocking one copy leaves the others free to drop
	private static String id(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		String uuid = NO_UUID;
		if (data != null) {
			uuid = UUIDS.getIfPresent(data);
			if (uuid == null) {
				uuid = data.copyTag().getStringOr("uuid", NO_UUID);
				UUIDS.put(data, uuid);
			}
		}
		return uuid.isEmpty() ? IgnoredItems.id(stack) : uuid;
	}
}
