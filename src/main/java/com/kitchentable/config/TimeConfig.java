package com.kitchentable.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class TimeConfig {

    @Bean
    public ZoneId appZoneId(AppProperties properties) {
        String configured = properties.getTimezone();
        if (configured == null || configured.isBlank()) {
            return ZoneId.systemDefault();
        }
        return ZoneId.of(configured.trim());
    }

    @Bean
    public Clock appClock() {
        return Clock.systemUTC();
    }
}
