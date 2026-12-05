package com.commerceadda.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.commerceadda.catalog.domain.CategoryEntity;
import com.commerceadda.catalog.domain.ProductEntity;
import com.commerceadda.catalog.repository.CategoryRepository;
import com.commerceadda.catalog.repository.ProductRepository;
import com.commerceadda.catalog.service.CategoryService;
import com.commerceadda.catalog.service.ProductService;
import com.commerceadda.catalog.web.dto.CatalogDtos.CategoryRequest;
import com.commerceadda.catalog.web.dto.CatalogDtos.ProductUpsertRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class CatalogRedisCacheIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void redisCacheProps(DynamicPropertyRegistry registry) {
        registry.add("spring.cache.type", () -> "redis");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("management.health.redis.enabled", () -> "true");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ProductService productService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Test
    void populatesAndInvalidatesRedisCacheAcrossProductAndCategoryMutations() throws Exception {
        // 1. Prime categories cache via public endpoint
        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk());
        assertThat(redisTemplate.hasKey("commerceadda:catalog:categories::active")).isTrue();

        // 2. Mutating category invalidates cached categories cleanly
        categoryService.createCategory(new CategoryRequest(
                "Wearables", "wearables", "Smart wearables and trackers", null, true));
        assertThat(redisTemplate.hasKey("commerceadda:catalog:categories::active")).isFalse();

        // 3. Prime product-by-slug Redis cache
        ProductEntity seeded = productRepository.findBySlugIgnoreCaseAndActiveTrue("commerceadda-pro-anc-headphones")
                .orElseThrow();
        UUID sellerId = seeded.getSellerId();
        UUID categoryId = categoryRepository.findAllByActiveTrueOrderByNameAsc().get(0).getId();

        mockMvc.perform(get("/api/v1/products/slug/commerceadda-pro-anc-headphones"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(seeded.getTitle()));
        String productCacheKey = "commerceadda:catalog:productBySlug::commerceadda-pro-anc-headphones";
        assertThat(redisTemplate.hasKey(productCacheKey)).isTrue();

        // 4. Seller update evicts product cache so next read serves fresh title
        String updatedTitle = seeded.getTitle() + " (Gen 2)";
        productService.updateProduct(sellerId, seeded.getId(), new ProductUpsertRequest(
                seeded.getSku(),
                updatedTitle,
                seeded.getSlug(),
                seeded.getDescription(),
                seeded.getPrice(),
                seeded.getCurrency(),
                seeded.getBrand(),
                true,
                Set.of(categoryId),
                List.of(),
                List.of()
        ));
        assertThat(redisTemplate.hasKey(productCacheKey)).isFalse();

        mockMvc.perform(get("/api/v1/products/slug/commerceadda-pro-anc-headphones"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(updatedTitle));
        assertThat(redisTemplate.hasKey(productCacheKey)).isTrue();
    }
}
