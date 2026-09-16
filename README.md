# ToolShare 🛠️

> **A Polyglot Microservices-Based Peer-to-Peer Tool Sharing & Rental Platform**

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Spring Cloud](https://img.shields.io/badge/Spring%20Cloud-2023.0.3-green.svg)](https://spring.io/projects/spring-cloud)
[![React](https://img.shields.io/badge/React-18-blue.svg)](https://react.dev/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5.5-blue.svg)](https://www.typescriptlang.org/)
[![Vite](https://img.shields.io/badge/Vite-5.4-purple.svg)](https://vitejs.dev/)
[![Tailwind CSS](https://img.shields.io/badge/Tailwind-3.4-38bdf8.svg)](https://tailwindcss.com/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue.svg)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ed.svg)](https://www.docker.com/)
[![Gemini AI](https://img.shields.io/badge/Google%20Gemini-AI%20Powered-8E75B2.svg)](https://ai.google.dev/)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

---

## 📌 Overview

**ToolShare** is a modern, enterprise-grade peer-to-peer (P2P) tool sharing and equipment rental marketplace. It connects homeowners, craftspeople, and tool owners with neighbors needing specialized tools, reducing consumer waste, saving money, and promoting sustainable local resource sharing.

The platform is engineered using a robust **polyglot microservices architecture** backed by **Spring Boot 3.3.5**, **Java 21**, **Spring Cloud Gateway**, **Netflix Eureka Service Discovery**, and a containerized **PostgreSQL 16** multi-database cluster. The frontend is a high-performance **React 18 + TypeScript SPA** styled with **Tailwind CSS** and powered by **Vite**. Google Gemini AI integration provides smart tool search, rental recommendations, and equipment matching.

---

## ✨ Key Features

- 🔐 **Authentication & Security**: Secure JWT authentication, OAuth2 Google Single Sign-On (SSO), stateless session management, role-based access control (RBAC).
- 🧰 **Tool Catalog Management**: Complete tool inventory management with categorization, daily/weekly rates, deposit settings, photo uploads, and real-time availability tracking.
- 🤖 **AI-Powered Recommendations & Smart Search**: Integrated Google Gemini AI for contextual search, automated tool tagging, and intelligent rental recommendations.
- 📅 **Rental Booking Lifecycle**: End-to-end booking lifecycle workflow supporting requests, confirmations, active rental tracking, completion, and cancellations.
- 💳 **Payment & Payout Engine**: Mock and production-ready transaction management, earnings tracking, and automated owner payout handling.
- 💬 **Messaging & Notifications**: Built-in user messaging for tool coordination, pick-up scheduling, and return confirmations.
- 🌐 **Service Discovery & Central Gateway**: Centralized dynamic service registry via Netflix Eureka (`8761`) and unified API routing via Spring Cloud Gateway (`8080`).
- ⚡ **Modern Responsive UI**: Ultra-fast React 18 SPA built with TypeScript, Vite, Lucide Icons, dynamic themes, and glassmorphism UI components.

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

    subgraph Databases PostgreSQL 16
        DBAuth[(toolshare_auth)]
        DBUser[(toolshare_user)]
        DBTool[(toolshare_tool)]
        DBBooking[(toolshare_booking)]
        DBAI[(toolshare_ai)]
        DBPayment[(toolshare_payment)]
    end

    AuthService --> DBAuth
    UserService --> DBUser
    ToolService --> DBTool
    BookingService --> DBBooking
    AIService --> DBAI
    PaymentService --> DBPayment
```

---

## 🧩 Microservices & Infrastructure Summary

| Component / Service | Port | Description | Database / Storage | Tech Stack |
| :--- | :---: | :--- | :--- | :--- |
| **Eureka Server** | `8761` | Microservice Registry & Discovery Server | *N/A* | Spring Cloud Netflix Eureka |
| **API Gateway** | `8080` | Unified Gateway, Request Routing & Security | *N/A* | Spring Cloud Gateway |
| **Auth Service** | `8081` | Authentication, JWT Generation/Validation, OAuth2 | `toolshare_auth` | Spring Boot, Spring Security |
| **User Service** | `8082` | User Profiles, Account Details & Preferences | `toolshare_user` | Spring Boot, Spring Data JPA |
| **Tool Service** | `8083` | Tool Inventory, Listings & Availability | `toolshare_tool` | Spring Boot, Spring Data JPA |
| **Booking Service** | `8084` | Tool Reservations, Dates & Status Workflow | `toolshare_booking` | Spring Boot, Spring Data JPA |
| **AI Service** | `8086` | Gemini AI Recommendations & Smart Search | `toolshare_ai` | Spring Boot, Google Gemini AI |
| **Payment Service** | `8087` | Rental Transactions, Security Deposits & Payouts | `toolshare_payment` | Spring Boot, Spring Data JPA |
| **Frontend SPA** | `5173` | Peer-to-Peer Rental UI Client | *N/A* | React 18, TypeScript, Vite, Tailwind |
| **PostgreSQL DB** | `5432` | Relational Database Cluster (6 Databases) | System Disk / Volume | PostgreSQL 16 Alpine |

---

## ⚡ Quick Start & Development

### 📋 Prerequisites

Make sure your local environment has the following installed:
- **Java Development Kit (JDK) 21** (JDK 21 is required for Spring Boot 3.3 runtime)
- **Apache Maven 3.8+**
- **Node.js 18+** & **npm 9+**
- **Docker Desktop** (for containerized PostgreSQL)

---

### ⚙️ Environment Configuration

1. **Clone the Repository**:
   ```bash
   git clone https://github.com/luvanidixit101/toolshare-microservices.git
   cd toolshare-microservices
   ```

2. **Setup Environment Files**:
   ```bash
   cp .env.example .env
   cp frontend/.env.example frontend/.env
   ```

3. **Configure Required Variables in `.env`**:
   - `JWT_SECRET`: Secret key for signing JWT tokens (min 32 characters).
   - `GEMINI_API_KEY`: API key from [Google AI Studio](https://aistudio.google.com/).
   - `GOOGLE_CLIENT_ID`: OAuth2 Client ID for Google login.

---

### 🚀 Launching the Platform

#### Method 1: One-Click Automated Launch (Recommended)

ToolShare provides automated PowerShell scripts that detect **JDK 21**, launch PostgreSQL, verify Maven builds, and spin up all microservices and the Vite frontend:

```powershell
# Start all microservices, database container, and frontend
.\start-services.ps1

# Stop all microservices and clean up running background processes
.\stop-services.ps1
```

#### Method 2: Manual Terminal Launch

1. **Start PostgreSQL Container**:
   ```bash
   docker-compose up -d postgres
   ```

2. **Build All Backend Services**:
   ```bash
   mvn -f backend/pom.xml clean package -DskipTests
   ```

3. **Start Microservices (In Order)**:
   - **Eureka Server** (Port `8761`): `mvn -f backend/eureka-server/pom.xml spring-boot:run`
   - *(Wait 10-15 seconds for Eureka to initialize)*
   - **Auth Service** (Port `8081`): `mvn -f backend/auth-service/pom.xml spring-boot:run`
   - **User Service** (Port `8082`): `mvn -f backend/user-service/pom.xml spring-boot:run`
   - **Tool Service** (Port `8083`): `mvn -f backend/tool-service/pom.xml spring-boot:run`
   - **Booking Service** (Port `8084`): `mvn -f backend/booking-service/pom.xml spring-boot:run`
   - **AI Service** (Port `8086`): `mvn -f backend/ai-service/pom.xml spring-boot:run`
   - **Payment Service** (Port `8087`): `mvn -f backend/payment-service/pom.xml spring-boot:run`
   - **API Gateway** (Port `8080`): `mvn -f backend/api-gateway/pom.xml spring-boot:run`

4. **Start Frontend Application**:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```

5. **Access Application**:
   - Frontend UI: [http://localhost:5173](http://localhost:5173)
   - API Gateway Base: [http://localhost:8080](http://localhost:8080)
   - Eureka Service Dashboard: [http://localhost:8761](http://localhost:8761)

---

## 🛠️ API & Interactive OpenAPI Documentation

Every microservice exposes full interactive OpenAPI / Swagger UI documentation:

- 🔑 **Auth Service API**: [http://localhost:8081/swagger-ui.html](http://localhost:8081/swagger-ui.html)
- 👤 **User Service API**: [http://localhost:8082/swagger-ui.html](http://localhost:8082/swagger-ui.html)
- 🧰 **Tool Service API**: [http://localhost:8083/swagger-ui.html](http://localhost:8083/swagger-ui.html)
- 📅 **Booking Service API**: [http://localhost:8084/swagger-ui.html](http://localhost:8084/swagger-ui.html)
- 🤖 **AI Service API**: [http://localhost:8086/swagger-ui.html](http://localhost:8086/swagger-ui.html)
- 💳 **Payment Service API**: [http://localhost:8087/swagger-ui.html](http://localhost:8087/swagger-ui.html)

### Postman Collections
A pre-configured Postman collection and environment are included in the repository root:
- Collection: `toolshare-postman-collection.json`
- Environment: `toolshare-postman-environment.json`

---

## 🐳 Production Deployment

ToolShare provides a production-ready Docker Compose baseline in `docker-compose.prod.yml`.

To build and launch the production stack:
```bash
docker compose -f docker-compose.prod.yml build
docker compose -f docker-compose.prod.yml up -d
```

For detailed production guidelines, see [PRODUCTION.md](PRODUCTION.md).

---

## 🧪 Testing & Code Quality

### Backend
```bash
# Run unit and integration tests for all microservices
mvn -f backend/pom.xml test
```

### Frontend
```bash
cd frontend

# Code linting
npm run lint

# TypeScript strict type verification
npm run typecheck

# Production build check
npm run build
```

---

## 📁 Repository Directory Structure

```
toolshare-microservices/
├── backend/                  # Java 21 / Spring Boot Microservices Root (See backend/README.md)
│   ├── ai-service/           # Gemini AI Recommendation & Search Engine (Port 8086)
│   ├── api-gateway/          # Spring Cloud API Gateway (Port 8080)
│   ├── auth-service/         # JWT Auth, User Registration & OAuth2 (Port 8081)
│   ├── booking-service/      # Tool Rental Reservations & Workflow (Port 8084)
│   ├── eureka-server/        # Netflix Eureka Service Discovery (Port 8761)
│   ├── payment-service/      # Transactions & Payout Processing (Port 8087)
│   ├── tool-service/         # Tool Listings, Categories & Availability (Port 8083)
│   ├── user-service/         # User Profiles & Accounts (Port 8082)
│   └── pom.xml               # Parent Maven POM
├── frontend/                 # React 18 + TypeScript + Vite Client (See frontend/README.md)
│   ├── src/                  # Components, Pages, Services, Context & Types
│   ├── index.html            # Main HTML Entrypoint
│   ├── package.json          # Node Dependencies & Scripts
│   ├── tailwind.config.js    # Styling System Configurations
│   └── vite.config.ts        # Vite Build & Dev Server Config
├── docker/                   # Database Init SQL & Docker configurations
│   └── postgres/
│       └── init-databases.sql # PostgreSQL multi-database setup script
├── .env.example              # Environment variables template
├── AGENTS.md                 # AI Agent Guidelines & Architecture Manual
├── HOW_TO_RUN.md             # Detailed Execution & Launch Guide
├── PRODUCTION.md             # Production Docker & Security Deployment Guide
├── docker-compose.yml        # Development Docker Compose file
├── docker-compose.prod.yml   # Production Docker Compose file
├── start-services.ps1        # One-Click Windows PowerShell Startup Script
├── stop-services.ps1         # One-Click Shutdown Script
└── README.md                 # Base Project README
```

---

## 📖 Additional Documentation

- 🏃 **[HOW_TO_RUN.md](HOW_TO_RUN.md)** — Step-by-step developer launch guide & troubleshooting.
- 🚀 **[PRODUCTION.md](PRODUCTION.md)** — Production deployment, security, and environment setup.
- 🤖 **[AGENTS.md](AGENTS.md)** — AI agent guide, backend/frontend conventions, and architecture reference.
- ☕ **[backend/README.md](backend/README.md)** — Backend microservices architecture & design documentation.
- ⚛️ **[frontend/README.md](frontend/README.md)** — Frontend React application documentation & structure.

---

## 📄 License

This project is licensed under the [MIT License](LICENSE).
