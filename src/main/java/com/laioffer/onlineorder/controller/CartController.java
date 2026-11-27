package com.laioffer.onlineorder.controller;


import com.laioffer.onlineorder.entity.CustomerEntity;
import com.laioffer.onlineorder.model.AddToCartBody;
import com.laioffer.onlineorder.model.CartDto;
import com.laioffer.onlineorder.model.CheckoutResult;
import com.laioffer.onlineorder.model.OrderDto;
import com.laioffer.onlineorder.model.UpdateCartItemBody;
import com.laioffer.onlineorder.service.CartService;
import com.laioffer.onlineorder.service.CheckoutService;
import com.laioffer.onlineorder.service.CustomerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;


@RestController
public class CartController {


    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";


    private final CartService cartService;
    private final CheckoutService checkoutService;
    private final CustomerService customerService;


    public CartController(
            CartService cartService,
            CheckoutService checkoutService,
            CustomerService customerService
    ) {
        this.cartService = cartService;
        this.checkoutService = checkoutService;
        this.customerService = customerService;
    }


    @GetMapping("/cart")
    public CartDto getCart(@AuthenticationPrincipal User user) {
        CustomerEntity customer = customerService.getCustomerByEmail(user.getUsername());
        return cartService.getCart(customer.id());
    }


    @PostMapping("/cart")
    public void addToCart(@AuthenticationPrincipal User user, @Valid @RequestBody AddToCartBody body) {
        CustomerEntity customer = customerService.getCustomerByEmail(user.getUsername());
        cartService.addMenuItemToCart(customer.id(), body.menuId());
    }


    @PutMapping("/cart/items/{menuItemId}")
    public void updateCartItem(
            @AuthenticationPrincipal User user,
            @PathVariable("menuItemId") long menuItemId,
            @Valid @RequestBody UpdateCartItemBody body) {
        CustomerEntity customer = customerService.getCustomerByEmail(user.getUsername());
        cartService.updateItemQuantity(customer.id(), menuItemId, body.quantity());
    }


    /**
     * Places an order from the cart. The client sends a fresh Idempotency-Key (e.g. a UUID) per checkout
     * attempt and reuses it on retries. 201 = order created now, 200 = same key seen before (original order).
     */
    @PostMapping("/cart/checkout")
    public ResponseEntity<OrderDto> checkout(
            @AuthenticationPrincipal User user,
            @RequestHeader(IDEMPOTENCY_KEY_HEADER)
            @Pattern(regexp = "[A-Za-z0-9_-]{8,100}", message = "must be 8-100 letters, digits, '-' or '_'")
            String idempotencyKey) {
        CustomerEntity customer = customerService.getCustomerByEmail(user.getUsername());
        CheckoutResult result = checkoutService.checkout(customer.id(), idempotencyKey);
        return ResponseEntity
                .status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.order());
    }
}
