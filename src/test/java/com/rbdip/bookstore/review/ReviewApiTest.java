package com.rbdip.bookstore.review;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.rbdip.bookstore.reference.AbstractIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ReviewApiTest extends AbstractIntegrationTest {

    @Test
    void createsAndListsAnonymousReviewWithoutAnyOrders() {
        Long product = jdbcTemplate.queryForObject(
                "INSERT INTO products (name, price) VALUES ('Book', 10.00) RETURNING id", Long.class);
        String path = "/products/{productId}/reviews";

        var created = restTemplate.postForEntity(path, Map.of("rating", 4), JsonNode.class, product);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().path("id").asLong()).isPositive();

        var listed = restTemplate.getForEntity(path, JsonNode.class, product);
        assertThat(listed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(listed.getBody()).hasSize(1);
        JsonNode review = listed.getBody().get(0);
        assertThat(review.path("authorName").asText()).isEqualTo("anonymous");
        assertThat(review.path("rating").asInt()).isEqualTo(4);
        assertThat(review.path("comment").textValue()).isEmpty();
    }
}
