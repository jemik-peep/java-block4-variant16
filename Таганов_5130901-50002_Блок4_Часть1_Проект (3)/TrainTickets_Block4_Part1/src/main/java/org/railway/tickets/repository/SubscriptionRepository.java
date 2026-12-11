package org.railway.tickets.repository;

import org.railway.tickets.exception.*;
import org.railway.tickets.model.*;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public class SubscriptionRepository {
    private final String url;

    public SubscriptionRepository(String url) {
        this.url = url;
    }

    private Connection open() throws SQLException {
        return DriverManager.getConnection(url, "sa", "");
    }

    public void initDatabase() {
        try (InputStream schema = getClass().getResourceAsStream("/schema.sql");
             Connection connection = open()) {
            if (schema == null) throw new IOException("Отсутствует schema.sql");
            for (String ddl : new String(schema.readAllBytes(), StandardCharsets.UTF_8).split(";")) {
                if (!ddl.isBlank()) {
                    try (PreparedStatement statement = connection.prepareStatement(ddl)) {
                        statement.execute();
                    }
                }
            }
        } catch (IOException | SQLException e) {
            throw new DataAccessException("Не удалось создать таблицы H2", e);
        }
    }

    public void save(String email, TicketSubscription sub) throws DuplicateSubscriptionException {
        try (Connection c = open()) {
            c.setAutoCommit(false);
            try {
                insertOrder(c, email, sub);
                insertChildren(c, email, sub);
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) {
                throw new DuplicateSubscriptionException("Email уже зарегистрирован: " + email);
            }
            throw new DataAccessException("Не удалось сохранить заказ", e);
        }
    }

    private void insertOrder(Connection c, String email, TicketSubscription sub) throws SQLException {
        String sql = """
                INSERT INTO subscriptions(email, phone, owner_name, sub_type, plan_name, base_price,
                    balance, licenses_count, corporate_discount, promo_code, promo_discount,
                    promo_description, promo_expiry) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
                """;
        CorporateTicketSubscription company = sub instanceof CorporateTicketSubscription corporate ? corporate : null;
        PromoCode promo = sub.getAppliedPromos().isEmpty() ? null : sub.getAppliedPromos().get(0);
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setString(1, email);
            s.setString(2, sub.getPhone());
            s.setString(3, sub.getPassengerName());
            s.setString(4, company == null ? "USER" : "CORPORATE");
            s.setString(5, sub.getCarriageClass());
            s.setDouble(6, sub.getBaseTicketPrice());
            s.setDouble(7, sub.getBalance());
            s.setInt(8, company == null ? 1 : company.getSeatsCount());
            s.setDouble(9, company == null ? 0 : company.getCorporateDiscountPercent());
            bindPromo(s, 10, promo);
            s.executeUpdate();
        }
    }

    private void bindPromo(PreparedStatement s, int start, PromoCode p) throws SQLException {
        s.setString(start, p == null ? null : p.getCode());
        s.setObject(start + 1, p == null ? null : p.getDiscountPercent());
        s.setString(start + 2, p == null ? null : p.getDescription());
        s.setObject(start + 3, p == null ? null : p.getExpirationDate());
    }

    private void insertChildren(Connection c, String email, TicketSubscription sub) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "INSERT INTO subscription_options(subscription_email, option_name, option_price) VALUES (?,?,?)")) {
            for (TicketOption option : sub.getOptions()) {
                s.setString(1, email);
                s.setString(2, option.getOptionName());
                s.setDouble(3, option.getPrice());
                s.addBatch();
            }
            s.executeBatch();
        }
        try (PreparedStatement s = c.prepareStatement("""
                INSERT INTO additional_promos(subscription_email, promo_code, promo_discount, promo_description,
                    promo_expiry) VALUES (?,?,?,?,?)
                """)) {
            for (int i = 1; i < sub.getAppliedPromos().size(); i++) {
                s.setString(1, email);
                bindPromo(s, 2, sub.getAppliedPromos().get(i));
                s.addBatch();
            }
            s.executeBatch();
        }
    }

    public Optional<TicketSubscription> findByEmail(String email) {
        return read("SELECT * FROM subscriptions WHERE email = ?", email).stream().findFirst();
    }

    public List<TicketSubscription> findAll() {
        return read("SELECT * FROM subscriptions ORDER BY email", null);
    }

    private List<TicketSubscription> read(String sql, String email) {
        List<TicketSubscription> result = new ArrayList<>();
        try (Connection c = open(); PreparedStatement s = c.prepareStatement(sql)) {
            if (email != null) s.setString(1, email);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    String owner = r.getString("owner_name");
                    String plan = r.getString("plan_name");
                    double price = r.getDouble("base_price");
                    double balance = r.getDouble("balance");
                    TicketSubscription sub = "CORPORATE".equals(r.getString("sub_type"))
                            ? new CorporateTicketSubscription(owner, plan, price, balance,
                                r.getInt("licenses_count"), r.getDouble("corporate_discount"))
                            : new PassengerTicketSubscription(owner, plan, price, balance);
                    sub.setPhone(r.getString("phone"));
                    if (r.getString("promo_code") != null) sub.addPromo(readPromo(r));
                    loadChildren(c, r.getString("email"), sub);
                    result.add(sub);
                }
            }
            return result;
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось прочитать заказ", e);
        }
    }

    private PromoCode readPromo(ResultSet r) throws SQLException {
        return new PromoCode(r.getString("promo_code"), r.getString("promo_description"),
                r.getDouble("promo_discount"), r.getObject("promo_expiry", LocalDate.class));
    }

    private void loadChildren(Connection c, String email, TicketSubscription sub) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "SELECT option_name, option_price FROM subscription_options WHERE subscription_email=? ORDER BY id")) {
            s.setString(1, email);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) sub.addOption(new TicketOption(r.getString(1), r.getDouble(2)));
            }
        }
        try (PreparedStatement s = c.prepareStatement(
                "SELECT * FROM additional_promos WHERE subscription_email=? ORDER BY id")) {
            s.setString(1, email);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) sub.addPromo(readPromo(r));
            }
        }
    }

    public void debit(String email, double amount) throws InsufficientFundsException {
        try (Connection c = open(); PreparedStatement s = c.prepareStatement(
                "UPDATE subscriptions SET balance = balance - ? WHERE email = ? AND balance >= ?")) {
            BigDecimal price = BigDecimal.valueOf(amount);
            s.setBigDecimal(1, price);
            s.setString(2, email);
            s.setBigDecimal(3, price);
            if (s.executeUpdate() == 0) throw new InsufficientFundsException("Недостаточно средств");
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось списать средства", e);
        }
    }
}
