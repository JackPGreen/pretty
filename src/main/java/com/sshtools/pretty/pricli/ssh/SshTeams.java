package com.sshtools.pretty.pricli.ssh;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.text.MessageFormat;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.concurrent.Callable;

import com.sshtools.pretty.Pretty;
import com.sshtools.pretty.TTY;
import com.sshtools.pretty.TTYContext;
import com.sshtools.pretty.pricli.AbstractRootCommand;
import com.sshtools.pretty.pricli.PricliShell;
import com.sshtools.pretty.pricli.ResultData;
import com.sshtools.pretty.pricli.Styling;

import picocli.CommandLine.Command;
import picocli.CommandLine.Help.Ansi;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

@Command(name = "sshteams",
         aliases = { "ssht" },
         footer = "%nAliasesssht",
         usageHelpAutoWidth = true, 
         mixinStandardHelpOptions = true, 
         description = "SSH Teams is a secure and convenient way to manage SSH keys and access to remote servers. It allows you to share SSH keys with your team members, manage access to servers, and enforce security policies.",
         subcommands = { SshTeams.SshTeamsCommand.class })
public class SshTeams extends AbstractRootCommand {
	final static ResourceBundle RESOURCES = ResourceBundle.getBundle(SshTeams.class.getName());


	public SshTeams(TTYContext ttyContext, PricliShell screen, TTY tty) {
		super(ttyContext, screen, tty);
	}
	
	@Command(name = "sshteams",
	         aliases = { "ssht" },
	         footer = "%nAliasesssht",
	         usageHelpAutoWidth = true, 
	         mixinStandardHelpOptions = true, 
	         description = "SSH Teams commands.",
	         subcommands = { 
        		 SshTeamsCommand.SshTeamsRegister.class ,
        		 SshTeamsCommand.SshTeamsStatus.class
	        })
	public final static class SshTeamsCommand implements Callable<Integer> {

		@Spec
		protected CommandSpec spec;
		
		public SshTeamsCommand() {
		}

		public Integer call() throws Exception {
			spec.commandLine().usage(parent().cli().jline().writer(), Ansi.ON);
			return 0;
		}

		private SshTeams parent() {
			return (SshTeams)spec.parent().userObject();
		}
		
		@Command(name = "register",
		         aliases = { "reg", "r" },
		         footer = "%nAliases reg, r",
		         usageHelpAutoWidth = true, 
		         mixinStandardHelpOptions = true, 
		         description = "Register with an SSH Teams server.")
		public final static class SshTeamsRegister implements Callable<Integer> {
			
			@Option(names = { "-c", "--clientId" }, description = "Client ID to use for registration. Default: sshteam-cli")
			private String clientId = "sshteam-cli";
			
			@Option(names = { "-s", "--scope" }, description = "Scope to request for registration. Default: signing")
			private String scope = "signing";
			
			@Option(names = { "-d", "--deviceName" }, description = "Device name to use for registration. Default: Current hostname")
			private Optional<String> deviceName;
			
			@Option(names = { "-p", "--pollIntervalSeconds" }, description = "Poll interval in seconds for registration. Default: 5")
			private int pollIntervalSeconds = 5;
			
			@Option(names = { "-m", "--maxWaitSeconds" }, description = "Maximum wait time in seconds for registration. Default: 600")
			private int maxWaitSeconds = 600;
			
			@Option(names = { "-i", "--ignoreSslTrust" }, description = "Ignore SSL trust during registration. Default: false")
			private boolean ignoreSslTrust = false;
			
			@Option(names = { "-D", "--setDefault" }, description = "Set as default SSH Teams server after registration. Default: true")
			private boolean setDefault = true;
			
			@Parameters(index = "0", arity = "1", description = "SSH Teams server URI to register with.")
			private String uri;
			
			@Spec
			protected CommandSpec spec;

			public SshTeamsRegister() {
			}

