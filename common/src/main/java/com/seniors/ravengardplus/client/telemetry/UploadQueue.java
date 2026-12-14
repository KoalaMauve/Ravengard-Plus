package com.seniors.ravengardplus.client.telemetry;

import com.google.gson.JsonObject;

import java.util.ArrayDeque;
import java.util.function.Consumer;

// A burst of finds goes out a few requests at a time instead of all at once
public final class UploadQueue {
	private static final int BATCH_SIZE = 4;
	private static final long BATCH_PAUSE_MILLIS = 2000;
	private static final int MAX_QUEUED = 64;
	private static final ArrayDeque<Request> queue = new ArrayDeque<>();
	private static boolean sending;
	private static int sentInBatch;
	private static long nextBatch;

	private record Request(String path, JsonObject body, Consumer<JsonObject> onResult) {
	}

	private UploadQueue() {
	}

	// A full queue answers like a failed request, so the caller retries later
	public static void send(String path, JsonObject body, Consumer<JsonObject> onResult) {
		if (queue.size() >= MAX_QUEUED) {
			onResult.accept(null);
			return;
		}
		queue.add(new Request(path, body, onResult));
	}

	// One request at a time keeps them in order, so a variant always reaches the server before its clip
	public static void tick() {
		if (sending || queue.isEmpty() || System.currentTimeMillis() < nextBatch) {
			return;
		}
		Request request = queue.poll();
		sending = true;
		Telemetry.post(request.path(), request.body(), result -> {
			sending = false;
			if (++sentInBatch >= BATCH_SIZE) {
				sentInBatch = 0;
				nextBatch = System.currentTimeMillis() + BATCH_PAUSE_MILLIS;
			}
			request.onResult().accept(result);
		});
	}
}
