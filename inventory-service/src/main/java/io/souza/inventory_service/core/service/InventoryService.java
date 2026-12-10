package io.souza.inventory_service.core.service;

import io.souza.inventory_service.config.exception.ValidationException;
import io.souza.inventory_service.core.dtos.Event;
import io.souza.inventory_service.core.dtos.History;
import io.souza.inventory_service.core.dtos.Order;
import io.souza.inventory_service.core.dtos.OrderProducts;
import io.souza.inventory_service.core.model.Inventory;
import io.souza.inventory_service.core.model.OrderInventory;
import io.souza.inventory_service.core.producer.KafkaProducer;
import io.souza.inventory_service.core.repository.InventoryRepository;
import io.souza.inventory_service.core.repository.OrderInventoryRepository;
import io.souza.inventory_service.core.utils.JsonUtil;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

import static io.souza.inventory_service.core.enums.ESagaStatus.*;

@Slf4j
@Service
@AllArgsConstructor
public class InventoryService {

    private static final String CURRENT_SOURCE = "INVENTORY_SERVICE";

    private final JsonUtil jsonUtil;
    private final KafkaProducer kafkaProducer;
    private final InventoryRepository inventoryRepository;
    private final OrderInventoryRepository orderInventoryRepository;

    public void updateInventory(Event event) {
        try {
            checkCurrentValidation(event);
            createOrderInventory(event);
            updateInventory(event.getPayload());
            handleSuccess(event);
        } catch (Exception e) {
            log.error("Error trying to update inventory:", e);
            handlefailCurrentNotExecuted(event, e.getMessage());
        }
        kafkaProducer.sendEvent(jsonUtil.toJson(event));
    }

    private void checkCurrentValidation(Event event) {
        if (Boolean.TRUE.equals(orderInventoryRepository.existsByOrderIdAndTransactionId(
                event.getOrderId(), event.getTransactionId()))) {
            throw new ValidationException("There's another transactionId for this validation.");
        }
    }

    private void createOrderInventory(Event event) {
        event
                .getPayload()
                .getProducts()
                .forEach(products -> {
                    var inventory = findInventoryByProductCode(products.getProduct().getCode());
                    var orderInventory = createOrderInventory(event, products, inventory);
                    orderInventoryRepository.save(orderInventory);
                });
    }

    private OrderInventory createOrderInventory(Event event, OrderProducts products, Inventory inventory) {
        return OrderInventory
                .builder()
                .inventory(inventory)
                .oldQuantity(inventory.getAvailable())
                .orderQuantity(products.getQuantity())
                .newQuantity(inventory.getAvailable() - products.getQuantity())
                .orderId(event.getPayload().getId())
                .transactionId(event.getTransactionId())
                .build();
    }

    private void updateInventory(Order order) {
        order
                .getProducts()
                .forEach(products -> {
            var inventory = findInventoryByProductCode(products.getProduct().getCode());
            checkInventory(inventory.getAvailable(), products.getQuantity());
            inventory.setAvailable(inventory.getAvailable() - products.getQuantity());
            inventoryRepository.save(inventory);
        });
    }

    private void checkInventory(int available, int orderQuantity) {
        if (available < orderQuantity) {
            throw new ValidationException("Product is out of stock!");
        }

    }


    private void handleSuccess(Event event) {
        event.setStatus(SUCCESS);
        event.setSource(CURRENT_SOURCE);
        addHistory(event, "Inventory update successfully");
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
        addHistory(event, "Fail to update inventory : ".concat(message));
    }

    public void rollbackInventory(Event event) {
        event.setStatus(FAIL);
        event.setSource(CURRENT_SOURCE);
        try{
            returnInventoryToPreviousValues(event);
            addHistory(event, "Rollback executed for inventory!");
        } catch (Exception e) {
            addHistory(event, "Rollback not executed for inventory: ".concat(e.getMessage()));
        }
        kafkaProducer.sendEvent(jsonUtil.toJson(event));
    }

    private void returnInventoryToPreviousValues(Event event) {
            orderInventoryRepository
                    .findByOrderIdAndTransactionId(event.getPayload().getId(), event.getTransactionId())
                    .forEach(orderInventory -> {
                        var inventory = orderInventory.getInventory();
                        inventory.setAvailable(orderInventory.getOldQuantity());
                        inventoryRepository.save(inventory);
                        log.info("Restored inventory for order {} from {} to {}",
                                event.getPayload().getId(),
                                orderInventory.getNewQuantity(),
                                inventory.getAvailable());
                    });
    }

    private Inventory findInventoryByProductCode(String productCode) {
        return inventoryRepository
                .findByProductCode(productCode)
                .orElseThrow(() -> new ValidationException("Product not found in inventory."));
    }
}
