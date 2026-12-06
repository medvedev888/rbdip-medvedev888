package com.rbdip.bookstore.order;

import com.rbdip.bookstore.product.Product;
import com.rbdip.bookstore.product.ProductRepository;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class OrderLineResolver {

    private final ProductRepository productRepository;
    private final OrderRequestValidator validator;

    OrderLineResolver(ProductRepository productRepository, OrderRequestValidator validator) {
        this.productRepository = productRepository;
        this.validator = validator;
    }

    List<Line> resolve(List<CreateOrderRequest.Item> items) {
        return items.stream().map(this::resolveLine).toList();
    }

    private Line resolveLine(CreateOrderRequest.Item item) {
        Product product = productRepository.findById(item.productId())
                .orElseThrow(() -> new IllegalArgumentException("product " + item.productId() + " not found"));
        return new Line(product, validator.resolveQuantity(item.quantity()));
    }

    record Line(Product product, int quantity) {
    }
}
