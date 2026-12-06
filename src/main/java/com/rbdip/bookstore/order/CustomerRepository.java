package com.rbdip.bookstore.order;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface CustomerRepository extends JpaRepository<Customer, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO customers (first_name, last_name, address, phone)
            SELECT name.first_name, name.last_name, :address, :phone
            FROM split_customer_name(:fullName) AS name
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(String fullName, String address, String phone);

    @Query(value = """
            SELECT customer.id, customer.first_name, customer.last_name, customer.address, customer.phone
            FROM customers AS customer
            JOIN split_customer_name(:fullName) AS name
                ON customer.first_name = name.first_name AND customer.last_name = name.last_name
            WHERE customer.address IS NOT DISTINCT FROM :address
              AND customer.phone IS NOT DISTINCT FROM :phone
            """, nativeQuery = true)
    Optional<Customer> findByNameAndContact(String fullName, String address, String phone);
}
