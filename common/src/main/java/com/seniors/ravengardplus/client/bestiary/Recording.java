package com.seniors.ravengardplus.client.bestiary;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.seniors.ravengardplus.client.mixin.DisplayAccessor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

// Keeps only the parts that changed each tick, plus how many ticks each change is interpolated over,
// which is what a replay needs to move the parts the way the game did
final class Recording {
	private static final int MAX_TICKS = 200;
	// Keeps a large creature moving every part each tick under the server's 1 MB body limit
	private static final int MAX_VALUES = 120_000;
	// A creature that dies or unloads sooner leaves too little to show an animation
	private static final int MIN_TICKS = 20;

	private final String creature;
	private final Composition.Shape shape;
	private final Vec3 origin;
	private final float originYaw;
	private final int[][] lastPoses;
	private int[] lastRoot;
	private final JsonArray frames = new JsonArray();
	private int tick;
	private int values;

	Recording(String creature, Composition.Shape shape) {
		this.creature = creature;
		this.shape = shape;
		this.origin = shape.reference().position();
		this.originYaw = shape.reference().getYRot();
		this.lastPoses = new int[shape.displays().size()][];
	}

	// False once the clip is over
	boolean tick() {
		List<Display.ItemDisplay> displays = shape.displays();
		if (tick > MAX_TICKS || values > MAX_VALUES || displays.stream().anyMatch(Entity::isRemoved)) {
			return false;
		}
		Display.ItemDisplay reference = shape.reference();
		JsonArray changed = new JsonArray();
		for (int index = 0; index < displays.size(); index++) {
			Display.ItemDisplay display = displays.get(index);
			int[] pose = Composition.pose(display, reference);
			if (Arrays.equals(pose, lastPoses[index])) {
				continue;
			}
			lastPoses[index] = pose;
			int[] entry = new int[pose.length + 2];
			entry[0] = index;
			entry[1] = ((DisplayAccessor) display).ravengardPlus$getTransformationInterpolationDuration();
			System.arraycopy(pose, 0, entry, 2, pose.length);
			changed.add(Composition.ints(entry));
			values += entry.length;
		}
		int[] root = root(reference);
		if (!changed.isEmpty() || !Arrays.equals(root, lastRoot)) {
			lastRoot = root;
			JsonObject frame = new JsonObject();
			frame.addProperty("t", tick);
			frame.add("root", Composition.ints(root));
			frame.add("parts", changed);
			frames.add(frame);
		}
		tick++;
		return true;
	}

	// Null when nothing moved, a still pose is already stored with the variant
	JsonObject body() {
		if (tick < MIN_TICKS || frames.size() < 2) {
			return null;
		}
		JsonObject body = new JsonObject();
		body.addProperty("creature", creature);
		body.addProperty("structure", shape.hash());
		body.addProperty("ticks", tick);
		body.add("frames", frames);
		return body;
	}

	// Where the whole creature moved since the clip started, in the frame it faced back then
	private int[] root(Display.ItemDisplay reference) {
		Vec3 delta = reference.position().subtract(origin);
		Vector3f moved = new Quaternionf().rotationY((float) Math.toRadians(originYaw))
				.transform(new Vector3f((float) delta.x, (float) delta.y, (float) delta.z));
		return new int[]{Composition.round(moved.x, Composition.LENGTH), Composition.round(moved.y, Composition.LENGTH),
				Composition.round(moved.z, Composition.LENGTH),
				Composition.round(Mth.wrapDegrees(reference.getYRot() - originYaw), Composition.ANGLE)};
	}
}
