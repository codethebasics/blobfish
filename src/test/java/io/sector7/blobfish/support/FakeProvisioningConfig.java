package io.sector7.blobfish.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration
public class FakeProvisioningConfig {

    @Bean
    @Primary
    public FakeBaileyProvisioner baileyProvisioner() {
        return new FakeBaileyProvisioner();
    }

    @Bean
    @Primary
    public FakeBaileyHealthChecker baileyHealthChecker() {
        return new FakeBaileyHealthChecker();
    }

    @Bean
    @Primary
    public FakeBaileySmokeTester baileySmokeTester() {
        return new FakeBaileySmokeTester();
    }
}
