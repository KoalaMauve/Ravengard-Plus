package com.seniors.ravengardplus.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

// Solid quads go through the GUI atlas, not the untextured GUI pipeline. Since 26.3 every GUI draw shares
// one vertex buffer, and the smaller position-color vertices shift the base vertex of every textured draw
// after them. Ravengard's health bar and hotbar shaders work out quad corners from the vertex index, so
// they render garbage. Textured quads keep the alignment.
public final class GuiQuads {
	private static final Identifier WHITE = Identifier.fromNamespaceAndPath("ravengard-plus", "white");

	private GuiQuads() {
	}

	public static void fill(GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2, int color) {
		VersionCompat.blitSprite(graphics, WHITE, x1, y1, x2 - x1, y2 - y1, color);
	}

	public static void outline(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
		fill(graphics, x, y, x + width, y + 1, color);
		fill(graphics, x, y + height - 1, x + width, y + height, color);
		fill(graphics, x, y + 1, x + 1, y + height - 1, color);
		fill(graphics, x + width - 1, y + 1, x + width, y + height - 1, color);
	}
}
