package com.commerceadda.order.client;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Decorates synchronous downstream HTTP calls with named Resilience4j CircuitBreaker and Retry policies.
 */
@Component
public class ResilientClientExecutor {

    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final RetryRegistry retryRegistry;

    @Autowired
    public ResilientClientExecutor(CircuitBreakerRegistry circuitBreakerRegistry, RetryRegistry retryRegistry) {
        this.circuitBreakerRegistry = circuitBreakerRegistry;
        this.retryRegistry = retryRegistry;
    }

    public ResilientClientExecutor() {
        this(CircuitBreakerRegistry.ofDefaults(), RetryRegistry.ofDefaults());
    }

    /**
     * Protects idempotent read operations with Retry wrapping CircuitBreaker.
     */
    public <T> T executeRead(String instanceName, Supplier<T> action) {
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(instanceName);
        Retry retry = retryRegistry.retry(instanceName);
        Supplier<T> guarded = CircuitBreaker.decorateSupplier(circuitBreaker, action);
        return Retry.decorateSupplier(retry, guarded).get();
    }

    /**
     * Protects state-changing calls with CircuitBreaker without blind client retries.
     */
    public <T> T executeCircuitBroken(String instanceName, Supplier<T> action) {
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(instanceName);
        return CircuitBreaker.decorateSupplier(circuitBreaker, action).get();
    }
}
