package io.souza.orchestrator_service.core.service;

import io.souza.orchestrator_service.core.dto.Event;
import io.souza.orchestrator_service.core.dto.History;
import io.souza.orchestrator_service.core.enuns.ETopics;
import io.souza.orchestrator_service.core.producer.SagaOrchestratorProducer;
import io.souza.orchestrator_service.core.saga.SagaExecutionController;
import io.souza.orchestrator_service.core.utils.JsonUtil;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

import static io.souza.orchestrator_service.core.enuns.EEventSource.ORCHESTRATOR;
import static io.souza.orchestrator_service.core.enuns.ESagaStatus.FAIL;
import static io.souza.orchestrator_service.core.enuns.ESagaStatus.SUCCESS;
import static io.souza.orchestrator_service.core.enuns.ETopics.NOTIFY_ENDING;

@AllArgsConstructor
@Service
@Slf4j
public class OrchestratorService {

    private final SagaOrchestratorProducer sagaOrchestratorProducer;
    private final JsonUtil jsonUtil;
    private final SagaExecutionController sagaExecutionController;

    public void startSaga(Event event) {
        event.setSource(ORCHESTRATOR);
        event.setStatus(SUCCESS);
        var topic = getTopic(event);
        log.info("Saga started");
        addHistory(event, "Starting saga");
        sendToProducerWithTopic(event, topic);
    }

    public void finishSagaSuccess(Event event) {
        event.setSource(ORCHESTRATOR);
        event.setStatus(SUCCESS);
        log.info("Saga finished successfully for event {}", event.getId());
        addHistory(event, "Saga finished successfully");
        notifyFinishedSaga(event);
    }

    public void finishSagaFail(Event event) {
        event.setSource(ORCHESTRATOR);
        event.setStatus(FAIL);
        log.info("Saga failed for event {}", event.getId());
        addHistory(event, "Saga failed");
        notifyFinishedSaga(event);
    }

    public void continueSaga(Event event) {
        var topic = getTopic(event);
        log.info("Saga continuing for event {}", event.getId());
        sendToProducerWithTopic(event, topic);
    }

    private void sendToProducerWithTopic(Event event, ETopics topic) {
        sagaOrchestratorProducer.sendEvent(jsonUtil.toJson(event), topic.getTopic());
    }

    private ETopics getTopic(Event event) {
        return sagaExecutionController.getNextTopic(event);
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

    private void notifyFinishedSaga(Event event) {
        sendToProducerWithTopic(event, NOTIFY_ENDING);
    }
}
