package com.commerceadda.order.client;

import com.commerceadda.order.exception.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class IdentityClient {

    private static final ParameterizedTypeReference<List<AddressSnapshot>> ADDRESS_LIST_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient identityRestClient;

    public IdentityClient(@Qualifier("identityRestClient") RestClient identityRestClient) {
        this.identityRestClient = identityRestClient;
    }

    public AddressSnapshot getUserAddress(UUID addressId, String authorizationHeader) {
        try {
            List<AddressSnapshot> addresses = identityRestClient.get()
                    .uri("/api/v1/users/me/addresses")
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .retrieve()
                    .body(ADDRESS_LIST_TYPE);
            if (addresses == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Shipping address not found: " + addressId);
            }
            return addresses.stream()
                    .filter(addr -> addressId.equals(addr.id()))
                    .findFirst()
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Shipping address not found: " + addressId));
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Identity service is currently unavailable");
        }
    }

    public record AddressSnapshot(
            UUID id,
            String label,
            String recipientName,
            String phone,
            String line1,
            String line2,
            String city,
            String state,
            String postalCode,
            String country,
            boolean isDefault
    ) {
    }
}
