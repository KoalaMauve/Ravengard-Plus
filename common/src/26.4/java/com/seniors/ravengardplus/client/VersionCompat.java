package com.seniors.ravengardplus.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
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
		graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, width, height);
	}

	public static void blitSprite(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height, int color) {
		graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, width, height, color);
	}

	// visit is bounded since 26.4; the minimap and ping parsers read whole messages as before
	public static <T> Optional<T> visit(FormattedText text, FormattedText.StyledContentConsumer<T> consumer, Style style) {
		return text.visitUnbounded(consumer, style);
	}

	public static SimpleSoundInstance uiSound(Holder<SoundEvent> sound) {
		return SimpleSoundInstance.forUI(sound);
	}

	public static SimpleSoundInstance uiSound(Holder<SoundEvent> sound, float volume) {
		return SimpleSoundInstance.forUI(sound, 1.0F, volume);
	}
}
