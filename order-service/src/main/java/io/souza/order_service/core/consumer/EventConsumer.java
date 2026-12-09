package io.souza.order_service.core.consumer;

import io.souza.order_service.core.service.EventService;
import io.souza.order_service.core.utils.JsonUtil;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@AllArgsConstructor
public class EventConsumer {

    private final JsonUtil jsonUtil;
    private final EventService eventService;

    @KafkaListener(
            groupId = "${spring.kafka.consumer.group-id}",
            topics = "${spring.kafka.topic.notify-ending}"
    )
    public void consumeNotifyEndingEvent(String payload) {
        log.info("Received ending notification event {} from notify-ending topic", payload);
        var event = jsonUtil.toEvent(payload);
        log.info(event.toString());
        eventService.notifyEndingEvent(event);
    }
}
