package io.souza.inventory_service.core.service;

import io.souza.inventory_service.config.exception.ValidationException;
import io.souza.inventory_service.core.dtos.Event;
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

        } catch (Exception e) {
            log.error("Error trying to update inventory:", e);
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

    private Inventory findInventoryByProductCode(String productCode) {
        return inventoryRepository
                .findByProductCode(productCode)
                .orElseThrow(() -> new ValidationException("Product not found in inventory."));
    }
}
