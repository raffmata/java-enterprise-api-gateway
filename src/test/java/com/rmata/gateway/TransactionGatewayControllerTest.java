package com.rmata.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rmata.gateway.adapter.RabbitMqPublisherAdapter;
import com.rmata.gateway.port.IdempotencyCache;
import com.rmata.gateway.port.TransactionStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class TransactionGatewayControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IdempotencyCache idempotencyCache;

    @Autowired
    private TransactionStore transactionStore;

    @Autowired
    private RabbitMqPublisherAdapter rabbitMqAdapter;

    @BeforeEach
    void setup() {
        idempotencyCache.clear();
        transactionStore.clear();
        rabbitMqAdapter.reset();
    }

    @Test
    void shouldCreateTransactionAndReplayIdempotently() throws Exception {
        String payload = """
                {
                  "externalReference": "ORD-2026-001",
                  "sourceAccount": "ACC-99412",
                  "amount": 1250.50,
                  "currency": "USD"
                }
                """;

        // First call -> 201 Created, published to RabbitMQ
        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Idempotent-Replay", "false"))
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.deliveryState").value("PUBLISHED"));

        // Duplicate retry -> 200 OK replayed from Redis idempotency cache, no duplicate publish
        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Idempotent-Replay", "true"))
                .andExpect(jsonPath("$.externalReference").value("ORD-2026-001"));

        assertThat(rabbitMqAdapter.getPublishedEvents()).hasSize(1);
    }

    @Test
    void shouldRejectIdempotencyConflictWhenPayloadDiffers() throws Exception {
        String payload1 = """
                {
                  "externalReference": "ORD-2026-002",
                  "sourceAccount": "ACC-99412",
                  "amount": 500.00,
                  "currency": "USD"
                }
                """;
        String payload2 = """
                {
                  "externalReference": "ORD-2026-002",
                  "sourceAccount": "ACC-99412",
                  "amount": 900.00,
                  "currency": "USD"
                }
                """;

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", "idem-key-002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload1))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", "idem-key-002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload2))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldPersistInOutboxWhenBrokerDownThenRecoverOrMoveToDlq() throws Exception {
        rabbitMqAdapter.setSimulateOutage(true);

        String payload = """
                {
                  "externalReference": "ORD-2026-003",
                  "sourceAccount": "ACC-88001",
                  "amount": 320.00,
                  "currency": "USD"
                }
                """;

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", "idem-key-003")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.deliveryState").value("OUTBOX_QUEUED_RETRY"));

        // Attempt 2 still fails -> still pending
        mockMvc.perform(post("/api/v1/outbox/relay"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stillPending").value(1));

        // Attempt 3 reaches MAX_OUTBOX_ATTEMPTS (3) -> moves to Dead-Letter Queue
        mockMvc.perform(post("/api/v1/outbox/relay"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deadLettered").value(1));

        assertThat(rabbitMqAdapter.getDeadLetterQueue()).hasSize(1);
    }

    @Test
    void shouldRejectInvalidRequestPayload() throws Exception {
        String invalidPayload = """
                {
                  "externalReference": "",
                  "sourceAccount": "ACC-1",
                  "amount": -10,
                  "currency": "US"
                }
                """;

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", "idem-key-004")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest());
    }
}
