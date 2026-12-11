package org.railway.tickets.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.railway.tickets.exception.InvalidSubscriptionException;

@Getter
@Setter
@ToString
@Builder
public class TicketOption {
    private final String optionName;
    private double price;

    public TicketOption(String optionName, double price) {
        if (optionName == null || optionName.isBlank()) {
            throw new InvalidSubscriptionException("Название дополнительной услуги билета не может быть пустым.");
        }
        validatePrice(price);
        this.optionName = optionName.trim();
        this.price = price;
    }

    public void setPrice(double price) {
        validatePrice(price);
        this.price = price;
    }

    private static void validatePrice(double price) {
        if (Double.isNaN(price) || Double.isInfinite(price) || price < 0.0) {
            throw new InvalidSubscriptionException(
                    "Стоимость опции билета должна быть конечным неотрицательным числом. Передано: " + price
            );
        }
    }
}
