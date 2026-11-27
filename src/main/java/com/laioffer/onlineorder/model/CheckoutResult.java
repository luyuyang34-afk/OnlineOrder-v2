package com.laioffer.onlineorder.model;


/**
 * @param order   the order for this idempotency key
 * @param created true if this request placed the order; false if it replayed an earlier request with the same key
 */
public record CheckoutResult(OrderDto order, boolean created) {
}
