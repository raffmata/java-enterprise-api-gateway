package com.rmata.gateway.port;

import com.rmata.gateway.model.OutboxEvent;

public interface BrokerPublisher {

    boolean publish(OutboxEvent event);

    void sendToDeadLetterQueue(OutboxEvent event, String reason);
}
