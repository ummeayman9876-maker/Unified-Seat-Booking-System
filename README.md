# Unified Seat Booking System

Bus, train and flight seat booking in one Java Swing desktop application with an embedded H2 database.

## Run
Needs JDK 17 or newer.

- Windows: double-click `run.bat`
- Linux / macOS: `./run.sh`
- Tests: `./run-tests.sh` (Linux / macOS)

Demo accounts (change or remove before any real use): `demo / demo1234`, `admin / admin123`.

Data is stored in `data/`. Delete that folder to start again with fresh demo trips
(demo trips cover the 14 days after first launch).

## Layout
- `src/com/usbs/model`   data classes
- `src/com/usbs/db`      JDBC, schema, demo data
- `src/com/usbs/service` booking rules
- `src/com/usbs/ui`      Swing screens
- `test/`                automated tests
- `lib/h2.jar`           H2 Database 2.2.220 (MPL 2.0 / EPL 1.0, https://h2database.com)

Payments are simulated. Operators, trips, fares and refund rules are fictional sample data.
