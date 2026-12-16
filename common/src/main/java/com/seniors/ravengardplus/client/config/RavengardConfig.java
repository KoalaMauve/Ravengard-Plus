package com.seniors.ravengardplus.client.config;

import com.seniors.ravengardplus.client.RavengardPlusClient;
import com.seniors.ravengardplus.client.ability.AbilityCooldownTracker;
import com.seniors.ravengardplus.client.bestiary.Bestiary;
import com.seniors.ravengardplus.client.item.BlockedItems;
import com.seniors.ravengardplus.client.telemetry.Telemetry;
import dev.isxander.yacl3.api.ButtonOption;
import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.NameableEnum;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.BooleanControllerBuilder;
import dev.isxander.yacl3.api.controller.ColorControllerBuilder;
import dev.isxander.yacl3.api.controller.DropdownStringControllerBuilder;
import dev.isxander.yacl3.api.controller.EnumControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerSliderControllerBuilder;
import dev.isxander.yacl3.config.v2.api.ConfigClassHandler;
import dev.isxander.yacl3.config.v2.api.SerialEntry;
import dev.isxander.yacl3.config.v2.api.serializer.GsonConfigSerializerBuilder;
import dev.isxander.yacl3.platform.YACLPlatform;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

public class RavengardConfig {
	private static final Color DEFAULT_CROWN_GLYPH_COLOR = new Color(0xFFD34E);
	private static final Color DEFAULT_MOST_VALUABLE_COLOR = new Color(0xFFC400);
	private static final Color DEFAULT_ARMOR_UPGRADE_COLOR = new Color(0x55FF7F);
	private static final Color DEFAULT_ACCESSORY_UPGRADE_COLOR = new Color(0x55D6FF);
	private static final Color DEFAULT_DOOR_COLOR = new Color(0xFFAA00);
	private static final Color DEFAULT_DEFENSE_COLOR = new Color(0x5FEC7B);
	private static final int DEFAULT_DOOR_RANGE = 24;
	private static final String DEFAULT_ABILITY_SOUND = "minecraft:block.note_block.pling";
	private static final String DEFAULT_PING_SOUND = "minecraft:block.note_block.bell";
	private static final String DEFAULT_BLOCKED_ITEM_SOUND = "minecraft:block.anvil.break";

	public static final ConfigClassHandler<RavengardConfig> HANDLER = ConfigClassHandler
			.createBuilder(RavengardConfig.class)
			.id(RavengardPlusClient.id("config"))
			.serializer(config -> GsonConfigSerializerBuilder.create(config)
					.setPath(YACLPlatform.getConfigDir().resolve("ravengard-plus.json5"))
					.setJson5(true)
					.build())
			.build();

	@SerialEntry
	public boolean crownValueOverlayEnabled = true;

	@SerialEntry
	public boolean crownValueOverlayShowGlyph = true;

	@SerialEntry
	public Color crownValueOverlayColor = Color.WHITE;

	@SerialEntry
	public Color crownValueOverlayGlyphColor = DEFAULT_CROWN_GLYPH_COLOR;

	@SerialEntry
	public boolean salvageMarkEnabled = true;

	@SerialEntry
	public boolean inventoryTotalEnabled = true;

	@SerialEntry
	public boolean defenseTotalEnabled = true;

	@SerialEntry
	public boolean defenseTotalShowIcon = true;

	@SerialEntry
	public Color defenseTotalColor = DEFAULT_DEFENSE_COLOR;

	@SerialEntry
	public boolean crownReplacementEnabled = true;

	@SerialEntry
	public boolean crownReplacementIncludeHealthItems = false;

	@SerialEntry
	public List<String> crownReplacementIgnoredItems = new ArrayList<>();

	@SerialEntry
	public List<String> blockedItems = new ArrayList<>();

	@SerialEntry
	public String blockedItemSound = DEFAULT_BLOCKED_ITEM_SOUND;

	@SerialEntry
	public int blockedItemSoundVolume = 50;

	@SerialEntry
	public boolean mostValuableHighlightEnabled = true;

