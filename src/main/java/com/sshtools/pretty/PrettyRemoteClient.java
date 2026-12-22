package com.sshtools.pretty;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class PrettyRemoteClient implements Closeable {

	private final SocketChannel channel;
	private final BufferedReader reader;
	private final BufferedWriter writer;
	private String token;

	public static PrettyRemoteClient connect(Path socketPath) throws IOException {
		return new PrettyRemoteClient(SocketChannel.open(UnixDomainSocketAddress.of(socketPath)));
	}

	private PrettyRemoteClient(SocketChannel channel) throws IOException {
		this.channel = channel;
		reader = new BufferedReader(
				new InputStreamReader(Channels.newInputStream(channel), StandardCharsets.UTF_8));
		writer = new BufferedWriter(
				new OutputStreamWriter(Channels.newOutputStream(channel), StandardCharsets.UTF_8));
	}

	public String authenticate(String requestingApplication) throws IOException {
		var response = request(List.of("AUTH", requestingApplication));
		if (response.size() != 1 || response.getFirst().size() != 1)
			throw new IOException("Malformed AUTH response");
		token = response.getFirst().getFirst();
		return token;
	}

	public List<List<String>> help(String sessionId, Optional<String> command) throws IOException {
		if(command.isPresent()) {
			return authenticatedRequest(List.of("HELP", sessionId, command.get()));
		}
		else {
			return authenticatedRequest(List.of("HELP", sessionId));
		}
	}

	public List<List<String>> sessions() throws IOException {
		return authenticatedRequest(List.of("SESSIONS"));
	}

	public List<List<String>> execute(String sessionId, List<String> command) throws IOException {
		var request = new ArrayList<String>(command.size() + 3);
		request.add("EXEC");
		request.add(sessionId);
		request.addAll(command);
		return authenticatedRequest(request);
	}

	private List<List<String>> authenticatedRequest(List<String> operation) throws IOException {
		if (token == null)
			throw new IllegalStateException("AUTH has not completed");
		var request = new ArrayList<String>(operation.size() + 1);
		request.add(operation.getFirst());
		request.add(token);
		request.addAll(operation.subList(1, operation.size()));
		return request(request);
	}

	private List<List<String>> request(List<String> request) throws IOException {
		writer.write(PrettyRemoteProtocol.encodeRow(request));
		writer.write('\n');
		writer.flush();

		var responses = new ArrayList<List<String>>();
		while (true) {
			var line = reader.readLine();
			if (line == null)
				throw new IOException("Pretty closed the remoting connection");
			var row = PrettyRemoteProtocol.decodeRow(line);
			if (row.isEmpty())
				throw new IOException("Malformed response");
			var status = row.getFirst().toUpperCase();
			var values = List.copyOf(row.subList(1, row.size()));
			switch (status) {
			case "MORE" -> responses.add(values);
			case "OK" -> {
				if (!values.isEmpty() || responses.isEmpty())
					responses.add(values);
				return responses;
			}
			case "ERR" -> throw new IOException(values.isEmpty() ? "Remote operation failed" : values.getFirst());
			default -> throw new IOException("Unknown response status: " + row.getFirst());
			}
		}
	}

	@Override
	public void close() throws IOException {
		try {
			writer.close();
		} finally {
			try {
				reader.close();
			} finally {
				channel.close();
			}
		}
	}
}