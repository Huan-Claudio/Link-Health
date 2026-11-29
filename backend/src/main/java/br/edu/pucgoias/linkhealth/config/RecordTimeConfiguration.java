package br.edu.pucgoias.linkhealth.config;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RecordTimeConfiguration {
    @Bean
    @ConditionalOnMissingBean(Clock.class)
    Clock recordClock() {
        return Clock.systemUTC();
    }
}
