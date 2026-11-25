# Arsitektur — bahan review

Dokumen ini menjelaskan arsitektur yang **benar-benar ada di repositori**
(`backend/`, `frontend/`, `cdc/`) dan infra lokal di `docker-compose.yml`.
Semua nama kelas, berkas, dan paket di bawah ini nyata. Diagram lengkap
seluruh sistem ada di [docs/architecture.md](file:///c:/dev/timesheet/docs/architecture.md);
di sini diagramnya dipecah agar cocok untuk 5 menit pembuka.

Tanda di setiap tabel: **terkonfirmasi** = barisnya terbukti dari kode/berkas
yang disebut; **terduga** = disimpulkan (mis. urutan filter runtime Spring),
bukan statis-terbukti.

---

## 1. Diagram sistem + alur "tambah timesheet" (langkah 1–5)

```mermaid
flowchart TB
    subgraph FE["Frontend — React + TypeScript (frontend/src)"]
        direction TB
        Form["features/timesheets/TimesheetForm.tsx<br/>validate() + handleSubmit()"]
        TsApi["features/timesheets/api.ts<br/>createTimesheet()"]
        Client["api/client.ts<br/>request('POST', …)"]
    end

    subgraph API["Presentation / API — com.example.timesheet.api"]
        direction TB
        Sec["config/SecurityConfig.java<br/>securityFilterChain()"]
        Ctrl["api/controller/TimesheetController.java<br/>create()"]
        Dto["api/dto/request/TimesheetRequest.java<br/>@NotNull · @Positive · @Digits"]
        Err["api/error/GlobalExceptionHandler.java"]
    end

    subgraph SVC["Service / Logic — com.example.timesheet.service"]
        direction TB
        Svc["TimesheetService.create()"]
        Cur["CurrentUserProvider.requireCurrent()"]
        Rule["requireValidDuration()<br/>requireActiveProject()"]
    end

    subgraph PER["Persistence — com.example.timesheet.persistence"]
        direction TB
        Repo["repository/TimesheetRepository.java<br/>saveAndFlush()"]
        Ent["entity/TimesheetEntity.java<br/>@Table(name = &quot;timesheets&quot;)"]
        Lookup["UserRepository · ProjectRepository"]
    end

    PG[("PostgreSQL 17<br/>users · projects · timesheets<br/>CHECK ck_timesheets_duration_positive")]

    Form -->|"1 kirim POST /api/timesheets"| TsApi
    TsApi -->|"2 api.post(TIMESHEETS_PATH, request)"| Client
    Client -->|"3 POST + cookie JSESSIONID + header X-XSRF-TOKEN"| Sec
    Sec --> Ctrl
    Ctrl -->|"4 @Valid TimesheetRequest"| Dto
    Ctrl --> Svc
    Dto --> Err
    Svc --> Cur
    Svc --> Rule
    Svc -->|"5 saveAndFlush"| Repo
    Svc --> Lookup
    Repo --> Ent
    Ent --> PG
```

**Arti langkah 1–5 (satu request "tambah timesheet"):**

1. `TimesheetForm.handleSubmit()` menyusun `TimesheetRequest` setelah
   `validate()` lokal lolos — [TimesheetForm.tsx](file:///c:/dev/timesheet/frontend/src/features/timesheets/TimesheetForm.tsx#L73-L106).
2. `createTimesheet()` memanggil klien bersama dengan path
   `TIMESHEETS_PATH = '/api/timesheets'` — [api.ts](file:///c:/dev/timesheet/frontend/src/features/timesheets/api.ts#L9-L48).
3. `api/client.ts` mengirim `credentials: 'include'` (cookie `JSESSIONID`)
   dan menyalin cookie `XSRF-TOKEN` ke header `X-XSRF-TOKEN` untuk metode
   non-GET — [client.ts](file:///c:/dev/timesheet/frontend/src/api/client.ts#L91-L116).
4. `SecurityFilterChain` memeriksa sesi, CSRF, dan rute; lalu
   `TimesheetController.create()` menerima `@Valid @RequestBody TimesheetRequest`
   (validasi struktur) — [SecurityConfig.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/config/SecurityConfig.java#L52-L83),
   [TimesheetController.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/controller/TimesheetController.java#L72-L78).
5. `TimesheetService.create()` mengambil pemilik dari sesi, memvalidasi ulang
   durasi & project, lalu `saveAndFlush(entry)` menulis baris ke
   `timesheets` — [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L78-L90).

**Tepi terkonfirmasi (diagram 1):**

| Tepi | Bukti |
| --- | --- |
| FE → `/api/timesheets` | `TIMESHEETS_PATH = '/api/timesheets'` di [api.ts](file:///c:/dev/timesheet/frontend/src/features/timesheets/api.ts#L9) |
| `@RequestMapping("/api/timesheets")` | [TimesheetController.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/controller/TimesheetController.java#L41-L43) |
| Controller → `TimesheetService` | konstruktor injeksi di [TimesheetController.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/controller/TimesheetController.java#L45-L49) |
| Service → `CurrentUserProvider` | field `currentUserProvider` dipakai di `create()` [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L81) |
| Service → `TimesheetRepository.saveAndFlush` | [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L89) |
| CHECK durasi ada di DB | [V1__init.sql](file:///c:/dev/timesheet/backend/src/main/resources/db/migration/V1__init.sql#L53-L56) |

**Tepi terduga (diagram 1):**

| Tepi | Alasan disimpulkan |
| --- | --- |
| `client.ts` → `SecurityFilterChain` → controller | Pengikatan rute HTTP yang sebenarnya adalah perilaku runtime Spring; yang bisa dibuktikan hanyalah kecocokan konstanta path dengan `@RequestMapping` dan aturan `anyRequest().authenticated()`. |
| Cookie `XSRF-TOKEN` selalu sudah ada sebelum non-GET pertama | `csrf.spa()` menulis cookie saat token diakses; urutan pasti penulisan cookie adalah perilaku runtime, bukan kode aplikasi. |

---

## 2. Otorisasi dua lapis (route-level **dan** Service layer)

Aturan proyek: izin diperiksa di Service pada **setiap** operasi, di samping
keamanan di tingkat rute. Jangan pernah mengandalkan UI.

```mermaid
flowchart LR
    Req["Request terautentikasi"] --> F1
    subgraph L1["Lapis 1 — route (SecurityConfig)"]
        F1["anyRequest().authenticated()"]
        F2["/api/users/** → hasRole('ADMIN')"]
        F3["401 tanpa sesi · 403 peran salah"]
    end
    F1 --> F2 --> F3 --> F4
    subgraph L2["Lapis 2 — Service (aturan bisnis)"]
        F4["TimesheetService.requireModifiable()<br/>isOwner() · isVisibleTo()"]
        F5["ReportService.resolveUserScope()<br/>USER_FILTER_MESSAGE"]
        F6["UserService cek peran tiap operasi"]
    end
    F4 --> F5 --> F6 --> Out["200 / 403 / 404"]
```

| Elemen | Berkas | Catatan |
| --- | --- | --- |
| `anyRequest().authenticated()` | [SecurityConfig.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/config/SecurityConfig.java#L64-L74) | terkonfirmasi |
| `/api/users` = ADMIN | [SecurityConfig.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/config/SecurityConfig.java#L71-L73) | terkonfirmasi |
| 401/403 dari filter chain | `authenticationEntryPoint` + `accessDeniedHandler` di [SecurityConfig.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/config/SecurityConfig.java#L75-L81) | terkonfirmasi |
| Cek pemilik di Service | `requireModifiable` / `isOwner` / `isVisibleTo` di [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L188-L208) | terkonfirmasi |
| Cek scope rekap di Service | `resolveUserScope` di [ReportService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/ReportService.java#L95-L103) | terkonfirmasi |
| Pemilik = ID sesi, bukan body | `TimesheetRequest` tanpa field owner; `CurrentUserProvider.requireCurrent()` | [TimesheetRequest.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/dto/request/TimesheetRequest.java#L12-L41), [CurrentUserProvider.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/CurrentUserProvider.java#L40-L56) |
| Urutan filter runtime | — | terduga (perilaku Spring, tak terlihat di kode aplikasi) |

---

## 3. Diagram alur rekap (report)

```mermaid
flowchart LR
    RP["features/reports/ReportPage.tsx<br/>getReport()"] --> RC
    RC["api/controller/ReportController.java<br/>timesheets()"] --> RS
    RS["service/ReportService.java<br/>summarize() → resolveUserScope()"] --> Port
    subgraph Port["persistence/report (port + 2 implementasi)"]
        PGsrc["PostgresReportSource.java<br/>@ConditionalOnProperty(matchIfMissing=true)"]
        MGs["MongoReportSource.java<br/>@ConditionalOnProperty(havingValue=&quot;mongo&quot;)"]
    end
    PGsrc --> Sum["TimesheetRepository.summarize()<br/>SUM(duration_minutes) GROUP BY user, project"]
    Sum --> PG[("PostgreSQL")]
    MGs --> MGT["MongoTemplate aggregation<br/>+ cek cdc_checkpoint.snapshot_done"]
    MGT --> MG[("MongoDB: timesheet_projection")]
    RS -.->|"503 ReportSourceUnavailableException"| Err["GlobalExceptionHandler<br/>handleReportSourceUnavailable()"]
```

Wajib diingat saat menjelaskan: **keputusan izin tidak ada di sumber data.**
`ReportService` menetapkan scope (`scopedUserId`) lebih dulu; implementasi
`ReportSource` hanya membaca apa yang diperintahkan. Karena itu memindahkan
sumber dari PostgreSQL ke MongoDB **tidak** memperluas data siapa pun.

| Tepi | Bukti |
| --- | --- |
| `ReportController` → `ReportService.summarize` | [ReportController.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/controller/ReportController.java#L41-L46) |
| Scope ditetapkan di Service | [ReportService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/ReportService.java#L77-L84) |
| `PostgresReportSource` default | [PostgresReportSource.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/PostgresReportSource.java#L26-L47) |
| `MongoReportSource` saat `mongo` | [MongoReportSource.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/MongoReportSource.java#L91-L167) |
| `SUM(duration_minutes)` + GROUP BY | [TimesheetRepository.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/repository/TimesheetRepository.java#L93-L107) |
| 503 hanya dari sumber Mongo | [GlobalExceptionHandler.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/error/GlobalExceptionHandler.java#L135-L138), [MongoReportSource.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/MongoReportSource.java#L69-L90) |
| Sumber dipilih oleh env var | `app.report.source` / `REPORT_SOURCE` di [application.yml](file:///c:/dev/timesheet/backend/src/main/resources/application.yml#L56-L64) |

---

## 4. Konteks infrastruktur yang relevan

- PostgreSQL dijalankan dari `docker/postgres/Dockerfile` sebagai
  `timesheet-postgres-logical:17` dengan `wal_level=logical` + plugin `wal2json`
  — [docker-compose.yml](file:///c:/dev/timesheet/docker-compose.yml#L16-L39).
- MongoDB 7 (`mongo:7`) adalah target proyeksi CDC opsional
  (PRD §8) — [docker-compose.yml](file:///c:/dev/timesheet/docker-compose.yml#L48-L59).
- Skema & seed hanya lewat Flyway: `V1__init.sql` (skema),
  `V2__seed.sql` (data fiktif); Hibernate `ddl-auto: validate` —
  [application.yml](file:///c:/dev/timesheet/backend/src/main/resources/application.yml#L10-L17).
- CDC worker adalah proses Python terpisah (`python -m cdc_worker`) di
  `cdc/`; tidak ada kode Java yang memanggilnya — lihat
  [cdc/cdc_worker](file:///c:/dev/timesheet/cdc/cdc_worker) dan
  [README §CDC projection](file:///c:/dev/timesheet/README.md).

---

## 5. Yang sengaja tidak digambar

Suite test (`AT01`–`AT09`, `TestcontainersConfiguration`), `PasswordEncoderConfig`,
bootstrap `TimesheetApplication`, kelas DTO satu per satu, `AuthenticatedUser`,
kelas-kelas exception, dan `docker/postgres/Dockerfile` — semuanya nyata tetapi
dihilangkan demi keterbacaan. Tidak ada komponen, kelas, atau hubungan yang
dikarang untuk mengisi celah.
