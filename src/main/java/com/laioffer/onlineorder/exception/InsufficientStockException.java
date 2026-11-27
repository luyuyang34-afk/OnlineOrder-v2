package com.laioffer.onlineorder.exception;


public class InsufficientStockException extends ConflictException {

    private final long menuItemId;

    public InsufficientStockException(long menuItemId, String menuItemName, int available) {
        super(available <= 0
                ? menuItemName + " is sold out."
                : "Only " + available + " left of " + menuItemName + ".");
        this.menuItemId = menuItemId;
    }

    public long getMenuItemId() {
        return menuItemId;
    }
}
