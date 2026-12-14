package com.seniors.ravengardplus.client.bestiary;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

public abstract class CreaturePipBase<T extends PictureInPictureRenderState> extends PictureInPictureRenderer<T> {
	protected CreaturePipBase() {
		super(Minecraft.getInstance().renderBuffers().bufferSource());
	}

	public static PictureInPictureRenderer<CreatureRenderState> create(MultiBufferSource.BufferSource ignored) {
		return new CreatureRenderer();
	}

	protected abstract void submitParts(T state, PoseStack poseStack, SubmitNodeCollector collector);

	// In 26.1 the renderer draws the submitted items itself, the way the vanilla oversized item renderer does
	@Override
	protected void renderToTexture(T state, PoseStack poseStack) {
		Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
		FeatureRenderDispatcher dispatcher = Minecraft.getInstance().gameRenderer.getFeatureRenderDispatcher();
		submitParts(state, poseStack, dispatcher.getSubmitNodeStorage());
		dispatcher.renderAllFeatures();
	}
}
