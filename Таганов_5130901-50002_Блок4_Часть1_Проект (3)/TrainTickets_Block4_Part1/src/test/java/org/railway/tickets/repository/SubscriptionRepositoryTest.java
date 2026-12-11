package org.railway.tickets.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.railway.tickets.billing.TicketBilling;
import org.railway.tickets.exception.*;
import org.railway.tickets.model.*;
import java.time.LocalDate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class SubscriptionRepositoryTest {
    private SubscriptionRepository repo;
    private TicketBilling billing;
    private static final String EMAIL = "passenger@example.com";

    @BeforeEach
    void openDatabase() {
        repo = new SubscriptionRepository("jdbc:h2:mem:testdb_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        repo.initDatabase();
        billing = new TicketBilling(repo, (to, msg) -> {}, (to, msg) -> {});
    }

    private TicketSubscription passenger() {
        TicketSubscription sub = new PassengerTicketSubscription("Анна", "Купе", 2000, 10000);
        sub.setPhone("+79001234567");
        sub.addOption(new TicketOption("Обед", 400));
        sub.addOption(new TicketOption("Бельё", 200));
        sub.addPromo(new PromoCode("RZD10", "Акция", 10, LocalDate.now().plusDays(10)));
        return sub;
    }

    @Test
    void saveAndLoad() throws Exception {
        TicketSubscription original = passenger();
        repo.save(EMAIL, original);
        TicketSubscription loaded = repo.findByEmail(EMAIL).orElseThrow();
        assertInstanceOf(PassengerTicketSubscription.class, loaded);
        assertEquals(2, loaded.getOptions().size());
        assertEquals("RZD10", loaded.getAppliedPromos().get(0).getCode());
        assertEquals(original.getPhone(), loaded.getPhone());
        assertEquals(original.calculateBillingPrice(), loaded.calculateBillingPrice());
        assertEquals(3600, loaded.calculateBillingPrice());
    }

    @Test
    void corporateRoundTripWithTwoPromos() throws Exception {
        TicketSubscription sub = new CorporateTicketSubscription("Транс", "СВ", 2000, 20000, 3, 10);
        sub.setPhone("+79001234567");
        sub.addPromo(new PromoCode("AAA", "Первая", 5, LocalDate.now()));
        sub.addPromo(new PromoCode("BBB", "Вторая", 10, LocalDate.now()));
        repo.save(EMAIL, sub);
        TicketSubscription restored = repo.findAll().get(0);
        assertInstanceOf(CorporateTicketSubscription.class, restored);
        assertEquals(2, restored.getAppliedPromos().size());
        assertEquals(sub.calculateBillingPrice(), restored.calculateBillingPrice());
    }

    @Test
    void debitPersistsAndOverdraftIsRejected() throws Exception {
        billing.registerSubscription(EMAIL, passenger());
        billing.processPaymentByEmail(EMAIL);
        billing.processPaymentByEmail(EMAIL);
        assertThrows(InsufficientFundsException.class, () -> billing.processPaymentByEmail(EMAIL));
        assertEquals(2800, repo.findByEmail(EMAIL).orElseThrow().getBalance());
    }

    @Test
    void invalidInputNeverEntersDatabase() {
        TicketSubscription sub = passenger();
        assertThrows(InvalidEmailException.class, () -> billing.registerSubscription("bad", sub));
        assertThrows(InvalidPromoCodeException.class, () -> new PromoCode("!", "", 10, LocalDate.now()));
        assertThrows(InvalidSubscriptionException.class, () -> sub.setPhone("123"));
        assertTrue(repo.findAll().isEmpty());
    }
}
