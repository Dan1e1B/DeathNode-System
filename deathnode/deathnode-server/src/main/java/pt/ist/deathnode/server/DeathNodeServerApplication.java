package pt.ist.deathnode.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import pt.ist.deathnode.server.config.DeathNodeAdminProperties;

/**
 * spring boot entry point for the deathnode server.
 */
@SpringBootApplication(scanBasePackages = {
    "pt.ist.deathnode.server",
    "pt.ist.deathnode.crypto"
})
@EntityScan(basePackages = "pt.ist.deathnode.server.model")
@EnableConfigurationProperties({DeathNodeAdminProperties.class})
public class DeathNodeServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(DeathNodeServerApplication.class, args);
    }
}
