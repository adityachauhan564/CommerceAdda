package com.commerceadda.identity;

import com.commerceadda.identity.domain.Role;
import com.commerceadda.identity.domain.UserEntity;
import com.commerceadda.identity.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.jwt.cookie-secure=false")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class IdentityIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void fullAuthRefreshRotationReuseDetectionAndIdorProtection() throws Exception {
        // Unauthenticated profile call returns RFC 7807 401 with correlationId
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.correlationId").isNotEmpty());

        // Register User A
        MvcResult regA = mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Correlation-Id", "corr-reg-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "alice.it@commerceadda.dev",
                                  "password": "StrongPassword1!",
                                  "fullName": "Alice Buyer",
                                  "phone": "+919876543210"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-Id", "corr-reg-a"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.roles[0]").value("CUSTOMER"))
                .andReturn();

        JsonNode regJsonA = objectMapper.readTree(regA.getResponse().getContentAsString());
        String tokenA = regJsonA.get("accessToken").asText();
        Cookie refreshCookie0 = regA.getResponse().getCookie("commerceadda_refresh");
        assertThat(refreshCookie0).isNotNull();
        assertThat(refreshCookie0.isHttpOnly()).isTrue();

        // Update profile and create an address for User A
        mockMvc.perform(put("/api/v1/users/me")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Alice CommerceAdda",
                                  "phone": "+919999999999"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Alice CommerceAdda"));

        MvcResult addrRes = mockMvc.perform(post("/api/v1/users/me/addresses")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "label": "Home",
                                  "recipientName": "Alice CommerceAdda",
                                  "phone": "+919999999999",
                                  "line1": "221B Residency Road",
                                  "city": "Bengaluru",
                                  "state": "Karnataka",
                                  "postalCode": "560001",
                                  "country": "India",
                                  "isDefault": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true))
                .andReturn();

        String addressId = objectMapper.readTree(addrRes.getResponse().getContentAsString()).get("id").asText();

        // Register User B and attempt IDOR update & delete on User A's address
        MvcResult regB = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "bob.it@commerceadda.dev",
                                  "password": "StrongPassword2!",
                                  "fullName": "Bob Intruder"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String tokenB = objectMapper.readTree(regB.getResponse().getContentAsString()).get("accessToken").asText();

        mockMvc.perform(put("/api/v1/users/me/addresses/" + addressId)
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "label": "Hijack",
                                  "recipientName": "Bob",
                                  "phone": "1111111111",
                                  "line1": "Evil St",
                                  "city": "Delhi",
                                  "state": "DL",
                                  "postalCode": "110001",
                                  "country": "India",
                                  "isDefault": true
                                }
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/users/me/addresses/" + addressId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Refresh rotation succeeds once with cookie0 -> produces cookie1
        MvcResult refresh1 = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(refreshCookie0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        Cookie refreshCookie1 = refresh1.getResponse().getCookie("commerceadda_refresh");
        assertThat(refreshCookie1).isNotNull();

        // Replaying stale cookie0 triggers reuse detection and revokes the entire token family
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(refreshCookie0))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Refresh token reuse detected; session revoked"));

        // Subsequent use of cookie1 must now also fail because the family was revoked
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(refreshCookie1))
                .andExpect(status().isUnauthorized());

        // Logout clears cookie cleanly
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(refreshCookie1))
                .andExpect(status().isNoContent());
    }

    @Test
    void sellerOnboardingAdminApprovalAndRoleManagementFlow() throws Exception {
        // Seed an ADMIN account directly in DB
        UserEntity admin = new UserEntity();
        admin.setEmail("admin.it@commerceadda.dev");
        admin.setPasswordHash(passwordEncoder.encode("AdminPass123!"));
        admin.setFullName("Platform Admin");
        admin.setActive(true);
        admin.setRoles(new HashSet<>(Set.of(Role.ADMIN)));
        userRepository.save(admin);

        // Register a seller applicant
        MvcResult applicantReg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "vendor.it@commerceadda.dev",
                                  "password": "VendorPassword1!",
                                  "fullName": "Vikram Seller"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode applicantJson = objectMapper.readTree(applicantReg.getResponse().getContentAsString());
        String applicantToken = applicantJson.get("accessToken").asText();
        String applicantUserId = applicantJson.get("user").get("id").asText();

        // Submit seller application
        MvcResult sellerReg = mockMvc.perform(post("/api/v1/sellers/register")
                        .header("Authorization", "Bearer " + applicantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "storeName": "Vikram Electronics",
                                  "storeSlug": "vikram-electronics",
                                  "taxId": "GSTIN29ABCDE1234F1Z5",
                                  "supportEmail": "support@vikram.test"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andReturn();
        String sellerId = objectMapper.readTree(sellerReg.getResponse().getContentAsString()).get("id").asText();

        // Ownership check fails while seller is still PENDING_APPROVAL
        mockMvc.perform(get("/api/v1/sellers/" + sellerId + "/ownership-check")
                        .header("Authorization", "Bearer " + applicantToken))
                .andExpect(status().isForbidden());

        // Non-admin cannot approve sellers
        mockMvc.perform(patch("/api/v1/admin/sellers/" + sellerId + "/status")
                        .header("Authorization", "Bearer " + applicantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isForbidden());

        // Admin logs in and approves seller
        MvcResult adminLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "admin.it@commerceadda.dev",
                                  "password": "AdminPass123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString())
                .get("accessToken").asText();

        mockMvc.perform(get("/api/v1/admin/sellers?status=PENDING_APPROVAL")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].storeSlug").value("vikram-electronics"));

        mockMvc.perform(patch("/api/v1/admin/sellers/" + sellerId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Seller logs in again -> JWT includes SELLER role and sellerId
        MvcResult sellerLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "vendor.it@commerceadda.dev",
                                  "password": "VendorPassword1!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.sellerId").value(sellerId))
                .andReturn();
        String approvedSellerToken = objectMapper.readTree(sellerLogin.getResponse().getContentAsString())
                .get("accessToken").asText();

        mockMvc.perform(get("/api/v1/sellers/" + sellerId + "/ownership-check")
                        .header("Authorization", "Bearer " + approvedSellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approved").value(true));

        // Admin cannot be impersonated by seller; admin can update roles
        mockMvc.perform(put("/api/v1/admin/users/" + applicantUserId + "/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"CUSTOMER\",\"SELLER\",\"OPERATIONS\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(3));

        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));

        // Different user fails seller ownership check
        mockMvc.perform(get("/api/v1/sellers/" + sellerId + "/ownership-check")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }
}
