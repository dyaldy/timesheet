# Persiapan Q&A — 15 pertanyaan yang mungkin muncul

Setiap jawaban menyertakan **bukti**: berkas kode, dokumen, atau test yang bisa
Anda buka saat review. Status test apa pun di bawah **disalin apa adanya** dari
[docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md) (hasil
eksekusi nyata, bukan transkripsi dari tempat lain). Bila sebuah pertanyaan tidak
bisa dijawab dari repositori, jawabannya ditandai **TODO**, tidak dikarang.

---

## Login & sesi

### Q1. Bagaimana autentikasi sebenarnya bekerja?

**Jawab:** Autentikasi memakai **sesi sisi server** (bukan token di klien).
Login menaruh `SecurityContext` di `HttpSession`; klien hanya memegang cookie
`JSESSIONID` (`HttpOnly`, `SameSite=Lax`, timeout `30m`). Karena state-nya di
server, backend bisa **mencabut** sesi (logout/deaktivasi) seketika.

**Bukti:** `securityFilterChain()` di
[SecurityConfig.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/config/SecurityConfig.java#L52-L83);
sesi `HttpSessionSecurityContextRepository` +
`ChangeSessionIdAuthenticationStrategy` (rotasi id saat login); konfigurasi
timeout/cookie di [application.yml](file:///c:/dev/timesheet/backend/src/main/resources/application.yml#L18-L30);
mekanisme didokumentasikan di [README §Session mechanism](file:///c:/dev/timesheet/README.md#L153-L170).

### Q2. Bagaimana logout dan akun nonaktif benar-benar mencabut akses?

**Jawab:** Dua jalur. (a) Logout mengembalikan **204** dan meng-**invalidate**
sesi, jadi request berikutnya tanpa sesi → 401. (b) Untuk akun yang
dinonaktifkan saat masih login, `CurrentUserProvider.requireCurrent()`
**membaca ulang kolom `active` dari DB pada tiap request** dan menolak dengan 401
— persis tuntutan FR-AUTH-02 ("kehilangan akses pada request berikutnya").

**Bukti:** `AuthController` (logout 204 + invalidate) di
[AuthController.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/controller/AuthController.java);
`requireCurrent()` di
[CurrentUserProvider.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/CurrentUserProvider.java#L40-L56);
test di `AT01AuthTest` (9 test) — lihat
[docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md) §1.

### Q3. Apakah kegagalan login membocorkan akun mana yang ada atau nonaktif?

**Jawab:** Tidak. Email tak dikenal, password salah, dan akun nonaktif
menghasilkan **401 dengan body identik** (`Invalid email or password`), sehingga
login tidak menjadi oracle keberadaan akun.

**Bukti:** `AuthService.authenticate()` di
[AuthService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/AuthService.java#L45-L61)
(satu exception yang sama untuk ketiga kasus); pemetaannya ke 401 di
[GlobalExceptionHandler.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/error/GlobalExceptionHandler.java#L42-L45);
keputusan dicatat di [decisions.md](file:///c:/dev/timesheet/docs/decisions.md).

### Q4. Bagaimana CSRF ditangani pada klien SPA yang memanggil API?

**Jawab:** `csrf.spa()` menulis cookie `XSRF-TOKEN` yang **dapat dibaca
JavaScript**; klien menyalinnya ke header `X-XSRF-TOKEN` untuk setiap metode
non-GET, dan request membawa `credentials: 'include'` agar cookie sesi ikut.
Tanpa header itu backend menjawab 403.

**Bukti:** `csrf.spa()` di
[SecurityConfig.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/config/SecurityConfig.java#L52-L83);
penyalinan cookie → header di
[client.ts](file:///c:/dev/timesheet/frontend/src/api/client.ts#L91-L116).

---

## Aturan Admin read-only

### Q5. Bolehkah Admin membaca timesheet orang lain? Bolehkah mengubahnya?

**Jawab:** Admin **boleh membaca** timesheet & rekap user lain (200), tetapi
**tidak boleh mengubah/menghapus** — PUT/DELETE → **403**. Server menghitung
flag `editable` dan mengirimkannya; UI hanya menyembunyikan tombol, keputusan
sesungguhnya tetap di server.

**Bukti:** `TimesheetDetail(entry, editable)` dan `requireModifiable()` di
[TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L178-L208);
gating tampilan di
[TimesheetDetailPage.tsx](file:///c:/dev/timesheet/frontend/src/features/timesheets/TimesheetDetailPage.tsx);
test `AT04AuthorizationTest` (5 test).

### Q6. Kapan sebuah operasi pada timesheet orang lain menjawab 404 dan kapan 403?

**Jawab:** Aturan satu kalimat: **404 bila baris tidak terlihat oleh pemanggil,
403 bila terlihat namun operasinya tidak diizinkan.**

| Caller | GET milik orang lain | PUT/DELETE milik orang lain | id tak dikenal |
| --- | --- | --- | --- |
| **User** | **404** | **404** | 404 |
| **Admin** | 200 | **403** | 404 |

Alasan: User tidak boleh bisa "menebak id" untuk memastikan sebuah baris ada
(jadi 404); Admin memang boleh membaca semua baris, jadi menulis baris orang lain
adalah kegagalan otorisasi biasa (403).

**Bukti:** tabel lengkap & rationale di
[decisions.md 2026-11-24](file:///c:/dev/timesheet/docs/decisions.md);
implementasi `(visible, allowed)` di
[TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L178-L208);
`AT04AuthorizationTest` (5 test).

---

## Validasi

### Q7. Bagaimana `duration_minutes` dijaga agar selalu bilangan bulat positif?

**Jawab:** Dipertahankan **berlapis**: (1) klien menolak sebelum request
(`!/^\d+$/.test(duration) || Number(duration) <= 0`); (2) DTO
`@NotNull @Positive @Digits(integer=7, fraction=0)`; (3) Service
`requireValidDuration()` menolak null, `signum() <= 0`, dan skala desimal > 0;
(4) DB `CHECK ck_timesheets_duration_positive (duration_minutes > 0)`.

**Bukti:** [TimesheetForm.tsx](file:///c:/dev/timesheet/frontend/src/features/timesheets/TimesheetForm.tsx#L54-L71);
[TimesheetRequest.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/dto/request/TimesheetRequest.java#L32-L41);
`requireValidDuration()` di
[TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L226-L232);
CHECK di [V1__init.sql](file:///c:/dev/timesheet/backend/src/main/resources/db/migration/V1__init.sql#L53-L56);
`AT03TimesheetDurationTest` (22 test).

### Q8. Apakah rentang tanggal inklusif, dan apa yang terjadi bila `dateFrom > dateTo`?

**Jawab:** `date_from`/`date_to` **inklusif**. Rentang terbalik ditolak dengan
**400** (`dateFrom must not be after dateTo`). `work_date` berformat `YYYY-MM-DD`.

**Bukti:** `DATE_RANGE_MESSAGE` + validasi rentang di
[TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java);
`AT05ReportTest` (8 test) dan `AT03TimesheetDurationTest`.

### Q9. Bisakah klien mengirim `user_id`/owner di body untuk menulis atas nama orang lain?

**Jawab:** Tidak. `TimesheetRequest` **tidak punya field owner**, jadi `userId`
di body tidak di-bind (diabaikan). Pemilik selalu diambil dari **sesi** lewat
`CurrentUserProvider.requireCurrent()`.

**Bukti:** [TimesheetRequest.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/dto/request/TimesheetRequest.java#L12-L41)
(tanpa field owner); langkah owner di
[TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L78-L90);
[CurrentUserProvider.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/CurrentUserProvider.java#L40-L56).

---

## Kueri rekap (report)

### Q10. Bagaimana total rekap dihitung, dan apakah totalnya disimpan?

**Jawab:** Total **dihitung saat dibaca** dengan
`SUM(duration_minutes)` yang dikelompokkan per (user, project) atas baris yang
cocok dengan filter **dan** izin pemanggil. Total **tidak pernah** disimpan atau
di-cache. Respons memuat total menit **dan** format `h:mm`.

**Bukti:** `TimesheetRepository.summarize()` di
[TimesheetRepository.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/repository/TimesheetRepository.java#L93-L107);
`ReportService.summarize()` di
[ReportService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/ReportService.java#L77-L84);
`ReportResponse` (`totalMinutes`, `totalHoursMinutes`); `AT05ReportTest` (8 test).

### Q11. Apa yang dikembalikan rekap untuk periode kosong — error atau 200?

**Jawab:** **200**, dengan `totalEntries = 0`, `totalMinutes = 0`,
`totalHoursMinutes = "0:00"`, dan `items = []`. Bukan 404, bukan 503.

**Bukti:** keputusan "hasil kosong = 200" di
[decisions.md 2026-11-24](file:///c:/dev/timesheet/docs/decisions.md);
langkah demo periode kosong di
[demo-runbook.md](file:///c:/dev/timesheet/docs/presentation/demo-runbook.md) §11.

### Q12. Kapan rekap mengembalikan 503?

**Jawab:** **Hanya** pada jalur sumber data opsional: bila
`REPORT_SOURCE=mongo` **dan** MongoDB tak terbaca **atau** initial load belum
selesai (`snapshot_done` belum diset). Sumber **PostgreSQL tidak pernah** 503.

**Bukti:** `ReportSourceUnavailableException` → 503 hanya di
[GlobalExceptionHandler.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/error/GlobalExceptionHandler.java#L135-L138);
`requireInitialLoadFinished()` di
[MongoReportSource.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/MongoReportSource.java#L169-L184);
keputusan di [decisions.md](file:///c:/dev/timesheet/docs/decisions.md) (P9);
`AT09MongoReportUnavailableTest` (1 test).

---

## Lapisan (layering)

### Q13. Bagaimana pemisahan tiga lapis dijaga?

**Jawab:** Tiga lapis, tanpa melompati: **Presentation/API** (`api` — controller,
DTO request/response, validasi struktur, status HTTP; tanpa logika bisnis, tanpa
repository), **Service/Logic** (`service` — aturan bisnis, cek izin,
transaksi), **Persistence** (`persistence` — entity & repository saja).
Controller **tidak pernah** mengembalikan entity (selalu DTO) dan
`password_hash` tidak pernah diekspos.

**Bukti:** struktur paket `backend/src/main/java/com/example/timesheet/{api,service,persistence}`;
`TimesheetController.create()` di
[TimesheetController.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/controller/TimesheetController.java#L72-L78);
aturan lapisan di
[project_rules.md](file:///c:/dev/timesheet/.trae/rules/project_rules.md);
diagram di
[architecture.md](file:///c:/dev/timesheet/docs/presentation/architecture.md) §1.

---

## Testing

### Q14. Apa yang benar-benar dijalankan, dan apa hasilnya?

**Jawab:** Semua **dijalankan nyata**; angka disalin apa adanya ke
[docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md):

- Backend `.\mvnw.cmd -B test` → `Tests run: 66, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` (41.638 s). Rincian per kelas: AT01 9, AT02 12, AT03 22, AT04 5, AT05 8, AT09MongoReport 6, AT09MongoReportUnavailable 1, ProjectApi 2, TimesheetApplication 1.
- Frontend `npm run lint` → `Found 0 warnings and 0 errors.`; `npm run build` → `vite v8.3.8`, `✓ 49 modules transformed`, `✓ built in 255ms`.
- CDC `scripts/at06..at09` → semuanya `ALL STEPS PASSED`.

**Catatan jujur:** **tidak ada** test otomatis frontend (`vitest` ditunda);
`README.md` menyatakan "The frontend has no test runner yet".

**Bukti:** [docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md) §1–§4;
[README §Test](file:///c:/dev/timesheet/README.md).

---

## Penggunaan AI

### Q15. Bagaimana AI dipakai, dan bagaimana klaimnya diverifikasi?

**Jawab:** Ada dua kebiasaan. (1) Setiap klaim versi/kemampuan **dicek dengan
perintah nyata**, bukan dipercaya — beberapa klaim di dokumen sendiri terbukti
salah saat dijalankan dan diperbaiki (mis. `postgres:18.7` vs `17`, `status` di
V2 yang membuat Flyway gagal). (2) Keputusan yang tidak ada di PRD **ditanyakan**,
tidak ditebak, lalu dicatat di `docs/decisions.md` (mis. aturan 404 vs 403,
normalisasi email, pengaman admin).

**Bukti:** [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) — tiga contoh
yang dipakai di
[decisions-talking-points.md](file:///c:/dev/timesheet/docs/presentation/decisions-talking-points.md) §B:
`used` (baris 5, commit `f31372e`), `fixed` (baris 8, commit `e41bb6c`), dan
**TODO** untuk `rejected` (tidak ada baris ber-verdict `rejected` di
`PROMPT_LOG.md`).

---

## Catatan

- Semua status test di dokumen ini berasal dari eksekusi nyata dan tercatat di
  [docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md).
- Satu-satunya **TODO** di sini adalah Q15: contoh AI ber-verdict `rejected`.
  Tambahkan satu baris baru ke `PROMPT_LOG.md` (verdict `rejected` + commit +
  cara validasi) bila contoh itu diperlukan; jangan mengarang.
