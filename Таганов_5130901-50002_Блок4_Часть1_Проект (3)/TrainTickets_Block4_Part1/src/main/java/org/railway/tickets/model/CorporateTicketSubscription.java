package org.railway.tickets.model;

import lombok.Getter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.railway.tickets.exception.InvalidSubscriptionException;
import org.railway.tickets.exception.PromoCodeExpiredException;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@ToString(callSuper = true)
@SuperBuilder
public class CorporateTicketSubscription extends TicketSubscription {
    private final int seatsCount;
    private final double corporateDiscountPercent;

    public CorporateTicketSubscription(String companyName,
                                       String carriageClass,
                                       double baseTicketPrice,
                                       double corporateLimit,
                                       int seatsCount,
                                       double corporateDiscountPercent) {
        super(companyName, carriageClass, baseTicketPrice, corporateLimit);
        if (seatsCount <= 0) {
            throw new InvalidSubscriptionException("Количество корпоративных мест должно быть больше 0.");
        }
        if (corporateDiscountPercent < 0.0 || corporateDiscountPercent > 90.0) {
            throw new InvalidSubscriptionException("Корпоративная скидка должна быть от 0% до 90%.");
        }
        this.seatsCount = seatsCount;
        this.corporateDiscountPercent = corporateDiscountPercent;
    }

    @Override
    public double calculateBillingPrice() throws PromoCodeExpiredException {
        LocalDate today = LocalDate.now();
        BigDecimal baseTicketsSum = BigDecimal.valueOf(baseTicketPrice)
                .multiply(BigDecimal.valueOf(getCarriageMultiplier()))
                .multiply(BigDecimal.valueOf(seatsCount));

        BigDecimal optionsSum = BigDecimal.ZERO;
        for (TicketOption option : options) {
            optionsSum = optionsSum.add(BigDecimal.valueOf(option.getPrice()).multiply(BigDecimal.valueOf(seatsCount)));
        }

        BigDecimal total = baseTicketsSum.add(optionsSum);

        BigDecimal corpFactor = BigDecimal.ONE.subtract(
                BigDecimal.valueOf(corporateDiscountPercent).divide(BigDecimal.valueOf(100.0))
        );
        total = total.multiply(corpFactor);

        for (PromoCode promo : appliedPromos) {
            promo.validateNotExpired(today);
            BigDecimal promoFactor = BigDecimal.ONE.subtract(
                    BigDecimal.valueOf(promo.getDiscountPercent()).divide(BigDecimal.valueOf(100.0))
            );
            total = total.multiply(promoFactor);
        }
        return roundMoney(total);
    }
}
