# ToolShare Platform - How to Run Guide 🛠️

> **Comprehensive Guide for Running the ToolShare Microservices & React SPA Platform**

---

## 📌 Overview

**ToolShare** is a polyglot microservices platform:
- **Backend**: 7 Java 21 / Spring Boot Microservices + 1 API Gateway + 1 Eureka Discovery Server
- **Frontend**: React 18 + TypeScript + Vite SPA
- **Database**: PostgreSQL 16 (Containerized via Docker)

---

## ⚙️ Prerequisites

Before launching the project, ensure you have the following installed:

| Tool | Recommended Version | Purpose |
| :--- | :--- | :--- |
| **JDK (Java)** | **Java 21** (`C:\Program Files\Java\jdk-21.0.11`) | Backend microservices compilation & runtime |
| **Docker Desktop** | Latest (PostgreSQL 16 Alpine) | Infrastructure database container |
| **Apache Maven** | **3.8+** | Java dependency management & build tool |
| **Node.js & npm** | **Node 18+** & **npm 9+** | React frontend development server |

---

## 🚀 Method 1: Automated One-Click Launch (Recommended)

The platform provides automated PowerShell scripts that detect your installed **JDK 21** environment, configure `JAVA_HOME`, start PostgreSQL, check Maven builds, and launch all services in correct order.

### 1. Start All Services
Open PowerShell in the root directory (`E:\ToolShareIntern`):

```powershell
.\start-services.ps1
```

