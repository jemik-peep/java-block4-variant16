package org.railway.tickets.model;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.railway.tickets.exception.InsufficientFundsException;
import org.railway.tickets.exception.InvalidSubscriptionException;
import org.railway.tickets.exception.PromoCodeExpiredException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Getter
@Setter
@ToString
@SuperBuilder
public abstract class TicketSubscription {
    protected final String passengerName;
    protected final String carriageClass;
    protected final double baseTicketPrice;
    protected double balance;
    private String phone;

    public void setPhone(String phone) {
        if (phone == null || !phone.matches("[+][1-9][0-9]{7,14}")) {
            throw new InvalidSubscriptionException("Телефон должен содержать + и от 8 до 15 цифр.");
        }
        this.phone = phone;
    }


    @lombok.Builder.Default
    protected final List<TicketOption> options = new ArrayList<>();

    @lombok.Builder.Default
    protected final List<PromoCode> appliedPromos = new ArrayList<>();

    protected TicketSubscription(String passengerName, String carriageClass, double baseTicketPrice, double balance) {
        if (passengerName == null || passengerName.isBlank()) {
            throw new InvalidSubscriptionException("ФИО пассажира / название организации не может быть пустым.");
        }
        if (carriageClass == null || carriageClass.isBlank()) {
            throw new InvalidSubscriptionException("Класс вагона не может быть пустым.");
        }
        if (Double.isNaN(baseTicketPrice) || Double.isInfinite(baseTicketPrice) || baseTicketPrice <= 0.0) {
            throw new InvalidSubscriptionException(
                    "Базовая стоимость билета должна быть строго больше 0. Передано: " + baseTicketPrice
            );
        }
        if (Double.isNaN(balance) || Double.isInfinite(balance) || balance < 0.0) {
            throw new InvalidSubscriptionException("Баланс / лимит клиента не может быть отрицательным.");
        }
        this.passengerName = passengerName.trim();
        this.carriageClass = carriageClass.trim();
        this.baseTicketPrice = baseTicketPrice;
        this.balance = balance;
        this.options = new ArrayList<>();
        this.appliedPromos = new ArrayList<>();
    }

    public void addOption(TicketOption option) {
        if (option == null) {
            throw new IllegalArgumentException("Переданная допуслуга билета не может быть null.");
        }
        options.add(option);
    }

    public void addPromo(PromoCode promo) {
        if (promo == null) {
            throw new IllegalArgumentException("Переданный промокод не может быть null.");
        }
        appliedPromos.add(promo);
    }

    public List<TicketOption> getOptions() {
        return Collections.unmodifiableList(options);
    }

    public List<PromoCode> getAppliedPromos() {
        return Collections.unmodifiableList(appliedPromos);
    }

    public String getNormalizedCarriageClass() {
        return switch (carriageClass.trim().toLowerCase()) {
            case "плацкарт", "platzkart" -> "ПЛАЦКАРТ";
            case "купе", "coupe" -> "КУПЕ";
            case "св", "sv", "premium" -> "СВ";
            default -> throw new InvalidSubscriptionException("Неизвестный класс вагона: " + carriageClass);
        };
    }

    protected double getCarriageMultiplier() {
        return switch (getNormalizedCarriageClass()) {
            case "ПЛАЦКАРТ" -> 1.0;
            case "КУПЕ" -> 1.7;
            case "СВ" -> 2.8;
            default -> throw new InvalidSubscriptionException("Неизвестный класс вагона: " + carriageClass);
        };
    }

    protected static double roundMoney(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    public void charge(double amount) throws InsufficientFundsException {
        if (balance < amount) {
            throw new InsufficientFundsException(
                    "Недостаточно средств у '" + passengerName + "': требуется "
                            + String.format("%.2f", amount) + " руб., доступно "
                            + String.format("%.2f", balance) + " руб."
            );
        }
        balance = roundMoney(BigDecimal.valueOf(balance).subtract(BigDecimal.valueOf(amount)));
    }

    public abstract double calculateBillingPrice() throws PromoCodeExpiredException;

    public double calculateBillingPrice(LocalDate date) throws PromoCodeExpiredException {
        for (PromoCode promo : appliedPromos) {
            promo.validateNotExpired(date);
        }
        return calculateBillingPrice();
    }
}
