package com.manabandhu.backend.expenses;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
class PendingSettlementMembershipTest {

    @Autowired SettlementRepository settlements;

    @Test
    void pendingPaymentBlocksBothPartiesOnlyInItsOwnGroup() {
        var group = UUID.randomUUID();
        var payer = UUID.randomUUID();
        var recipient = UUID.randomUUID();
        var otherGroup = UUID.randomUUID();
        var otherMember = UUID.randomUUID();
        var payment = settlements.saveAndFlush(new Settlement(group, payer, recipient,
                BigDecimal.TEN, "USD", "pending", null));

        assertThat(settlements.existsPendingForGroupMember(group, payer)).isTrue();
        assertThat(settlements.existsPendingForGroupMember(group, recipient)).isTrue();
        assertThat(settlements.existsPendingForGroupMember(group, otherMember)).isFalse();
        assertThat(settlements.existsPendingForGroupMember(otherGroup, payer)).isFalse();

        payment.status = "cancelled";
        settlements.saveAndFlush(payment);
        assertThat(settlements.existsPendingForGroupMember(group, payer)).isFalse();

        payment.status = "completed";
        settlements.saveAndFlush(payment);
        assertThat(settlements.existsPendingForGroupMember(group, recipient)).isFalse();
    }
}
