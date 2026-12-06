package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.rbdip.bookstore.reference.AbstractIntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

class OrderListingTest extends AbstractIntegrationTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void loadsAllItemsAndKeepsOrdersWithoutItemsInOneQuery() {
        Long firstProduct = insertProduct("First book");
        Long secondProduct = insertProduct("Second book");
        var order = new CreateOrderRequest("Reader", "Address", null, "regular", null,
                List.of(new CreateOrderRequest.Item(firstProduct, 2), new CreateOrderRequest.Item(secondProduct, 1)));
        assertThat(restTemplate.postForEntity("/orders", order, Void.class).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        jdbcTemplate.update("INSERT INTO orders (customer_id) SELECT id FROM customers");

        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        var response = restTemplate.getForEntity("/orders", JsonNode.class);
        long queryCount = statistics.getPrepareStatementCount();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode orders = response.getBody();
        assertThat(orders).hasSize(2);
        assertThat(orders.findValuesAsText("customerFullName")).containsExactly("Reader", "Reader");
        assertThat(orders.findValues("items")).extracting(JsonNode::size).containsExactlyInAnyOrder(2, 0);
        assertThat(orders.findValuesAsText("productName")).containsExactly("First book", "Second book");
        assertThat(orders.findValuesAsText("quantity")).containsExactly("2", "1");
        assertThat(queryCount).isEqualTo(1);
    }

    private Long insertProduct(String name) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO products (name, price) VALUES (?, 10.00) RETURNING id", Long.class, name);
    }
}
