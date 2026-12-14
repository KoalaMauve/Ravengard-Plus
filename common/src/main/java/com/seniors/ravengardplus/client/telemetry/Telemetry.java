package com.seniors.ravengardplus.client.telemetry;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.seniors.ravengardplus.client.config.RavengardConfig;
import com.seniors.ravengardplus.client.update.UpdateChecker;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class Telemetry {
	static final String ID_FILE = "anonymous-id.txt";
	private static final Duration TIMEOUT = Duration.ofSeconds(5);
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Ravengard Plus telemetry");
		thread.setDaemon(true);
		return thread;
	});
	private static volatile String modVersion;
	private static volatile String loader;
	// Only the executor thread touches these two
	private static Telemetry instance;
	private static boolean failureLogged;

	private final Transport transport;
	private final Path idFile;

	Telemetry(Transport transport, Path directory) {
		this.transport = transport;
		this.idFile = directory.resolve(ID_FILE);
	}

	public static void init(String version, String modLoader) {
		modVersion = version;
		loader = modLoader;
	}

	public static void onClientStarted(Minecraft client) {
		UUID accountId = client.getUser().getProfileId();
		String minecraftVersion = SharedConstants.getCurrentVersion().name();
		boolean anonymous = RavengardConfig.HANDLER.instance().anonymousTelemetry;
		EXECUTOR.execute(() -> {
			String latestVersion = run(telemetry -> telemetry.sendLaunch(accountId, anonymous, modVersion, loader, minecraftVersion));
			UpdateChecker.check(latestVersion, modVersion, loader, minecraftVersion);
		});
	}

	// Gets an anonymous id as soon as the option is turned on, so it's ready for the next launch
	public static void onConfigSaved(boolean anonymous) {
		if (anonymous) {
			submit(Telemetry::anonymousId);
		}
	}

	// Results arrive on the render thread, null when the request failed
	public static void post(String path, JsonObject fields, Consumer<JsonObject> onResult) {
		Minecraft client = Minecraft.getInstance();
		UUID accountId = client.getUser().getProfileId();
		boolean anonymous = RavengardConfig.HANDLER.instance().anonymousTelemetry;
		EXECUTOR.execute(() -> {
			JsonObject result = run(telemetry -> {
				JsonObject body = fields.deepCopy();
				body.addProperty("uuid", telemetry.playerId(accountId, anonymous));
				body.addProperty("anonymous", anonymous);
				body.addProperty("modVersion", modVersion);
				return telemetry.postJson(path, body.toString());
			});
			client.execute(() -> onResult.accept(result));
		});
	}

	public static void fetchBestiary(Consumer<JsonArray> onResult) {
		Minecraft client = Minecraft.getInstance();
		UUID accountId = client.getUser().getProfileId();
		boolean anonymous = RavengardConfig.HANDLER.instance().anonymousTelemetry;
		EXECUTOR.execute(() -> {
			JsonArray creatures = run(telemetry -> {
				JsonObject body = new JsonObject();
				body.addProperty("uuid", telemetry.playerId(accountId, anonymous));
				return telemetry.postJson("/v1/bestiary/list", body.toString()).getAsJsonArray("creatures");
			});
			client.execute(() -> onResult.accept(creatures));
		});
	}

	private String playerId(UUID accountId, boolean anonymous) throws IOException, InterruptedException {
		return anonymous ? anonymousId() : accountId.toString();
	}

	private JsonObject postJson(String path, String body) throws IOException, InterruptedException {
		Response response = transport.post(path, body);
		expectSuccess(response, path);
		try {
			return JsonParser.parseString(response.body()).getAsJsonObject();
		} catch (RuntimeException e) {
			throw new IOException("Bad response from " + path, e);
		}
	}

	String sendLaunch(UUID accountId, boolean anonymous, String modVersion, String loader, String minecraftVersion) throws IOException, InterruptedException {
		String id = playerId(accountId, anonymous);
		String body = launchBody(id, anonymous, modVersion, loader, minecraftVersion);
		Response response = transport.post("/v1/launch", body);
		if (anonymous && isUnknownAnonymous(response)) {
			body = launchBody(requestAnonymousId(), anonymous, modVersion, loader, minecraftVersion);
			response = transport.post("/v1/launch", body);
		}
		expectSuccess(response, "/v1/launch");
		try {
			JsonElement latestVersion = JsonParser.parseString(response.body()).getAsJsonObject().get("latestVersion");
			return latestVersion == null || latestVersion.isJsonNull() ? null : latestVersion.getAsString();
		} catch (RuntimeException e) {
			throw new IOException("Bad launch response", e);
		}
	}

	String anonymousId() throws IOException, InterruptedException {
		String saved = savedId();
		return saved != null ? saved : requestAnonymousId();
	}

	private String requestAnonymousId() throws IOException, InterruptedException {
		Response response = transport.post("/v1/anonymous", "{}");
		expectSuccess(response, "/v1/anonymous");
		String id;
		try {
			id = UUID.fromString(JsonParser.parseString(response.body()).getAsJsonObject().get("uuid").getAsString()).toString();
		} catch (RuntimeException e) {
			throw new IOException("Bad anonymous id response", e);
		}
		save(id);
		return id;
	}

	private String savedId() throws IOException {
		if (!Files.exists(idFile)) {
			return null;
		}
		try {
			return UUID.fromString(Files.readString(idFile).strip()).toString();
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private void save(String id) throws IOException {
		writeAtomically(idFile, id);
	}

	static void writeAtomically(Path file, String content) throws IOException {
		Files.createDirectories(file.getParent());
		Path temp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
		try {
			Files.writeString(temp, content);
			try {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	// Keeps file writes off the render thread
	static void runInBackground(Runnable task) {
		EXECUTOR.execute(task);
	}

	private static String launchBody(String id, boolean anonymous, String modVersion, String loader, String minecraftVersion) {
		JsonObject body = new JsonObject();
		body.addProperty("uuid", id);
		body.addProperty("anonymous", anonymous);
		body.addProperty("modVersion", modVersion);
		body.addProperty("minecraftVersion", minecraftVersion);
		body.addProperty("loader", loader);
		return body.toString();
	}

	private static boolean isUnknownAnonymous(Response response) {
		if (response.status() != 404) {
			return false;
		}
		try {
			JsonElement error = JsonParser.parseString(response.body()).getAsJsonObject().get("error");
			return error != null && "unknown_anonymous".equals(error.getAsString());
		} catch (RuntimeException e) {
			return false;
		}
	}

	private static void expectSuccess(Response response, String path) throws IOException {
		if (response.status() / 100 != 2) {
			throw new IOException("HTTP " + response.status() + " from " + path);
		}
	}

	private static void submit(Task<?> task) {
		EXECUTOR.execute(() -> run(task));
	}

	private static <T> T run(Task<T> task) {
		try {
			return task.run(instance());
		} catch (Exception | LinkageError e) {
			if (!failureLogged) {
				failureLogged = true;
				LOGGER.info("Ravengard Plus telemetry failed, further failures won't be logged: {}", e.toString());
			}
			return null;
		}
	}

	private static Telemetry instance() throws IOException {
		if (instance == null) {
			String url = System.getProperty("ravengardplus.telemetry.url", bundledUrl()).replaceAll("/+$", "");
			if (url.isEmpty()) {
				throw new IOException("No telemetry server in this build");
			}
			instance = new Telemetry(new HttpTransport(url, "RavengardPlus/" + modVersion), dataDirectory());
		}
		return instance;
	}

	private static String bundledUrl() throws IOException {
		try (InputStream stream = Telemetry.class.getResourceAsStream("/ravengardplus/telemetry.properties")) {
			if (stream == null) {
				return "";
			}
			Properties properties = new Properties();
			properties.load(stream);
			return properties.getProperty("url", "");
		}
	}

	// Outside the game folder, so the anonymous id survives mod and Minecraft updates.
	// Uses environment variables rather than the Windows shell API because the Modrinth App sandbox points them
	// at folders the game can write, while the shell API fails inside it.
	static Path dataDirectory() {
		String home = System.getProperty("user.home");
		String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
		if (os.startsWith("windows")) {
			return Path.of(envOr("LOCALAPPDATA", Path.of(home, "AppData", "Local").toString()), "RavengardPlus", "ravengardplus");
		}
		if (os.startsWith("mac")) {
			return Path.of(home, "Library", "Preferences", "ravengardplus");
		}
		return Path.of(envOr("XDG_CONFIG_HOME", Path.of(home, ".config").toString()), "ravengardplus");
	}

	private static String envOr(String name, String fallback) {
		String value = System.getenv(name);
		return value == null || value.isBlank() ? fallback : value;
	}

	interface Transport {
		Response post(String path, String json) throws IOException, InterruptedException;
	}

	record Response(int status, String body) {
	}

	private interface Task<T> {
		T run(Telemetry telemetry) throws Exception;
	}

	private record HttpTransport(HttpClient client, String baseUrl, String userAgent) implements Transport {
		HttpTransport(String baseUrl, String userAgent) {
			this(HttpClient.newBuilder().connectTimeout(TIMEOUT).build(), baseUrl, userAgent);
		}

		@Override
		public Response post(String path, String json) throws IOException, InterruptedException {
			HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
					.timeout(TIMEOUT)
					.header("User-Agent", userAgent)
					.header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString(json))
					.build();
			HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
			return new Response(response.statusCode(), response.body());
		}
	}
}
