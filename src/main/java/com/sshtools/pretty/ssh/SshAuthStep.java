package com.sshtools.pretty.ssh;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import com.sshtools.client.AuthenticationService.AuthenticationResult;
import com.sshtools.client.ClientAuthenticator;

public record SshAuthStep(ClientAuthenticator authenticator, Consumer<AuthenticationResult> onSuccess, Consumer<AuthenticationResult> onFailure, AtomicInteger retryCount) {
	public SshAuthStep(ClientAuthenticator authenticator, Consumer<AuthenticationResult> onSuccess, Consumer<AuthenticationResult> onFailure) {
		this(authenticator, onSuccess, onFailure, new AtomicInteger(1));
	}
}
