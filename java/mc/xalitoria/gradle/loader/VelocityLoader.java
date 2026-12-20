package mc.xalitoria.gradle.loader;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Template for the entry point the Gradle plugin writes into a Velocity plugin (see {@code GenerateLoaderClasses}).
 * Velocity can't download libraries, so this class does: once the proxy initializes it fetches the ones in
 * {@code /loader.json} into the plugin's {@code libraries} folder, checks each against its SHA-256, adds them to the
 * plugin's classpath, and only then creates the real plugin, named by {@code main} in the same file. It has to wait
 * for the event: Velocity only lets a plugin extend its classpath once the plugin has been created.
 *
 * <p>The real plugin is a plain class with a public constructor taking the {@link ProxyServer}, the {@link Logger},
 * the data directory and this loader (the object to register event listeners with; the last two may be left out).
 * If it is a {@link Runnable} it is run once the proxy has initialized, and if it is an {@link AutoCloseable} it is
 * closed on shutdown.
 *
 * <p>One class with no nested types or Kotlin, since it is copied as a single file and runs before anything the
 * plugin ships is on the classpath.
 */
public final class VelocityLoader {

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;
    private Object implementation;

    @Inject
    public VelocityLoader(final ProxyServer server, final Logger logger, final @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    private void loadLibraries(final JsonObject manifest) throws IOException {
        final Path folder = dataDirectory.resolve("libraries");
        Files.createDirectories(folder);
        final List<Path> jars = new ArrayList<>();
        final List<JsonObject> missing = new ArrayList<>();
        final List<Path> missingTargets = new ArrayList<>();
        final byte[] buffer = new byte[32_768];
        final MessageDigest digest = newSha256();
        for (final JsonElement element : manifest.getAsJsonArray("libraries")) {
            final JsonObject library = element.getAsJsonObject();
            final String[] gav = library.get("coordinates").getAsString().split(":");
            final String sha256 = library.get("sha256").getAsString();
            final Path jar = folder.resolve(gav[0] + "." + gav[1] + "-" + gav[2] + ".jar");
            jars.add(jar);
            if (!Files.isRegularFile(jar) || !sha256(jar, digest, buffer).equals(sha256)) {
                missing.add(library);
                missingTargets.add(jar);
            }
        }
        if (!missing.isEmpty()) {
            final List<String> repositories = new ArrayList<>();
            for (final Map.Entry<String, JsonElement> entry : manifest.getAsJsonObject("repositories").entrySet()) {
                final String base = entry.getValue().getAsString();
                repositories.add(base.endsWith("/") ? base : base + "/");
            }
            try (final HttpClient http = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(10))
                    .build()) {
                if (missing.size() == 1) {
                    final JsonObject library = missing.get(0);
                    final String coordinates = library.get("coordinates").getAsString();
                    logger.info("Downloading {}", coordinates);
                    download(http, repositories, coordinates.split(":"), library.get("sha256").getAsString(), missingTargets.get(0), digest, buffer);
                } else {
                    final ExecutorService pool = Executors.newFixedThreadPool(Math.min(4, missing.size()));
                    try {
                        final List<Future<Void>> futures = new ArrayList<>(missing.size());
                        for (int i = 0; i < missing.size(); i++) {
                            final JsonObject library = missing.get(i);
                            final Path target = missingTargets.get(i);
                            final String coordinates = library.get("coordinates").getAsString();
                            final String expected = library.get("sha256").getAsString();
                            futures.add(pool.submit(() -> {
                                logger.info("Downloading {}", coordinates);
                                download(http, repositories, coordinates.split(":"), expected, target, newSha256(), new byte[32_768]);
                                return null;
                            }));
                        }
                        for (final Future<Void> future : futures) {
                            try {
                                future.get();
                            } catch (final InterruptedException e) {
                                Thread.currentThread().interrupt();
                                throw new IOException("Interrupted while downloading plugin libraries", e);
                            } catch (final ExecutionException e) {
                                final Throwable cause = e.getCause();
                                if (cause instanceof IOException io) throw io;
                                if (cause instanceof RuntimeException rt) throw rt;
                                throw new IOException("Failed to download plugin library", cause);
                            }
                        }
                    } finally {
                        pool.shutdownNow();
                    }
                }
            }
        }
        for (final Path jar : jars) {
            server.getPluginManager().addToClasspath(this, jar);
        }
    }

