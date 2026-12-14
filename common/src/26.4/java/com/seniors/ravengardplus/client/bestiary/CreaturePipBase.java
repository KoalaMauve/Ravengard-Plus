package com.seniors.ravengardplus.client.bestiary;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

public abstract class CreaturePipBase<T extends PictureInPictureRenderState> extends PictureInPictureRenderer<T> {
	public static PictureInPictureRenderer<CreatureRenderState> create() {
		return new CreatureRenderer();
	}

	protected abstract void submitParts(T state, PoseStack poseStack, SubmitNodeCollector collector);

	@Override
	protected void renderToTexture(T state, PoseStack poseStack, SubmitNodeCollector collector) {
		Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
		submitParts(state, poseStack, collector);
	}
}
