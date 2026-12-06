package com.rbdip.bookstore.order;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final OrderRequestValidator validator;
    private final OrderLineResolver lineResolver;
    private final PricingCalculator pricingCalculator;
    private final OrderWriter orderWriter;
    private final OrderConfirmationSender confirmationSender;

    public OrderService(
            OrderRequestValidator validator,
            OrderLineResolver lineResolver,
            PricingCalculator pricingCalculator,
            OrderWriter orderWriter,
            OrderConfirmationSender confirmationSender) {
        this.validator = validator;
        this.lineResolver = lineResolver;
        this.pricingCalculator = pricingCalculator;
        this.orderWriter = orderWriter;
        this.confirmationSender = confirmationSender;
    }

    @Transactional
    public Order createOrder(CreateOrderRequest request) {
        validator.validate(request);
        List<OrderLineResolver.Line> lines = lineResolver.resolve(request.items());
        List<PricingCalculator.LineItem> priceLines = lines.stream()
                .map(line -> new PricingCalculator.LineItem(line.product().getPrice(), line.quantity()))
                .toList();
        BigDecimal total = pricingCalculator.calculateOrderTotal(priceLines, request.customerType(), request.couponCode());

        Order order = orderWriter.save(request, lines);
        confirmationSender.sendConfirmationEmail(request.customerFullName(), order.getId(), total);
        return order;
    }
}