	@SerialEntry
	public boolean bestiaryMessages = true;

	@SerialEntry
	public Color mostValuableHighlightColor = DEFAULT_MOST_VALUABLE_COLOR;

	@SerialEntry
	public boolean armorUpgradeIndicatorEnabled = true;

	@SerialEntry
	public Color armorUpgradeColor = DEFAULT_ARMOR_UPGRADE_COLOR;

	@SerialEntry
	public boolean accessoryUpgradeIndicatorEnabled = true;

	@SerialEntry
	public Color accessoryUpgradeColor = DEFAULT_ACCESSORY_UPGRADE_COLOR;

	@SerialEntry
	public boolean accessorySlotHintEnabled = true;

	@SerialEntry
	public boolean abilityCooldownEnabled = true;

	@SerialEntry
	public Color abilityCooldownColor = Color.WHITE;

	@SerialEntry
	public int abilityCooldownScale = 100;

	@SerialEntry
	public boolean abilityCooldownSoundEnabled = true;

	@SerialEntry
	public String abilityCooldownSound = DEFAULT_ABILITY_SOUND;

	@SerialEntry
	public boolean entityFullBrightEnabled = true;

	@SerialEntry
	public boolean teammateGlowColorsEnabled = true;

	@SerialEntry
	public boolean mapCenterMarkerEnabled = true;

	@SerialEntry
	public int mapCenterMarkerOpacity = 100;

	@SerialEntry
	public int doorMarkerOpacity = 100;

	@SerialEntry
	public int pingDuration = 8;

	@SerialEntry
	public int pingMarkerOpacity = 100;

	@SerialEntry
	public boolean doorIndicatorsEnabled = true;

	@SerialEntry
	public boolean pingsEnabled = true;

	@SerialEntry
	public boolean pingSoundEnabled = true;

	@SerialEntry
	public String pingSound = DEFAULT_PING_SOUND;

	@SerialEntry
	public DoorIndicatorStyle doorIndicatorStyle = DoorIndicatorStyle.MARKER;

	@SerialEntry
	public int doorIndicatorRange = DEFAULT_DOOR_RANGE;

	@SerialEntry
	public Color doorColor = DEFAULT_DOOR_COLOR;

	@SerialEntry
	public boolean anonymousTelemetry = false;

