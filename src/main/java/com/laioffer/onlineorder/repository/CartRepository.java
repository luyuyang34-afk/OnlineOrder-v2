package com.laioffer.onlineorder.repository;


import com.laioffer.onlineorder.entity.CartEntity;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;

import java.math.BigDecimal;
import java.util.Optional;


public interface CartRepository extends ListCrudRepository<CartEntity, Long> {


    CartEntity getByCustomerId(Long customerId);


    /**
     * Row-locks the customer's cart until the transaction ends. Every cart write (add, change quantity,
     * checkout) takes this lock first, so two requests for the same cart run one after another.
     */
    @Query("SELECT * FROM carts WHERE customer_id = :customerId FOR UPDATE")
    Optional<CartEntity> lockByCustomerId(Long customerId);


    @Modifying
    @Query("UPDATE carts SET total_price = :totalPrice WHERE id = :cartId")
    void updateTotalPrice(Long cartId, BigDecimal totalPrice);


    /** Recomputes the total from the cart lines instead of adding to a value read earlier (no lost updates). */
    @Modifying
    @Query("""
            UPDATE carts
            SET total_price = (SELECT COALESCE(SUM(price * quantity), 0) FROM order_items WHERE cart_id = :cartId)
            WHERE id = :cartId
            """)
    void recalculateTotalPrice(Long cartId);
}
