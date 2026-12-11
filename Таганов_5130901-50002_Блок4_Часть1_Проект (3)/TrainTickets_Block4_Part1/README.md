# Железнодорожные билеты • Блок 4, часть 1 • Вариант 16

Java 17+, Maven, JDBC и H2 2.3.232. Откройте в IntelliJ IDEA папку с этим pom.xml.
Из неё же выполняйте команды, чтобы оба запуска обращались к одному файлу базы.

```sh
mvn clean test
mvn package
java -jar target/railway-tickets-lab4-v16.jar
java -jar target/railway-tickets-lab4-v16.jar --read-only
```

Первый запуск на пустой базе создаёт 30 заказов и оплачивает один из них. Уведомления
email и SMS имитируются в консоли. Повторный запуск показывает сохранённые записи.
Для запуска с флагом --read-only нужен файл data/skyservice_db.mv.db, созданный первым запуском.
Для демонстрации с чистого листа достаточно другой пустой рабочей папки.

В resources/schema.sql описаны заказ, его опции и дополнительные промокоды.
SubscriptionRepository работает с JDBC. TicketBilling использует репозиторий для регистрации,
оплаты и аналитики. SubscriptionRepositoryTest проверяет запись и восстановление заказов
в отдельной H2 в памяти. TicketBillingTest проверяет сценарии кассы.
