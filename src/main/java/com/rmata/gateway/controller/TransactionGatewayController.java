package com.rmata.gateway.controller;

import com.rmata.gateway.model.TransactionRequest;
import com.rmata.gateway.model.TransactionResponse;
import com.rmata.gateway.service.TransactionGatewayService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class TransactionGatewayController {

    private final TransactionGatewayService gatewayService;

    public TransactionGatewayController(TransactionGatewayService gatewayService) {
        this.gatewayService = gatewayService;
    }

    @PostMapping("/transactions")
    public ResponseEntity<TransactionResponse> submitTransaction(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody TransactionRequest request) {
        TransactionGatewayService.SubmissionResult result =
                gatewayService.submitTransaction(idempotencyKey, request);

        if (result.replayed()) {
            return ResponseEntity.ok()
                    .header("X-Idempotent-Replay", "true")
                    .body(result.response());
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("X-Idempotent-Replay", "false")
                .body(result.response());
    }

    @GetMapping("/transactions/{id}")
    public ResponseEntity<TransactionResponse> getTransaction(@PathVariable("id") String transactionId) {
        return gatewayService.findTransaction(transactionId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/outbox/relay")
    public ResponseEntity<TransactionGatewayService.RelaySummary> relayOutbox() {
        return ResponseEntity.ok(gatewayService.relayPendingOutbox());
    }
}
