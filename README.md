# PetCare_2021127
Εργασία κατανεμημένων συστημάτων-PetCare. ΑΜ 2021127 Δήμος Αθανάσιος.

## Stack

- Java 21, Spring Boot 3.4, Maven
- Spring Data JPA with an in-memory H2 database (development)

## Build and run

```bash
mvn test              # run the tests
mvn spring-boot:run   # start the app on http://localhost:8080
```

Check that it is running:

```bash
curl http://localhost:8080/api/health
# {"status":"UP","service":"petcare"}
```

The H2 console is at http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:petcare`, user `sa`, no password).

## Project layout

```
src/main/java/gr/petcare
├── PetCareApplication.java   entry point
├── model/                    Owner, Pet entities
├── repository/               Spring Data repositories
└── web/                      REST controllers
```
