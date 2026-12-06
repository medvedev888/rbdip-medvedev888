package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.BookstoreApplication;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.DefaultUriBuilderFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class CustomerNameMigrationLoadTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    @Timeout(90)
    void servesReadsAndWritesWhileContractRuns() throws Exception {
        PGSimpleDataSource source = new PGSimpleDataSource();
        source.setUrl(POSTGRES.getJdbcUrl());
        source.setUser(POSTGRES.getUsername());
        source.setPassword(POSTGRES.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(source);

        migrate(source, "2");
        long productId = jdbc.queryForObject(
                "INSERT INTO products (name, price) VALUES ('Book', 10.00) RETURNING id", Long.class);
        prepareExpandedSchema(source, jdbc);

        try (var app = new SpringApplicationBuilder(BookstoreApplication.class).run(
                "--server.port=0",
                "--spring.flyway.enabled=false",
                "--spring.jpa.properties.hibernate.generate_statistics=false",
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword())) {
            int port = ((ServletWebServerApplicationContext) app).getWebServer().getPort();
            RestTemplate http = client(port);
            CreateOrderRequest order = new CreateOrderRequest(
                    "New Customer", "Address", null, "regular", null,
                    List.of(new CreateOrderRequest.Item(productId, 1)));
            createOrder(http, order);
            assertThat(jdbc.queryForObject(
                    "SELECT full_name FROM customers WHERE first_name = 'New'", String.class))
                    .isEqualTo("New Customer");

            migrateWithTraffic(source, http, order);

            createOrder(http, order);
            readOrders(http);
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM customers WHERE first_name = 'New' AND last_name = 'Customer'", Integer.class))
                    .isEqualTo(1);
        }
    }

    private static void prepareExpandedSchema(PGSimpleDataSource source, JdbcTemplate jdbc) {
        jdbc.update("INSERT INTO customers (full_name) VALUES ('Legacy  Customer'), ('Solo')");
        jdbc.update("INSERT INTO orders (customer_id) SELECT id FROM customers");

        migrate(source, "3");
        jdbc.update("INSERT INTO customers (full_name) VALUES ('Another Customer')");
        jdbc.update("UPDATE customers SET full_name = 'Updated Customer' WHERE full_name = 'Another Customer'");
        assertThat(jdbc.queryForObject("SELECT first_name FROM customers WHERE full_name = 'Updated Customer'",
                String.class)).isEqualTo("Updated");

        migrate(source, "4");
        assertThat(jdbc.queryForList(
                "SELECT first_name || '|' || last_name FROM customers ORDER BY id", String.class))
                .containsExactly("Legacy| Customer", "Solo|", "Updated|Customer");
    }

    private static void migrateWithTraffic(PGSimpleDataSource source, RestTemplate http, CreateOrderRequest order)
            throws Exception {
        var running = new AtomicBoolean(true);
        var ready = new CountDownLatch(2);
        var reads = new AtomicInteger();
        var writes = new AtomicInteger();

        try (var pool = Executors.newFixedThreadPool(2)) {
            var reader = pool.submit(() -> sendTraffic(() -> readOrders(http), reads, running, ready));
            var writer = pool.submit(() -> sendTraffic(() -> createOrder(http, order), writes, running, ready));
            try {
                assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
                new JdbcTemplate(source).execute("""
                        CREATE UNIQUE INDEX CONCURRENTLY customers_name_parts_contact_idx
                        ON customers (first_name, last_name, address, phone) NULLS NOT DISTINCT
                        """);
                migrate(source, "5");
                migrate(source, "6");
            } finally {
                running.set(false);
            }
            reader.get(10, TimeUnit.SECONDS);
            writer.get(10, TimeUnit.SECONDS);
            assertThat(reads.get()).isGreaterThan(1);
            assertThat(writes.get()).isGreaterThan(1);
        }
    }

    private static void sendTraffic(Runnable request, AtomicInteger completed, AtomicBoolean running,
            CountDownLatch ready) {
        request.run();
        completed.incrementAndGet();
        ready.countDown();
        while (running.get()) {
            request.run();
            completed.incrementAndGet();
        }
    }

    private static void createOrder(RestTemplate http, CreateOrderRequest order) {
        assertThat(http.postForEntity("/orders", order, Void.class).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private static void readOrders(RestTemplate http) {
        var response = http.getForEntity("/orders", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("Legacy  Customer", "Solo", "New Customer");
    }

    private static RestTemplate client(int port) {
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(5));
        requests.setReadTimeout(Duration.ofSeconds(5));
        var http = new RestTemplate(requests);
        http.setUriTemplateHandler(new DefaultUriBuilderFactory("http://localhost:" + port));
        return http;
    }

    private static void migrate(PGSimpleDataSource source, String target) {
        Flyway.configure().dataSource(source).target(target).load().migrate();
    }
}
