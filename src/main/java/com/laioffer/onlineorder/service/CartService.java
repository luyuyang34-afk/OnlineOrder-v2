package com.laioffer.onlineorder.service;


import com.laioffer.onlineorder.config.CacheConfig;
import com.laioffer.onlineorder.entity.CartEntity;
import com.laioffer.onlineorder.entity.MenuItemEntity;
import com.laioffer.onlineorder.entity.OrderItemEntity;
import com.laioffer.onlineorder.exception.InsufficientStockException;
import com.laioffer.onlineorder.exception.NotFoundException;
import com.laioffer.onlineorder.model.CartDto;
import com.laioffer.onlineorder.model.OrderItemDto;
import com.laioffer.onlineorder.repository.CartRepository;
import com.laioffer.onlineorder.repository.MenuItemRepository;
import com.laioffer.onlineorder.repository.OrderItemRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;


@Service
public class CartService {


    static final int MAX_QUANTITY_PER_ITEM = 99;


    private final CartRepository cartRepository;
    private final MenuItemRepository menuItemRepository;
    private final OrderItemRepository orderItemRepository;


    public CartService(
            CartRepository cartRepository,
            MenuItemRepository menuItemRepository,
            OrderItemRepository orderItemRepository) {
        this.cartRepository = cartRepository;
        this.menuItemRepository = menuItemRepository;
        this.orderItemRepository = orderItemRepository;
    }


    /** Adds one serving. Stock is checked here for fast feedback; checkout enforces it atomically. */
    @CacheEvict(cacheNames = CacheConfig.CART, key = "#customerId")
    @Transactional
    public void addMenuItemToCart(long customerId, long menuItemId) {
        CartEntity cart = lockCart(customerId);
        MenuItemEntity menuItem = menuItemRepository.findById(menuItemId)
                .orElseThrow(() -> new NotFoundException("Menu item " + menuItemId + " does not exist."));
        OrderItemEntity orderItem = orderItemRepository.findByCartIdAndMenuItemId(cart.id(), menuItem.id());


        Long orderItemId;
        int quantity;


        if (orderItem == null) {
            orderItemId = null;
            quantity = 1;
        } else {
            orderItemId = orderItem.id();
            quantity = Math.min(orderItem.quantity() + 1, MAX_QUANTITY_PER_ITEM);
        }
        requireStock(menuItem, quantity);
        OrderItemEntity newOrderItem = new OrderItemEntity(orderItemId, menuItemId, cart.id(), menuItem.price(), quantity);
        orderItemRepository.save(newOrderItem);
        cartRepository.recalculateTotalPrice(cart.id());
    }


    /** Sets the quantity of a dish that is already in the cart. 0 removes it. */
    @CacheEvict(cacheNames = CacheConfig.CART, key = "#customerId")
    @Transactional
    public void updateItemQuantity(long customerId, long menuItemId, int quantity) {
        CartEntity cart = lockCart(customerId);
        OrderItemEntity orderItem = orderItemRepository.findByCartIdAndMenuItemId(cart.id(), menuItemId);
        if (orderItem == null) {
            throw new NotFoundException("Menu item " + menuItemId + " is not in your cart.");
        }
        if (quantity == 0) {
            orderItemRepository.deleteById(orderItem.id());
        } else {
            if (quantity > orderItem.quantity()) {
                MenuItemEntity menuItem = menuItemRepository.findById(menuItemId)
                        .orElseThrow(() -> new NotFoundException("Menu item " + menuItemId + " does not exist."));
                requireStock(menuItem, quantity);
            }
            orderItemRepository.save(new OrderItemEntity(
                    orderItem.id(), menuItemId, cart.id(), orderItem.price(), quantity));
        }
        cartRepository.recalculateTotalPrice(cart.id());
    }


    @Cacheable(cacheNames = CacheConfig.CART, key = "#customerId")
    public CartDto getCart(Long customerId) {
        CartEntity cart = cartRepository.getByCustomerId(customerId);
        List<OrderItemEntity> orderItems = orderItemRepository.getAllByCartId(cart.id());
        List<OrderItemDto> orderItemDtos = getOrderItemDtos(orderItems);
        return new CartDto(cart, orderItemDtos);
    }


    @CacheEvict(cacheNames = CacheConfig.CART, key = "#customerId")
    @Transactional
    public void clearCart(Long customerId) {
        CartEntity cartEntity = lockCart(customerId);
        orderItemRepository.deleteByCartId(cartEntity.id());
        cartRepository.updateTotalPrice(cartEntity.id(), BigDecimal.ZERO);
    }


    private CartEntity lockCart(long customerId) {
        return cartRepository.lockByCustomerId(customerId)
                .orElseThrow(() -> new NotFoundException("Cart not found."));
    }


    private static void requireStock(MenuItemEntity menuItem, int quantity) {
        if (menuItem.stock() < quantity) {
            throw new InsufficientStockException(menuItem.id(), menuItem.name(), menuItem.stock());
        }
    }


    /** One batched lookup for all dishes in the cart (was one query per line). */
    private List<OrderItemDto> getOrderItemDtos(List<OrderItemEntity> orderItems) {
        if (orderItems.isEmpty()) {
            return List.of();
        }
        List<Long> menuItemIds = orderItems.stream().map(OrderItemEntity::menuItemId).toList();
        Map<Long, MenuItemEntity> menuItems = menuItemRepository.findAllById(menuItemIds).stream()
                .collect(Collectors.toMap(MenuItemEntity::id, Function.identity()));
        List<OrderItemDto> orderItemDtos = new ArrayList<>();
        for (OrderItemEntity orderItem : orderItems) {
            orderItemDtos.add(new OrderItemDto(orderItem, menuItems.get(orderItem.menuItemId())));
        }
        return orderItemDtos;
    }
}
