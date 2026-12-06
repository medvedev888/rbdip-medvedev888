package com.rbdip.bookstore.order;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
class OrderWriter {

    private static final String INITIAL_STATUS = "new";

    private final CustomerRepository customerRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    OrderWriter(
            CustomerRepository customerRepository,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository) {
        this.customerRepository = customerRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
    }

    Order save(CreateOrderRequest request, List<OrderLineResolver.Line> lines) {
        customerRepository.insertIfAbsent(request.customerFullName(), request.customerAddress(), request.customerPhone());
        Customer customer = customerRepository
                .findByFullNameAndAddressAndPhone(
                        request.customerFullName(), request.customerAddress(), request.customerPhone())
                .orElseThrow();
        Order order = orderRepository.save(new Order(customer, INITIAL_STATUS));

        for (OrderLineResolver.Line line : lines) {
            orderItemRepository.save(new OrderItem(order.getId(), line.product(), line.quantity()));
        }
        return order;
    }
}
