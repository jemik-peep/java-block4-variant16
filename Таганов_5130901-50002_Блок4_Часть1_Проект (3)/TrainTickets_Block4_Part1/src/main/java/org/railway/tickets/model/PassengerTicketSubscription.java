package org.railway.tickets.model;

import lombok.Getter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.railway.tickets.exception.PromoCodeExpiredException;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@ToString(callSuper = true)
@SuperBuilder
public class PassengerTicketSubscription extends TicketSubscription {

    public PassengerTicketSubscription(String passengerName, String carriageClass, double baseTicketPrice, double balance) {
        super(passengerName, carriageClass, baseTicketPrice, balance);
    }

    @Override
    public double calculateBillingPrice() throws PromoCodeExpiredException {
        LocalDate today = LocalDate.now();
        BigDecimal price = BigDecimal.valueOf(baseTicketPrice)
                .multiply(BigDecimal.valueOf(getCarriageMultiplier()));

        for (TicketOption option : options) {
            price = price.add(BigDecimal.valueOf(option.getPrice()));
        }

        for (PromoCode promo : appliedPromos) {
            promo.validateNotExpired(today);
            BigDecimal discountFactor = BigDecimal.ONE.subtract(
                    BigDecimal.valueOf(promo.getDiscountPercent()).divide(BigDecimal.valueOf(100.0))
            );
            price = price.multiply(discountFactor);
        }
        return roundMoney(price);
    }
}
