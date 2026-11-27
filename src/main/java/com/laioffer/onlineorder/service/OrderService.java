package com.laioffer.onlineorder.service;


import com.laioffer.onlineorder.entity.OrderEntity;
import com.laioffer.onlineorder.entity.OrderLineEntity;
import com.laioffer.onlineorder.model.OrderDto;
import com.laioffer.onlineorder.model.OrderLineDto;
import com.laioffer.onlineorder.repository.OrderLineRepository;
import com.laioffer.onlineorder.repository.OrderRepository;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;


@Service
public class OrderService {


    static final int RECENT_ORDER_LIMIT = 20;


    private final OrderRepository orderRepository;
    private final OrderLineRepository orderLineRepository;


    public OrderService(OrderRepository orderRepository, OrderLineRepository orderLineRepository) {
        this.orderRepository = orderRepository;
        this.orderLineRepository = orderLineRepository;
    }


    /** Two queries: the latest orders, then all their lines in one IN (...) query. */
    public List<OrderDto> getRecentOrders(long customerId) {
        List<OrderEntity> orders = orderRepository.findRecentByCustomerId(customerId, RECENT_ORDER_LIMIT);
        if (orders.isEmpty()) {
            return List.of();
        }
        Map<Long, List<OrderLineDto>> linesByOrder = orderLineRepository
                .findAllByOrderIdIn(orders.stream().map(OrderEntity::id).toList())
                .stream()
                .sorted(Comparator.comparing(OrderLineEntity::id))
                .collect(Collectors.groupingBy(OrderLineEntity::orderId,
                        Collectors.mapping(OrderLineDto::new, Collectors.toList())));
        return orders.stream()
                .map(order -> new OrderDto(order, linesByOrder.getOrDefault(order.id(), List.of())))
                .toList();
    }


    public OrderDto toDto(OrderEntity order) {
        List<OrderLineDto> lines = orderLineRepository.findAllByOrderIdIn(List.of(order.id())).stream()
                .sorted(Comparator.comparing(OrderLineEntity::id))
                .map(OrderLineDto::new)
                .toList();
        return new OrderDto(order, lines);
    }
}
