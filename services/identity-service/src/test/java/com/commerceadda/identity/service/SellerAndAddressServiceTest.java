package com.commerceadda.identity.service;

import com.commerceadda.identity.domain.AddressEntity;
import com.commerceadda.identity.domain.Role;
import com.commerceadda.identity.domain.SellerEntity;
import com.commerceadda.identity.domain.SellerStatus;
import com.commerceadda.identity.domain.UserEntity;
import com.commerceadda.identity.exception.ApiException;
import com.commerceadda.identity.repository.AddressRepository;
import com.commerceadda.identity.repository.RefreshTokenRepository;
import com.commerceadda.identity.repository.SellerRepository;
import com.commerceadda.identity.repository.UserRepository;
import com.commerceadda.identity.web.dto.IdentityDtos.AddressRequest;
import com.commerceadda.identity.web.dto.IdentityDtos.SellerRegisterRequest;
import com.commerceadda.identity.web.dto.IdentityDtos.SellerStatusUpdateRequest;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SellerAndAddressServiceTest {

    @Mock
    private SellerRepository sellerRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private AddressRepository addressRepository;

    private SellerService sellerService;
    private AddressService addressService;

    @BeforeEach
    void setUp() {
        sellerService = new SellerService(sellerRepository, userRepository, refreshTokenRepository);
        addressService = new AddressService(addressRepository, userRepository);
    }

    @Test
    void sellerApprovalGrantsRoleAndRevokesRefreshTokens() {
        UUID userId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        UUID reviewerId = UUID.randomUUID();

        UserEntity user = new UserEntity();
        user.setId(userId);
        user.setRoles(new HashSet<>(Set.of(Role.CUSTOMER)));

        SellerEntity seller = new SellerEntity();
        seller.setId(sellerId);
        seller.setUser(user);
        seller.setStoreName("Tech Bazaar");
        seller.setStoreSlug("tech-bazaar");
        seller.setSupportEmail("support@techbazaar.test");
        seller.setStatus(SellerStatus.PENDING_APPROVAL);

        when(sellerRepository.findById(sellerId)).thenReturn(Optional.of(seller));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(sellerRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var response = sellerService.updateSellerStatus(
                sellerId,
                reviewerId,
                new SellerStatusUpdateRequest(SellerStatus.APPROVED, null)
        );

        assertThat(response.status()).isEqualTo(SellerStatus.APPROVED);
        assertThat(user.getRoles()).contains(Role.CUSTOMER, Role.SELLER);
        verify(refreshTokenRepository).revokeAllForUser(eq(userId), any());

        // Rejection without reason is rejected
        assertThatThrownBy(() -> sellerService.updateSellerStatus(
                sellerId,
                reviewerId,
                new SellerStatusUpdateRequest(SellerStatus.SUSPENDED, "   ")
        )).isInstanceOf(ApiException.class).extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void validateSellerOwnershipRequiresOwnerAndApprovedStatus() {
        UUID ownerId = UUID.randomUUID();
        UUID intruderId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();

        UserEntity owner = new UserEntity();
        owner.setId(ownerId);

        SellerEntity seller = new SellerEntity();
        seller.setId(sellerId);
        seller.setUser(owner);
        seller.setStatus(SellerStatus.PENDING_APPROVAL);

        when(sellerRepository.findById(sellerId)).thenReturn(Optional.of(seller));

        assertThatThrownBy(() -> sellerService.validateSellerOwnership(intruderId, sellerId))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.FORBIDDEN);

        assertThatThrownBy(() -> sellerService.validateSellerOwnership(ownerId, sellerId))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.FORBIDDEN);

        seller.setStatus(SellerStatus.APPROVED);
        assertThatCode(() -> sellerService.validateSellerOwnership(ownerId, sellerId))
                .doesNotThrowAnyException();
    }

    @Test
    void registerSellerRejectsDuplicateSlug() {
        UUID userId = UUID.randomUUID();
        UserEntity user = new UserEntity();
        user.setId(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(sellerRepository.existsByUserId(userId)).thenReturn(false);
        when(sellerRepository.existsByStoreSlugIgnoreCase("my-store")).thenReturn(true);

        var req = new SellerRegisterRequest("My Store", "my-store", null, "help@mystore.test");
        assertThatThrownBy(() -> sellerService.registerSeller(userId, req))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void addressUpdateBlocksIdorAccessByAnotherUser() {
        UUID intruderId = UUID.randomUUID();
        UUID addressId = UUID.randomUUID();
        when(addressRepository.findByIdAndUserId(addressId, intruderId)).thenReturn(Optional.empty());

        var req = new AddressRequest("Home", "User", "9999999999", "Line 1", null, "Pune", "MH", "411001", "IN", true);
        assertThatThrownBy(() -> addressService.updateAddress(intruderId, addressId, req))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void createAddressClearsExistingDefaultWhenMarkedDefault() {
        UUID userId = UUID.randomUUID();
        UserEntity user = new UserEntity();
        user.setId(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(addressRepository.save(any(AddressEntity.class))).thenAnswer(inv -> {
            AddressEntity saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        var req = new AddressRequest("Office", "Alice", "9876543210", "MG Road", null, "Bengaluru", "KA", "560001", "IN", true);
        var created = addressService.createAddress(userId, req);

        assertThat(created.isDefault()).isTrue();
        verify(addressRepository).clearDefaultForUser(userId);
    }
}
