package com.commerceadda.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class CatalogIntegrationTest {

    private static final String JWT_SECRET = "change_me_local_dev_secret_key_at_least_32_bytes_long";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void seededCatalogSupportsPublicSearchFilterSortAndPagination() throws Exception {
        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)));

        mockMvc.perform(get("/api/v1/products/slug/commerceadda-pro-anc-headphones"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("CA-AUDIO-001"))
                .andExpect(jsonPath("$.attributes.length()").value(2))
                .andExpect(jsonPath("$.images[0].primary").value(true));

        // Keyword search + price filter + sort
        mockMvc.perform(get("/api/v1/products")
                        .param("q", "keyboard")
                        .param("minPrice", "4000")
                        .param("maxPrice", "6000")
                        .param("sort", "price,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].slug").value("mechanical-75-tactile-keyboard"));

        // Category slug filter + pagination
        mockMvc.perform(get("/api/v1/products")
                        .param("category", "audio-headphones")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].brand").value("SoundCraft"));
    }

    @Test
    void sellerLifecycleOwnershipChecksAndAdminModeration() throws Exception {
        UUID sellerAId = UUID.randomUUID();
        UUID sellerBId = UUID.randomUUID();
        String sellerAToken = signToken(UUID.randomUUID(), "sellera@commerceadda.dev", List.of("CUSTOMER", "SELLER"), sellerAId);
        String sellerBToken = signToken(UUID.randomUUID(), "sellerb@commerceadda.dev", List.of("CUSTOMER", "SELLER"), sellerBId);
        String customerToken = signToken(UUID.randomUUID(), "buyer@commerceadda.dev", List.of("CUSTOMER"), null);
        String adminToken = signToken(UUID.randomUUID(), "admin@commerceadda.dev", List.of("ADMIN"), null);

        // Customer cannot create categories or seller products
        mockMvc.perform(post("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Gaming",
                                  "slug": "gaming",
                                  "description": "Gaming gear"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(post("/api/v1/seller/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // Admin creates a new category
        MvcResult catRes = mockMvc.perform(post("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Gaming Accessories",
                                  "slug": "gaming-accessories",
                                  "description": "Controllers and gaming mice"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String categoryId = objectMapper.readTree(catRes.getResponse().getContentAsString()).get("id").asText();

        // Seller A creates a product
        MvcResult prodRes = mockMvc.perform(post("/api/v1/seller/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerAToken)
                        .header("X-Correlation-Id", "corr-cat-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sku": "CA-GAME-901",
                                  "title": "Precision Wireless Gaming Mouse",
                                  "slug": "precision-wireless-gaming-mouse",
                                  "description": "Lightweight 58g wireless gaming mouse with optical switches.",
                                  "price": 3999.00,
                                  "currency": "INR",
                                  "brand": "ApexGear",
                                  "categoryIds": ["%s"],
                                  "images": [
                                    {"url": "https://cdn.commerceadda.dev/mouse-1.jpg", "altText": "Mouse front", "displayOrder": 0, "primary": true}
                                  ],
                                  "attributes": [
                                    {"key": "DPI", "value": "26000"},
                                    {"key": "Weight", "value": "58g"}
                                  ]
                                }
                                """.formatted(categoryId)))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-Id", "corr-cat-1"))
                .andExpect(jsonPath("$.sellerId").value(sellerAId.toString()))
                .andExpect(jsonPath("$.categories[0].slug").value("gaming-accessories"))
                .andReturn();

        JsonNode created = objectMapper.readTree(prodRes.getResponse().getContentAsString());
        String productId = created.get("id").asText();

        // Update product including in-place attribute merge (DPI updated, Weight kept/replaced)
        mockMvc.perform(put("/api/v1/seller/products/" + productId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sku": "CA-GAME-901",
                                  "title": "Precision Wireless Gaming Mouse V2",
                                  "slug": "precision-wireless-gaming-mouse",
                                  "description": "Updated 55g wireless gaming mouse with 8K polling.",
                                  "price": 4299.00,
                                  "currency": "INR",
                                  "brand": "ApexGear",
                                  "categoryIds": ["%s"],
                                  "images": [
                                    {"url": "https://cdn.commerceadda.dev/mouse-v2.jpg", "altText": "Mouse V2", "displayOrder": 0, "primary": true}
                                  ],
                                  "attributes": [
                                    {"key": "DPI", "value": "30000"},
                                    {"key": "Polling Rate", "value": "8000 Hz"}
                                  ]
                                }
                                """.formatted(categoryId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Precision Wireless Gaming Mouse V2"))
                .andExpect(jsonPath("$.attributes.length()").value(2));

        // Add and delete a secondary image
        MvcResult imgRes = mockMvc.perform(post("/api/v1/seller/products/" + productId + "/images")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "url": "https://cdn.commerceadda.dev/mouse-side.jpg",
                                  "altText": "Mouse side",
                                  "displayOrder": 1,
                                  "primary": false
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.images.length()").value(2))
                .andReturn();

        JsonNode imgNode = objectMapper.readTree(imgRes.getResponse().getContentAsString()).get("images");
        String sideImageId = imgNode.get(1).get("id").asText();

        mockMvc.perform(delete("/api/v1/seller/products/" + productId + "/images/" + sideImageId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.images.length()").value(1));

        // Seller B cannot read, update, or deactivate Seller A's product
        mockMvc.perform(get("/api/v1/seller/products/" + productId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerBToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("You do not own this product"));

        mockMvc.perform(patch("/api/v1/seller/products/" + productId + "/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerBToken))
                .andExpect(status().isForbidden());

        // Batch endpoint returns active product
        mockMvc.perform(get("/api/v1/products/batch")
                        .param("ids", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(productId));

        // Seller A deactivates product -> hidden from public endpoints, visible in seller & admin endpoints
        mockMvc.perform(patch("/api/v1/seller/products/" + productId + "/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/v1/products/" + productId))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/seller/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerAToken)
                        .param("active", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(productId));

        // Admin reactivates product via moderation endpoint
        mockMvc.perform(patch("/api/v1/admin/products/" + productId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(get("/api/v1/products/" + productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    private String signToken(UUID userId, String email, List<String> roles, UUID sellerId) {
        SecretKey key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        var builder = Jwts.builder()
                .subject(userId.toString())
                .claim("email", email)
                .claim("roles", roles)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(key);
        if (sellerId != null) {
            builder.claim("sellerId", sellerId.toString());
        }
        return builder.compact();
    }
}
