package com.commerceadda.identity.repository;

import com.commerceadda.identity.domain.AddressEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AddressRepository extends JpaRepository<AddressEntity, UUID> {
    List<AddressEntity> findAllByUserIdOrderByIsDefaultDescCreatedAtDesc(UUID userId);
    Optional<AddressEntity> findByIdAndUserId(UUID id, UUID userId);

    @Modifying
    @Query("UPDATE AddressEntity a SET a.isDefault = false WHERE a.user.id = :userId AND a.isDefault = true")
    void clearDefaultForUser(@Param("userId") UUID userId);
}
