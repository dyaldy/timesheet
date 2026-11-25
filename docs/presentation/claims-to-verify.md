# Klaim → sumber (claims to verify)

Setiap klaim faktual di keempat berkas bahan review dipetakan ke **berkas yang
membuktikannya**. Bila ada klaim yang tidak bisa ditelusuri ke repositori, klaim
itu ditandai **TODO/terduga**, bukan diklaim sebagai fakta.

Nomor baris mengacu pada berkas saat dokumen ini ditulis. Nama berkas tanpa tautan
adalah berkas yang sudah dibahas di bagian lain dokumen ini.

Dokumen yang dipetakan:

- **[A]** [architecture.md](file:///c:/dev/timesheet/docs/presentation/architecture.md)
- **[B]** [demo-runbook.md](file:///c:/dev/timesheet/docs/presentation/demo-runbook.md)
- **[C]** [decisions-talking-points.md](file:///c:/dev/timesheet/docs/presentation/decisions-talking-points.md)
- **[D]** [qa-prep.md](file:///c:/dev/timesheet/docs/presentation/qa-prep.md)

---

## [A] architecture.md

| Klaim | Sumber |
| --- | --- |
| Path `'/api/timesheets'` | [frontend/src/features/timesheets/api.ts](file:///c:/dev/timesheet/frontend/src/features/timesheets/api.ts#L9-L48) |
| Path `'/api/reports/timesheets'` | [frontend/src/features/reports/api.ts](file:///c:/dev/timesheet/frontend/src/features/reports/api.ts) |
| `TimesheetForm.validate()` / `handleSubmit()` | [TimesheetForm.tsx](file:///c:/dev/timesheet/frontend/src/features/timesheets/TimesheetForm.tsx#L54-L106) |
| `client.ts` `credentials: 'include'` + salin `XSRF-TOKEN` → `X-XSRF-TOKEN` | [client.ts](file:///c:/dev/timesheet/frontend/src/api/client.ts#L91-L126) |
| `securityFilterChain()`; `csrf.spa()`; `anyRequest().authenticated()`; `/api/users` = ADMIN | [SecurityConfig.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/config/SecurityConfig.java#L52-L83) |
| 401 `authenticationEntryPoint`, 403 `accessDeniedHandler` | [SecurityConfig.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/config/SecurityConfig.java#L75-L81) |
| `@RequestMapping("/api/timesheets")`; `create()` → 201 | [TimesheetController.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/controller/TimesheetController.java#L41-L78) |
| `TimesheetRequest` anotasi `@NotNull`/`@Positive`/`@Digits`; tanpa field owner | [TimesheetRequest.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/dto/request/TimesheetRequest.java#L12-L41) |
| `create()` ambil pemilik dari sesi; `requireValidDuration`/`requireActiveProject`; `saveAndFlush` | [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L78-L90) |
| `requireCurrent()` baca ulang `active` dari DB | [CurrentUserProvider.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/CurrentUserProvider.java#L40-L56) |
| `requireModifiable`/`isOwner`/`isVisibleTo` | [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L178-L208) |
| `resolveUserScope` / `USER_FILTER_MESSAGE` | [ReportService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/ReportService.java#L95-L103) |
| `PostgresReportSource` default (`matchIfMissing=true`) | [PostgresReportSource.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/PostgresReportSource.java#L26-L47) |
| `MongoReportSource` saat `mongo`; cek `snapshot_done`; `criteria()` | [MongoReportSource.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/MongoReportSource.java#L91-L235) |
| `SUM(duration_minutes)` + GROUP BY (user, project) | [TimesheetRepository.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/repository/TimesheetRepository.java#L93-L107) |
| 503 hanya untuk `ReportSourceUnavailableException` | [GlobalExceptionHandler.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/error/GlobalExceptionHandler.java#L135-L138) |
| Sumber dipilih oleh `app.report.source` / `REPORT_SOURCE` | [application.yml](file:///c:/dev/timesheet/backend/src/main/resources/application.yml#L56-L64) |
| CHECK `ck_timesheets_duration_positive` | [V1__init.sql](file:///c:/dev/timesheet/backend/src/main/resources/db/migration/V1__init.sql#L53-L56) |
| Entity `@Table(name = "timesheets")` | `backend/src/main/java/com/example/timesheet/persistence/entity/TimesheetEntity.java` |
| `ddl-auto: validate`, `open-in-view: false`, Flyway | [application.yml](file:///c:/dev/timesheet/backend/src/main/resources/application.yml#L10-L17) |
| PostgreSQL `wal_level=logical` + `wal2json`; MongoDB 7 (`mongo:7`) | [docker-compose.yml](file:///c:/dev/timesheet/docker-compose.yml#L16-L59) |
| CDC worker = proses Python terpisah; tak ada kode Java memanggilnya | [cdc/cdc_worker](file:///c:/dev/timesheet/cdc/cdc_worker), [README](file:///c:/dev/timesheet/README.md) |
| Urutan filter runtime Spring *(terduga)* | Tidak ada di kode aplikasi — **ditandai terduga** di dokumen; bukan klaim terverifikasi |
| Cookie `XSRF-TOKEN` selalu ada sebelum non-GET pertama *(terduga)* | Perilaku runtime `csrf.spa()` — **ditandai terduga** |

---

## [B] demo-runbook.md

| Klaim | Sumber |
| --- | --- |
| Repo **tidak** memuat skrip API (`*.ps1`/`*.sh` buatan sendiri) | `Glob **/*.{ps1,sh}` hanya menemukan `cdc/.venv/Scripts/Activate.ps1` + bin `node_modules` — tidak ada skrip API. **Diakui "disusun", bukan skrip repo.** |
| Versi env: Temurin 25.0.5, Node 26.13.0, npm 11.20.0, Docker 29.9.2 | [docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md#L10-L13) |
| Container `timesheet-postgres` (17) + `timesheet-mongo` (mongo:7) | [docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md#L10-L13), [docker-compose.yml](file:///c:/dev/timesheet/docker-compose.yml) |
| Perintah `docker compose up -d`, `.\mvnw.cmd spring-boot:run`, `npm run dev` | [README §Run](file:///c:/dev/timesheet/README.md#L188-L200) |
| `/actuator/health` → `UP` | [README](file:///c:/dev/timesheet/README.md), [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) baris 6/9 |
| `select count(*) from timesheets` → 0 (seed) | [V2__seed.sql](file:///c:/dev/timesheet/backend/src/main/resources/db/migration/V2__seed.sql) ("No timesheets are seeded"), [README §Seed accounts](file:///c:/dev/timesheet/README.md#L184-L186) |
| Akun seed: admin & budi aktif, siti nonaktif | [README §Seed accounts](file:///c:/dev/timesheet/README.md#L178-L182), [V2__seed.sql](file:///c:/dev/timesheet/backend/src/main/resources/db/migration/V2__seed.sql) |
| Project: APOLLO & INTERNAL aktif, LEGACY nonaktif | [README §Seed accounts](file:///c:/dev/timesheet/README.md#L184-L186), [V2__seed.sql](file:///c:/dev/timesheet/backend/src/main/resources/db/migration/V2__seed.sql) |
| APOLLO id = `1` | [V2__seed.sql](file:///c:/dev/timesheet/backend/src/main/resources/db/migration/V2__seed.sql) (urutan insert) |
| Kata sandi seed `Password123!` (nilai pengembangan fiktif) | [README §Seed accounts](file:///c:/dev/timesheet/README.md#L172-L176) ("local-development password `Password123!`") |
| Pesan 401 `Invalid email or password` | `backend/.../service/InvalidCredentialsException.java` (`MESSAGE`), [decisions.md](file:///c:/dev/timesheet/docs/decisions.md) |
| Login mengembalikan profil tanpa `passwordHash` | DTO respons user (`UserResponse`) — tidak memuat `passwordHash`; [project_rules.md](file:///c:/dev/timesheet/.trae/rules/project_rules.md) ("Never expose password_hash") |
| Menu USER = Dashboard/Timesheets/Reports, tanpa Users | [AppShell.tsx](file:///c:/dev/timesheet/frontend/src/components/AppShell.tsx#L7-L121) (Users hanya untuk Admin) |
| Pesan validasi klien `Enter a whole number of minutes greater than 0` | [TimesheetForm.tsx](file:///c:/dev/timesheet/frontend/src/features/timesheets/TimesheetForm.tsx#L54-L71) |
| Rekap 120=`2:00`, 90=`1:30`, 60=`1:00` | [PRD §6.1](file:///c:/dev/timesheet/docs/PRD.md) (walkthrough 120→90→60); format `h:mm` dari `ReportResponse.hoursMinutes` |
| Filter tanggal inklusif; rentang terbalik → 400 | [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java) (`DATE_RANGE_MESSAGE`) |
| Durasi 0 → 400, pesan `Duration must be a positive whole number of minutes` | [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java) (`DURATION_MESSAGE`) |
| Admin PUT → 403, pesan `Only the entry's owner can change or delete it` | [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java) (`MODIFY_MESSAGE`) |
| Perintah CDC `.\.venv\Scripts\python.exe -m cdc_worker` | `cdc/cdc_worker/__main__.py`, `cdc/.env.example` |
| AT-06..AT-09 semua `ALL STEPS PASSED` | [docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md#L99-L104) §3 |
| Walkthrough kode (berkas/metode/urutan) | Berkas aplikasi nyata di `frontend/src/...` dan `backend/src/main/java/...` (TimesheetForm, api.ts, client.ts, SecurityConfig, TimesheetController, TimesheetRequest, TimesheetService, CurrentUserProvider, TimesheetRepository, TimesheetEntity) |
| Perintah API PowerShell "disusun dari kontrak", butuh PS 7+ (`-SkipHttpErrorCheck`) | **Bukan** dari repo — **diakui disusun** di catatan kejujuran berkas itu; catatan versi PowerShell = pengetahuan umum, bukan fakta repo |

---

## [C] decisions-talking-points.md

| Klaim | Sumber |
| --- | --- |
| Spring Boot **4.1.2**, Temurin **25**, `mvnw`/`mvnw.cmd` | [decisions.md 2026-11-23](file:///c:/dev/timesheet/docs/decisions.md), `backend/pom.xml`, [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) baris 1/5 |
| Spring Security 7.1 + `HttpSession` bisa mencabut sesi; Quarkus tidak | [decisions.md](file:///c:/dev/timesheet/docs/decisions.md), [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) baris 1; mekanisme di [README §Session mechanism](file:///c:/dev/timesheet/README.md#L153-L170) |
| Quarkus ditolak **hanya** pada syarat sesi | [decisions.md](file:///c:/dev/timesheet/docs/decisions.md) |
| Hashing **bukan** alasan memilih Spring (Quarkus punya bcrypt) | [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) baris 1 ("Quarkus does ship bcrypt") |
| Konflik PRD §4 `active` vs §5 `status`; pemetaan di lapisan DTO | [PRD.md](file:///c:/dev/timesheet/docs/PRD.md), [decisions.md](file:///c:/dev/timesheet/docs/decisions.md), [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) baris 7 |
| `active BOOLEAN` di skema; `UserStatus` di API | [V1__init.sql](file:///c:/dev/timesheet/backend/src/main/resources/db/migration/V1__init.sql#L14-L25), `backend/.../api/dto/UserStatus.java` |
| Akun nonaktif login → 401 pesan sama | [AuthService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/AuthService.java#L45-L61), [decisions.md](file:///c:/dev/timesheet/docs/decisions.md), `AT01AuthTest` (9 test) |
| Normalisasi email trim + lowercase (`Locale.ROOT`) saat tulis & login | [AuthService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/AuthService.java), `backend/.../service/UserService.java`, [decisions.md](file:///c:/dev/timesheet/docs/decisions.md) |
| Pengaman admin: tak bisa menonaktifkan diri sendiri (403), tak bisa hapus admin aktif terakhir (403) | [decisions.md](file:///c:/dev/timesheet/docs/decisions.md), `backend/.../service/UserService.java`, `AT02UserAdminTest` (12 test) |
| Tabel 404 vs 403 (User vs Admin) | [decisions.md 2026-11-24](file:///c:/dev/timesheet/docs/decisions.md), [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L178-L208), `AT04AuthorizationTest` (5 test) |
| Rekap awal tanpa 503, lalu disuperseded P9 | [decisions.md](file:///c:/dev/timesheet/docs/decisions.md), [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) baris 17/19, [MongoReportSource.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/MongoReportSource.java#L169-L184) |
| `ReportSource` port + 2 impl; scope izin tetap di Service | [PostgresReportSource.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/PostgresReportSource.java), [MongoReportSource.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/MongoReportSource.java), [application.yml](file:///c:/dev/timesheet/backend/src/main/resources/application.yml#L56-L64) |
| wal2json lewat fungsi SQL karena psycopg 3 tak punya klien replikasi | [decisions.md](file:///c:/dev/timesheet/docs/decisions.md) (P9), [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) baris 19, `cdc/cdc_worker/` |
| Urutan slot-sebelum-snapshot; batch peek→apply→advance→checkpoint; idempoten `_id` | [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) baris 19, `cdc/cdc_worker/{pipeline,projection,checkpoint}.py` |
| Dua jebakan Boot 4: `spring.mongodb.uri`; satu key `Criteria` dua batas tanggal | [decisions.md](file:///c:/dev/timesheet/docs/decisions.md), [application.yml](file:///c:/dev/timesheet/backend/src/main/resources/application.yml), [MongoReportSource.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/MongoReportSource.java#L208-L235) |
| Keterbatasan diketahui (worker lab, sesi in-memory, tanpa test frontend, tanpa rate limit, user nonaktif tetap simpan timesheet) | [decisions.md](file:///c:/dev/timesheet/docs/decisions.md) (known limitations), [README §Test](file:///c:/dev/timesheet/README.md#L212-L213), [project_rules.md](file:///c:/dev/timesheet/.trae/rules/project_rules.md) |
| B1 `used` — baris 5, commit `f31372e` | [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) baris 5 |
| B2 `fixed` — baris 8, commit `e41bb6c` | [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) baris 8 |
| B3: **tidak ada** baris ber-verdict `rejected`; kandidat terdekat baris 1 | [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) kolom Verdict (hanya `used`/`fixed`) — **ditandai TODO** |
| Harapan `mvnw test` → 66 test, 0 gagal | [docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md#L27-L35) |

---

## [D] qa-prep.md

| Pertanyaan | Klaim kunci | Sumber |
| --- | --- | --- |
| Q1 | Sesi sisi server; `JSESSIONID` HttpOnly/SameSite=Lax/30m | [SecurityConfig.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/config/SecurityConfig.java#L52-L83), [application.yml](file:///c:/dev/timesheet/backend/src/main/resources/application.yml#L18-L30), [README §Session mechanism](file:///c:/dev/timesheet/README.md#L153-L170) |
| Q2 | Logout 204 + invalidate; `requireCurrent()` baca ulang `active` | `AuthController`, [CurrentUserProvider.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/CurrentUserProvider.java#L40-L56), `AT01AuthTest` (9) |
| Q3 | Pesan gagal login identik | [AuthService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/AuthService.java#L45-L61), [decisions.md](file:///c:/dev/timesheet/docs/decisions.md) |
| Q4 | `csrf.spa()`; cookie → header `X-XSRF-TOKEN` | [SecurityConfig.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/config/SecurityConfig.java#L52-L83), [client.ts](file:///c:/dev/timesheet/frontend/src/api/client.ts#L91-L116) |
| Q5 | Admin baca 200 `editable=false`, tulis 403 | [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L178-L208), [TimesheetDetailPage.tsx](file:///c:/dev/timesheet/frontend/src/features/timesheets/TimesheetDetailPage.tsx), `AT04AuthorizationTest` (5) |
| Q6 | Aturan 404-vs-403 + tabel caller × operasi | [decisions.md 2026-11-24](file:///c:/dev/timesheet/docs/decisions.md), [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L178-L208) |
| Q7 | Durasi berlapis (klien, DTO, service, CHECK) | [TimesheetForm.tsx](file:///c:/dev/timesheet/frontend/src/features/timesheets/TimesheetForm.tsx#L54-L71), [TimesheetRequest.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/dto/request/TimesheetRequest.java#L32-L41), [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L226-L232), [V1__init.sql](file:///c:/dev/timesheet/backend/src/main/resources/db/migration/V1__init.sql#L53-L56) |
| Q8 | Rentang inklusif; terbalik → 400 | [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java) (`DATE_RANGE_MESSAGE`), `AT05ReportTest` (8) |
| Q9 | Owner dari sesi; `TimesheetRequest` tanpa field owner | [TimesheetRequest.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/dto/request/TimesheetRequest.java#L12-L41), [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L78-L90), [CurrentUserProvider.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/CurrentUserProvider.java#L40-L56) |
| Q10 | `SUM(duration_minutes)` saat baca, tidak disimpan | [TimesheetRepository.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/repository/TimesheetRepository.java#L93-L107), [ReportService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/ReportService.java#L77-L84) |
| Q11 | Periode kosong → 200, total 0, `items: []` | [decisions.md 2026-11-24](file:///c:/dev/timesheet/docs/decisions.md), [demo-runbook.md](file:///c:/dev/timesheet/docs/presentation/demo-runbook.md) §11 |
| Q12 | 503 hanya jalur Mongo (mati / load belum selesai) | [GlobalExceptionHandler.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/error/GlobalExceptionHandler.java#L135-L138), [MongoReportSource.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/MongoReportSource.java#L169-L184), `AT09MongoReportUnavailableTest` (1) |
| Q13 | Tiga lapis; controller → DTO; tanpa `password_hash` | Paket `backend/.../{api,service,persistence}`, [TimesheetController.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/controller/TimesheetController.java#L72-L78), [project_rules.md](file:///c:/dev/timesheet/.trae/rules/project_rules.md) |
| Q14 | 66 test lulus; lint 0/0; build sukses; AT-06..09 lulus; tanpa test frontend | [docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md) §1–§4, [README §Test](file:///c:/dev/timesheet/README.md#L212-L213) |
| Q15 | Contoh AI used/fixed; rejected = TODO; verifikasi klaim | [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) baris 1/5/8, [decisions-talking-points.md](file:///c:/dev/timesheet/docs/presentation/decisions-talking-points.md) §B |

---

## Ringkasan hal yang **tidak** dapat diverifikasi dari repositori

Ini yang sengaja ditandai, bukan diklaim:

1. **Contoh AI ber-verdict `rejected`** — tidak ada barisnya di `PROMPT_LOG.md`
   (kolom Verdict hanya `used`/`fixed`). **TODO** di [C] §B3 dan [D] Q15.
2. **Skrip API untuk demo** — repo tidak punya skrip `*.ps1`/`*.sh` pemanggil
   endpoint; perintah PowerShell di [B] **disusun** dari kontrak, dan berkasnya
   menyatakan itu. Catatan "butuh PowerShell 7+" adalah pengetahuan umum, bukan
   fakta repo.
3. **Urutan filter runtime Spring** dan **kapan tepatnya cookie `XSRF-TOKEN`
   ditulis** — perilaku runtime; ditandai **terduga** di [A].
4. **Kegagalan AT-07 pada percobaan pertama** — tercatat di
   [docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md#L111-L115)
   sebagai masalah **izin sandbox**, bukan kegagalan test; tidak diklaim sebagai
   bug aplikasi.
