package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.order.PricingCalculator.LineItem;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PricingCalculatorCharacterizationTest {

    private final PricingCalculator calculator = new PricingCalculator();

    @ParameterizedTest
    @CsvSource({"9, 90.00", "10, 100.00", "11, 104.50"})
    void appliesBulkDiscountOnlyAboveTenCopies(int quantity, String expected) {
        assertTotal(List.of(line("10.00", quantity)), "regular", null, expected);
    }

    @ParameterizedTest
    @CsvSource(value = {"vip, 90.00", "wholesale, 85.00", "unknown, 100.00", "NONE, 100.00"},
            nullValues = "NONE")
    void appliesOnlyRecognizedCustomerDiscounts(String customerType, String expected) {
        assertTotal(List.of(line("100.00", 1)), customerType, null, expected);
    }

    @ParameterizedTest
    @CsvSource({"SAVE10, 70.00", "SAVE20PERCENT, 64.00", "UNKNOWN, 80.00", "save10, 80.00"})
    void appliesOnlyRecognizedCoupons(String coupon, String expected) {
        assertTotal(List.of(line("80.00", 1)), "regular", coupon, expected);
    }

    @ParameterizedTest
    @CsvSource({"999.99, 999.99", "1000.00, 1000.00", "1000.001, 980.00", "1000.01, 980.01"})
    void discountsTotalsStrictlyAboveOneThousand(String price, String expected) {
        assertTotal(List.of(line(price, 1)), "regular", null, expected);
    }

    @ParameterizedTest
    @CsvSource({"9.99, 0.00", "10.00, 0.00", "10.01, 0.01"})
    void floorsNegativeTotalsAfterFixedCoupon(String price, String expected) {
        assertTotal(List.of(line(price, 1)), "regular", "SAVE10", expected);
    }

    @Test
    void appliesBulkDiscountPerLineThenCustomerDiscountAndCouponBeforeCheckingLargeOrderThreshold() {
        assertTotal(List.of(line("100.00", 11), line("75.00", 1)), "vip", "SAVE10", "998.00");
    }

    @Test
    void appliesLargeOrderDiscountWhenStackedDiscountsLeaveTotalAboveThreshold() {
        assertTotal(List.of(line("150.00", 11), line("20.00", 1)), "wholesale", "SAVE20PERCENT", "1057.91");
    }

    @Test
    void offsetsPositiveLinesWithNegativeLinesBeforeApplyingCoupon() {
        assertTotal(List.of(line("-50.00", 1), line("70.00", 1)), "regular", "SAVE10", "10.00");
    }

    @Test
    void roundsOnlyTheFinalTotalHalfUpToTwoDecimals() {
        assertTotal(List.of(line("1.0025", 1), line("1.0025", 1)), "regular", null, "2.01");
    }

    @Test
    void returnsZeroForEmptyOrderOrNegativeSubtotal() {
        assertTotal(List.of(), null, "SAVE10", "0.00");
        assertTotal(List.of(line("-1.00", 1)), null, null, "0.00");
        assertTotal(List.of(line("1.00", -1)), null, null, "0.00");
    }

    private static LineItem line(String price, int quantity) {
        return new LineItem(new BigDecimal(price), quantity);
    }

    private void assertTotal(List<LineItem> items, String customerType, String coupon, String expected) {
        assertThat(calculator.calculateOrderTotal(items, customerType, coupon)).isEqualTo(new BigDecimal(expected));
    }
}
