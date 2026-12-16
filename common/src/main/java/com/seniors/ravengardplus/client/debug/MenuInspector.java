package com.seniors.ravengardplus.client.debug;

import com.mojang.logging.LogUtils;
import com.seniors.ravengardplus.client.ScreenCompat;
import com.seniors.ravengardplus.client.VersionCompat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.slf4j.Logger;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

public final class MenuInspector {
	private static final Logger LOGGER = LogUtils.getLogger();

	private static boolean enabled;
	private static Screen lastScreen;

	private MenuInspector() {
	}

	public static void toggle(Consumer<Component> chat) {
		enabled = !enabled;
		lastScreen = null;
		chat.accept(Component.literal(enabled
				? "Menu inspector on: open a menu to copy its details. Run /rgp menu again to stop."
				: "Menu inspector off.").withStyle(ChatFormatting.GOLD));
	}

	public static void tick(Minecraft client) {
		if (!enabled || client.player == null) {
			return;
		}
		Screen screen = ScreenCompat.get(client);
		if (screen == lastScreen) {
			return;
		}
		lastScreen = screen;
		if (screen instanceof AbstractContainerScreen<?> containerScreen) {
			inspect(client, containerScreen);
		}
	}

	private static void inspect(Minecraft client, AbstractContainerScreen<?> screen) {
		AbstractContainerMenu menu = screen.getMenu();
		Set<String> fonts = new LinkedHashSet<>();
		VersionCompat.visit(screen.getTitle(), (Style style, String text) -> {
			fonts.add(String.valueOf(style.getFont()));
			return Optional.empty();
		}, Style.EMPTY);

		String[][] rows = {
				{"Title", EntityInspector.text(screen.getTitle())},
				{"Title fonts", String.join(", ", fonts)},
				{"Menu type", menuType(menu)},
				{"Screen", screen.getClass().getName()},
				{"Slots", String.valueOf(menu.slots.size())}
		};
		StringBuilder dump = new StringBuilder();
		client.player.sendSystemMessage(Component.literal("Menu (copied to clipboard)").withStyle(ChatFormatting.GOLD));
		for (String[] row : rows) {
			dump.append(row[0]).append(": ").append(row[1]).append('\n');
			client.player.sendSystemMessage(Component.literal(row[0] + ": ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(row[1]).withStyle(ChatFormatting.WHITE)));
		}
		client.keyboardHandler.setClipboard(dump.toString());
		LOGGER.info("Inspected menu:\n{}", dump);
	}

	// The player inventory and creative menus have no registered type, and getType() throws for them
	private static String menuType(AbstractContainerMenu menu) {
		try {
			return String.valueOf(BuiltInRegistries.MENU.getKey(menu.getType()));
		} catch (UnsupportedOperationException exception) {
			return "none";
		}
	}
}
