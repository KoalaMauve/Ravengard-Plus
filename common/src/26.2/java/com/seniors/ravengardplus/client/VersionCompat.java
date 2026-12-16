package com.seniors.ravengardplus.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.Optional;

public final class VersionCompat {
	private VersionCompat() {
	}

	public static void blitSprite(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);
	}

	public static void blitSprite(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height, int color) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height, color);
	}

	public static <T> Optional<T> visit(FormattedText text, FormattedText.StyledContentConsumer<T> consumer, Style style) {
		return text.visit(consumer, style);
	}

	public static SimpleSoundInstance uiSound(Holder<SoundEvent> sound) {
		return SimpleSoundInstance.forUI(sound, 1.0F);
	}

	public static SimpleSoundInstance uiSound(Holder<SoundEvent> sound, float volume) {
		return SimpleSoundInstance.forUI(sound.value(), 1.0F, volume);
	}
}
