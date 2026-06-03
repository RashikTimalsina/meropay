# MeroPay - Digital Wallet System

A production-grade digital wallet and payment system built with Spring Boot 3.5 and Java 21. MeroPay supports user authentication, wallet management, peer-to-peer money transfers, Khalti payment integration for top-ups, and an admin dashboard with basic fraud detection.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 3.5 |
| Security | Spring Security + JWT (jjwt 0.12.6) |
| Database | PostgreSQL |
| ORM | Spring Data JPA / Hibernate |
| Validation | Jakarta Bean Validation |
| Build Tool | Maven |
| Payment Gateway | Khalti ePay API v2 |

---

## Features

- **JWT Authentication** — Stateless registration and login with BCrypt password hashing
- **Wallet Management** — Auto-generated wallet numbers, balance tracking with BigDecimal precision
- **P2P Transfers** — Send money between wallets with transaction atomicity via `@Transactional`
- **Transaction History** — Paginated history with reference numbers and status tracking
- **Khalti Top-up** — Initiate and verify wallet top-ups via Khalti ePay API
- **Admin Dashboard** — User and wallet management, enable/disable accounts, fraud detection
- **Fraud Detection** — Flag large transactions (above 50k) and high-frequency wallets
- **Global Exception Handling** — Unified `ApiResponse<T>` wrapper with custom `ErrorCode` enum

---

## Project Structure

```
com.rashiktimalsina.meropay
├── common/
│   ├── config/         # JWT config, filter, Security config
│   ├── exception/      # GlobalExceptionHandler, ErrorCode, MeroPayException
│   └── response/       # ApiResponse<T> wrapper
├── user/               # Auth, registration, login, UserDetails
├── wallet/             # Wallet creation and balance management
├── transaction/        # Transfers and transaction history
├── khalti/             # Khalti payment integration
└── admin/              # Admin endpoints and fraud detection
```

---

## API Endpoints

### Auth
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| POST | `/api/v1/auth/register` | Public | Register new user |
| POST | `/api/v1/auth/login` | Public | Login and receive JWT |

### Wallet
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| POST | `/api/v1/wallet/create` | Bearer Token | Create wallet for authenticated user |
| GET | `/api/v1/wallet/me` | Bearer Token | Fetch own wallet details |

### Transactions
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| POST | `/api/v1/transactions/transfer` | Bearer Token | Transfer money to another wallet |
| GET | `/api/v1/transactions/my` | Bearer Token | Paginated transaction history |

### Khalti Top-up
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| POST | `/api/v1/khalti/initiate` | Bearer Token | Initiate Khalti payment |
| GET | `/api/v1/khalti/callback` | Public | Khalti payment callback |

### Admin
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| GET | `/api/v1/admin/users` | ROLE_ADMIN | List all users |
| GET | `/api/v1/admin/users/{id}/wallet` | ROLE_ADMIN | Get user wallet |
| PATCH | `/api/v1/admin/users/{id}/toggle` | ROLE_ADMIN | Enable/disable user |
| PATCH | `/api/v1/admin/wallets/{id}/toggle` | ROLE_ADMIN | Activate/deactivate wallet |
| GET | `/api/v1/admin/transactions` | ROLE_ADMIN | All transactions |
| GET | `/api/v1/admin/fraud/large-transactions` | ROLE_ADMIN | Flag large transactions |
| GET | `/api/v1/admin/fraud/high-frequency` | ROLE_ADMIN | Flag high-frequency wallets |

---

## Getting Started

### Prerequisites
- Java 21
- PostgreSQL 14+
- Maven 3.8+

### Setup

**1. Clone the repository**
```bash
git clone https://github.com/RashikTimalsina/meropay.git
cd meropay
```

**2. Create the database**
```sql
CREATE DATABASE meropay_db;
```

**3. Configure environment variables**

Copy `.env.example` to `.env` and fill in your values:
```env
DB_URL=jdbc:postgresql://localhost:5432/meropay_db
DB_USERNAME=your_postgres_username
DB_PASSWORD=your_postgres_password
JWT_SECRET=your_jwt_secret_minimum_32_characters
JWT_EXPIRATION=86400000
KHALTI_SECRET_KEY=your_khalti_secret_key
```

**4. Run the application**
```bash
./mvnw spring-boot:run
```

The server starts on `http://localhost:8090`

---

## Authentication Flow

```
POST /auth/register → save user → generate JWT → return token
POST /auth/login    → verify password → generate JWT → return token

Protected request:
  Authorization: Bearer <token>
        ↓
  JwtAuthFilter → extract email → validate token
        ↓
  Load user from DB → set SecurityContext
        ↓
  Request reaches controller
```

---

## Database Schema

```
users
  id, email, password, full_name, phone_number, role, enabled, created_at, updated_at

wallets
  id, wallet_number, balance, active, user_id (FK → users), created_at, updated_at

transactions
  id, amount, type, status, reference_number, remarks,
  sender_wallet_id (FK → wallets), receiver_wallet_id (FK → wallets), created_at
```

---

## Key Design Decisions

**BigDecimal for money** — Float and Double introduce floating point errors. BigDecimal with `precision=19, scale=2` ensures exact arithmetic for financial transactions.

**Stateless JWT** — No server-side sessions. Every request carries a self-contained signed token. Scales horizontally without shared session storage.

**@Transactional on transfers** — Deducting sender balance and crediting receiver balance are atomic. If either step fails, both roll back. No money is lost.

**Feature-based package structure** — Each domain (user, wallet, transaction) is self-contained with its own controller, service, repository, entity, and DTO layers.

---

## Author

**Rashik Timalsina**  
Full Stack Java Developer  
[GitHub](https://github.com/RashikTimalsina) || [LinkedIn](https://linkedin.com/in/rashik-timalsina)
