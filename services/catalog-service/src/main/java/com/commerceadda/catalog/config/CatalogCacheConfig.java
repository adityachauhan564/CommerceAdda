package com.commerceadda.catalog.config;

import com.commerceadda.catalog.web.dto.CatalogDtos.CategoryResponse;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductResponse;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

/**
 * Configures catalog read-through caching and write-invalidation policies.
 * Uses typed Jackson Redis serializers when Redis caching is active (`CACHE_TYPE=redis`).
 */
@Configuration
@EnableCaching
public class CatalogCacheConfig {

    public static final String CATEGORIES_CACHE = "categories";
    public static final String PRODUCT_BY_SLUG_CACHE = "productBySlug";

    @Bean
    @ConditionalOnProperty(name = "spring.cache.type", havingValue = "redis")
    public RedisCacheManagerBuilderCustomizer catalogRedisCacheCustomizer(ObjectMapper objectMapper) {
        ObjectMapper cacheMapper = objectMapper.copy();
        JavaType categoryListType = cacheMapper.getTypeFactory()
                .constructCollectionType(List.class, CategoryResponse.class);

        RedisCacheConfiguration baseConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(5))
                .disableCachingNullValues()
                .prefixCacheNameWith("commerceadda:catalog:");

        RedisCacheConfiguration productConfig = baseConfig.serializeValuesWith(
                SerializationPair.fromSerializer(new Jackson2JsonRedisSerializer<>(cacheMapper, ProductResponse.class)));
        RedisCacheConfiguration categoriesConfig = baseConfig.serializeValuesWith(
                SerializationPair.fromSerializer(new Jackson2JsonRedisSerializer<>(cacheMapper, categoryListType)));
        RedisCacheConfiguration categoryBySlugConfig = baseConfig.serializeValuesWith(
                SerializationPair.fromSerializer(new Jackson2JsonRedisSerializer<>(cacheMapper, CategoryResponse.class)));

        return builder -> builder
                .withCacheConfiguration(PRODUCT_BY_SLUG_CACHE, productConfig)
                .withCacheConfiguration(CATEGORIES_CACHE, categoriesConfig)
                .withCacheConfiguration("categoryBySlug", categoryBySlugConfig);
    }
}
