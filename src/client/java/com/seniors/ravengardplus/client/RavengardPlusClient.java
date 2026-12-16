package com.seniors.ravengardplus.client;

import com.google.common.collect.Iterables;
import com.mojang.blaze3d.platform.InputConstants;
import com.seniors.ravengardplus.client.accessory.AccessoryUpgradeDetector;
import com.seniors.ravengardplus.client.ability.AbilityCooldownTracker;
import com.seniors.ravengardplus.client.armor.ArmorUpgradeDetector;
import com.seniors.ravengardplus.client.config.RavengardConfig;
import com.seniors.ravengardplus.client.debug.EntityInspector;
import com.seniors.ravengardplus.client.debug.MenuInspector;
import com.seniors.ravengardplus.client.door.DoorTracker;
import com.seniors.ravengardplus.client.item.CrownReplacementDetector;
import com.seniors.ravengardplus.client.item.BlockedItems;
import com.seniors.ravengardplus.client.item.IgnoredItems;
import com.seniors.ravengardplus.client.minimap.MinimapReader;
import com.seniors.ravengardplus.client.salvage.SalvageAdvisor;
import com.seniors.ravengardplus.client.salvage.SalvageDetector;
import com.seniors.ravengardplus.client.ping.PingWheel;
import com.seniors.ravengardplus.client.bestiary.Bestiary;
import com.seniors.ravengardplus.client.bestiary.CreatureRenderer;
import com.seniors.ravengardplus.client.telemetry.BossPortalTracker;
import com.seniors.ravengardplus.client.telemetry.ItemCatalog;
import com.seniors.ravengardplus.client.telemetry.UploadQueue;
import com.seniors.ravengardplus.client.team.TeammateGlowTracker;
import com.seniors.ravengardplus.client.telemetry.Telemetry;
import com.seniors.ravengardplus.client.update.UpdateChecker;
import com.seniors.ravengardplus.client.wiki.ItemWiki;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.entity.player.Inventory;

public class RavengardPlusClient implements ClientModInitializer {
	public static final String MOD_ID = "ravengard-plus";

	@Override
	public void onInitializeClient() {
		RavengardConfig.HANDLER.load();
		Telemetry.init(FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow().getMetadata().getVersion().getFriendlyString(), "fabric");
		ClientLifecycleEvents.CLIENT_STARTED.register(Telemetry::onClientStarted);

		KeyMapping.Category category = KeyMapping.Category.register(id("general"));
		KeyMapping openConfig = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.ravengard-plus.open_config",
				InputConstants.KEY_O,
				category
		));
		IgnoredItems.setKey(KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.ravengard-plus.ignore_item",
				InputConstants.KEY_H,
				category
		)));
		BlockedItems.setKey(KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.ravengard-plus.block_item",
				InputConstants.KEY_X,
				category
		)));
		PingWheel.setKey(KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.ravengard-plus.ping",
				InputConstants.Type.MOUSE,
				InputConstants.MOUSE_BUTTON_MIDDLE,
				category
		)));
		if (Bestiary.ENABLED) {
			Bestiary.setKey(KeyMappingHelper.registerKeyMapping(new KeyMapping(
					"key.ravengard-plus.bestiary",
					InputConstants.KEY_B,
					category
			)));
			ClientTickEvents.END_CLIENT_TICK.register(Bestiary::tick);
			PictureInPictureRendererRegistry.register(context -> new CreatureRenderer());
		}
		ItemWiki.setKey(KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.ravengard-plus.wiki",
				InputConstants.KEY_V,
				category
		)));
		ClientTickEvents.END_CLIENT_TICK.register(ItemWiki::tick);

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
				ClientCommands.literal("rgp").then(ClientCommands.literal("entity").executes(command -> {
					EntityInspector.inspect(command.getSource().getClient(), command.getSource()::sendFeedback);
					return 1;
				})).then(ClientCommands.literal("menu").executes(command -> {
					MenuInspector.toggle(command.getSource()::sendFeedback);
					return 1;
				})).then(ClientCommands.literal("bestiary").requires(source -> Bestiary.ENABLED).executes(command -> {
					Bestiary.requestOpen();
					return 1;
				})).then(ClientCommands.literal("wiki").executes(command -> {
					ItemWiki.requestOpen();
					return 1;
				}))
		));
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> IgnoredItems.appendTooltip(stack, lines));
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> BlockedItems.appendTooltip(stack, lines));
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> SalvageAdvisor.appendTooltip(stack, lines));
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> AbilityCooldownTracker.onGameMessage(message.getString()));
		ClientTickEvents.START_CLIENT_TICK.register(Ravengard::tick);
		ClientTickEvents.START_CLIENT_TICK.register(AbilityCooldownTracker::tick);
		ClientTickEvents.START_CLIENT_TICK.register(BlockedItems::tick);
		ClientTickEvents.END_CLIENT_TICK.register(MinimapReader::tick);
		ClientTickEvents.END_CLIENT_TICK.register(MenuInspector::tick);
		ClientTickEvents.END_CLIENT_TICK.register(SalvageDetector::tick);
		ClientTickEvents.END_CLIENT_TICK.register(SalvageAdvisor::tick);
		ClientTickEvents.END_CLIENT_TICK.register(TeammateGlowTracker::tick);
		ClientTickEvents.END_CLIENT_TICK.register(DoorTracker::tick);
		ClientTickEvents.END_CLIENT_TICK.register(PingWheel::tick);
		ClientTickEvents.END_CLIENT_TICK.register(UpdateChecker::tick);
		ClientTickEvents.END_CLIENT_TICK.register(ItemCatalog::tick);
		ClientTickEvents.END_CLIENT_TICK.register(BossPortalTracker::tick);
		ClientTickEvents.END_CLIENT_TICK.register(client -> UploadQueue.tick());
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			RavengardConfig config = RavengardConfig.HANDLER.instance();
			Inventory inventory = client.player == null ? null : client.player.getInventory();
			boolean inside = Ravengard.inside();
			boolean armorUpgrades = inside && config.armorUpgradeIndicatorEnabled;
			boolean accessoryUpgrades = inside && config.accessoryUpgradeIndicatorEnabled;
			Iterable<ItemStack> candidates = null;
			AbstractContainerScreen<?> containerScreen = null;
			if (client.player != null) {
				containerScreen = ScreenCompat.get(client) instanceof AbstractContainerScreen<?> screen ? screen : null;
				if (armorUpgrades || accessoryUpgrades) {
					candidates = containerScreen != null
							? Iterables.transform(containerScreen.getMenu().slots, Slot::getItem)
							: inventory.getNonEquipmentItems();
				}
			}
			ArmorUpgradeDetector.update(client.player, candidates, armorUpgrades);
			AccessoryUpgradeDetector.update(inventory, candidates, accessoryUpgrades);
			AbstractContainerMenu openContainer = containerScreen == null || containerScreen.getMenu() == client.player.inventoryMenu
					|| Ravengard.isSalvagingMenu(containerScreen) ? null : containerScreen.getMenu();
			CrownReplacementDetector.updateMostValuable(inventory, openContainer, inside && config.mostValuableHighlightEnabled);
			CrownReplacementDetector.update(
					inventory,
					openContainer,
					inside && config.crownReplacementEnabled,
					config.crownReplacementIncludeHealthItems,
					IgnoredItems::isIgnored
			);

			while (openConfig.consumeClick()) {
				ScreenCompat.set(client, RavengardConfig.createScreen(ScreenCompat.get(client)));
			}
		});
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
