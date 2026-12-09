package io.souza.order_service.core.service;

import io.souza.order_service.config.exception.ValidationException;
import io.souza.order_service.core.document.Event;
import io.souza.order_service.core.dto.EventFilters;
import io.souza.order_service.core.repository.EventRepository;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

import static org.apache.logging.log4j.ThreadContext.isEmpty;

@Slf4j
@Service
@AllArgsConstructor
public class EventService {

    private final EventRepository repository;

    public void notifyEndingEvent(Event event) {
        event.setOrderId(event.getOrderId());
        event.setCreatedAt(LocalDateTime.now());
        save(event);
        log.info("Order {} with saga notified! TransactionId: {}", event.getOrderId(), event.getTransactionId());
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
}
