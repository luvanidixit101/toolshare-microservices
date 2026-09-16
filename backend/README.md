# ToolShare Backend Microservices ☕

> **Polyglot Spring Boot 3.3 / Java 21 Microservices Architecture**

This directory contains the 8 Spring Boot microservices that power the backend infrastructure of the ToolShare peer-to-peer rental platform.

---

## 🏗️ Architecture & Services Breakdown

| Service | Port | Database | Description | Main Class |
| :--- | :---: | :--- | :--- | :--- |
| **eureka-server** | `8761` | *None* | Service Registry & Discovery Server | `EurekaServerApplication` |
| **api-gateway** | `8080` | *None* | Centralized Request Routing & CORS Gateway | `ApiGatewayApplication` |
| **auth-service** | `8081` | `toolshare_auth` | User Authentication, JWT Tokens & OAuth2 | `AuthServiceApplication` |
| **user-service** | `8082` | `toolshare_user` | User Profiles, Account Details & Verification | `UserServiceApplication` |
| **tool-service** | `8083` | `toolshare_tool` | Tool Listings, Catalog, Categories & Rates | `ToolServiceApplication` |
| **booking-service** | `8084` | `toolshare_booking` | Rental Reservations & Status Management | `BookingServiceApplication` |
| **ai-service** | `8086` | `toolshare_ai` | Google Gemini AI Recommendation & Search Engine | `AiServiceApplication` |
| **payment-service** | `8087` | `toolshare_payment` | Rental Payments, Security Deposits & Payouts | `PaymentServiceApplication` |

---

## 🛠️ Tech Stack & Conventions

- **Framework**: Spring Boot 3.3.5 (api-gateway: 3.2.5)
- **Java Version**: Java 21
- **Service Discovery**: Netflix Eureka Client & Server
- **Routing**: Spring Cloud Gateway
- **Security**: Spring Security + JWT Validation + OAuth2 Resource Server
- **Database Access**: Spring Data JPA + Hibernate
- **Database**: PostgreSQL 16
- **API Specs**: SpringDoc OpenAPI 2.5 (Swagger UI enabled at `/swagger-ui.html` on each service port)
- **Utilities**: Lombok

---

## 📦 Package Layout Structure

Every service adheres to the standard layered package architecture:

```
src/main/java/com/toolshare/{service-name}/
├── config/           # Spring configuration, Security, CORS
├── controller/       # REST Controller layer with OpenAPI annotations
├── dto/             # Data Transfer Objects (Request/Response models)
├── exception/       # Custom business exceptions & @RestControllerAdvice
├── model/           # JPA Domain Entities
├── repository/      # Spring Data JPA Repository interfaces
├── security/        # JWT utilities, Spring Security filters
└── service/         # Business logic layer interfaces & implementations
```

---

## 🚀 Building & Running Microservices

### Prerequisites
- JDK 21 configured in environment (`JAVA_HOME`)
- Apache Maven 3.8+
- PostgreSQL database container running (Port `5432`)

### 1. Build All Services
```bash
mvn -f pom.xml clean package -DskipTests
```

### 2. Build Specific Service
```bash
mvn -f auth-service/pom.xml clean package
```

### 3. Run Specific Service
```bash
mvn -f auth-service/pom.xml spring-boot:run
```

---

## 🧪 Testing

To run unit tests across all backend microservices:
```bash
mvn -f pom.xml test
```
