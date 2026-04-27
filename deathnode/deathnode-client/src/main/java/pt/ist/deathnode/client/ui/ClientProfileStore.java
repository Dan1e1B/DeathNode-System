package pt.ist.deathnode.client.ui;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class ClientProfileStore {
	private final ObjectMapper mapper = new ObjectMapper()
			.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

	public ClientProfile loadOrCreate(Path profileFile) throws IOException {
		if (Files.exists(profileFile)) {
			return mapper.readValue(profileFile.toFile(), ClientProfile.class);
		}
		ClientProfile p = ClientProfile.defaults();
		save(profileFile, p);
		return p;
	}

	public void save(Path profileFile, ClientProfile profile) throws IOException {
		Files.createDirectories(profileFile.getParent());
		Path tmp = profileFile.resolveSibling(profileFile.getFileName().toString() + ".tmp");
		mapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), profile);
		Files.move(tmp, profileFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}
}
