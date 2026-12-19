package com.sshtools.pretty.pricli.ssh;

import static com.sshtools.pretty.pricli.ResultData.result;

import java.net.URI;
import java.util.ResourceBundle;

import com.sshtools.common.forwarding.ForwardingRequest;
import com.sshtools.common.forwarding.ForwardingRequest.ForwardingRequestBuilder;
import com.sshtools.pretty.Pretty;

import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;

@Command(name = "local-webtunnel", aliases = { "webtun",
		"lswt" }, usageHelpAutoWidth = true, description = "Forward connections from your host or LAN on certain ports or unix domain sockets to a listener running on the other end of the tunnel.")
public class LocalWebTunnel extends SftpCommand {
	final static ResourceBundle RESOURCES = ResourceBundle.getBundle(AbstractForward.class.getName());

	@Parameters(index = "0", arity = "1", description = "The local-swebtunnel URI.")
	private String uri;

	public LocalWebTunnel() {
		super(FilenameCompletionMode.NONE);
	}

	@Override
	public Integer call() throws Exception {
		var ssh = sshClient();
		var uriObj = URI.create(uri);
		if (uriObj.getScheme() == null
				|| (!uriObj.getScheme().equals("local-swebtunnel") && !uriObj.getScheme().equals("local-webtunnel"))) {
			throw new IllegalArgumentException("Invalid URI scheme: " + uriObj.getScheme());
		}
		var bldr = ForwardingRequestBuilder.create();
		bldr.withProtocol(ForwardingRequest.Protocol.TCP);
		bldr.withDestination(uriObj.getHost(),
				uriObj.getPort() == -1 ? (uriObj.getScheme().equals("local-swebtunnel") ? 443 : 80) : uriObj.getPort());

		var bound = ssh.bindLocal(bldr.build());

		Pretty.getInstance().getFXApp().getHostServices()
				.showDocument((uriObj.getScheme().equals("local-swebtunnel") ? "https" : "http") + "://localhost:"
						+ bound.boundPort().orElseGet(() -> 443) + uriObj.getPath());
		result(bound.bindSpec(), RESOURCES.getString("tunneling"));

		return 0;
	}

}
