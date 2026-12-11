package com.sshtools.pretty.ssh.sshteams;

import java.nio.file.Path;

public final class SshTeamsDeviceStore extends AbstractDeviceStore {

    private static final String HSM_KEYSTORE_FILE = "sshteam-pretty-hsm.p12";

    public SshTeamsDeviceStore(Path baseDir) {
    	super(baseDir, HSM_KEYSTORE_FILE);
    }

    public static SshTeamsDeviceStore forPath(Path baseDir) {
        return new SshTeamsDeviceStore(baseDir);
    }
}
