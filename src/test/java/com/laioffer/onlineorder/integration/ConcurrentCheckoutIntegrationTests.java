package com.laioffer.onlineorder.integration;


import com.laioffer.onlineorder.exception.InsufficientStockException;
import com.laioffer.onlineorder.model.CheckoutResult;
import com.laioffer.onlineorder.service.CartService;
import com.laioffer.onlineorder.service.CheckoutService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;


/**
 * Real threads, real PostgreSQL transactions. All workers wait on a start gate and then hit the
 * service at the same moment, so the database (not luck) has to keep the data consistent.
 */
class ConcurrentCheckoutIntegrationTests extends IntegrationTestBase {


    private static final int THREADS = 32;


    @Autowired
    private CartService cartService;


    @Autowired
    private CheckoutService checkoutService;


    /** Runs every task at once and returns each task's outcome (a result or the exception it threw). */
    private static <T> List<Object> runConcurrently(List<Callable<T>> tasks) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch startGate = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    startGate.await();
                    return task.call();
                }));
            }
            startGate.countDown();
            List<Object> outcomes = new ArrayList<>();
            for (Future<T> future : futures) {
                try {
                    outcomes.add(future.get(60, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    outcomes.add(e.getCause());
                } catch (java.util.concurrent.TimeoutException e) {
                    throw new AssertionError("Worker timed out (deadlock?)", e);
                }
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }


    @Test
    void manyCustomersRaceForLimitedStock_exactlyStockOrdersSucceed_neverOversold() throws Exception {
        int stock = 5;
        long dish = createMenuItem(createRestaurant(), "Limited Ramen", "14.00", stock);
        List<Long> customers = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            long customerId = signUp(newEmail());
            cartService.addMenuItemToCart(customerId, dish);   // every cart passes the soft stock check
            customers.add(customerId);
        }

        List<Callable<CheckoutResult>> tasks = customers.stream()
                .<Callable<CheckoutResult>>map(id -> () -> checkoutService.checkout(id, newKey()))
                .toList();
        List<Object> outcomes = runConcurrently(tasks);

        long placed = outcomes.stream().filter(o -> o instanceof CheckoutResult r && r.created()).count();
        long rejected = outcomes.stream().filter(o -> o instanceof InsufficientStockException).count();
        assertThat(outcomes).allMatch(o -> o instanceof CheckoutResult || o instanceof InsufficientStockException);
        assertThat(placed).isEqualTo(stock);
        assertThat(rejected).isEqualTo(THREADS - stock);
        assertThat(stockOf(dish)).isZero();
        int unitsSold = jdbc.sql("SELECT COALESCE(SUM(quantity), 0) FROM order_lines WHERE menu_item_id = :id")
                .param("id", dish).query(Integer.class).single();
        assertThat(unitsSold).isEqualTo(stock);
        // Losers keep their cart so they can change it.
        long cartsStillFull = customers.stream().filter(id -> cartLineCount(id) == 1).count();
        assertThat(cartsStillFull).isEqualTo(THREADS - stock);
    }


    @Test
    void sameRequestSubmittedConcurrently_createsExactlyOneOrder() throws Exception {
        long customerId = signUp(newEmail());
        long dish = createMenuItem(createRestaurant(), "Bibimbap", "13.00", 100);
        cartService.addMenuItemToCart(customerId, dish);
        cartService.addMenuItemToCart(customerId, dish);
        String key = newKey();

        List<Callable<CheckoutResult>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> checkoutService.checkout(customerId, key));
        }
        List<Object> outcomes = runConcurrently(tasks);

        assertThat(outcomes).allMatch(o -> o instanceof CheckoutResult);
        List<CheckoutResult> results = outcomes.stream().map(o -> (CheckoutResult) o).toList();
        assertThat(results).filteredOn(CheckoutResult::created).hasSize(1);
        assertThat(results).extracting(r -> r.order().id()).containsOnly(results.getFirst().order().id());
        assertThat(results).allSatisfy(r -> assertThat(r.order().totalPrice()).isEqualByComparingTo("26.00"));
        assertThat(orderCount(customerId)).isEqualTo(1);
        assertThat(stockOf(dish)).isEqualTo(98);
    }


    @Test
    void concurrentAddsToSameCart_noLostUpdates() throws Exception {
        long customerId = signUp(newEmail());
        long dish = createMenuItem(createRestaurant(), "Dumpling", "1.25", 1_000);

        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> {
                cartService.addMenuItemToCart(customerId, dish);
                return true;
            });
        }
        assertThat(runConcurrently(tasks)).allMatch(Boolean.TRUE::equals);

        int quantity = jdbc.sql("""
                        SELECT oi.quantity FROM order_items oi JOIN carts c ON c.id = oi.cart_id
                        WHERE c.customer_id = :customerId
                        """)
                .param("customerId", customerId).query(Integer.class).single();
        assertThat(quantity).isEqualTo(THREADS);
        assertThat(cartTotal(customerId)).isEqualByComparingTo(new BigDecimal("1.25").multiply(BigDecimal.valueOf(THREADS)));
    }
}
