package io.souza.order_service.core.service;

import io.souza.order_service.config.exception.ValidationException;
import io.souza.order_service.core.document.Event;
import io.souza.order_service.core.document.History;
import io.souza.order_service.core.document.Order;
import io.souza.order_service.core.dto.EventFilters;
import io.souza.order_service.core.repository.EventRepository;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

import static io.souza.order_service.core.enums.ESagaStatus.SUCCESS;
import static org.apache.logging.log4j.ThreadContext.isEmpty;

@Slf4j
@Service
@AllArgsConstructor
public class EventService {

    private static final String CURRENT_SERVICE = "ORDER-SERVICE";

    private final EventRepository repository;

    public void notifyEndingEvent(Event event) {
        event.setSource(CURRENT_SERVICE);
        event.setOrderId(event.getPayload().getId());
        event.setCreatedAt(LocalDateTime.now());
        setEndingHistory(event);
        save(event);
        log.info("Order {} with saga notified! TransactionId: {}", event.getOrderId(), event.getTransactionId());
    }

    private void setEndingHistory(Event event) {
        if (event.getStatus().equals(SUCCESS)) {
            log.info("Saga finished successfully for event: {}", event.getId());
            addHistory(event, "Saga finished successfully!");
        } else {
            log.info("Saga finished with errors for event: {}", event.getId());
            addHistory(event, "Saga finished with errors!");
        }
    }

    public List<Event> findAll() {
        return repository.findAllByOrderByCreatedAtDesc();
    }

    public Event findByFilters(EventFilters filters) {
        validateEmptyFilters(filters);

        if(filters.getOrderId() != null) {
            return findByOrderId(filters.getOrderId());
        } else {
            return findByTransactionId(filters.getTransactionId());

        }
    }

    private Event findByOrderId(String orderId) {
        return repository.findTop1ByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow( () -> new ValidationException("Event not found for orderId: " + orderId));
    }

    private Event findByTransactionId(String transactionId) {
        return repository.findTop1ByTransactionIdOrderByCreatedAtDesc(transactionId)
                .orElseThrow( () -> new ValidationException("Event not found for transactionId: " + transactionId));
    }

    public Event save(Event event) {
        return repository.save(event);
    }

    private void validateEmptyFilters(EventFilters event) {
        if (event.getOrderId() == null && event.getTransactionId() == null) {
            throw new ValidationException("OrderID or TransactionID must be informed");
        }
    }

    public Event createEvent(Order order) {
        var event = Event
                .builder()
                .source(CURRENT_SERVICE)
                .status(SUCCESS)
                .orderId(order.getId())
                .transactionId(order.getTransactionId())
                .payload(order)
                .createdAt(LocalDateTime.now())
                .build();
        addHistory(event, "Saga started!");
        save(event);
        return event;
    }

    private void addHistory(Event event, String message) {
        var history = History
                .builder()
                .source(event.getSource())
                .status(event.getStatus())
                .message(message)
                .createdAt(LocalDateTime.now())
                .build();
        event.addToHistory(history);
    }
}
