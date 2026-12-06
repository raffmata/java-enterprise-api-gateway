package com.rmata.gateway.adapter;

import com.rmata.gateway.model.OutboxEvent;
import com.rmata.gateway.port.BrokerPublisher;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

// Thread-safe RabbitMQ exchange + DLQ simulation adapter for testing and demo execution.
@Component
public class RabbitMqPublisherAdapter implements BrokerPublisher {

    public record DeadLetterRecord(OutboxEvent event, String reason) {}

    private final AtomicBoolean simulateOutage = new AtomicBoolean(false);
    private final CopyOnWriteArrayList<OutboxEvent> publishedEvents = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<DeadLetterRecord> deadLetterQueue = new CopyOnWriteArrayList<>();

    @Override
    public boolean publish(OutboxEvent event) {
        if (simulateOutage.get()) {
            return false;
        }
        publishedEvents.add(event);
        return true;
    }

    @Override
    public void sendToDeadLetterQueue(OutboxEvent event, String reason) {
        deadLetterQueue.add(new DeadLetterRecord(event, reason));
    }

    public void setSimulateOutage(boolean outage) {
        simulateOutage.set(outage);
    }

    public List<OutboxEvent> getPublishedEvents() {
        return List.copyOf(publishedEvents);
    }

    public List<DeadLetterRecord> getDeadLetterQueue() {
        return List.copyOf(deadLetterQueue);
    }

    public void reset() {
        simulateOutage.set(false);
        publishedEvents.clear();
        deadLetterQueue.clear();
    }
}
