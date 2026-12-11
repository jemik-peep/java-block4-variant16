package org.railway.tickets;

import lombok.extern.slf4j.Slf4j;
import net.datafaker.Faker;
import org.railway.tickets.billing.TicketBilling;
import org.railway.tickets.exception.DuplicateSubscriptionException;
import org.railway.tickets.exception.InsufficientFundsException;
import org.railway.tickets.exception.InvalidEmailException;
import org.railway.tickets.exception.InvalidSubscriptionException;
import org.railway.tickets.exception.PromoCodeExpiredException;
import org.railway.tickets.exception.SubscriptionNotFoundException;
import org.railway.tickets.model.CorporateTicketSubscription;
import org.railway.tickets.model.PassengerTicketSubscription;
import org.railway.tickets.model.PromoCode;
import org.railway.tickets.model.TicketOption;
import org.railway.tickets.model.TicketSubscription;
import org.railway.tickets.repository.SubscriptionRepository;
import org.railway.tickets.service.impl.EmailNotificationService;
import org.railway.tickets.service.impl.SmsNotificationService;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.IntStream;

@Slf4j
public class Main {
    private static final int GENERATED_COUNT = 30;

    public static void main(String[] args) throws Exception {
        boolean readOnly = args.length == 1 && "--read-only".equals(args[0]);
        if (args.length > 0 && !readOnly) throw new IllegalArgumentException("Допустим только --read-only");
        String url = "jdbc:h2:./data/skyservice_db";
        SubscriptionRepository repository = new SubscriptionRepository(
                readOnly ? url + ";IFEXISTS=TRUE;ACCESS_MODE_DATA=r" : url);
        if (!readOnly) repository.initDatabase();
        TicketBilling billing = new TicketBilling(repository, new EmailNotificationService(), new SmsNotificationService());
        if (!readOnly && billing.getDatabaseSize() == 0) {
            String first = generateFakeData(billing, GENERATED_COUNT);
            log.info("Первый запуск: создано {} заказов", GENERATED_COUNT);
            billing.processPaymentByEmail(first);
        } else {
            log.info("Чтение сохранённых заказов без генерации и оплаты");
        }
        log.info("Заказов в базе: {}", billing.getDatabaseSize());
        log.info("Стоимость заказов в реестре: {} руб.", String.format("%.2f", billing.calculateTotalRevenue()));
        log.info("Заказов в СВ: {}", billing.countByCarriageClass("СВ"));
        List<TicketSubscription> vip = billing.findVipClients(7000);
        log.info("VIP-заказов: {}", vip.size());
        for (TicketSubscription sub : vip) {
            log.info("VIP: {} | {} | {} руб.", sub.getPassengerName(), sub.getCarriageClass(),
                    String.format("%.2f", sub.calculateBillingPrice()));
        }
        demonstrateExceptions();
    }

    private static void demonstrateExceptions()
            throws DuplicateSubscriptionException, PromoCodeExpiredException, InsufficientFundsException {
        // Отдельная база гарантирует, что пример оплаты не затронет реальный заказ.
        SubscriptionRepository demoRepository = new SubscriptionRepository(
                "jdbc:h2:mem:exception_demo;DB_CLOSE_DELAY=-1");
        demoRepository.initDatabase();
        TicketBilling demoBilling = new TicketBilling(demoRepository,
                new EmailNotificationService(), new SmsNotificationService());

        log.info("=== Проверка некорректных данных (H2 в памяти) ===");
        TicketSubscription ticket = new PassengerTicketSubscription("Тест", "Купе", 2000, 10000);
        ticket.setPhone("+79000000001");
        try {
            demoBilling.registerSubscription("bad", ticket);
        } catch (InvalidEmailException e) {
            log.info("Регистрация отклонена. {}: {}", e.getClass().getSimpleName(), e.getMessage());
        }

        try {
            ticket.setPhone("123");
        } catch (InvalidSubscriptionException e) {
            log.info("Телефон 123 отклонён. {}: {}", e.getClass().getSimpleName(), e.getMessage());
        }

        try {
            new PassengerTicketSubscription("Тест", "Плацкарт", -1200, 10000);
        } catch (InvalidSubscriptionException e) {
            log.info("Заказ отклонён. {}: {}", e.getClass().getSimpleName(), e.getMessage());
        }

        try {
            demoBilling.processPaymentByEmail("unknown@example.com");
        } catch (SubscriptionNotFoundException e) {
            log.info("Оплата отклонена. {}: {}", e.getClass().getSimpleName(), e.getMessage());
        }
        log.info("Заказов в тестовой базе после проверок: {}", demoBilling.getDatabaseSize());
    }

    public static String generateFakeData(TicketBilling billing, int count) {
        Faker faker = new Faker(Locale.forLanguageTag("ru"));
        Random random = new Random(16L);
        String[] classes = {"Плацкарт", "Купе", "СВ"};
        String[] optionNames = {"Постельное бельё", "Горячий обед", "Трансфер до вокзала", "Приоритетная посадка"};
        double[] optionPrices = {250.0, 450.0, 900.0, 300.0};
        String[] promoCodes = {"RZD10", "EXPRESS15", "TRAVEL5", "RAIL20"};
        double[] promoDiscounts = {10.0, 15.0, 5.0, 20.0};

        String[] firstEmailHolder = new String[1];

        IntStream.range(0, count).forEach(i -> {
            String fullName = faker.name().fullName();
            String uniqueEmail = faker.internet().emailAddress("user" + (i + 1) + "_" + faker.number().digits(6));
            String carriage = classes[i % classes.length];
            double basePrice = 1500.0 + random.nextInt(25) * 100.0;
            double balance = 50000.0;

            TicketSubscription sub;
            if (i % 4 == 0) {
                int seats = 2 + random.nextInt(4);
                double corpDiscount = 10.0;
                sub = new CorporateTicketSubscription(
                        "ООО «" + faker.company().name().replace("\"", "") + "»",
                        carriage,
                        basePrice,
                        balance,
                        seats,
                        corpDiscount
                );
            } else {
                sub = new PassengerTicketSubscription(fullName, carriage, basePrice, balance);
            }

            sub.setPhone(String.format(Locale.ROOT, "+7900%07d", i + 1));
            int optIdx1 = random.nextInt(optionNames.length);
            int optIdx2 = (optIdx1 + 1 + random.nextInt(optionNames.length - 1)) % optionNames.length;
            sub.addOption(new TicketOption(optionNames[optIdx1], optionPrices[optIdx1]));
            sub.addOption(new TicketOption(optionNames[optIdx2], optionPrices[optIdx2]));

            int promoIdx = i % promoCodes.length;
            sub.addPromo(new PromoCode(
                    promoCodes[promoIdx],
                    "Акция Варианта 16",
                    promoDiscounts[promoIdx],
                    LocalDate.now().plusMonths(3)
            ));

            try {
                billing.registerSubscription(uniqueEmail, sub);
                if (firstEmailHolder[0] == null) {
                    firstEmailHolder[0] = uniqueEmail;
                }
            } catch (DuplicateSubscriptionException e) {
                log.warn("Дубликат при генерации {}: {}", uniqueEmail, e.getMessage());
            }
        });

        return firstEmailHolder[0];
    }
}
