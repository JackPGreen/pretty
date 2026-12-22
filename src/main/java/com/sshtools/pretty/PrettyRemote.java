package com.sshtools.pretty;

import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParentCommand;
import picocli.CommandLine.Spec;
import picocli.CommandLine.Model.CommandSpec;

@Command(name = "pretty-remote", mixinStandardHelpOptions = true,
		description = "Connect to and control a running Pretty terminal emulator.",
		versionProvider = Pretty.Version.class,
		subcommands = { PrettyRemote.Sessions.class, PrettyRemote.Exec.class, PrettyRemote.Help.class })
public final class PrettyRemote implements Callable<Integer> {

	@Spec
	private CommandSpec spec;

	@Option(names = { "-s", "--socket" }, description = "Path to Pretty's Unix-domain socket.")
	private Path socket = PrettyRemoteProtocol.defaultSocketPath();

	@Option(names = { "-a", "--application" }, description = "Application name presented during authentication.")
	private String application = "pretty-remote";

	public static void main(String[] args) {
		System.exit(new CommandLine(new PrettyRemote()).setCaseInsensitiveEnumValuesAllowed(true).execute(args));
	}

	@Override
	public Integer call() {
		spec.commandLine().usage(spec.commandLine().getOut());
		return 0;
	}

	PrettyRemoteClient connect() throws Exception {
		var client = PrettyRemoteClient.connect(socket);
		try {
			client.authenticate(application);
			return client;
		} catch (Exception e) {
			client.close();
			throw e;
		}
	}

	private static PrintWriter output(ParentState state) {
		return state.spec().commandLine().getOut();
	}

	private interface ParentState {
		CommandSpec spec();
		PrettyRemote parent();
	}

	@Command(name = "sessions", mixinStandardHelpOptions = true,
			description = "List the terminal sessions in Pretty.")
	public static final class Sessions implements Callable<Integer>, ParentState {

		@ParentCommand
		private PrettyRemote parent;

		@Spec
		private CommandSpec commandSpec;

		@Override
		public Integer call() throws Exception {
			try (var client = parent.connect()) {
				for (var session : client.sessions()) {
					if (!session.isEmpty())
						output(this).println(session.getFirst() + "\t"
								+ (session.size() > 1 ? session.get(1) : ""));
				}
			}
			return 0;
		}

		@Override
		public CommandSpec spec() {
			return commandSpec;
		}

		@Override
		public PrettyRemote parent() {
			return parent;
		}
	}

	@Command(name = "help", mixinStandardHelpOptions = true,
			description = "Gets a list of available commands or a description of a given command.")
	public static final class Help implements Callable<Integer>, ParentState {

		@ParentCommand
		private PrettyRemote parent;

		@Spec
		private CommandSpec commandSpec;

		@Parameters(index = "0", arity = "1", paramLabel = "SESSION", description = "Target terminal session id.")
		private String sessionId;

		@Parameters(index = "1", arity = "0..1", paramLabel = "COMMAND", description = "Subshell command.")
		private Optional<String> command;

		@Override
		public Integer call() throws Exception {
			try (var client = parent.connect()) {
				for (var row : client.help(sessionId, command)) {
					if (!row.isEmpty())
						output(this).println(row.getFirst());
				}
			}
			return 0;
		}

		@Override
		public CommandSpec spec() {
			return commandSpec;
		}

		@Override
		public PrettyRemote parent() {
			return parent;
		}
	}

	@Command(name = "exec", mixinStandardHelpOptions = true,
			description = "Execute a Pretty subshell command in a terminal session.")
	public static final class Exec implements Callable<Integer>, ParentState {

		@ParentCommand
		private PrettyRemote parent;

		@Spec
		private CommandSpec commandSpec;

		@Parameters(index = "0", arity = "1", paramLabel = "SESSION", description = "Target terminal session id.")
		private String sessionId;

		@Parameters(index = "1..*", arity = "1..*", paramLabel = "COMMAND", description = "Subshell command and arguments.")
		private List<String> command;

		@Override
		public Integer call() throws Exception {
			try (var client = parent.connect()) {
				for (var row : client.execute(sessionId, command)) {
					if (!row.isEmpty())
						output(this).println(row.getFirst());
				}
			}
			return 0;
		}

		@Override
		public CommandSpec spec() {
			return commandSpec;
		}

		@Override
		public PrettyRemote parent() {
			return parent;
		}
	}
}