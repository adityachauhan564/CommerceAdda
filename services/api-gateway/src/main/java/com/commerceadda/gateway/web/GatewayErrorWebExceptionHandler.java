package com.commerceadda.gateway.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
@Order(-2)
public class GatewayErrorWebExceptionHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorWebExceptionHandler.class);

    private final GatewayProblemSupport problemSupport;

    public GatewayErrorWebExceptionHandler(GatewayProblemSupport problemSupport) {
        this.problemSupport = problemSupport;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }

        if (ex instanceof ResponseStatusException rse) {
            HttpStatus status = HttpStatus.resolve(rse.getStatusCode().value());
            HttpStatus resolved = status != null ? status : HttpStatus.BAD_GATEWAY;
            String detail = rse.getReason() != null ? rse.getReason() : resolved.getReasonPhrase();
            return problemSupport.writeProblem(exchange, resolved, "gateway-" + resolved.value(), detail);
        }

        log.error("Unhandled gateway exception on path={}", exchange.getRequest().getPath(), ex);
        return problemSupport.writeProblem(
                exchange,
                HttpStatus.BAD_GATEWAY,
                "upstream-error",
                "Downstream service unavailable or returned an unexpected error"
        );
    }
}
