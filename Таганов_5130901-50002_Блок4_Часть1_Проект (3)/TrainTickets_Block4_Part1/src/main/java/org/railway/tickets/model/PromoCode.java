package org.railway.tickets.model;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;
import org.railway.tickets.exception.InvalidPromoCodeException;
import org.railway.tickets.exception.PromoCodeExpiredException;

import java.time.LocalDate;
import java.util.regex.Pattern;

@Getter
@ToString
@Builder
public class PromoCode {
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]{3,20}$");

    private final String code;
    private final String description;
    private final double discountPercent;
    private final LocalDate expirationDate;

    public PromoCode(String code, String description, double discountPercent, LocalDate expirationDate) {
        if (code == null || code.isBlank() || !CODE_PATTERN.matcher(code).matches()) {
            throw new InvalidPromoCodeException(
                    "Некорректный промокод: допускаются только заглавные латинские буквы, цифры, '_' и '-' без пробелов (3-20 символов)."
            );
        }
        if (Double.isNaN(discountPercent) || Double.isInfinite(discountPercent)
                || discountPercent <= 0.0 || discountPercent > 100.0) {
            throw new InvalidPromoCodeException(
                    "Скидка по промокоду должна быть в диапазоне (0; 100]%. Передано: " + discountPercent
            );
        }
        if (expirationDate == null) {
            throw new InvalidPromoCodeException("Дата окончания действия промокода не может быть null.");
        }
        this.code = code.trim();
        this.description = (description == null || description.isBlank()) ? "Специальная скидка РЖД" : description.trim();
        this.discountPercent = discountPercent;
        this.expirationDate = expirationDate;
    }

    public void validateNotExpired(LocalDate currentDate) throws PromoCodeExpiredException {
        if (expirationDate.isBefore(currentDate)) {
            throw new PromoCodeExpiredException(
                    "Срок действия промокода '" + code + "' истёк " + expirationDate + "."
            );
        }
    }
}
