package com.laioffer.onlineorder;


import com.laioffer.onlineorder.entity.*;
import com.laioffer.onlineorder.model.RestaurantDto;
import com.laioffer.onlineorder.repository.*;
import com.laioffer.onlineorder.service.CartService;
import com.laioffer.onlineorder.service.MenuItemService;
import com.laioffer.onlineorder.service.RestaurantService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;


import java.math.BigDecimal;
import java.util.List;


@Component
@Profile("dev")
public class DevRunner implements ApplicationRunner {


    // A logger for print
    private static final Logger logger = LoggerFactory.getLogger(DevRunner.class);


    private final CartRepository cartRepository;
    private final CustomerRepository customerRepository;
    private final MenuItemRepository menuItemRepository;
    private final OrderItemRepository orderItemRepository;
    private final RestaurantRepository restaurantRepository;
    private final CartService cartService;
    private final MenuItemService menuItemService;
    private final RestaurantService restaurantService;


    public DevRunner(
            CartRepository cartRepository,
            CustomerRepository customerRepository,
            MenuItemRepository menuItemRepository,
            OrderItemRepository orderItemRepository,
            RestaurantRepository restaurantRepository,
            CartService cartService,
            MenuItemService menuItemService,
            RestaurantService restaurantService) {
        this.cartRepository = cartRepository;
        this.customerRepository = customerRepository;
        this.menuItemRepository = menuItemRepository;
        this.orderItemRepository = orderItemRepository;
        this.restaurantRepository = restaurantRepository;
        this.cartService = cartService;
        this.menuItemService = menuItemService;
        this.restaurantService = restaurantService;
    }


    @Override
    public void run(ApplicationArguments args) throws Exception {
        CustomerEntity customer0 = new CustomerEntity(null, "user_a@mail.com", "123", true, "Foo", "Bar");
        customerRepository.save(customer0);


        CustomerEntity customer1 = new CustomerEntity(null, "user_b@mail.com", "123", true, "Zoo", "Yoo");
        customerRepository.save(customer1);


        cartRepository.saveAll(List.of(
                new CartEntity(null, 1L, BigDecimal.ZERO),
                new CartEntity(null, 2L, BigDecimal.ZERO)
        ));


        List<RestaurantEntity> newRestaurants = List.of(
                new RestaurantEntity(null, "restaurant_a", "address_a", "6505550000", "https://001.jpg"),
                new RestaurantEntity(null, "restaurant_b", "address_b", "6505550001", "https://002.jpg"),
                new RestaurantEntity(null, "restaurant_c", "address_c", "6505550002", "https://003.jpg")
        );
        restaurantRepository.saveAll(newRestaurants);
        List<MenuItemEntity> newMenuItems = List.of(
                new MenuItemEntity(null, 4L, "entree_aa", "description_aa", new BigDecimal("10.0"), "https://001.jpg", 50),
                new MenuItemEntity(null, 4L, "entree_ab", "description_ab", new BigDecimal("20.0"), "https://002.jpg", 50),
                new MenuItemEntity(null, 4L, "entree_ac", "description_ac", new BigDecimal("33.3"), "https://003.jpg", 50),
                new MenuItemEntity(null, 5L, "entree_ba", "description_ba", new BigDecimal("1.0"), "https://004.jpg", 50),
                new MenuItemEntity(null, 5L, "entree_bb", "description_bb", new BigDecimal("2.0"), "https://005.jpg", 50),
                new MenuItemEntity(null, 5L, "entree_bc", "description_bc", new BigDecimal("3.3"), "https://006.jpg", 50),
                new MenuItemEntity(null, 6L, "entree_ca", "description_ca", new BigDecimal("100.0"), "https://007.jpg", 50),
                new MenuItemEntity(null, 6L, "entree_cb", "description_cb", new BigDecimal("200.0"), "https://008.jpg", 50),
                new MenuItemEntity(null, 6L, "entree_dd", "description_cc", new BigDecimal("333.3"), "https://009.jpg", 50)
        );
        menuItemRepository.saveAll(newMenuItems);


        List<OrderItemEntity> newOrderItems = List.of(
                new OrderItemEntity(null, 1L, 1L, new BigDecimal("1.0"), 1),
                new OrderItemEntity(null, 3L, 1L, new BigDecimal("10.0"), 1),
                new OrderItemEntity(null, 5L, 1L, new BigDecimal("20.0"), 1),
                new OrderItemEntity(null, 7L, 1L, new BigDecimal("200.0"), 1),
                new OrderItemEntity(null, 9L, 1L, new BigDecimal("30.0"), 1),
                new OrderItemEntity(null, 1L, 2L, new BigDecimal("1.0"), 1),
                new OrderItemEntity(null, 2L, 2L, new BigDecimal("10.0"), 1),
                new OrderItemEntity(null, 3L, 2L, new BigDecimal("20.0"), 1),
                new OrderItemEntity(null, 4L, 2L, new BigDecimal("200.0"), 1),
                new OrderItemEntity(null, 5L, 2L, new BigDecimal("30.0"), 1)
        );
        orderItemRepository.saveAll(newOrderItems);
        customerRepository.deleteById(2L);
        restaurantRepository.deleteById(4L);
        customerRepository.updateNameByEmail("user_a@mail.com", "first", "last");




        List<RestaurantDto> restaurantDtos = restaurantService.getRestaurants();
        logger.info(restaurantDtos.toString());


        List<MenuItemEntity> menuItemEntities = menuItemService.getMenuItemsByRestaurantId(2L);
        logger.info(menuItemEntities.toString());


        logger.info(menuItemService.getMenuItemById(1L).toString());


        cartService.addMenuItemToCart(1L, 1L);
        cartService.addMenuItemToCart(1L, 3L);
        cartService.addMenuItemToCart(1L, 3L);
        cartService.addMenuItemToCart(1L, 3L);
        cartService.addMenuItemToCart(1L, 5L);
        cartService.addMenuItemToCart(1L, 5L);


        logger.info(cartService.getCart(1L).toString());


        cartService.clearCart(1L);


        logger.info(cartService.getCart(1L).toString());


    }
}
