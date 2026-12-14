package com.seniors.ravengardplus.client.bestiary;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import com.seniors.ravengardplus.client.mixin.ItemDisplayAccessor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

// Offsets and yaws are relative to the first part, so a creature looks the same whichever way it faced when seen
public record Composition(List<Part> parts, Bounds bounds) {
	public static final Composition EMPTY = new Composition(List.of());
	// Poses travel as integers: millimeters, hundredths of a degree and quaternions in ten-thousandths.
	// Integers compare exactly, so an unchanged part never looks changed because of float noise.
	public static final float LENGTH = 1000;
	public static final float ANGLE = 100;
	private static final float ROTATION = 10000;
	public static final int NO_COLOR = -1;
	private static final int DAMAGE_TINT = 0xFF6666;

	public Composition(List<Part> parts) {
		this(parts, measure(parts));
	}

	// Item models fill a block centered on their origin, so a unit cube per part is a close enough box
	public record Bounds(Vector3f center, float radius, float height) {
	}

	public record Part(Identifier model, ItemDisplayContext context, Vector3f offset, float yaw, float pitch, Transformation transformation, int color) {
	}

	// Every client sorts parts the same way, so the hash and a clip's part indexes mean the same everywhere
	public record Shape(List<Display.ItemDisplay> displays, List<String> descriptors, String hash) {
		public Display.ItemDisplay reference() {
			return displays.getFirst();
		}
	}

	public static Shape shape(List<Display.ItemDisplay> displays) {
		List<Display.ItemDisplay> ready = new ArrayList<>();
		for (Display.ItemDisplay display : displays) {
			if (display.renderState() != null && display.itemRenderState() != null && model(display) != null) {
				ready.add(display);
			}
		}
		ready.sort(Comparator.comparing(Composition::descriptor).thenComparingInt(Entity::getId));
		List<String> descriptors = ready.stream().map(Composition::descriptor).toList();
		return new Shape(List.copyOf(ready), descriptors, hash(descriptors));
	}

