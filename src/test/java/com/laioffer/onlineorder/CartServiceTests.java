package com.laioffer.onlineorder;


import com.laioffer.onlineorder.entity.CartEntity;
import com.laioffer.onlineorder.entity.MenuItemEntity;
import com.laioffer.onlineorder.entity.OrderItemEntity;
import com.laioffer.onlineorder.exception.InsufficientStockException;
import com.laioffer.onlineorder.exception.NotFoundException;
import com.laioffer.onlineorder.model.CartDto;
import com.laioffer.onlineorder.repository.CartRepository;
import com.laioffer.onlineorder.repository.MenuItemRepository;
import com.laioffer.onlineorder.repository.OrderItemRepository;
import com.laioffer.onlineorder.service.CartService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;


import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;


@ExtendWith(MockitoExtension.class)
public class CartServiceTests {


    @Mock
    private CartRepository cartRepository;


    @Mock
    private MenuItemRepository menuItemRepository;


    @Mock
    private OrderItemRepository orderItemRepository;


    private CartService cartService;


    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }


    @BeforeEach
    void setup() {
        cartService = new CartService(cartRepository, menuItemRepository, orderItemRepository);
    }


    @Test
    void addMenuItemToCart_whenOrderNotExist_shouldCreateOneOrderItem() {
        // Mock data
        long customerId = 1L;
        long menuItemId = 2L;
        long cartId = 3L;
        CartEntity cartEntity = new CartEntity(cartId, customerId, BigDecimal.ZERO);
        MenuItemEntity menuItem = new MenuItemEntity(menuItemId, 1L, "Name", "", money("10.00"), "", 5);


        // Mock repository method calls
        Mockito.when(cartRepository.lockByCustomerId(customerId)).thenReturn(Optional.of(cartEntity));
        Mockito.when(menuItemRepository.findById(menuItemId)).thenReturn(Optional.of(menuItem));
        Mockito.when(orderItemRepository.findByCartIdAndMenuItemId(cartId, menuItemId)).thenReturn(null);


        // Perform the method under test
        cartService.addMenuItemToCart(customerId, menuItemId);


        // Verify the repository method calls
        OrderItemEntity newOrderItem = new OrderItemEntity(null, menuItemId, cartId, money("10.00"), 1);
        Mockito.verify(orderItemRepository).save(newOrderItem);
        Mockito.verify(cartRepository).recalculateTotalPrice(cartId);
    }


    @Test
    void addMenuItemToCart_whenOrderAlreadyExist_shouldUpdateOrderItem() {
        // Mock data
        long customerId = 1L;
        long menuItemId = 2L;
        long cartId = 3L;
        long orderItemId = 4L;
        CartEntity cartEntity = new CartEntity(cartId, customerId, money("10.00"));
        MenuItemEntity menuItem = new MenuItemEntity(menuItemId, 1L, "Name", "", money("10.00"), "", 5);
        OrderItemEntity orderItemEntity = new OrderItemEntity(orderItemId, menuItemId, cartId, money("10.00"), 1);


        // Mock repository method calls
        Mockito.when(cartRepository.lockByCustomerId(customerId)).thenReturn(Optional.of(cartEntity));
        Mockito.when(menuItemRepository.findById(menuItemId)).thenReturn(Optional.of(menuItem));
        Mockito.when(orderItemRepository.findByCartIdAndMenuItemId(cartId, menuItemId)).thenReturn(orderItemEntity);


        // Perform the method under test
        cartService.addMenuItemToCart(customerId, menuItemId);


        // Verify the repository method calls
        OrderItemEntity newOrderItem = new OrderItemEntity(orderItemId, menuItemId, cartId, money("10.00"), 2);
        Mockito.verify(orderItemRepository).save(newOrderItem);
        Mockito.verify(cartRepository).recalculateTotalPrice(cartId);
    }


    @Test
    void addMenuItemToCart_whenMenuItemMissing_shouldThrowNotFound() {
        Mockito.when(cartRepository.lockByCustomerId(1L)).thenReturn(Optional.of(new CartEntity(3L, 1L, BigDecimal.ZERO)));
        Mockito.when(menuItemRepository.findById(2L)).thenReturn(Optional.empty());

        Assertions.assertThrows(NotFoundException.class, () -> cartService.addMenuItemToCart(1L, 2L));
        Mockito.verify(orderItemRepository, Mockito.never()).save(Mockito.any());
    }


    @Test
    void addMenuItemToCart_whenSoldOut_shouldThrowAndNotSave() {
        Mockito.when(cartRepository.lockByCustomerId(1L)).thenReturn(Optional.of(new CartEntity(3L, 1L, BigDecimal.ZERO)));
        Mockito.when(menuItemRepository.findById(2L))
                .thenReturn(Optional.of(new MenuItemEntity(2L, 1L, "Pie", "", money("3.00"), "", 0)));

        InsufficientStockException ex = Assertions.assertThrows(InsufficientStockException.class,
                () -> cartService.addMenuItemToCart(1L, 2L));
        Assertions.assertEquals("Pie is sold out.", ex.getMessage());
        Mockito.verify(orderItemRepository, Mockito.never()).save(Mockito.any());
    }


    @Test
    void updateItemQuantity_toZero_shouldDeleteLine() {
        Mockito.when(cartRepository.lockByCustomerId(1L)).thenReturn(Optional.of(new CartEntity(3L, 1L, money("6.00"))));
        Mockito.when(orderItemRepository.findByCartIdAndMenuItemId(3L, 2L))
                .thenReturn(new OrderItemEntity(9L, 2L, 3L, money("3.00"), 2));

        cartService.updateItemQuantity(1L, 2L, 0);

        Mockito.verify(orderItemRepository).deleteById(9L);
        Mockito.verify(cartRepository).recalculateTotalPrice(3L);
    }


    @Test
    void getCart_shouldReturnCartDto_withOneBatchedMenuLookup() {
        // Mock data
        long customerId = 1L;
        long cartId = 3L;
        CartEntity cartEntity = new CartEntity(cartId, customerId, money("21.00"));
        List<OrderItemEntity> orderItems = List.of(
                new OrderItemEntity(1L, 1L, cartId, money("1.00"), 1),
                new OrderItemEntity(2L, 2L, cartId, money("10.00"), 2)
        );
        List<MenuItemEntity> menuItems = List.of(
                new MenuItemEntity(1L, 1L, "Name1", "", money("1.00"), "", 5),
                new MenuItemEntity(2L, 1L, "Name2", "", money("10.00"), "", 5)
        );


        // Mock repository method calls
        Mockito.when(cartRepository.getByCustomerId(customerId)).thenReturn(cartEntity);
        Mockito.when(orderItemRepository.getAllByCartId(cartEntity.id())).thenReturn(orderItems);
        Mockito.when(menuItemRepository.findAllById(List.of(1L, 2L))).thenReturn(menuItems);


        // Perform the method under test
        CartDto cartDto = cartService.getCart(customerId);


        // Verify the expected CartDto properties
        Assertions.assertEquals(cartId, cartDto.id());
        Assertions.assertEquals(cartEntity.totalPrice(), cartDto.totalPrice());
        Assertions.assertEquals(orderItems.size(), cartDto.orderItems().size());
        Assertions.assertEquals("Name2", cartDto.orderItems().get(1).menuItemName());
        Mockito.verify(menuItemRepository, Mockito.never()).findById(Mockito.anyLong());
    }


    @Test
    void clearCart_shouldRemoveAllItemsAndResetTotalPrice() {
        // Mock data
        long customerId = 1L;
        long cartId = 2L;
        CartEntity cartEntity = new CartEntity(cartId, customerId, money("21.00"));


        // Mock repository method calls
        Mockito.when(cartRepository.lockByCustomerId(customerId)).thenReturn(Optional.of(cartEntity));


        // Perform the method under test
        cartService.clearCart(customerId);


        // Verify the repository method calls
        Mockito.verify(orderItemRepository).deleteByCartId(cartId);
        Mockito.verify(cartRepository).updateTotalPrice(cartId, BigDecimal.ZERO);
    }
}
