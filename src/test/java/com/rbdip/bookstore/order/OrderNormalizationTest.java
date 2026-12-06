package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbdip.bookstore.reference.AbstractIntegrationTest;
import java.util.List;
import java.util.Objects;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

class OrderNormalizationTest extends AbstractIntegrationTest {

    @Test
    void reusesCustomerWithoutPhoneWhenPlacingAnotherOrder() {
        Long productId = jdbcTemplate.queryForObject(
                "INSERT INTO products (name, price) VALUES ('Book', 20.00) RETURNING id", Long.class);
        CreateOrderRequest request = new CreateOrderRequest(
                "Customer", "Address", null, "regular", null, List.of(new CreateOrderRequest.Item(productId, 1)));

        assertThat(restTemplate.postForEntity("/orders", request, Void.class).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        assertThat(restTemplate.postForEntity("/orders", request, Void.class).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM customers", Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForList("SELECT product_id FROM order_items", Long.class))
                .containsExactly(productId, productId);
    }

    @Test
    void upgradesExistingOrdersAndItemsFromV1() {
        flyway("1").migrate();
        insertV1Data();

        flyway("2").migrate();

        assertThat(jdbcTemplate.queryForList(
                "SELECT customer_id FROM v1_upgrade.orders ORDER BY id", Long.class))
                .hasSize(3)
                .satisfies(ids -> {
                    assertThat(ids.get(1)).isEqualTo(ids.get(0));
                    assertThat(ids.get(2)).isNotEqualTo(ids.get(0));
                });
        assertThat(jdbcTemplate.queryForList("""
                SELECT c.full_name || '|' || c.address || '|' || COALESCE(c.phone, '')
                FROM v1_upgrade.orders o
                JOIN v1_upgrade.customers c ON c.id = o.customer_id
                ORDER BY o.id
                """, String.class)).containsExactly("Customer|Address|", "Customer|Address|", "Customer|Address|123");
        assertThat(jdbcTemplate.queryForList("""
                SELECT p.id || '|' || p.name || '|' || p.price || '|' || i.quantity
                FROM v1_upgrade.order_items i
                JOIN v1_upgrade.products p ON p.id = i.product_id
                WHERE p.name = 'Book' AND p.price = 20.00
                """, String.class)).containsExactly("1|Book|20.00|2");
        assertThat(jdbcTemplate.queryForList("""
                SELECT p.name || '|' || p.price || '|' || i.quantity
                FROM v1_upgrade.order_items i
                JOIN v1_upgrade.products p ON p.id = i.product_id
                WHERE p.name = 'Book' AND p.price = 15.00
                ORDER BY i.id
                """, String.class)).containsExactly("Book|15.00|1", "Book|15.00|3");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM v1_upgrade.products WHERE name = 'Book' AND price = 15.00
                """, Integer.class)).isEqualTo(1);
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE v1_upgrade.orders SET customer_id = -1"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE v1_upgrade.order_items SET product_id = -1"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Flyway flyway(String target) {
        return Flyway.configure()
                .dataSource(Objects.requireNonNull(jdbcTemplate.getDataSource()))
                .defaultSchema("v1_upgrade")
                .target(target)
                .load();
    }

    private void insertV1Data() {
        jdbcTemplate.update("""
                INSERT INTO v1_upgrade.products (name, price, description)
                VALUES ('Book', 20.00, 'First'), ('Book', 20.00, 'Second')
                """);
        jdbcTemplate.update("""
                INSERT INTO v1_upgrade.orders (customer_full_name, customer_address, customer_phone)
                VALUES ('Customer', 'Address', NULL), ('Customer', 'Address', NULL), ('Customer', 'Address', '123')
                """);
        jdbcTemplate.update("""
                INSERT INTO v1_upgrade.order_items (order_id, product_name, product_price, quantity)
                VALUES (1, 'Book', 20.00, 2), (2, 'Book', 15.00, 1), (3, 'Book', 15.00, 3)
                """);
    }
}