    /** Tries each repository in turn; hashes while streaming and only moves the jar into place once its checksum matches. */
    private void download(
            final HttpClient http,
            final List<String> repositories,
            final String[] gav,
            final String sha256,
            final Path target,
            final MessageDigest digest,
            final byte[] buffer
    ) throws IOException {
        final String path = gav[0].replace('.', '/') + "/" + gav[1] + "/" + gav[2] + "/" + gav[1] + "-" + gav[2] + ".jar";
        final Path partial = target.resolveSibling(target.getFileName() + ".part");
        final IOException failure = new IOException("Could not download " + String.join(":", gav) + " from any repository");
        try {
            for (final String base : repositories) {
                final URI uri = URI.create(base + path);
                try {
                    final HttpRequest request = HttpRequest.newBuilder(uri)
                            .timeout(Duration.ofSeconds(30))
                            .GET()
                            .build();
                    final HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
                    if (response.statusCode() != 200) {
                        try (final InputStream ignored = response.body()) {
                            // Drain/close response stream before moving on.
                        }
                        throw new IOException(uri + " answered " + response.statusCode());
                    }
                    digest.reset();
                    try (final DigestInputStream in = new DigestInputStream(response.body(), digest);
                         final OutputStream out = Files.newOutputStream(partial)) {
                        int read;
                        while ((read = in.read(buffer)) >= 0) {
                            out.write(buffer, 0, read);
                        }
                    }
                    final String actual = HexFormat.of().formatHex(digest.digest());
                    if (!actual.equals(sha256)) throw new IOException(uri + " is not the expected jar (checksum differs)");
                    Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
                    return;
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted while downloading " + uri, e);
                } catch (final IOException e) {
                    failure.addSuppressed(e);
                }
            }
            throw failure;
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    /** Downloads verified runtime libraries from {@code /loader.json}, extends the classpath, and starts the real plugin. */
    @Subscribe
    public void onInitialize(final ProxyInitializeEvent event) {
        try {
            final JsonObject manifest;
            try (final InputStream in = VelocityLoader.class.getResourceAsStream("/loader.json")) {
                if (in == null) throw new IllegalStateException("/loader.json is missing from the plugin jar");
                manifest = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
            }
            loadLibraries(manifest);
            final Class<?> main = Class.forName(manifest.get("main").getAsString(), true, getClass().getClassLoader());
            try {
                implementation = main.getConstructor(ProxyServer.class, Logger.class, Path.class, Object.class)
                        .newInstance(server, logger, dataDirectory, this);
            } catch (final NoSuchMethodException e) {
                try {
                    implementation = main.getConstructor(ProxyServer.class, Logger.class, Path.class)
                            .newInstance(server, logger, dataDirectory);
                } catch (final NoSuchMethodException e2) {
                    implementation = main.getConstructor(ProxyServer.class, Logger.class)
                            .newInstance(server, logger);
                }
            }
            if (implementation instanceof Runnable runnable) runnable.run();
        } catch (final Exception e) {
            logger.error("Failed to load the plugin's libraries or start it", e);
        }
    }

    /** Closes the instantiated plugin implementation when it implements {@link AutoCloseable}. */
    @Subscribe
    public void onShutdown(final ProxyShutdownEvent event) {
        if (!(implementation instanceof AutoCloseable closeable)) return;
        try {
            closeable.close();
        } catch (final Exception e) {
            logger.error("Failed to stop the plugin cleanly", e);
        }
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256(final Path file, final MessageDigest digest, final byte[] buffer) throws IOException {
        digest.reset();
        try (final InputStream in = Files.newInputStream(file)) {
            int read;
            while ((read = in.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
