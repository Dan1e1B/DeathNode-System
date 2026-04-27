package pt.ist.deathnode.proxy;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import pt.ist.deathnode.proxy.config.ProxyAbuseProperties;
import pt.ist.deathnode.proxy.config.ProxyAdminProperties;
import pt.ist.deathnode.proxy.config.UpstreamTlsProperties;

@SpringBootApplication(scanBasePackages = {"pt.ist.deathnode.proxy", "pt.ist.deathnode.crypto"})
@EnableConfigurationProperties({ProxyAbuseProperties.class, ProxyAdminProperties.class, UpstreamTlsProperties.class})
public class DeathNodeProxyApplication {
    public static void main(String[] args) {
        SpringApplication.run(DeathNodeProxyApplication.class, args);
    }
}
