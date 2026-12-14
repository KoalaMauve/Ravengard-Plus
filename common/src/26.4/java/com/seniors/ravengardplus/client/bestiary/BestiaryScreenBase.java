package com.seniors.ravengardplus.client.bestiary;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public abstract class BestiaryScreenBase extends Screen {
	protected BestiaryScreenBase(Component title) {
		super(title);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		extractScreen(graphics, graphics.mouseX(), graphics.mouseY());
	}

	protected abstract void extractScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY);
}
