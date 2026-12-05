package io.sector7.blobfish.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration
public class FakeMetaGraphClientConfig {

    @Bean
    @Primary
    public FakeMetaGraphClient metaGraphClient() {
        return new FakeMetaGraphClient();
    }
}