> [!TIP]
> What `start-services.ps1` automatically does:
> 1. Detects JDK 21 on your system and sets `JAVA_HOME`.
> 2. Launches PostgreSQL container `toolshare-postgres` on port `5432`.
> 3. Verifies backend JAR builds (`mvn package`).
> 4. Starts Eureka Discovery Server (`8761`), 6 Core Microservices, and API Gateway (`8080`).
> 5. Starts Vite Frontend server at [`http://localhost:5173`](http://localhost:5173).

### 2. Stop All Services
When you finish testing, run:

```powershell
.\stop-services.ps1
```

---

## 💻 Method 2: Manual Step-by-Step Terminal Launch

If you prefer running services manually across separate terminal windows:

### Step 1: Verify Neon PostgreSQL Connection
The platform uses **Neon Cloud PostgreSQL** (`neondb`).
Your database configuration is stored in `.env`. No local Docker container is needed!

---

### Step 2: Build All Microservices
In **Terminal 1** (or any terminal):

```bash
mvn -f backend/pom.xml clean package -DskipTests
```

---

### Step 3: Launch Microservices (One Terminal Per Service)

> [!IMPORTANT]
> Always launch **Eureka Server** first and wait ~10-15 seconds before launching other microservices!

#### Terminal 1 — Eureka Discovery Server (Port 8761)
- **PowerShell**:
  ```powershell
  & "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend/eureka-server/target/eureka-server-0.0.1-SNAPSHOT.jar
  ```
- **CMD**:
  ```cmd
  "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend\eureka-server\target\eureka-server-0.0.1-SNAPSHOT.jar
  ```

#### Terminal 2 — Auth Service (Port 8081)
- **PowerShell**:
  ```powershell
  & "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend/auth-service/target/auth-service-0.0.1-SNAPSHOT.jar
  ```
- **CMD**:
  ```cmd
  "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend\auth-service\target\auth-service-0.0.1-SNAPSHOT.jar
  ```

#### Terminal 3 — User Service (Port 8082)
- **PowerShell**:
  ```powershell
  & "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend/user-service/target/user-service-0.0.1-SNAPSHOT.jar
  ```
- **CMD**:
  ```cmd
  "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend\user-service\target\user-service-0.0.1-SNAPSHOT.jar
  ```

#### Terminal 4 — Tool Service (Port 8083)
- **PowerShell**:
  ```powershell
  & "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend/tool-service/target/tool-service-0.0.1-SNAPSHOT.jar
  ```
- **CMD**:
  ```cmd
  "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend\tool-service\target\tool-service-0.0.1-SNAPSHOT.jar
  ```

#### Terminal 5 — Booking Service (Port 8084)
- **PowerShell**:
  ```powershell
  & "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend/booking-service/target/booking-service-0.0.1-SNAPSHOT.jar
  ```
- **CMD**:
  ```cmd
  "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend\booking-service\target\booking-service-0.0.1-SNAPSHOT.jar
  ```

#### Terminal 6 — Payment Service (Port 8087)
- **PowerShell**:
  ```powershell
  & "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend/payment-service/target/payment-service-0.0.1-SNAPSHOT.jar
  ```
- **CMD**:
  ```cmd
  "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend\payment-service\target\payment-service-0.0.1-SNAPSHOT.jar
  ```

#### Terminal 7 — AI Service (Port 8086)
- **PowerShell**:
  ```powershell
  & "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend/ai-service/target/ai-service-0.0.1-SNAPSHOT.jar
  ```
- **CMD**:
  ```cmd
  "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend\ai-service\target\ai-service-0.0.1-SNAPSHOT.jar
  ```

#### Terminal 8 — API Gateway (Port 8080)
- **PowerShell**:
  ```powershell
  & "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend/api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar
  ```
- **CMD**:
  ```cmd
  "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar backend\api-gateway\target\api-gateway-0.0.1-SNAPSHOT.jar
  ```

---

### Step 4: Launch Frontend Application
#### Terminal 9 — React Frontend (Port 5173)

```bash
cd frontend
npm install
npm run dev
```

> Open your browser at: **[http://localhost:5173](http://localhost:5173)**

---

## 🌐 Ports & Health Verification Reference

| Service | Port | Health Check / Dashboard | Database Name |
| :--- | :---: | :--- | :--- |
| **PostgreSQL** | `5432` | `docker ps` | 6 service DBs |
| **Eureka Server** | `8761` | [http://localhost:8761](http://localhost:8761) | *N/A* |
| **API Gateway** | `8080` | [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health) | *N/A* |
| **Auth Service** | `8081` | [http://localhost:8081/actuator/health](http://localhost:8081/actuator/health) | `toolshare_auth` |
| **User Service** | `8082` | [http://localhost:8082/actuator/health](http://localhost:8082/actuator/health) | `toolshare_user` |
| **Tool Service** | `8083` | [http://localhost:8083/actuator/health](http://localhost:8083/actuator/health) | `toolshare_tool` |
| **Booking Service** | `8084` | [http://localhost:8084/actuator/health](http://localhost:8084/actuator/health) | `toolshare_booking` |
| **AI Service** | `8086` | [http://localhost:8086/actuator/health](http://localhost:8086/actuator/health) | `toolshare_ai` |
| **Payment Service** | `8087` | [http://localhost:8087/actuator/health](http://localhost:8087/actuator/health) | `toolshare_payment` |
| **Frontend SPA** | `5173` | [http://localhost:5173](http://localhost:5173) | *N/A* |

---

## 📚 Interactive API Documentation (Swagger UI)

- **Auth Service**: [http://localhost:8081/swagger-ui.html](http://localhost:8081/swagger-ui.html)
- **User Service**: [http://localhost:8082/swagger-ui.html](http://localhost:8082/swagger-ui.html)
- **Tool Service**: [http://localhost:8083/swagger-ui.html](http://localhost:8083/swagger-ui.html)
- **Booking Service**: [http://localhost:8084/swagger-ui.html](http://localhost:8084/swagger-ui.html)
- **AI Service**: [http://localhost:8086/swagger-ui.html](http://localhost:8086/swagger-ui.html)
- **Payment Service**: [http://localhost:8087/swagger-ui.html](http://localhost:8087/swagger-ui.html)

---

## ❓ Troubleshooting

> [!WARNING]
> **Issue 1: `UnsupportedClassVersionError` (Java 65.0 vs 61.0)**
> - **Cause**: Default system `java` is pointing to Java 17, but Spring Boot 3.3 microservices require JDK 21.
> - **Fix**: Use `.\start-services.ps1` or run explicitly using `& "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" -jar ...`.

> [!WARNING]
> **Issue 2: `Failed to delete ...-SNAPSHOT.jar` during `mvn clean`**
> - **Cause**: A running Java microservice process is currently executing the `.jar` file, holding a Windows OS file lock.
> - **Fix**: Stop the running services first using `.\stop-services.ps1`, then re-run `mvn -f backend/pom.xml clean package -DskipTests`.

> [!WARNING]
> **Issue 3: `Port 8761 (or 8080-8087) is already in use`**
> - **Fix**: Run `.\stop-services.ps1` to stop all running processes on ToolShare ports.

> [!WARNING]
> **Issue 4: PostgreSQL Connection Failed**
> - **Fix**: Ensure your internet connection is active and verify your Neon PostgreSQL connection credentials in `.env`.
