# ToolShare 🛠️

> **A Polyglot Microservices-Based Peer-to-Peer Tool Sharing & Rental Platform**

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Spring Cloud](https://img.shields.io/badge/Spring%20Cloud-2023.0.3-green.svg)](https://spring.io/projects/spring-cloud)
[![React](https://img.shields.io/badge/React-18.3-blue.svg)](https://react.dev/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5.5-blue.svg)](https://www.typescriptlang.org/)
[![Vite](https://img.shields.io/badge/Vite-5.4-purple.svg)](https://vitejs.dev/)
[![Tailwind CSS](https://img.shields.io/badge/Tailwind-3.4-38bdf8.svg)](https://tailwindcss.com/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16%20(Neon)-blue.svg)](https://neon.tech/)
[![Razorpay](https://img.shields.io/badge/Razorpay-Payments-02042B.svg)](https://razorpay.com/)
[![Gemini AI](https://img.shields.io/badge/Google%20Gemini-AI%20Powered-8E75B2.svg)](https://ai.google.dev/)

---

## 📌 Overview

**ToolShare** is a full-stack peer-to-peer (P2P) tool sharing and equipment rental marketplace. It connects homeowners, craftspeople, and tool owners with renters needing specialized tools—saving money, reducing waste, and enabling secure local rentals.

The backend uses a **microservices architecture** built with **Java 21**, **Spring Boot 3.3.5** (`api-gateway` on 3.2.5), **Spring Cloud Gateway**, **Netflix Eureka**, and **PostgreSQL** (configured for **Neon Cloud PostgreSQL** or local PostgreSQL via `.env`). The frontend is a **React 18 + TypeScript SPA** powered by **Vite** and **Tailwind CSS**, featuring **Razorpay** payment checkout, **Google OAuth2** login, **Google Gemini AI** chat & recommendations, and full client/server validation.

---

## ✨ Key Features

- 🔐 **Authentication & Security**:
  - JWT access/refresh token authentication with expiry checking on the client.
  - Google OAuth2 Single Sign-On (`GoogleLoginButton`) and Forgot Password flow.
  - Role-Based Access Control (RBAC) with `ProtectedRoute` (`requireAdmin` for `/admin` Admin Dashboard).
  - Strict input validation: `+91` 10-digit Indian mobile number validation (`^[6-9]\d{9}$`), password complexity checks, email validation, and Terms & Privacy consent on registration.
- 🧰 **Tool Catalog & Search**:
  - Create, edit, and manage tool listings (`MyTools`, `AddTool`, `EditTool`) with price/deposit limits, negative-number guards, and character counters.
  - Debounced search (`400ms`), category/location filtering, sorting, and pagination (`ToolsList`).
- 📅 **Booking Lifecycle & Real-Time Notifications**:
  - End-to-end booking workflow (`PENDING` → `APPROVED` / `REJECTED` → `ACTIVE` → `COMPLETED` / `CANCELLED`) with automatic pending booking expiry and date conflict locking.
  - Persistent in-app notifications (`NotificationService`) for booking requests, approvals, rejections, cancellations, and review prompts.
- 💳 **Razorpay Payment Integration**:
  - Integrated Razorpay Standard Checkout (`CheckoutModal`) supporting UPI/QR, Cards, Net Banking, and Wallets.
  - Tracks both `payerId` and tool `ownerId` per payment (`PaymentService`), with authorization checks so only the payer, owner, or admin can access or confirm a payment.
  - Receipt verification page (`/payments/success`) with print support.
- 🤖 **AI Assistant & Recommendations**:
  - Floating AI Chat assistant (`AIChat`) and `ai-service` powered by Google Gemini AI.
- 📄 **Legal & Compliance Pages**:
  - Dedicated Terms of Service (`/terms`) and Privacy Policy (`/privacy`) routes linked from Registration and Footer.
- 🌐 **Service Discovery & API Gateway**:
  - Dynamic service registration via Netflix Eureka (`8761`) and unified routing via Spring Cloud Gateway (`8080`).

---

## 🏗️ System Architecture

```mermaid
graph TD
    Client[React 18 SPA Frontend / Port 5173] --> Gateway[API Gateway / Port 8080]

    subgraph Service Discovery
        Eureka[Eureka Server / Port 8761]
    end

    subgraph Backend Microservices
        AuthService[Auth Service / Port 8081]
        UserService[User Service / Port 8082]
        ToolService[Tool Service / Port 8083]
        BookingService[Booking Service / Port 8084]
        AIService[AI Service / Port 8086]
        PaymentService[Payment Service / Port 8087]
    end

    Gateway -->|/api/auth/**| AuthService
    Gateway -->|/api/users/** & /api/profile/**| UserService
    Gateway -->|/api/tools/**| ToolService
    Gateway -->|/api/bookings/**| BookingService
    Gateway -->|/api/ai/**| AIService
    Gateway -->|/api/payments/**| PaymentService

    AuthService -.->|Register| Eureka
    UserService -.->|Register| Eureka
    ToolService -.->|Register| Eureka
    BookingService -.->|Register| Eureka
    AIService -.->|Register| Eureka
    PaymentService -.->|Register| Eureka

    subgraph PostgreSQL Databases
        DBAuth[(toolshare_auth)]
        DBUser[(toolshare_user)]
        DBTool[(toolshare_tool)]
        DBBooking[(toolshare_booking)]
        DBPayment[(toolshare_payment)]
    end

    AuthService --> DBAuth
    UserService --> DBUser
    ToolService --> DBTool
    BookingService --> DBBooking
    PaymentService --> DBPayment
```

---

## 🧩 Microservices & Ports

| Component / Service | Port | Description | Database |
| :--- | :---: | :--- | :--- |
| **Eureka Server** | `8761` | Service Registry & Discovery Server | *N/A* |
| **API Gateway** | `8080` | Unified API Gateway & CORS / Routing | *N/A* |
| **Auth Service** | `8081` | Registration, Login, JWT, Google OAuth2 | `toolshare_auth` |
| **User Service** | `8082` | User Profiles, Account Management & Preferences | `toolshare_user` |
| **Tool Service** | `8083` | Tool Listings, Categories, Search & Availability | `toolshare_tool` |
| **Booking Service** | `8084` | Reservations, Conflict Locking, Notifications | `toolshare_booking` |
| **AI Service** | `8086` | Gemini AI Chat, Smart Search & Recommendations | *N/A* |
| **Payment Service** | `8087` | Razorpay/Mock Transactions, Owner Payout Tracking | `toolshare_payment` |
| **Frontend SPA** | `5173` | React 18 + TypeScript + Vite + Tailwind CSS | *N/A* |

---

## ⚡ Quick Start & Development

### 📋 Prerequisites

- **Java Development Kit (JDK) 21** (required for Spring Boot 3.3 runtime)
- **Apache Maven 3.8+**
- **Node.js 18+** & **npm 9+**
- **PostgreSQL 16** (or **Neon Cloud PostgreSQL** credentials in `.env`)

---

### ⚙️ Environment Configuration

1. **Copy the environment template**:
   ```bash
   cp .env.example .env
   ```

2. **Configure variables in `.env`** (see `.env.example` for all options):
   - **Database**: `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, and service DB names (`AUTH_DB_NAME`, `USER_DB_NAME`, `TOOL_DB_NAME`, `BOOKING_DB_NAME`, `PAYMENT_DB_NAME`)
   - **Security**: `JWT_SECRET` (min 32 bytes), `GOOGLE_CLIENT_ID`
   - **AI**: `GEMINI_API_KEY`
   - **Frontend / Payments**: `VITE_API_BASE_URL=http://localhost:8080/api`, `VITE_USE_MOCK=false`, `VITE_GOOGLE_CLIENT_ID`, `VITE_RAZORPAY_KEY_ID`

---

### 🚀 Building & Running

#### 1. Build All Backend Services
```bash
mvn -f backend/pom.xml clean package -DskipTests
```

#### 2. Start Microservices (In Order)
> Always start **Eureka Server (`8761`)** first and wait ~10–15 seconds before starting the remaining services.

```bash
# 1. Service Discovery
mvn -f backend/eureka-server/pom.xml spring-boot:run

# 2. Core Microservices (separate terminals)
mvn -f backend/auth-service/pom.xml spring-boot:run
mvn -f backend/user-service/pom.xml spring-boot:run
mvn -f backend/tool-service/pom.xml spring-boot:run
mvn -f backend/booking-service/pom.xml spring-boot:run
mvn -f backend/ai-service/pom.xml spring-boot:run
mvn -f backend/payment-service/pom.xml spring-boot:run

# 3. API Gateway
mvn -f backend/api-gateway/pom.xml spring-boot:run
```

#### 3. Start Frontend Application
```bash
cd frontend
npm install
npm run dev
```

#### 4. Access the Platform
- **Frontend UI**: [http://localhost:5173](http://localhost:5173)
- **API Gateway**: [http://localhost:8080](http://localhost:8080)
- **Eureka Dashboard**: [http://localhost:8761](http://localhost:8761)

---

## 🛠️ API & OpenAPI Documentation

Each backend service provides Swagger UI documentation when running:

- **Auth Service**: `http://localhost:8081/swagger-ui.html`
- **User Service**: `http://localhost:8082/swagger-ui.html`
- **Tool Service**: `http://localhost:8083/swagger-ui.html`
- **Booking Service**: `http://localhost:8084/swagger-ui.html`
- **AI Service**: `http://localhost:8086/swagger-ui.html`
- **Payment Service**: `http://localhost:8087/swagger-ui.html`

### Postman Collection
Pre-configured Postman files are included in the repository root:
- `toolshare-postman-collection.json`
- `toolshare-postman-environment.json`

---

## 🧪 Testing & Code Quality

### Backend
```bash
# Run tests across all backend modules
mvn -f backend/pom.xml test

# Run tests for a specific service
mvn -f backend/payment-service/pom.xml test
mvn -f backend/booking-service/pom.xml test
```

### Frontend
```bash
cd frontend

# ESLint check
npm run lint

# TypeScript typecheck
npm run typecheck

# Production build
npm run build
```

---

## 📁 Repository Structure

```text
ToolShareIntern/
├── backend/                          # Java 21 / Spring Boot Microservices (see backend/README.md)
│   ├── ai-service/                   # Gemini AI Chat & Recommendations (Port 8086)
│   ├── api-gateway/                  # Spring Cloud API Gateway (Port 8080)
│   ├── auth-service/                 # JWT Auth, Registration & Google OAuth2 (Port 8081)
│   ├── booking-service/              # Reservations, Conflict Locking & Notifications (Port 8084)
│   ├── eureka-server/                # Netflix Eureka Service Discovery (Port 8761)
│   ├── payment-service/              # Razorpay / Payment Records & Owner Tracking (Port 8087)
│   ├── tool-service/                 # Tool Listings, Categories & Availability (Port 8083)
│   ├── user-service/                 # User Profiles & Account Preferences (Port 8082)
│   ├── README.md                     # Backend documentation
│   └── pom.xml                       # Parent Maven POM
├── frontend/                         # React 18 + TypeScript + Vite SPA (see frontend/README.md)
│   ├── src/
│   │   ├── components/               # Reusable UI, layout, tools & CheckoutModal
│   │   ├── context/                  # AuthContext
│   │   ├── hooks/                    # Custom hooks
│   │   ├── pages/                    # admin, auth, bookings, chat, home, legal, payments, profile, tools
│   │   ├── services/                 # Axios API services & DTO mappers
│   │   ├── types/                    # TypeScript interfaces
│   │   └── utils/                    # Formatters, validators & helpers
│   ├── package.json
│   ├── tailwind.config.js
│   ├── tsconfig.json
│   ├── vite.config.ts
│   └── README.md                     # Frontend documentation
├── .env.example                      # Environment variables template
├── AGENTS.md                         # Codebase guide & conventions
├── HOW_TO_RUN.md                     # Detailed launch guide
├── PRODUCTION.md                     # Production deployment guide
├── toolshare-postman-collection.json
├── toolshare-postman-environment.json
└── README.md
```

---

## 📖 Additional Documentation

- **[HOW_TO_RUN.md](HOW_TO_RUN.md)** — Developer launch guide & troubleshooting
- **[PRODUCTION.md](PRODUCTION.md)** — Production deployment & security checklist
- **[AGENTS.md](AGENTS.md)** — Codebase conventions & architecture reference
- **[backend/README.md](backend/README.md)** — Backend microservices details
- **[frontend/README.md](frontend/README.md)** — Frontend React application details
