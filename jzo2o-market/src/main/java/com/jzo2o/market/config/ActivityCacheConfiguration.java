package com.jzo2o.market.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.jzo2o.market.model.dto.response.ActivityInfoResDTO;
import com.jzo2o.market.model.dto.response.SeizeCouponInfoResDTO;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

@Configuration
public class ActivityCacheConfiguration {
    private static final Duration ACTIVITY_CACHE_TTL = Duration.ofSeconds(5);

    @Bean
    public Cache<String, List<SeizeCouponInfoResDTO>> activityListCache() {
        return Caffeine.newBuilder()
                .expireAfterWrite(ACTIVITY_CACHE_TTL)
                .maximumSize(1)
                .build();
    }

    @Bean
    public Cache<Long, ActivityInfoResDTO> activityInfoCache() {
        return Caffeine.newBuilder()
                .expireAfterWrite(ACTIVITY_CACHE_TTL)
                .maximumSize(1000)
                .build();
    }
}
