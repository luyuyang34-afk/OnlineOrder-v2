package com.laioffer.onlineorder.repository;


import com.laioffer.onlineorder.entity.OrderEntity;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;


public interface OrderRepository extends ListCrudRepository<OrderEntity, Long> {


    /**
     * Claims an idempotency key. Returns true if this call inserted the order row, false if an order with the
     * same (customer, key) already exists. A concurrent request with the same key blocks on the unique index
     * until the first transaction commits or rolls back.
     */
    @Modifying
    @Query("""
            INSERT INTO orders (customer_id, idempotency_key)
            VALUES (:customerId, :idempotencyKey)
            ON CONFLICT (customer_id, idempotency_key) DO NOTHING
            """)
    boolean tryCreate(long customerId, String idempotencyKey);


    Optional<OrderEntity> findByCustomerIdAndIdempotencyKey(Long customerId, String idempotencyKey);


    @Modifying
    @Query("UPDATE orders SET total_price = :totalPrice WHERE id = :orderId")
    void updateTotalPrice(long orderId, BigDecimal totalPrice);


    /** Served by the index (customer_id, created_at DESC). */
    @Query("SELECT * FROM orders WHERE customer_id = :customerId ORDER BY created_at DESC, id DESC LIMIT :limit")
    List<OrderEntity> findRecentByCustomerId(long customerId, int limit);
}
