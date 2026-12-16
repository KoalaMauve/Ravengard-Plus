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
import com.seniors.ravengardplus.client.bestiary.CreaturePipBase;
import com.seniors.ravengardplus.client.bestiary.CreatureRenderState;
import com.seniors.ravengardplus.client.telemetry.BossPortalTracker;
import com.seniors.ravengardplus.client.telemetry.ItemCatalog;
import com.seniors.ravengardplus.client.telemetry.UploadQueue;
import com.seniors.ravengardplus.client.team.TeammateGlowTracker;
import com.seniors.ravengardplus.client.telemetry.Telemetry;
import com.seniors.ravengardplus.client.update.UpdateChecker;
import com.seniors.ravengardplus.client.wiki.ItemWiki;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@Mod(value = RavengardPlusClient.MOD_ID, dist = Dist.CLIENT)
public class RavengardPlusClient {
	public static final String MOD_ID = "ravengardplus";

	public RavengardPlusClient(IEventBus modEventBus, ModContainer container) {
		RavengardConfig.HANDLER.load();
		Telemetry.init(container.getModInfo().getVersion().toString(), "neoforge");
		NeoForge.EVENT_BUS.addListener((ClientStartedEvent event) -> Telemetry.onClientStarted(event.getClient()));

		KeyMapping.Category category = new KeyMapping.Category(id("general"));
		KeyMapping openConfig = new KeyMapping(
				"key.ravengard-plus.open_config",
				InputConstants.KEY_O,
				category
		);
		KeyMapping ignoreItem = new KeyMapping(
				"key.ravengard-plus.ignore_item",
				InputConstants.KEY_H,
				category
		);
		IgnoredItems.setKey(ignoreItem);
		KeyMapping blockItem = new KeyMapping(
				"key.ravengard-plus.block_item",
				InputConstants.KEY_X,
				category
		);
		BlockedItems.setKey(blockItem);
		KeyMapping ping = new KeyMapping(
				"key.ravengard-plus.ping",
				InputConstants.Type.MOUSE,
				InputConstants.MOUSE_BUTTON_MIDDLE,
				category
		);
		PingWheel.setKey(ping);
		if (Bestiary.ENABLED) {
			Bestiary.setKey(new KeyMapping(
					"key.ravengard-plus.bestiary",
					InputConstants.KEY_B,
					category
			));
		}
		ItemWiki.setKey(new KeyMapping(
				"key.ravengard-plus.wiki",
				InputConstants.KEY_V,
				category
		));

		if (Bestiary.ENABLED) {
			modEventBus.addListener((RegisterPictureInPictureRenderersEvent event) ->
					event.register(CreatureRenderState.class, CreaturePipBase::create));
		}
		modEventBus.addListener((RegisterKeyMappingsEvent event) -> {
			event.registerCategory(category);
			event.register(openConfig);
			event.register(ignoreItem);
			event.register(blockItem);
			event.register(ping);
			if (Bestiary.ENABLED) {
				event.register(Bestiary.key());
			}
			event.register(ItemWiki.key());
		});
		container.registerExtensionPoint(
				IConfigScreenFactory.class,
				(mod, parent) -> RavengardConfig.createScreen(parent)
		);

		NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) -> event.getDispatcher().register(
				Commands.literal("rgp").then(Commands.literal("entity").executes(command -> {
					EntityInspector.inspect(Minecraft.getInstance(), command.getSource()::sendSystemMessage);
					return 1;
				})).then(Commands.literal("menu").executes(command -> {
					MenuInspector.toggle(command.getSource()::sendSystemMessage);
					return 1;
				})).then(Commands.literal("bestiary").requires(source -> Bestiary.ENABLED).executes(command -> {
					Bestiary.requestOpen();
					return 1;
				})).then(Commands.literal("wiki").executes(command -> {
					ItemWiki.requestOpen();
					return 1;
				}))
		));
		NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) -> IgnoredItems.appendTooltip(event.getItemStack(), event.getToolTip()));
		NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) -> BlockedItems.appendTooltip(event.getItemStack(), event.getToolTip()));
		NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) -> SalvageAdvisor.appendTooltip(event.getItemStack(), event.getToolTip()));
		NeoForge.EVENT_BUS.addListener((ClientChatReceivedEvent.System event) ->
				AbilityCooldownTracker.onGameMessage(event.getMessage().getString()));
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> {
			Ravengard.tick(Minecraft.getInstance());
			AbilityCooldownTracker.tick(Minecraft.getInstance());
			BlockedItems.tick(Minecraft.getInstance());
		});
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
			MinimapReader.tick(Minecraft.getInstance());
			MenuInspector.tick(Minecraft.getInstance());
			SalvageDetector.tick(Minecraft.getInstance());
			SalvageAdvisor.tick(Minecraft.getInstance());
			TeammateGlowTracker.tick(Minecraft.getInstance());
			DoorTracker.tick(Minecraft.getInstance());
			PingWheel.tick(Minecraft.getInstance());
			if (Bestiary.ENABLED) {
				Bestiary.tick(Minecraft.getInstance());
			}
			ItemWiki.tick(Minecraft.getInstance());
			UpdateChecker.tick(Minecraft.getInstance());
			ItemCatalog.tick(Minecraft.getInstance());
			BossPortalTracker.tick(Minecraft.getInstance());
			UploadQueue.tick();
		});
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
			Minecraft client = Minecraft.getInstance();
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
