package com.sshtools.pretty;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PrettyRemoteServer implements Closeable {

	private static final Logger LOG = LoggerFactory.getLogger(PrettyRemoteServer.class);

	public record Session(String id, String title) {
	}

	@FunctionalInterface
	public interface AuthenticationHandler {
		CompletionStage<Boolean> authenticate(String requestingApplication);
	}

	public interface Backend {
		CompletionStage<List<Session>> sessions();

		CompletionStage<List<String>> execute(String sessionId, List<String> command);

		CompletionStage<List<String>> help(String sessionId, Optional<String> command);
	}

	private final Path socketPath;
	private final AtomicBoolean running = new AtomicBoolean();
	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
	private final Set<String> tokens = ConcurrentHashMap.newKeySet();
	private final SecureRandom random = new SecureRandom();
	private final AuthenticationHandler authenticationHandler;
	private final Backend backend;
	private volatile ServerSocketChannel server;
	private volatile boolean ownsSocket;

	public PrettyRemoteServer(AuthenticationHandler authenticationHandler, Backend backend, Path socketPath) {
		this.socketPath = Objects.requireNonNull(socketPath).toAbsolutePath().normalize();
		this.backend = Objects.requireNonNull(backend);
		this.authenticationHandler = Objects.requireNonNull(authenticationHandler);
	}

	public Path socketPath() {
		return socketPath;
	}

	public void start() throws IOException {
		if (!running.compareAndSet(false, true))
			throw new IllegalStateException("Pretty remote server is already running");

		try {
			var parent = socketPath.getParent();
			if (parent != null)
				Files.createDirectories(parent);
			removeStaleSocket();

			server = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
			server.bind(UnixDomainSocketAddress.of(socketPath));
			ownsSocket = true;
			try {
				Files.setPosixFilePermissions(socketPath, PosixFilePermissions.fromString("rw-------"));
			} catch (UnsupportedOperationException e) {
				LOG.debug("Cannot set socket permissions on this filesystem", e);
			}
			executor.execute(this::acceptConnections);
			LOG.info("Pretty remoting listening on {}", socketPath);
		} catch (IOException | RuntimeException e) {
			running.set(false);
			closeQuietly(server);
			server = null;
			try {
				if (ownsSocket)
					Files.deleteIfExists(socketPath);
			} catch (IOException cleanup) {
				e.addSuppressed(cleanup);
			} finally {
				ownsSocket = false;
			}
			throw e;
		}
	}

	private void acceptConnections() {
		while (running.get()) {
			try {
				var channel = server.accept();
				executor.execute(() -> serve(channel));
			} catch (IOException e) {
				if (running.get())
					LOG.error("Pretty remote accept failed", e);
			}
		}
	}

	private void serve(SocketChannel channel) {
		try (channel; var reader = new BufferedReader(
				new InputStreamReader(Channels.newInputStream(channel), StandardCharsets.UTF_8));
				var writer = new BufferedWriter(
						new OutputStreamWriter(Channels.newOutputStream(channel), StandardCharsets.UTF_8))) {
			String line;
			String sessionToken = null;
			while ((line = reader.readLine()) != null) {
				try {
					var request = PrettyRemoteProtocol.decodeRow(line);
					if (request.isEmpty() || request.getFirst().isBlank()) {
						writeError(writer, "Missing operation");
						continue;
					}
					if (request.getFirst().equalsIgnoreCase("AUTH")) {
						sessionToken = authenticate(writer, request);
					} else {
						if (!isAuthenticated(request, sessionToken)) {
							writeError(writer, "AUTH required");
							continue;
						}
						dispatch(writer, request);
					}
				} catch (Exception e) {
					LOG.error("Error while processing request: " + line, e);
					writeError(writer, message(e));
				}
			}
		} catch (IOException e) {
			if (running.get())
				LOG.debug("Pretty remote connection closed", e);
		}
	}

	private String authenticate(BufferedWriter writer, List<String> request) throws IOException {
		if (request.size() != 2)
			throw new IllegalArgumentException("AUTH requires an application name");
		var accepted = Boolean.TRUE.equals(authenticationHandler.authenticate(request.get(1)).toCompletableFuture().join());
		if (!accepted) {
			writeError(writer, "Authentication rejected");
			return null;
		}
		var token = generateToken();
		tokens.add(token);
		writeRow(writer, "OK", List.of(token));
		return token;
	}

	private boolean isAuthenticated(List<String> request, String connectionToken) {
		return request.size() >= 2 && connectionToken != null && connectionToken.equals(request.get(1))
				&& tokens.contains(connectionToken);
	}

	private void dispatch(BufferedWriter writer, List<String> request) throws IOException {
		switch (request.getFirst().toUpperCase()) {
		case "SESSIONS" -> sessions(writer, request);
		case "EXEC" -> execute(writer, request);
		case "HELP" -> help(writer, request);
		default -> writeError(writer, "Unknown operation: " + request.getFirst());
		}
	}

	private void sessions(BufferedWriter writer, List<String> request) throws IOException {
		if (request.size() != 2)
			throw new IllegalArgumentException("SESSIONS requires only an authentication token");
		var sessions = backend.sessions().toCompletableFuture().join();
		for (var i = 0; i < sessions.size(); i++) {
			var session = sessions.get(i);
			writeRow(writer, i == sessions.size() - 1 ? "OK" : "MORE", List.of(session.id(), session.title()));
		}
		if (sessions.isEmpty())
			writeRow(writer, "OK", List.of());
	}

	private void execute(BufferedWriter writer, List<String> request) throws IOException {
		if (request.size() < 4)
			throw new IllegalArgumentException("EXEC requires an authentication token, session id and command");
		var output = backend.execute(request.get(2), List.copyOf(request.subList(3, request.size()))).toCompletableFuture()
				.join();
		for (var i = 0; i < output.size(); i++)
			writeRow(writer, i == output.size() - 1 ? "OK" : "MORE", List.of(output.get(i)));
		if (output.isEmpty())
			writeRow(writer, "OK", List.of());
	}

	private void help(BufferedWriter writer, List<String> request) throws IOException {
		if (request.size() < 3 || request.size() > 4)
			throw new IllegalArgumentException("HELP requires an authentication token, session id and optional command");
		var output = backend.help(request.get(2), request.size() > 3 ? Optional.of(request.get(3)) : Optional.empty()).toCompletableFuture()
				.join();
		for (var i = 0; i < output.size(); i++)
			writeRow(writer, i == output.size() - 1 ? "OK" : "MORE", List.of(output.get(i)));
		if (output.isEmpty())
			writeRow(writer, "OK", List.of());
	}

	private String generateToken() {
		var bytes = new byte[32];
		random.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private void removeStaleSocket() throws IOException {
		if (!Files.exists(socketPath))
			return;
		var active = false;
		try (var ignored = SocketChannel.open(UnixDomainSocketAddress.of(socketPath))) {
			active = true;
		} catch (IOException stale) {
			Files.delete(socketPath);
		}
		if (active)
			throw new IOException("Pretty remoting socket is already in use: " + socketPath);
	}

	private static void writeError(BufferedWriter writer, String message) throws IOException {
		writeRow(writer, "ERR", List.of(message));
	}

	private static void writeRow(BufferedWriter writer, String status, List<String> values) throws IOException {
		var row = new java.util.ArrayList<String>(values.size() + 1);
		row.add(status);
		row.addAll(values);
		writer.write(PrettyRemoteProtocol.encodeRow(row));
		writer.write('\n');
		writer.flush();
	}

	private static String message(Throwable throwable) {
		while ((throwable instanceof CompletionException || throwable instanceof java.util.concurrent.ExecutionException)
				&& throwable.getCause() != null)
			throwable = throwable.getCause();
		return throwable.getMessage() == null ? throwable.getClass().getSimpleName() : throwable.getMessage();
	}

	@Override
	public void close() throws IOException {
		if (!running.compareAndSet(true, false)) {
			executor.shutdownNow();
			if (ownsSocket) {
				try {
					Files.deleteIfExists(socketPath);
				} finally {
					ownsSocket = false;
				}
			}
			return;
		}
		closeQuietly(server);
		server = null;
		executor.shutdownNow();
		if (ownsSocket) {
			try {
				Files.deleteIfExists(socketPath);
			} finally {
				ownsSocket = false;
			}
		}
	}

	private static void closeQuietly(Closeable closeable) {
		try {
			if (closeable != null)
				closeable.close();
		} catch (IOException e) {
			LOG.debug("Suppressing exception during close", e);
		}
	}
}