			@Override
			public Integer call() throws Exception {
				var teamsOr = parent().parent().ttyContext().getContainer().sshTeams();
				if(teamsOr.isEmpty()) {
					throw new IllegalStateException(RESOURCES.getString("sshTeamsNotAvailable"));
				}
				else {
					var teams = teamsOr.get();
					var device = deviceName.orElseGet(() -> {
						try {
							return InetAddress.getLocalHost().getHostName();
						} catch (UnknownHostException e) {
							return "unknown";
						}
					});
					var req = teams.register(uri, clientId, scope, device, pollIntervalSeconds, maxWaitSeconds, false, ignoreSslTrust, setDefault);
					var jline = parent().parent().cli().jline();
					
					
					try {
						Pretty.getInstance().getFXApp().getHostServices()
						.showDocument(req.verificationUri());
					}
					catch(Exception e) {
						Styling.styled(MessageFormat.format(RESOURCES.getString("verify"), req.verificationUri()))
							.println(jline);
					}
					
					Styling.styled(MessageFormat.format(RESOURCES.getString("usercode"), req.userCode()))
						.println(jline);
					
					jline.flush();
					
					var res = teams.pollRegistration(
							req.server(), clientId,  
							req.deviceCode(), 
							req.verificationUri(), 
							req.userCode(),  
							pollIntervalSeconds, 
							maxWaitSeconds, 
							ignoreSslTrust, 
							setDefault);
					
					if(res.isAuthorized()) {
						ResultData.result(res.server(), RESOURCES.getString("registered"));
					}
					else {
						throw new IllegalStateException(MessageFormat.format(RESOURCES.getString("registrationFailed"), res.status(), res.message()));
					}
				}
				return 0;
			}

			private SshTeamsCommand parent() {
				return (SshTeamsCommand)spec.parent().userObject();
			}

		}
		
		@Command(name = "status",
		         aliases = { "st", "s" },
		         footer = "%nAliases st, s",
		         usageHelpAutoWidth = true, 
		         mixinStandardHelpOptions = true, 
		         description = "Show SSH Teams registration status.")
		public final static class SshTeamsStatus implements Callable<Integer> {
			
			@Parameters(index = "0", arity = "1", description = "SSH Teams server URI.")
			private String uri;
			
			@Spec
			protected CommandSpec spec;

			public SshTeamsStatus() {
			}

			@Override
			public Integer call() throws Exception {
				var teamsOr = parent().parent().ttyContext().getContainer().sshTeams();
				if(teamsOr.isEmpty()) {
					throw new IllegalStateException(RESOURCES.getString("sshTeamsNotAvailable"));
				}
				else {
					var teams = teamsOr.get();
					var jline = parent().parent().cli().jline();
					if(teams.isRegistered(uri)) {
						Styling.styled(MessageFormat.format(RESOURCES.getString("isRegistered"), uri))
							.println(jline);
					}
					else {
						Styling.styled(MessageFormat.format(RESOURCES.getString("notRegistered"), uri))
							.println(jline);
					}
					jline.flush();
				}
				return 0;
			}

			private SshTeamsCommand parent() {
				return (SshTeamsCommand)spec.parent().userObject();
			}

		}
		
		@Command(name = "status",
		         aliases = { "st", "s" },
		         footer = "%nAliases st, s",
		         usageHelpAutoWidth = true, 
		         mixinStandardHelpOptions = true, 
		         description = "Show SSH Teams registration status.")
		public final static class SshTeamsDeregister implements Callable<Integer> {
			
			@Parameters(index = "0", arity = "1", description = "SSH Teams server URI.")
			private String uri;
			
			@Spec
			protected CommandSpec spec;

			public SshTeamsDeregister() {
			}

			@Override
			public Integer call() throws Exception {
				var teamsOr = parent().parent().ttyContext().getContainer().sshTeams();
				if(teamsOr.isEmpty()) {
					throw new IllegalStateException(RESOURCES.getString("sshTeamsNotAvailable"));
				}
				else {
					var teams = teamsOr.get();
					var jline = parent().parent().cli().jline();
					if(teams.isRegistered(uri)) {
						Styling.styled(MessageFormat.format(RESOURCES.getString("isRegistered"), uri))
							.println(jline);
					}
					else {
						Styling.styled(MessageFormat.format(RESOURCES.getString("notRegistered"), uri))
							.println(jline);
					}
					jline.flush();
				}
				return 0;
			}

			private SshTeamsCommand parent() {
				return (SshTeamsCommand)spec.parent().userObject();
			}

		}
	}
}
