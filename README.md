BDSHKA

Что это bdshka — маленькая СУБД на Java 21. Она понимает простые SQL-запросы и общается с клиентами по протоколу PostgreSQL 3.0, поэтому подключиться к ней можно обычным psql или JDBC-драйвером PostgreSQL, как к настоящей базе.

Возможности

- Создание и удаление таблиц.
- Добавление, изменение, удаление и чтение строк: INSERT, UPDATE, DELETE, SELECT.
- Первичный ключ, с быстрым поиском через B-дерево.
- Хранение на диске.
- 14 типов данных.
- Несколько клиентов одновременно.

Запуск Нужны Java 21 и Maven. Сборка и запуск: mvn clean package exec:java -Dexec.mainClass=org.bdshka.Main Или через Docker: docker build -t bdshka . затем docker run -p 4455:4455 bdshka Сервер слушает порт 4455. 

Подключение psql "host=localhost port=4455 user=postgres dbname=testdb sslmode=disable" sslmode=disable обязателен: SSL не поддержан.

Примеры 

SQL CREATE TABLE users (id INT PRIMARY KEY, name VARCHAR);

 INSERT INTO users VALUES (1, 'Alice');

INSERT INTO users (id, name) VALUES (2, 'Bob'); 

SELECT * FROM users; 

SELECT name FROM users WHERE id = 1;

UPDATE users SET name = 'Bobby' WHERE id = 2;

 DELETE FROM users WHERE id = 1;

 DROP TABLE IF EXISTS users;

Правила: у таблицы обязателен PRIMARY KEY; имена без кавычек, регистр не важен; WHERE — только одно равенство колонка = значение (без WHERE команда затрагивает все строки); значения — только литералы: числа, 'строки', TRUE/FALSE, NULL; INSERT — одна строка за запрос.

Типы данных SMALLINT (INT2) — целое, 2 байта INT (INTEGER, INT4) — целое, 4 байта BIGINT (INT8) — целое, 8 байт REAL (FLOAT4) — дробное, 4 байта DOUBLE (DOUBLE PRECISION, FLOAT8) — дробное, 8 байт FLOAT(p) — при p от 1 до 24 это REAL, от 25 до 53 — DOUBLE DECIMAL (NUMERIC) — точное дробное число BOOLEAN (BOOL) — TRUE или FALSE CHAR(n) (CHARACTER) — строка фиксированной длины, без n длина 1 VARCHAR(n) (CHARACTER VARYING) — строка до n символов, без n — без ограничения TEXT — строка без ограничения DATE — дата, например '2026-12-17' TIME (TIME WITHOUT TIME ZONE) — время, например '10:30:00' TIMESTAMP (TIMESTAMP WITHOUT TIME ZONE) — дата и время, например '2026-12-17T10:30:00' BYTEA — двоичные данные (пока нельзя вставить через SQL)

Как это устроено Запрос проходит через три слоя: сеть, SQL, хранилище.

1. Сетевой слой (server) Слушает порт 4455 и говорит на протоколе PostgreSQL. Каждое соединение обслуживает отдельный виртуальный поток. MessageReader читает сообщения клиента, MessageWriter отправляет ответы, ConnectionHandler ведёт диалог: приветствие, приём запросов, отправка результатов или ошибок. QueryResultEncoder превращает результат в сообщения протокола: описание колонок, строки данных, отметка о выполнении.
2. SQL-слой (sql и engine) SqlParser разбирает текст запроса на команды с помощью библиотеки JSqlParser. Сессия движка для каждой команды выбирает исполнителя: CreateTable, Insert, Update, Delete, Select или DropTable. Исполнитель проверяет запрос, приводит значения к типам колонок (TypeMapper — имена типов, ColumnValueConverter — сами значения) и обращается к хранилищу. Неподдерживаемые конструкции отклоняются с понятной ошибкой.
3. Слой хранения (storage) Storage управляет таблицами.  Таблица хранит строки на страницах по 8 КБ: строки растут с конца страницы, каталог слотов — с начала. Первичный ключ индексируется B-деревом, поэтому поиск по ключу быстрый. RecordCodec кодирует строки в байты и обратно, проверяя типы, NOT NULL, длину строк и уникальность ключа.

Путь запроса целиком: клиент шлёт SQL, сервер читает сообщение, парсер разбирает, исполнитель выполняет, хранилище читает или меняет страницы, результат кодируется в протокол и уходит клиенту.

Ограничения Нет транзакций, JOIN, ORDER BY, LIMIT, GROUP BY, агрегатов, ALTER TABLE и индексов кроме первичного ключа. INSERT принимает только одну строку и только литералы. WHERE — только одно равенство.

Авторы: Leonid Guryanov, Eduard Baturin, Andrei Arlovski, 2026.