	// The server hashes uploads the same way and rejects a mismatch
	private static String hash(List<String> descriptors) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(String.join("\n", descriptors).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String descriptor(Display.ItemDisplay display) {
		return model(display) + "|" + display.itemRenderState().itemTransform().getSerializedName()
				+ "|" + display.renderState().billboardConstraints().getSerializedName();
	}

	// Ravengard flashes every part of a hit creature with this dye, a pose caught then isn't how the creature looks
	public static boolean damaged(Shape shape) {
		for (Display.ItemDisplay display : shape.displays()) {
			DyedItemColor dye = display.itemRenderState().itemStack().get(DataComponents.DYED_COLOR);
			if (dye != null && dye.rgb() == DAMAGE_TINT) {
				return true;
			}
		}
		return false;
	}

	public static int[] pose(Display.ItemDisplay display, Display.ItemDisplay reference) {
		Vec3 delta = display.position().subtract(reference.position());
		Vector3f offset = new Quaternionf().rotationY((float) Math.toRadians(reference.getYRot()))
				.transform(new Vector3f((float) delta.x, (float) delta.y, (float) delta.z));
		Transformation transformation = display.renderState().transformation().get(1.0F);
		Vector3fc translation = transformation.translation();
		Quaternionfc left = transformation.leftRotation();
		Vector3fc scale = transformation.scale();
		Quaternionfc right = transformation.rightRotation();
		DyedItemColor dye = display.itemRenderState().itemStack().get(DataComponents.DYED_COLOR);
		return new int[]{
				round(offset.x, LENGTH), round(offset.y, LENGTH), round(offset.z, LENGTH),
				round(Mth.wrapDegrees(display.getYRot() - reference.getYRot()), ANGLE), round(display.getXRot(), ANGLE),
				round(translation.x(), LENGTH), round(translation.y(), LENGTH), round(translation.z(), LENGTH),
				round(left.x(), ROTATION), round(left.y(), ROTATION), round(left.z(), ROTATION), round(left.w(), ROTATION),
				round(scale.x(), LENGTH), round(scale.y(), LENGTH), round(scale.z(), LENGTH),
				round(right.x(), ROTATION), round(right.y(), ROTATION), round(right.z(), ROTATION), round(right.w(), ROTATION),
				dye == null ? NO_COLOR : dye.rgb()};
	}

	public static int round(double value, float scale) {
		return (int) Math.round(value * scale);
	}

	public static JsonArray partsJson(Shape shape) {
		JsonArray parts = new JsonArray();
		for (String descriptor : shape.descriptors()) {
			String[] fields = descriptor.split("\\|");
			JsonObject part = new JsonObject();
			part.addProperty("model", fields[0]);
			part.addProperty("context", fields[1]);
			part.addProperty("billboard", fields[2]);
			parts.add(part);
		}
		return parts;
	}

	public static JsonArray poseJson(Shape shape) {
		JsonArray pose = new JsonArray();
		for (Display.ItemDisplay display : shape.displays()) {
			pose.add(ints(pose(display, shape.reference())));
		}
		return pose;
	}

	public static JsonArray ints(int... values) {
		JsonArray array = new JsonArray();
		for (int value : values) {
			array.add(value);
		}
		return array;
	}

	public static Composition fromJson(JsonArray parts, JsonArray pose) {
		List<Part> decoded = new ArrayList<>();
		for (int index = 0; index < Math.min(parts.size(), pose.size()); index++) {
			JsonObject part = parts.get(index).getAsJsonObject();
			Identifier model = Identifier.tryParse(part.get("model").getAsString());
			if (model == null) {
				continue;
			}
			JsonArray v = pose.get(index).getAsJsonArray();
			decoded.add(new Part(model, context(part.get("context").getAsString()),
					new Vector3f(v.get(0).getAsInt() / LENGTH, v.get(1).getAsInt() / LENGTH, v.get(2).getAsInt() / LENGTH),
					v.get(3).getAsInt() / ANGLE, v.get(4).getAsInt() / ANGLE,
					new Transformation(
							new Vector3f(v.get(5).getAsInt() / LENGTH, v.get(6).getAsInt() / LENGTH, v.get(7).getAsInt() / LENGTH),
							new Quaternionf(v.get(8).getAsInt() / ROTATION, v.get(9).getAsInt() / ROTATION, v.get(10).getAsInt() / ROTATION, v.get(11).getAsInt() / ROTATION),
							new Vector3f(v.get(12).getAsInt() / LENGTH, v.get(13).getAsInt() / LENGTH, v.get(14).getAsInt() / LENGTH),
							new Quaternionf(v.get(15).getAsInt() / ROTATION, v.get(16).getAsInt() / ROTATION, v.get(17).getAsInt() / ROTATION, v.get(18).getAsInt() / ROTATION)),
					v.get(19).getAsInt()));
		}
		return new Composition(List.copyOf(decoded));
	}

	// Same order as the vanilla display renderer: entity rotation, display transformation, then the item flip
	public static Matrix4f matrix(Part part) {
		return new Matrix4f()
				.translate(part.offset())
				.rotateYXZ((float) Math.toRadians(-part.yaw()), (float) Math.toRadians(part.pitch()), 0.0F)
				.mul(part.transformation().getMatrix())
				.rotateY((float) Math.PI);
	}

	private static Bounds measure(List<Part> parts) {
		Vector3f min = new Vector3f(Float.MAX_VALUE);
		Vector3f max = new Vector3f(-Float.MAX_VALUE);
		List<Vector3f> corners = new ArrayList<>();
		for (Part part : parts) {
			Matrix4f matrix = matrix(part);
			for (int corner = 0; corner < 8; corner++) {
				Vector3f point = matrix.transformPosition(new Vector3f((corner & 1) - 0.5F, (corner >> 1 & 1) - 0.5F, (corner >> 2 & 1) - 0.5F));
				min.min(point);
				max.max(point);
				corners.add(point);
			}
		}
		if (corners.isEmpty()) {
			return new Bounds(new Vector3f(), 1, 1);
		}
		Vector3f center = new Vector3f(min).add(max).mul(0.5F);
		float radius = 0;
		for (Vector3f point : corners) {
			radius = Math.max(radius, (float) Math.hypot(point.x - center.x, point.z - center.z));
		}
		return new Bounds(center, Math.max(radius, 0.1F), Math.max(max.y - min.y, 0.1F));
	}

	public static Identifier model(Display.ItemDisplay display) {
		ItemStack stack = ((ItemDisplayAccessor) display).ravengardPlus$getItemStack();
		return stack.get(DataComponents.ITEM_MODEL);
	}

	private static ItemDisplayContext context(String name) {
		for (ItemDisplayContext context : ItemDisplayContext.values()) {
			if (context.getSerializedName().equals(name.toLowerCase(Locale.ROOT))) {
				return context;
			}
		}
		return ItemDisplayContext.NONE;
	}
}
