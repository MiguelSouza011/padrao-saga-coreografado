package io.souza.order_service.core.service;

import io.souza.order_service.core.document.Event;
import io.souza.order_service.core.document.Order;
import io.souza.order_service.core.dto.OrderRequest;
import io.souza.order_service.core.producer.SagaProducer;
import io.souza.order_service.core.repository.OrderRepository;
import io.souza.order_service.core.utils.JsonUtil;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@AllArgsConstructor
public class OrderService {

    private static final String TRANSACTION_ID_PATTERN = "%s-%s";

    private final OrderRepository repository;

    private final JsonUtil jsonUtil;

    private final SagaProducer sagaProducer;

    private final EventService eventService;



    public Order createOrder(OrderRequest orderRequest) {
        var order = Order
                .builder()
                .products(orderRequest.getProducts())
                .createdAt(LocalDateTime.now())
                .transactionId(
                        String.format(TRANSACTION_ID_PATTERN, Instant.now().toEpochMilli(), UUID.randomUUID()))
                .build();
        repository.save(order);
        sagaProducer.sendEvent(jsonUtil.toJson(createPayload(order)));
        return order;
    }

    private Event createPayload(Order order) {
        var event = Event
                .builder()
                .orderId(order.getId())
                .transactionId(order.getTransactionId())
                .payload(order)
                .createdAt(LocalDateTime.now())
                .build();
        eventService.save(event);
        return event;
    }
}
