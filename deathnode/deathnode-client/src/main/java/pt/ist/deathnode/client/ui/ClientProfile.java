package pt.ist.deathnode.client.ui;

import java.nio.file.Path;
public class ClientProfile {
	public Long nodeId;
	public String apiUrl;
	public Path keyDir;

	public String keystorePass;

	public ClientProfile() {
	}

	public static ClientProfile defaults() {
		ClientProfile p = new ClientProfile();
		p.keyDir = Path.of("security", "nodes");
		p.keystorePass = "deathnode";
		return p;
	}
}
