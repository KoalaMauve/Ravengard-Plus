package com.seniors.ravengardplus.client.bestiary;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import org.joml.Matrix4f;

public final class CreatureRenderer extends CreaturePipBase<CreatureRenderState> {
	private static final int FULL_BRIGHT = 15728880;
	// The texture keeps its alpha but loses its color, which leaves a flat black shape
	private static final int SILHOUETTE = 0xFF000000;
	public static final float TILT_DEGREES = 12;

	private final Recolor recolor = new Recolor();

	@Override
	public Class<CreatureRenderState> getRenderStateClass() {
		return CreatureRenderState.class;
	}

	@Override
	protected String getTextureLabel() {
		return "ravengard_plus_creature";
	}

	@Override
	protected float getTranslateY(int height, int guiScale) {
		return height / 2.0F;
	}

	@Override
	protected void submitParts(CreatureRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
		Minecraft client = Minecraft.getInstance();
		Composition.Bounds bounds = state.composition().bounds();
		poseStack.scale(1.0F, -1.0F, -1.0F);
		poseStack.mulPose(new Matrix4f().rotationXYZ((float) Math.toRadians(TILT_DEGREES), (float) Math.toRadians(state.angle()), 0.0F));
		poseStack.translate(-bounds.center().x, -bounds.center().y, -bounds.center().z);
		ItemStack stack = new ItemStack(Items.PAPER);
		for (Composition.Part part : state.composition().parts()) {
			stack.set(DataComponents.ITEM_MODEL, part.model());
			// The pack's dye tint defaults to a color with no alpha, so a part without its dye draws invisible
			if (part.color() == Composition.NO_COLOR) {
				stack.remove(DataComponents.DYED_COLOR);
			} else {
				stack.set(DataComponents.DYED_COLOR, new DyedItemColor(part.color()));
			}
			// Submits are drawn later and keep a reference to the state's layers, so each part needs its own
			ItemStackRenderState item = new ItemStackRenderState();
			client.getItemModelResolver().updateForTopItem(item, stack, part.context(), client.level, null, 0);
			poseStack.pushPose();
			poseStack.mulPose(Composition.matrix(part));
			item.submit(poseStack, collector, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
		}
	}

	@Override
	protected void blitTexture(CreatureRenderState state, GuiRenderState guiRenderState) {
		super.blitTexture(state, state.silhouette() ? recolor.wrap(guiRenderState) : guiRenderState);
	}

	// The texture view the blit needs is private, so recolor the blit the parent class builds
	private static final class Recolor extends GuiRenderState {
		private GuiRenderState target;

		GuiRenderState wrap(GuiRenderState guiRenderState) {
			target = guiRenderState;
			return this;
		}

		@Override
		public void addBlitToCurrentLayer(BlitRenderState blit) {
			target.addBlitToCurrentLayer(new BlitRenderState(blit.pipeline(), blit.textureSetup(), blit.pose(),
					blit.x0(), blit.y0(), blit.x1(), blit.y1(), blit.u0(), blit.u1(), blit.v0(), blit.v1(),
					SILHOUETTE, blit.scissorArea(), blit.bounds()));
		}
	}
}
