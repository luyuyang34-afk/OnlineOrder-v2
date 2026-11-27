package com.laioffer.onlineorder.controller;


import com.laioffer.onlineorder.entity.MenuItemEntity;
import com.laioffer.onlineorder.model.UpdateMenuItemBody;
import com.laioffer.onlineorder.service.MenuItemService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;


/** Restaurant-side updates. Requires ROLE_ADMIN (see AppConfig). */
@RestController
public class AdminController {


    private final MenuItemService menuItemService;


    public AdminController(MenuItemService menuItemService) {
        this.menuItemService = menuItemService;
    }


    @PatchMapping("/admin/menu-items/{menuItemId}")
    public MenuItemEntity updateMenuItem(
            @PathVariable("menuItemId") long menuItemId,
            @Valid @RequestBody UpdateMenuItemBody body) {
        return menuItemService.updateMenuItem(menuItemId, body);
    }
}
