package com.sshtools.pretty.ssh;

import com.sshtools.client.ClientAuthenticator;

public record SshAuthStep(ClientAuthenticator authenticator, Runnable onSuccess, Runnable onFailure) {
}
