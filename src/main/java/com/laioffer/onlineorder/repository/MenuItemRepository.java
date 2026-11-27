package com.laioffer.onlineorder.repository;


import com.laioffer.onlineorder.entity.MenuItemEntity;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;

import java.math.BigDecimal;
import java.util.List;


public interface MenuItemRepository extends ListCrudRepository<MenuItemEntity, Long> {


    /** Served by the composite index (restaurant_id, id): filter and order without a sort step. */
    @Query("SELECT * FROM menu_items WHERE restaurant_id = :restaurantId ORDER BY id")
    List<MenuItemEntity> getByRestaurantId(Long restaurantId);


    /**
     * Conditional atomic decrement. The row is changed only if enough stock is left, so two checkouts
     * can never both take the last unit. Returns false when the stock is insufficient.
     */
    @Modifying
    @Query("UPDATE menu_items SET stock = stock - :quantity WHERE id = :menuItemId AND stock >= :quantity")
    boolean decrementStock(long menuItemId, int quantity);


    @Modifying
    @Query("UPDATE menu_items SET price = :price WHERE id = :menuItemId")
    boolean updatePrice(long menuItemId, BigDecimal price);


    @Modifying
    @Query("UPDATE menu_items SET stock = :stock WHERE id = :menuItemId")
    boolean updateStock(long menuItemId, int stock);
}
