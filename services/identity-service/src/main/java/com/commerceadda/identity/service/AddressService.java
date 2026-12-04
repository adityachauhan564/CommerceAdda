package com.commerceadda.identity.service;

import com.commerceadda.identity.domain.AddressEntity;
import com.commerceadda.identity.domain.UserEntity;
import com.commerceadda.identity.exception.ApiException;
import com.commerceadda.identity.repository.AddressRepository;
import com.commerceadda.identity.repository.UserRepository;
import com.commerceadda.identity.web.dto.IdentityDtos.AddressRequest;
import com.commerceadda.identity.web.dto.IdentityDtos.AddressResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AddressService {

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;

    public AddressService(AddressRepository addressRepository, UserRepository userRepository) {
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> listAddresses(UUID userId) {
        return addressRepository.findAllByUserIdOrderByIsDefaultDescCreatedAtDesc(userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AddressResponse createAddress(UUID userId, AddressRequest request) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        if (request.isDefault()) {
            addressRepository.clearDefaultForUser(userId);
        }

        AddressEntity entity = new AddressEntity();
        entity.setUser(user);
        applyFields(entity, request);
        return toResponse(addressRepository.save(entity));
    }

    @Transactional
    public AddressResponse updateAddress(UUID userId, UUID addressId, AddressRequest request) {
        // Scoped by userId to prevent Insecure Direct Object Reference (IDOR)
        AddressEntity entity = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Address not found"));

        if (request.isDefault() && !entity.isDefault()) {
            addressRepository.clearDefaultForUser(userId);
        }
        applyFields(entity, request);
        return toResponse(addressRepository.save(entity));
    }

    @Transactional
    public void deleteAddress(UUID userId, UUID addressId) {
        AddressEntity entity = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Address not found"));
        addressRepository.delete(entity);
    }

    private void applyFields(AddressEntity entity, AddressRequest req) {
        entity.setLabel(req.label().trim());
        entity.setRecipientName(req.recipientName().trim());
        entity.setPhone(req.phone().trim());
        entity.setLine1(req.line1().trim());
        entity.setLine2(req.line2() != null ? req.line2().trim() : null);
        entity.setCity(req.city().trim());
        entity.setState(req.state().trim());
        entity.setPostalCode(req.postalCode().trim());
        entity.setCountry(req.country().trim());
        entity.setDefault(req.isDefault());
    }

    private AddressResponse toResponse(AddressEntity entity) {
        return new AddressResponse(
                entity.getId(),
                entity.getLabel(),
                entity.getRecipientName(),
                entity.getPhone(),
                entity.getLine1(),
                entity.getLine2(),
                entity.getCity(),
                entity.getState(),
                entity.getPostalCode(),
                entity.getCountry(),
                entity.isDefault()
        );
    }
}
