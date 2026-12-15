package com.sshtools.pretty.ssh;

import java.util.concurrent.atomic.AtomicInteger;

import com.sshtools.client.ClientAuthenticator;

public record SshAuthStep(ClientAuthenticator authenticator, Runnable onSuccess, Runnable onFailure, AtomicInteger retryCount) {
	public SshAuthStep(ClientAuthenticator authenticator, Runnable onSuccess, Runnable onFailure) {
		this(authenticator, onSuccess, onFailure, new AtomicInteger(1));
	}
}