	public static Screen createScreen(Screen parent) {
		RavengardConfig config = HANDLER.instance();
		Option<String> abilitySoundOption = Option.<String>createBuilder()
				.name(Component.translatable("ravengard-plus.config.ability_cooldown_sound"))
				.description(OptionDescription.of(Component.translatable("ravengard-plus.config.ability_cooldown_sound.description")))
				.binding(DEFAULT_ABILITY_SOUND, () -> config.abilityCooldownSound, value -> config.abilityCooldownSound = value)
				.controller(option -> DropdownStringControllerBuilder.create(option)
						.values(BuiltInRegistries.SOUND_EVENT.keySet().stream().map(Object::toString).sorted().toList())
						.allowAnyValue(false))
				.build();
		Option<String> pingSoundOption = Option.<String>createBuilder()
				.name(Component.translatable("ravengard-plus.config.ping_sound_choice"))
				.description(OptionDescription.of(Component.translatable("ravengard-plus.config.ability_cooldown_sound.description")))
				.binding(DEFAULT_PING_SOUND, () -> config.pingSound, value -> config.pingSound = value)
				.controller(option -> DropdownStringControllerBuilder.create(option)
						.values(BuiltInRegistries.SOUND_EVENT.keySet().stream().map(Object::toString).sorted().toList())
						.allowAnyValue(false))
				.build();
		Option<String> blockedSoundOption = Option.<String>createBuilder()
				.name(Component.translatable("ravengard-plus.config.blocked_item_sound"))
				.description(OptionDescription.of(Component.translatable("ravengard-plus.config.ability_cooldown_sound.description")))
				.binding(DEFAULT_BLOCKED_ITEM_SOUND, () -> config.blockedItemSound, value -> config.blockedItemSound = value)
				.controller(option -> DropdownStringControllerBuilder.create(option)
						.values(BuiltInRegistries.SOUND_EVENT.keySet().stream().map(Object::toString).sorted().toList())
						.allowAnyValue(false))
				.build();
		Option<Integer> blockedVolumeOption = Option.<Integer>createBuilder()
				.name(Component.translatable("ravengard-plus.config.blocked_item_volume"))
				.binding(50, () -> config.blockedItemSoundVolume, value -> config.blockedItemSoundVolume = value)
				.controller(option -> IntegerSliderControllerBuilder.create(option).range(0, 100).step(5)
						.formatValue(value -> Component.literal(value + "%")))
				.build();

		ConfigCategory.Builder category = ConfigCategory.createBuilder()
						.name(Component.translatable("ravengard-plus.config.crowns"))
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.crown_value_overlay"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.crown_value_overlay.description")))
								.binding(true, () -> config.crownValueOverlayEnabled, value -> config.crownValueOverlayEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.crown_value_overlay_glyph"))
								.binding(true, () -> config.crownValueOverlayShowGlyph, value -> config.crownValueOverlayShowGlyph = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Color>createBuilder()
								.name(Component.translatable("ravengard-plus.config.crown_value_overlay_color"))
								.binding(Color.WHITE, () -> config.crownValueOverlayColor, value -> config.crownValueOverlayColor = value)
								.controller(ColorControllerBuilder::create)
								.build())
						.option(Option.<Color>createBuilder()
								.name(Component.translatable("ravengard-plus.config.crown_value_overlay_glyph_color"))
								.binding(DEFAULT_CROWN_GLYPH_COLOR, () -> config.crownValueOverlayGlyphColor, value -> config.crownValueOverlayGlyphColor = value)
								.controller(ColorControllerBuilder::create)
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.salvage_mark"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.salvage_mark.description")))
								.binding(true, () -> config.salvageMarkEnabled, value -> config.salvageMarkEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.inventory_total"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.inventory_total.description")))
								.binding(true, () -> config.inventoryTotalEnabled, value -> config.inventoryTotalEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.defense_total"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.defense_total.description")))
								.binding(true, () -> config.defenseTotalEnabled, value -> config.defenseTotalEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.defense_total_icon"))
								.binding(true, () -> config.defenseTotalShowIcon, value -> config.defenseTotalShowIcon = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Color>createBuilder()
								.name(Component.translatable("ravengard-plus.config.defense_total_color"))
								.binding(DEFAULT_DEFENSE_COLOR, () -> config.defenseTotalColor, value -> config.defenseTotalColor = value)
								.controller(ColorControllerBuilder::create)
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.crown_replacement"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.crown_replacement.description")))
								.binding(true, () -> config.crownReplacementEnabled, value -> config.crownReplacementEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.crown_replacement_health_items"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.crown_replacement_health_items.description")))
								.binding(false, () -> config.crownReplacementIncludeHealthItems, value -> config.crownReplacementIncludeHealthItems = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(ButtonOption.createBuilder()
								.name(Component.translatable("ravengard-plus.config.crown_replacement_ignored"))
								.text(Component.translatable("ravengard-plus.config.clear"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.crown_replacement_ignored.description")))
								.action((screen, button) -> {
									config.crownReplacementIgnoredItems.clear();
									HANDLER.save();
								})
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.most_valuable_highlight"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.most_valuable_highlight.description")))
								.binding(true, () -> config.mostValuableHighlightEnabled, value -> config.mostValuableHighlightEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Color>createBuilder()
								.name(Component.translatable("ravengard-plus.config.most_valuable_highlight_color"))
								.binding(DEFAULT_MOST_VALUABLE_COLOR, () -> config.mostValuableHighlightColor, value -> config.mostValuableHighlightColor = value)
								.controller(ColorControllerBuilder::create)
								.build())
						.group(OptionGroup.createBuilder()
								.name(Component.translatable("ravengard-plus.config.blocked_items"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.blocked_items.description")))
								.option(blockedSoundOption)
								.option(blockedVolumeOption)
								.option(ButtonOption.createBuilder()
										.name(Component.translatable("ravengard-plus.config.blocked_item_preview"))
										.text(Component.translatable("ravengard-plus.config.preview"))
										.action((screen, button) -> BlockedItems.playSound(blockedSoundOption.pendingValue(), blockedVolumeOption.pendingValue()))
										.build())
								.option(ButtonOption.createBuilder()
										.name(Component.translatable("ravengard-plus.config.blocked_items_clear"))
										.text(Component.translatable("ravengard-plus.config.clear"))
										.description(OptionDescription.of(Component.translatable("ravengard-plus.config.blocked_items_clear.description")))
										.action((screen, button) -> {
											config.blockedItems.clear();
											HANDLER.save();
										})
										.build())
								.build());

		YetAnotherConfigLib.Builder builder = YetAnotherConfigLib.createBuilder()
				.title(Component.translatable("ravengard-plus.config.title"))
				.category(category.build())
				.category(ConfigCategory.createBuilder()
						.name(Component.translatable("ravengard-plus.config.upgrades"))
						.group(OptionGroup.createBuilder()
								.name(Component.translatable("ravengard-plus.config.armor_upgrades"))
								.option(Option.<Boolean>createBuilder()
										.name(Component.translatable("ravengard-plus.config.armor_upgrade_indicator"))
										.description(OptionDescription.of(Component.translatable("ravengard-plus.config.armor_upgrade_indicator.description")))
										.binding(true, () -> config.armorUpgradeIndicatorEnabled, value -> config.armorUpgradeIndicatorEnabled = value)
										.controller(BooleanControllerBuilder::create)
										.build())
								.option(Option.<Color>createBuilder()
										.name(Component.translatable("ravengard-plus.config.armor_upgrade_color"))
										.binding(DEFAULT_ARMOR_UPGRADE_COLOR, () -> config.armorUpgradeColor, value -> config.armorUpgradeColor = value)
										.controller(ColorControllerBuilder::create)
										.build())
								.build())
						.group(OptionGroup.createBuilder()
								.name(Component.translatable("ravengard-plus.config.accessory_upgrades"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.accessory_upgrades.description")))
								.option(Option.<Boolean>createBuilder()
										.name(Component.translatable("ravengard-plus.config.accessory_upgrade_indicator"))
										.description(OptionDescription.of(Component.translatable("ravengard-plus.config.accessory_upgrade_indicator.description")))
										.binding(true, () -> config.accessoryUpgradeIndicatorEnabled, value -> config.accessoryUpgradeIndicatorEnabled = value)
										.controller(BooleanControllerBuilder::create)
										.build())
								.option(Option.<Color>createBuilder()
										.name(Component.translatable("ravengard-plus.config.accessory_upgrade_color"))
										.binding(DEFAULT_ACCESSORY_UPGRADE_COLOR, () -> config.accessoryUpgradeColor, value -> config.accessoryUpgradeColor = value)
										.controller(ColorControllerBuilder::create)
										.build())
								.option(Option.<Boolean>createBuilder()
										.name(Component.translatable("ravengard-plus.config.accessory_slot_hint"))
										.description(OptionDescription.of(Component.translatable("ravengard-plus.config.accessory_slot_hint.description")))
										.binding(true, () -> config.accessorySlotHintEnabled, value -> config.accessorySlotHintEnabled = value)
										.controller(BooleanControllerBuilder::create)
										.build())
								.build())
						.build())
				.category(ConfigCategory.createBuilder()
						.name(Component.translatable("ravengard-plus.config.ability_cooldowns"))
						.tooltip(Component.translatable("ravengard-plus.config.ability_cooldowns.description"))
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.ability_cooldown_enabled"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.ability_cooldown_enabled.description")))
								.binding(true, () -> config.abilityCooldownEnabled, value -> config.abilityCooldownEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Color>createBuilder()
								.name(Component.translatable("ravengard-plus.config.ability_cooldown_color"))
								.binding(Color.WHITE, () -> config.abilityCooldownColor, value -> config.abilityCooldownColor = value)
								.controller(ColorControllerBuilder::create)
								.build())
						.option(Option.<Integer>createBuilder()
								.name(Component.translatable("ravengard-plus.config.ability_cooldown_scale"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.ability_cooldown_scale.description")))
								.binding(100, () -> config.abilityCooldownScale, value -> config.abilityCooldownScale = value)
								.controller(option -> IntegerSliderControllerBuilder.create(option).range(50, 150).step(5))
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.ability_cooldown_sound_enabled"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.ability_cooldown_sound_enabled.description")))
								.binding(true, () -> config.abilityCooldownSoundEnabled, value -> config.abilityCooldownSoundEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(abilitySoundOption)
						.option(ButtonOption.createBuilder()
								.name(Component.translatable("ravengard-plus.config.preview_ability_cooldown_sound"))
								.text(Component.translatable("ravengard-plus.config.preview"))
								.action((screen, button) -> AbilityCooldownTracker.playSound(abilitySoundOption.pendingValue()))
								.build())
						.build())
				.category(ConfigCategory.createBuilder()
						.name(Component.translatable("ravengard-plus.config.entity_visibility"))
						.tooltip(Component.translatable("ravengard-plus.config.entity_visibility.description"))
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.entity_full_bright"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.entity_full_bright.description")))
								.binding(true, () -> config.entityFullBrightEnabled, value -> config.entityFullBrightEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.teammate_glow_colors"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.teammate_glow_colors.description")))
								.binding(true, () -> config.teammateGlowColorsEnabled, value -> config.teammateGlowColorsEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.map_center_marker"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.map_center_marker.description")))
								.binding(true, () -> config.mapCenterMarkerEnabled, value -> config.mapCenterMarkerEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Integer>createBuilder()
								.name(Component.translatable("ravengard-plus.config.map_center_marker_opacity"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.map_center_marker_opacity.description")))
								.binding(100, () -> config.mapCenterMarkerOpacity, value -> config.mapCenterMarkerOpacity = value)
								.controller(option -> IntegerSliderControllerBuilder.create(option).range(25, 100).step(5)
										.formatValue(value -> Component.literal(value + "%")))
								.build())
						.group(OptionGroup.createBuilder()
								.name(Component.translatable("ravengard-plus.config.doors"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.doors.description")))
								.option(Option.<Boolean>createBuilder()
										.name(Component.translatable("ravengard-plus.config.door_indicators"))
										.description(OptionDescription.of(Component.translatable("ravengard-plus.config.door_indicators.description")))
										.binding(true, () -> config.doorIndicatorsEnabled, value -> config.doorIndicatorsEnabled = value)
										.controller(BooleanControllerBuilder::create)
										.build())
								.option(Option.<DoorIndicatorStyle>createBuilder()
										.name(Component.translatable("ravengard-plus.config.door_indicator_style"))
										.description(OptionDescription.of(Component.translatable("ravengard-plus.config.door_indicator_style.description")))
										.binding(DoorIndicatorStyle.MARKER, () -> config.doorIndicatorStyle, value -> config.doorIndicatorStyle = value)
										.controller(option -> EnumControllerBuilder.create(option).enumClass(DoorIndicatorStyle.class))
										.build())
								.option(Option.<Integer>createBuilder()
										.name(Component.translatable("ravengard-plus.config.door_indicator_range"))
										.description(OptionDescription.of(Component.translatable("ravengard-plus.config.door_indicator_range.description")))
										.binding(DEFAULT_DOOR_RANGE, () -> config.doorIndicatorRange, value -> config.doorIndicatorRange = value)
										.controller(option -> IntegerSliderControllerBuilder.create(option).range(8, 128).step(8))
										.build())
								.option(Option.<Color>createBuilder()
										.name(Component.translatable("ravengard-plus.config.door_color"))
										.description(OptionDescription.of(Component.translatable("ravengard-plus.config.door_color.description")))
										.binding(DEFAULT_DOOR_COLOR, () -> config.doorColor, value -> config.doorColor = value)
										.controller(ColorControllerBuilder::create)
										.build())
								.option(Option.<Integer>createBuilder()
										.name(Component.translatable("ravengard-plus.config.door_marker_opacity"))
										.description(OptionDescription.of(Component.translatable("ravengard-plus.config.door_marker_opacity.description")))
										.binding(100, () -> config.doorMarkerOpacity, value -> config.doorMarkerOpacity = value)
										.controller(option -> IntegerSliderControllerBuilder.create(option).range(25, 100).step(5)
												.formatValue(value -> Component.literal(value + "%")))
										.build())
								.build())
						.build())
				.category(ConfigCategory.createBuilder()
						.name(Component.translatable("ravengard-plus.config.pings"))
						.tooltip(Component.translatable("ravengard-plus.config.pings.description"))
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.pings_enabled"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.pings_enabled.description")))
								.binding(true, () -> config.pingsEnabled, value -> config.pingsEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(Option.<Integer>createBuilder()
								.name(Component.translatable("ravengard-plus.config.ping_duration"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.ping_duration.description")))
								.binding(8, () -> config.pingDuration, value -> config.pingDuration = value)
								.controller(option -> IntegerSliderControllerBuilder.create(option).range(1, 10).step(1)
										.formatValue(value -> Component.translatable("ravengard-plus.config.seconds", value)))
								.build())
						.option(Option.<Integer>createBuilder()
								.name(Component.translatable("ravengard-plus.config.ping_marker_opacity"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.ping_marker_opacity.description")))
								.binding(100, () -> config.pingMarkerOpacity, value -> config.pingMarkerOpacity = value)
								.controller(option -> IntegerSliderControllerBuilder.create(option).range(25, 100).step(5)
										.formatValue(value -> Component.literal(value + "%")))
								.build())
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.ping_sound"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.ping_sound.description")))
								.binding(true, () -> config.pingSoundEnabled, value -> config.pingSoundEnabled = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.option(pingSoundOption)
						.option(ButtonOption.createBuilder()
								.name(Component.translatable("ravengard-plus.config.preview_ping_sound"))
								.text(Component.translatable("ravengard-plus.config.preview"))
								.action((screen, button) -> AbilityCooldownTracker.playSound(pingSoundOption.pendingValue()))
								.build())
						.build());
		if (Bestiary.ENABLED) {
			builder.category(ConfigCategory.createBuilder()
					.name(Component.translatable("ravengard-plus.config.bestiary"))
					.tooltip(Component.translatable("ravengard-plus.config.bestiary.description"))
					.option(Option.<Boolean>createBuilder()
							.name(Component.translatable("ravengard-plus.config.bestiary_messages"))
							.description(OptionDescription.of(Component.translatable("ravengard-plus.config.bestiary_messages.description")))
							.binding(true, () -> config.bestiaryMessages, value -> config.bestiaryMessages = value)
							.controller(BooleanControllerBuilder::create)
							.build())
					.build());
		}
		return builder
				.category(ConfigCategory.createBuilder()
						.name(Component.translatable("ravengard-plus.config.privacy"))
						.option(Option.<Boolean>createBuilder()
								.name(Component.translatable("ravengard-plus.config.anonymous_telemetry"))
								.description(OptionDescription.of(Component.translatable("ravengard-plus.config.anonymous_telemetry.description")))
								.binding(false, () -> config.anonymousTelemetry, value -> config.anonymousTelemetry = value)
								.controller(BooleanControllerBuilder::create)
								.build())
						.build())
				.save(() -> {
					HANDLER.save();
					Telemetry.onConfigSaved(config.anonymousTelemetry);
				})
				.build()
				.generateScreen(parent);
	}

	public enum DoorIndicatorStyle implements NameableEnum {
		MARKER("marker"),
		GLOW("glow");

		private final String translationKey;

		DoorIndicatorStyle(String translationKey) {
			this.translationKey = translationKey;
		}

		@Override
		public Component getDisplayName() {
			return Component.translatable("ravengard-plus.config.door_indicator_style." + translationKey);
		}
	}
}
