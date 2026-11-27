package com.laioffer.onlineorder;


import com.laioffer.onlineorder.entity.CartEntity;
import com.laioffer.onlineorder.entity.MenuItemEntity;
import com.laioffer.onlineorder.entity.OrderEntity;
import com.laioffer.onlineorder.entity.OrderItemEntity;
import com.laioffer.onlineorder.entity.OrderLineEntity;
import com.laioffer.onlineorder.exception.EmptyCartException;
import com.laioffer.onlineorder.exception.InsufficientStockException;
import com.laioffer.onlineorder.model.CheckoutResult;
import com.laioffer.onlineorder.model.OrderDto;
import com.laioffer.onlineorder.repository.CartRepository;
import com.laioffer.onlineorder.repository.MenuItemRepository;
import com.laioffer.onlineorder.repository.OrderItemRepository;
import com.laioffer.onlineorder.repository.OrderLineRepository;
import com.laioffer.onlineorder.repository.OrderRepository;
import com.laioffer.onlineorder.service.CheckoutService;
import com.laioffer.onlineorder.service.MenuCacheInvalidator;
import com.laioffer.onlineorder.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;


@ExtendWith(MockitoExtension.class)
class CheckoutServiceTests {


    private static final long CUSTOMER = 1L;
    private static final long CART = 10L;
    private static final long ORDER = 100L;
    private static final String KEY = "key-12345678";


    @Mock private CartRepository cartRepository;
    @Mock private MenuItemRepository menuItemRepository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private OrderLineRepository orderLineRepository;
    @Mock private OrderService orderService;
    @Mock private MenuCacheInvalidator menuCacheInvalidator;


    private CheckoutService checkoutService;
    private final OrderEntity newOrder =
            new OrderEntity(ORDER, CUSTOMER, KEY, BigDecimal.ZERO, "PLACED", OffsetDateTime.now());


    @BeforeEach
    void setup() {
        checkoutService = new CheckoutService(cartRepository, menuItemRepository, orderItemRepository,
                orderRepository, orderLineRepository, orderService, menuCacheInvalidator);
    }


    private void givenClaimedKeyAndCart(List<OrderItemEntity> lines, List<MenuItemEntity> menuItems) {
        Mockito.when(orderRepository.tryCreate(CUSTOMER, KEY)).thenReturn(true);
        Mockito.when(orderRepository.findByCustomerIdAndIdempotencyKey(CUSTOMER, KEY)).thenReturn(Optional.of(newOrder));
        Mockito.when(cartRepository.lockByCustomerId(CUSTOMER))
                .thenReturn(Optional.of(new CartEntity(CART, CUSTOMER, BigDecimal.ZERO)));
        Mockito.when(orderItemRepository.getAllByCartId(CART)).thenReturn(lines);
        if (!lines.isEmpty()) {
            Mockito.when(menuItemRepository.findAllById(Mockito.anyList())).thenReturn(menuItems);
        }
    }


    @Test
    void replayedKey_returnsExistingOrder_withoutTouchingCartOrStock() {
        OrderDto existing = new OrderDto(newOrder, List.of());
        Mockito.when(orderRepository.tryCreate(CUSTOMER, KEY)).thenReturn(false);
        Mockito.when(orderRepository.findByCustomerIdAndIdempotencyKey(CUSTOMER, KEY)).thenReturn(Optional.of(newOrder));
        Mockito.when(orderService.toDto(newOrder)).thenReturn(existing);

        CheckoutResult result = checkoutService.checkout(CUSTOMER, KEY);

        assertThat(result.created()).isFalse();
        assertThat(result.order()).isSameAs(existing);
        Mockito.verifyNoInteractions(cartRepository, menuItemRepository, orderItemRepository, orderLineRepository);
    }


    @Test
    void emptyCart_throws_andWritesNothing() {
        givenClaimedKeyAndCart(List.of(), List.of());

        assertThrows(EmptyCartException.class, () -> checkoutService.checkout(CUSTOMER, KEY));
        Mockito.verify(menuItemRepository, Mockito.never()).decrementStock(Mockito.anyLong(), Mockito.anyInt());
        Mockito.verifyNoInteractions(orderLineRepository);
    }


    @Test
    void insufficientStock_throws_beforeSavingLinesOrClearingCart() {
        givenClaimedKeyAndCart(
                List.of(new OrderItemEntity(1L, 7L, CART, new BigDecimal("5.00"), 3)),
                List.of(new MenuItemEntity(7L, 2L, "Cake", "", new BigDecimal("5.00"), "", 1)));
        Mockito.when(menuItemRepository.decrementStock(7L, 3)).thenReturn(false);
        Mockito.when(menuItemRepository.findById(7L))
                .thenReturn(Optional.of(new MenuItemEntity(7L, 2L, "Cake", "", new BigDecimal("5.00"), "", 1)));

        InsufficientStockException ex =
                assertThrows(InsufficientStockException.class, () -> checkoutService.checkout(CUSTOMER, KEY));
        assertThat(ex.getMessage()).isEqualTo("Only 1 left of Cake.");
        Mockito.verifyNoInteractions(orderLineRepository);
        Mockito.verify(orderItemRepository, Mockito.never()).deleteByCartId(Mockito.anyLong());
    }


    @Test
    @SuppressWarnings("unchecked")
    void success_decrementsInMenuItemOrder_savesSnapshot_setsTotal_clearsCart() {
        givenClaimedKeyAndCart(
                List.of(new OrderItemEntity(1L, 9L, CART, new BigDecimal("2.50"), 2),
                        new OrderItemEntity(2L, 4L, CART, new BigDecimal("10.00"), 1)),
                List.of(new MenuItemEntity(9L, 1L, "Fries", "", new BigDecimal("2.50"), "", 10),
                        new MenuItemEntity(4L, 2L, "Burger", "", new BigDecimal("10.00"), "", 10)));
        Mockito.when(menuItemRepository.decrementStock(Mockito.anyLong(), Mockito.anyInt())).thenReturn(true);

        CheckoutResult result = checkoutService.checkout(CUSTOMER, KEY);

        // Lock order is by menu_item_id (4 before 9) in every transaction, which prevents deadlocks.
        InOrder inOrder = Mockito.inOrder(menuItemRepository);
        inOrder.verify(menuItemRepository).decrementStock(4L, 1);
        inOrder.verify(menuItemRepository).decrementStock(9L, 2);

        ArgumentCaptor<List<OrderLineEntity>> lines = ArgumentCaptor.forClass(List.class);
        Mockito.verify(orderLineRepository).saveAll(lines.capture());
        assertThat(lines.getValue()).extracting(OrderLineEntity::menuItemName).containsExactly("Burger", "Fries");

        assertThat(result.created()).isTrue();
        assertThat(result.order().totalPrice()).isEqualByComparingTo("15.00");
        Mockito.verify(orderRepository).updateTotalPrice(ORDER, new BigDecimal("15.00"));
        Mockito.verify(orderItemRepository).deleteByCartId(CART);
        Mockito.verify(cartRepository).updateTotalPrice(CART, BigDecimal.ZERO);
        Mockito.verify(menuCacheInvalidator).evictRestaurants(Set.of(2L, 1L));
    }
}
