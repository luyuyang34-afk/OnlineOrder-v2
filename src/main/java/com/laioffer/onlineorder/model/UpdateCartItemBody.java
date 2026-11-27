package com.laioffer.onlineorder.model;


import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;


/** New quantity for one dish in the cart. 0 removes the dish. */
public record UpdateCartItemBody(
        @NotNull @Min(0) @Max(99) Integer quantity
) {
}
