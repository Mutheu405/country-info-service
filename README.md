# Country Info Service — Spring Boot + SOAP + MySQL

## ⚡ Quick Start (for reviewers)
```bash
# 1. Run tests — no MySQL or internet needed (uses H2 in-memory DB)
.\gradlew test

# 2. Run the app — requires MySQL running + internet connection
.\gradlew bootRun
```
> **MySQL password:** Default is `root`. If yours is different, update line 6 in:
> `src/main/resources/application.properties` → `spring.datasource.password=YOUR_PASSWORD`

## System Design

```
┌─────────────────────────────────────────────────────────────┐
│                        CLIENT                               │
│              (Postman / curl / Browser)                     │
└────────────────────────┬────────────────────────────────────┘
                         │ HTTP REST
                         ▼
┌─────────────────────────────────────────────────────────────┐
│               CountryController (REST Layer)                │
│   POST /api/countries    GET /api/countries                 │
│   GET  /api/countries/{id}   PUT    /api/countries/{id}    │
│   DELETE /api/countries/{id}                                │
└────────────────────────┬────────────────────────────────────┘
                         │
                         ▼
┌─────────────────────────────────────────────────────────────┐
│                  CountryService (Business Logic)            │
│   - Converts name to sentence case                          │
│   - Orchestrates SOAP calls                                 │
│   - Persists to MySQL                                       │
└────────────┬──────────────────────────┬─────────────────────┘
             │                          │
             ▼                          ▼
┌────────────────────────┐   ┌──────────────────────────────┐
│   SoapClientService    │   │  CountryInfoRepository (JPA) │
│  @Retryable (3x)       │   │  Spring Data JPA             │
│  @Cacheable            │   │  MySQL 8.0                   │
│  Timeouts: 5s/10s      │   └──────────────────────────────┘
│                        │
│  ① CountryISOCode      │──► http://webservices.oorsprong.org
│  ② FullCountryInfo     │       /websamples.countryinfo/
└────────────────────────┘       CountryInfoService.wso
```

### Key Design Decisions

| Decision | Justification |
|---|---|
| Raw SOAP over RestTemplate | No code generation needed; simple and maintainable |
| `@Retryable` with exponential backoff | Handles transient SOAP service failures gracefully |
| `@Cacheable` on SOAP calls | Reduces load on external service; improves response time for repeated queries |
| `@OneToMany` CountryInfo → Language | Normalised schema; languages stored separately and linked |
| Spring Actuator probes | Kubernetes liveness/readiness health checks work out of the box |
| `spring.jpa.hibernate.ddl-auto=update` | Tables auto-created; no manual SQL scripts needed |
| Stateless REST controllers | Enables horizontal scaling — any replica handles any request |

---

## Prerequisites

| Tool | Version |
|---|---|
| Java | 17 |
| MySQL | 8.0 (running locally) |
| Gradle | Wrapper included (`./gradlew`) |

---

## Steps to Run the Application

### 1. Clone / open the project
```bash
cd "C:\Users\Mercy Mutheu Makau\Downloads\Assesment"
```

### 2. Verify MySQL is running
```bash
# Windows
Get-Service MySQL80
```

### 3. (Optional) Update credentials
Edit `src/main/resources/application.properties` if your MySQL password differs from `root`:
```properties
spring.datasource.username=root
spring.datasource.password=root
```

### 4. Build the project
```bash
.\gradlew build -x test
```

### 5. Run the application
```bash
.\gradlew bootRun
```
The app starts on **http://localhost:8080**

The database `country_db` is created automatically on first start.

---

## Steps to Test the Application

### Using Postman or curl

#### ① Add a country (triggers SOAP flow)
```bash
curl -X POST http://localhost:8080/api/countries \
  -H "Content-Type: application/json" \
  -d '{"name": "kenya"}'
```
**What happens:**
1. "kenya" → converted to "Kenya" (sentence case)
2. SOAP call: `CountryISOCode("Kenya")` → returns `"KE"`
3. SOAP call: `FullCountryInfo("KE")` → returns full country data
4. Data saved to MySQL

**Expected response (201 Created):**
```json
{
  "id": 1,
  "isoCode": "KE",
  "name": "Kenya",
  "capitalCity": "Nairobi",
  "phoneCode": "254",
  "continentCode": "AF",
  "currencyISOCode": "KES",
  "countrySovereignty": "Independent State",
  "languages": [{"id": 1, "isoCode": "SW", "name": "Swahili"}, ...]
}
```

#### ② Get all countries
```bash
curl http://localhost:8080/api/countries
```

#### ③ Get country by ID
```bash
curl http://localhost:8080/api/countries/1
```

#### ④ Update a country
```bash
curl -X PUT http://localhost:8080/api/countries/1 \
  -H "Content-Type: application/json" \
  -d '{"name": "Kenya Updated", "capitalCity": "Nairobi", "phoneCode": "254", "continentCode": "AF", "currencyISOCode": "KES", "countrySovereignty": "Independent"}'
```

#### ⑤ Delete a country
```bash
curl -X DELETE http://localhost:8080/api/countries/1
```

#### ⑥ Health check (Actuator)
```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8080/actuator/health/liveness
curl http://localhost:8080/actuator/health/readiness
curl http://localhost:8080/actuator/metrics
```

---

## Resilience Features

| Feature | Implementation |
|---|---|
| **Timeouts** | RestTemplate: connect=5s, read=10s |
| **Retries** | `@Retryable`: 3 attempts, 2s exponential backoff |
| **Fallback** | `@Recover`: throws user-friendly error if all retries fail |
| **Caching** | `@Cacheable`: ISO code + full info cached in-memory |
| **Error handling** | `GlobalExceptionHandler` maps all errors to structured JSON |
| **Health checks** | `/actuator/health/liveness` + `/actuator/health/readiness` |

---

## API Summary

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/countries` | Fetch from SOAP + save to DB |
| `GET` | `/api/countries` | Get all countries |
| `GET` | `/api/countries/{id}` | Get country by ID |
| `PUT` | `/api/countries/{id}` | Update country |
| `DELETE` | `/api/countries/{id}` | Delete country |
| `GET` | `/actuator/health` | Health status |
| `GET` | `/actuator/metrics` | App metrics |

---

## Kubernetes Deployment

See **[KUBERNETES-GUIDE.md](KUBERNETES-GUIDE.md)** for full deploy + troubleshoot guide.

