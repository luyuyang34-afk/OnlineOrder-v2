package com.laioffer.onlineorder.service;


import com.laioffer.onlineorder.config.CacheConfig;
import com.laioffer.onlineorder.entity.CartEntity;
import com.laioffer.onlineorder.entity.MenuItemEntity;
import com.laioffer.onlineorder.entity.OrderEntity;
import com.laioffer.onlineorder.entity.OrderItemEntity;
import com.laioffer.onlineorder.entity.OrderLineEntity;
import com.laioffer.onlineorder.exception.EmptyCartException;
import com.laioffer.onlineorder.exception.InsufficientStockException;
import com.laioffer.onlineorder.exception.NotFoundException;
import com.laioffer.onlineorder.model.CheckoutResult;
import com.laioffer.onlineorder.model.OrderDto;
import com.laioffer.onlineorder.model.OrderLineDto;
import com.laioffer.onlineorder.repository.CartRepository;
import com.laioffer.onlineorder.repository.MenuItemRepository;
import com.laioffer.onlineorder.repository.OrderItemRepository;
import com.laioffer.onlineorder.repository.OrderLineRepository;
import com.laioffer.onlineorder.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;


/**
 * Turns a cart into an order in ONE database transaction:
 * <ol>
 *   <li>Claim the idempotency key (INSERT ... ON CONFLICT DO NOTHING). If it was already used,
 *       return the original order: a retried request never creates a second order.</li>
 *   <li>Lock the cart row (SELECT ... FOR UPDATE) so cart edits cannot interleave.</li>
 *   <li>For each line, in menu_item_id order (same lock order in every transaction, so no deadlocks):
 *       {@code UPDATE menu_items SET stock = stock - q WHERE id = ? AND stock >= q}.
 *       0 rows updated means not enough stock: throw, and the whole transaction rolls back.</li>
 *   <li>Write order lines (name/price snapshot), set the order total, empty the cart.</li>
 * </ol>
 * Any exception rolls everything back, including the claimed key, so the client can fix the cart and retry.
 */
@Service
public class CheckoutService {


    private static final Logger logger = LoggerFactory.getLogger(CheckoutService.class);


    private final CartRepository cartRepository;
    private final MenuItemRepository menuItemRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderRepository orderRepository;
    private final OrderLineRepository orderLineRepository;
    private final OrderService orderService;
    private final MenuCacheInvalidator menuCacheInvalidator;


    public CheckoutService(
            CartRepository cartRepository,
            MenuItemRepository menuItemRepository,
            OrderItemRepository orderItemRepository,
            OrderRepository orderRepository,
            OrderLineRepository orderLineRepository,
            OrderService orderService,
            MenuCacheInvalidator menuCacheInvalidator) {
        this.cartRepository = cartRepository;
        this.menuItemRepository = menuItemRepository;
        this.orderItemRepository = orderItemRepository;
        this.orderRepository = orderRepository;
        this.orderLineRepository = orderLineRepository;
        this.orderService = orderService;
        this.menuCacheInvalidator = menuCacheInvalidator;
    }


    @CacheEvict(cacheNames = CacheConfig.CART, key = "#customerId")
    @Transactional
    public CheckoutResult checkout(long customerId, String idempotencyKey) {
        boolean claimed = orderRepository.tryCreate(customerId, idempotencyKey);
        OrderEntity order = orderRepository.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey)
                .orElseThrow(() -> new IllegalStateException("Order row missing after claim"));
        if (!claimed) {
            logger.info("Checkout replayed: customer={} order={}", customerId, order.id());
            return new CheckoutResult(orderService.toDto(order), false);
        }


        CartEntity cart = cartRepository.lockByCustomerId(customerId)
                .orElseThrow(() -> new NotFoundException("Cart not found."));
        List<OrderItemEntity> cartLines = new ArrayList<>(orderItemRepository.getAllByCartId(cart.id()));
        if (cartLines.isEmpty()) {
            throw new EmptyCartException();
        }
        cartLines.sort(Comparator.comparing(OrderItemEntity::menuItemId));


        Map<Long, MenuItemEntity> menuItems = menuItemRepository
                .findAllById(cartLines.stream().map(OrderItemEntity::menuItemId).toList())
                .stream()
                .collect(Collectors.toMap(MenuItemEntity::id, Function.identity()));


        List<OrderLineEntity> orderLines = new ArrayList<>();
        Set<Long> restaurantIds = new LinkedHashSet<>();
        BigDecimal total = BigDecimal.ZERO;
        for (OrderItemEntity line : cartLines) {
            MenuItemEntity menuItem = menuItems.get(line.menuItemId());
            if (!menuItemRepository.decrementStock(line.menuItemId(), line.quantity())) {
                int available = menuItemRepository.findById(line.menuItemId()).map(MenuItemEntity::stock).orElse(0);
                throw new InsufficientStockException(menuItem.id(), menuItem.name(), available);
            }
            orderLines.add(new OrderLineEntity(null, order.id(), menuItem.id(), menuItem.restaurantId(),
                    menuItem.name(), line.price(), line.quantity()));
            restaurantIds.add(menuItem.restaurantId());
            total = total.add(line.price().multiply(BigDecimal.valueOf(line.quantity())));
        }


        orderLineRepository.saveAll(orderLines);
        orderRepository.updateTotalPrice(order.id(), total);
        orderItemRepository.deleteByCartId(cart.id());
        cartRepository.updateTotalPrice(cart.id(), BigDecimal.ZERO);
        // Stock changed, so cached menus for these restaurants are stale (evicted after commit).
        menuCacheInvalidator.evictRestaurants(restaurantIds);


        logger.info("Order placed: customer={} order={} lines={} total={}", customerId, order.id(), orderLines.size(), total);
        List<OrderLineDto> lineDtos = orderLines.stream().map(OrderLineDto::new).toList();
        return new CheckoutResult(
                new OrderDto(order.id(), total, order.status(), order.createdAt(), lineDtos),
                true);
    }
}
