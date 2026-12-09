package io.souza.product_validation_service.core.service;

import io.souza.product_validation_service.config.exception.ValidationException;
import io.souza.product_validation_service.core.dto.Event;
import io.souza.product_validation_service.core.dto.History;
import io.souza.product_validation_service.core.dto.OrderProducts;
import io.souza.product_validation_service.core.model.Validation;
import io.souza.product_validation_service.core.producer.KafkaProducer;
import io.souza.product_validation_service.core.repository.ProductRepository;
import io.souza.product_validation_service.core.repository.ValidationRepository;
import io.souza.product_validation_service.core.utils.JsonUtil;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

import static io.souza.product_validation_service.core.enums.ESagaStatus.*;

@Slf4j
@Service
@AllArgsConstructor
public class ProductValidationService {

    private static final String CURRENT_SOURCE = "PRODUCT_VALIDATION_SERVICE";

    private final JsonUtil jsonUtil;
    private final KafkaProducer kafkaProducer;
    private final ProductRepository productRepository;
    private final ValidationRepository validationRepository;

    public void validationExistingProducts(Event event) {
        try {
            checkCurrentValidation(event);
            createValidation(event, true);
            handleSuccess(event);

        } catch (Exception e) {
            log.error("Error trying to validate products:", e);
            handlefailCurrentNotExecuted(event, e.getMessage());
        }
        kafkaProducer.sendEvent(jsonUtil.toJson(event));
    }

    private void validateProductsInformed(Event event) {
        if (event.getPayload() == null || event.getPayload().getProducts() == null) {
            throw new ValidationException("Product list is empty");
        }
        if (event.getPayload().getId() == null || event.getPayload().getTransactionId() == null) {
            throw new ValidationException("OrderID and TransactionID must be informed");
        }
    }

    private void checkCurrentValidation(Event event) {
        validateProductsInformed(event);
        if (Boolean.TRUE.equals(validationRepository.existsByOrderIdAndTransactionId(
                event.getOrderId(), event.getTransactionId()))) {
            throw new ValidationException("There's another transactionId for this validation.");
        }
        event.getPayload().getProducts().forEach(product -> {
            validateProductInformed(product);
            validateExistingProduct(product.getProduct().getCode());
        });
    }

    private void validateProductInformed(OrderProducts product) {
        if (product.getProduct() == null || product.getProduct().getCode() == null) {
            throw new ValidationException("Product code must be informed");
        }
    }

    private void validateExistingProduct(String code) {
        if (!productRepository.existsByCode(code)) {
            throw new ValidationException("Product does not exist in the system: " + code);
        }
    }

    private void createValidation(Event event, boolean success) {
        var validation = Validation
                .builder()
                .orderId(event.getPayload().getId())
                .transactionId(event.getTransactionId())
                .success(success)
                .build();
        validationRepository.save(validation);
    }

    private void handleSuccess(Event event) {
        event.setStatus(SUCCESS);
        event.setSource(CURRENT_SOURCE);
        addHistory(event, "Products are validated successfully");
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

    private void handlefailCurrentNotExecuted(Event event, String message) {
        event.setStatus(ROLLBACK_PENDING);
        event.setSource(CURRENT_SOURCE);
        addHistory(event, "Fail to validate products: ".concat(message));
    }

    private void changeValidationToFail(Event event) {
        validationRepository.findByOrderIdAndTransactionId(
                event.getPayload().getId(), event.getTransactionId())
                .ifPresentOrElse( validation1 -> {
                    validation1.setSuccess(false);
                    validationRepository.save(validation1);
                }, () -> createValidation(event, false));
    }

    public void rollbackEvent(Event event) {
        changeValidationToFail(event);
        event.setStatus(FAIL);
        event.setSource(CURRENT_SOURCE);
        addHistory(event, "Rollback executed on product validation!");
        kafkaProducer.sendEvent(jsonUtil.toJson(event));
    }
}

