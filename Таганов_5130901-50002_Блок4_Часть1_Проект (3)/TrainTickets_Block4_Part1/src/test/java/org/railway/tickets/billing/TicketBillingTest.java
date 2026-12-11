package org.railway.tickets.billing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.railway.tickets.Main;
import org.railway.tickets.exception.DuplicateSubscriptionException;
import org.railway.tickets.exception.InvalidSubscriptionException;
import org.railway.tickets.exception.PromoCodeExpiredException;
import org.railway.tickets.exception.SubscriptionNotFoundException;
import org.railway.tickets.model.PassengerTicketSubscription;
import org.railway.tickets.model.PromoCode;
import org.railway.tickets.model.TicketOption;
import org.railway.tickets.model.TicketSubscription;
import org.railway.tickets.service.impl.EmailNotificationService;

import java.time.LocalDate;
import java.util.UUID;
import org.railway.tickets.repository.SubscriptionRepository;
import org.railway.tickets.service.impl.SmsNotificationService;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TicketBillingTest {
    private TicketBilling billing;

    @BeforeEach
    void setUp() {
        SubscriptionRepository repo = new SubscriptionRepository("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        repo.initDatabase();
        billing = new TicketBilling(repo, new EmailNotificationService(), new SmsNotificationService());
    }

    @Test
    void generatedOrdersRegisterWithValidUniqueEmails() {
        String firstEmail = Main.generateFakeData(billing, 55);

        assertEquals(55, billing.getDatabaseSize());
        assertTrue(firstEmail.startsWith("user1_"));
    }

    @Test
    void testCalculateBillingPriceWithOptionsAndPromo() throws Exception {
        // Arrange
        TicketSubscription ticket = new PassengerTicketSubscription("Алексей Волков", "Купе", 2000.0, 10000.0);
        ticket.addOption(new TicketOption("Горячий обед", 400.0));
        ticket.addOption(new TicketOption("Постельное бельё", 200.0));
        ticket.addPromo(new PromoCode("RZD10", "Скидка 10%", 10.0, LocalDate.now().plusDays(30)));

        // Act
        double actualPrice = ticket.calculateBillingPrice();

        // Assert
        assertEquals(3600.0, actualPrice, 0.01);
    }

    @Test
    void testInvalidSubscriptionAndNotFoundExceptions() {
        // Arrange
        String missingEmail = "unknown@example.com";

        // Act & Assert
        assertThrows(InvalidSubscriptionException.class,
                () -> new PassengerTicketSubscription("Тест", "Плацкарт", -500.0, 2000.0));
        assertThrows(SubscriptionNotFoundException.class,
                () -> billing.processPaymentByEmail(missingEmail));
    }

    @Test
    void testFindVipClientsStreamFilter() throws Exception {
        // Arrange
        TicketSubscription cheap = new PassengerTicketSubscription("Клиент 1", "Плацкарт", 1500.0, 5000.0);
        TicketSubscription vip = new PassengerTicketSubscription("VIP Клиент", "СВ", 3000.0, 20000.0);
        cheap.setPhone("+79000000001");
        vip.setPhone("+79000000002");
        billing.registerSubscription("cheap@mail.ru", cheap);
        billing.registerSubscription("vip@mail.ru", vip);

        // Act
        List<TicketSubscription> vipList = billing.findVipClients(5000.0);

        // Assert
        assertEquals(1, vipList.size());
        assertEquals("VIP Клиент", vipList.get(0).getPassengerName());
    }

    @Test
    void testCalculateTotalRevenueStreamAggregation() throws Exception {
        // Arrange
        TicketSubscription s1 = new PassengerTicketSubscription("Пассажир 1", "Плацкарт", 2000.0, 10000.0);
        TicketSubscription s2 = new PassengerTicketSubscription("Пассажир 2", "Купе", 2000.0, 10000.0);
        s1.setPhone("+79000000001");
        s2.setPhone("+79000000002");
        billing.registerSubscription("p1@mail.ru", s1);
        billing.registerSubscription("p2@mail.ru", s2);

        // Act
        double total = billing.calculateTotalRevenue();

        // Assert
        assertEquals(5400.0, total, 0.01);
    }

    @Test
    void testDuplicateRegistrationThrowsException() throws Exception {
        // Arrange
        TicketSubscription s1 = new PassengerTicketSubscription("Дубликат", "Плацкарт", 1500.0, 5000.0);
        s1.setPhone("+79000000001");
        billing.registerSubscription("dup@mail.ru", s1);

        // Act & Assert
        assertThrows(DuplicateSubscriptionException.class,
                () -> billing.registerSubscription("dup@mail.ru", s1));
    }

    @Test
    void testExpiredPromoThrowsExceptionOnCalculation() {
        // Arrange
        TicketSubscription sub = new PassengerTicketSubscription("Просрочка", "Купе", 2000.0, 5000.0);
        sub.addPromo(new PromoCode("OLD10", "Истёкший", 10.0, LocalDate.now().minusDays(1)));

        // Act & Assert
        assertThrows(PromoCodeExpiredException.class, sub::calculateBillingPrice);
    }
}
