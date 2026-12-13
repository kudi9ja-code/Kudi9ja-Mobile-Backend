package com.quadrilateral.kudi9ja;

import static org.assertj.core.api.Assertions.assertThat;

import com.quadrilateral.kudi9ja.common.util.Money;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MoneyFormatTest {

    @Test
    @DisplayName("naira amounts carry thousands separators and kobo")
    void nairaIsGrouped() {
        assertThat(Money.naira(new BigDecimal("200000"))).isEqualTo("₦200,000.00");
        assertThat(Money.naira(new BigDecimal("1234567.5"))).isEqualTo("₦1,234,567.50");
        assertThat(Money.naira(new BigDecimal("999.99"))).isEqualTo("₦999.99");
        assertThat(Money.naira(new BigDecimal("5"))).isEqualTo("₦5.00");
        assertThat(Money.naira(new BigDecimal("-1500"))).isEqualTo("-₦1,500.00");
        assertThat(Money.naira(null)).isEqualTo("₦0.00");
    }

    @Test
    @DisplayName("plain figures are whole and grouped")
    void plainIsGrouped() {
        assertThat(Money.plain(new BigDecimal("242400.40"))).isEqualTo("242,400");
        assertThat(Money.plain(new BigDecimal("100"))).isEqualTo("100");
    }

    @Test
    @DisplayName("grouping keeps the decimals it is given")
    void groupedKeepsDecimals() {
        assertThat(Money.grouped(new BigDecimal("1E+6"))).isEqualTo("1,000,000");
        assertThat(Money.grouped(new BigDecimal("2000.5"))).isEqualTo("2,000.5");
        assertThat(Money.grouped(new BigDecimal("0.18"))).isEqualTo("0.18");
    }
}
