package io.souza.order_service.core.service;

import io.souza.order_service.core.document.Event;
import io.souza.order_service.core.repository.EventRepository;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
public class EventService {

    private final EventRepository repository;

    public Event save(Event event) {
        return repository.save(event);
    }
}
