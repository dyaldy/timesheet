# Poin bicara keputusan teknis (5 menit)

Semua poin di bawah berasal dari [docs/decisions.md](file:///c:/dev/timesheet/docs/decisions.md)
dan kode nyata. Tidak ada versi, hasil, atau hash commit yang dikarang.

---

## A. Keputusan yang perlu Anda bisa jelaskan (urut prioritas)

### 1. Framework: Spring Boot 4.1.2 di Temurin 25, Maven wrapper
- **Keputusan:** backend Spring Boot **4.1.2**, JDK **Temurin 25 (LTS)**, dibangun
  lewat wrapper `mvnw.cmd`.
- **Alasan yang menentukan:** aturan proyek berbunyi *"Auth uses a server-side
  session."* Digabung FR-AUTH-02 ("akun dinonaktifkan → ditolak pada request
  berikutnya"), backend **harus bisa membatalkan sesi di sisi server**.
  Spring Security 7.1 + `HttpSession` melakukan itu; Quarkus (cookie identitas
  terenkripsi) tidak bisa mencabut sesi sebelum kedaluwarsa.
- **Alternatif yang ditolak:** Quarkus 3.33/3.40 — ditolak **hanya** pada syarat
  sesi; Quarkus justru lebih kuat pada OpenAPI (nol konfigurasi) dan DX testing.
- **Catatan penting:** *hashing* password **bukan** alasan memilih Spring;
  Quarkus juga menyediakan bcrypt. Jadi jangan pakai hashing sebagai pembenaran.
- **Bukti:** [decisions.md 2026-11-23](file:///c:/dev/timesheet/docs/decisions.md);
  mekanisme sesi di [README §Session mechanism](file:///c:/dev/timesheet/README.md#L153-L170).

### 2. `active` (boolean) di skema vs `status` (ACTIVE/INACTIVE) di API
- **Konflik di dalam PRD:** §4 menulis kolom `active` (boolean); §5/FR-USER-02
  menyebut `PATCH /api/users/{id}` mengubah **"status"** dengan nilai
  `ACTIVE`/`INACTIVE`.
- **Keputusan:** skema mengikuti §4 **verbatim** (`active BOOLEAN`); API
  mengeksposnya sebagai `status`; **pemetaan boolean ↔ string ada di lapisan
  DTO**, bukan di DB.
- **Bukti:** [V1__init.sql](file:///c:/dev/timesheet/backend/src/main/resources/db/migration/V1__init.sql#L14-L25),
  [UserStatus.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/dto/UserStatus.java).

### 3. Login akun nonaktif → 401 dengan pesan yang sama
- **Keputusan:** email tak dikenal, password salah, dan akun nonaktif
  menghasilkan **401 dengan body identik** (`Invalid email or password`).
- **Alasan:** agar login tidak membocorkan akun mana yang ada/nonaktif.
- **Bukti:** [AuthService.authenticate()](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/AuthService.java#L45-L61),
  [GlobalExceptionHandler](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/error/GlobalExceptionHandler.java#L42-L45),
  `AT01AuthTest` (9 test).

### 4. Manajemen user (P3): normalisasi email + 2 pengaman admin
- **Email dinormalisasi** (trim + lowercase, `Locale.ROOT`) saat tulis **dan**
  saat login → mencegah dua akun yang beda hanya pada huruf besar/kecil.
- **Pengaman:** admin **tidak boleh** menonaktifkan akunnya sendiri (403), dan
  tidak boleh menghapus admin aktif terakhir (403). PRD diam soal ini → ditanya,
  bukan ditebak.
- **Bukti:** [UserService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/UserService.java),
  `AT02UserAdminTest` (12 test).

### 5. 404 vs 403 untuk timesheet milik orang lain ← *tanyakan ini di Q&A*
- **Aturan satu kalimat:** **404 bila baris tidak terlihat oleh pemanggil, 403
  bila terlihat namun operasinya tidak boleh.**
- Tabel caller × operasi:

| Caller | GET milik sendiri | GET milik orang lain | PUT/DELETE sendiri | PUT/DELETE orang lain | id tak dikenal |
| --- | --- | --- | --- | --- | --- |
| **User** | 200 | **404** | 200 / 204 | **404** | 404 |
| **Admin** | 200 | 200 | 200 / 204 | **403** | 404 |

- **Alasan:** User tidak boleh bisa "menebak id" untuk memastikan sebuah baris
  ada → 404. Admin memang boleh membaca semua baris, jadi menulis baris orang
  lain adalah kegagalan otorisasi biasa → 403.
- **Di kode:** `TimesheetService.requireModifiable()` memilih status dari
  `(visible, allowed)` — [TimesheetService.java](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L178-L208).
- **Bukti:** [decisions.md 2026-11-24](file:///c:/dev/timesheet/docs/decisions.md), `AT04AuthorizationTest` (5 test).

### 6. Rekap: tanpa jalur 503 (lalu dipakai ulang di P9)
- **Keputusan awal:** `GET /api/reports/timesheets` **tidak** punya 503; status itu
  disisihkan untuk sumber data CDC opsional. Hasil kosong = **200** dengan total 0
  dan daftar kosong — bukan error.
- **Disuperseded (P9):** karena CDC dijalankan, 503 kini punya sumber nyata —
  hanya saat `REPORT_SOURCE=mongo` dan MongoDB tak terbaca atau initial load
  belum selesai. Sumber PostgreSQL **tetap tidak pernah** 503.
- **Bukti:** [decisions.md 2026-11-24](file:///c:/dev/timesheet/docs/decisions.md),
  [MongoReportSource.requireInitialLoadFinished()](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/MongoReportSource.java#L169-L184),
  `AT05ReportTest` (8 test).

### 7. P9 (CDC) — keputusan desain
- **Sumber rekap = properti, bukan cabang kode:** `ReportSource` (port) dengan
  `PostgresReportSource` (default) dan `MongoReportSource`, dipilih oleh
  `app.report.source` via `@ConditionalOnProperty`. **Keputusan izin tidak ikut
  pindah** — scope ditetapkan di Service lalu hanya "diberikan" ke sumber.
- **wal2json via fungsi SQL** (`pg_logical_slot_peek_changes`,
  `pg_replication_slot_advance`) karena psycopg 3 tidak punya klien protokol
  replikasi.
- **Urutan yang membuat replay aman:** slot dibuat **sebelum** snapshot; tiap
  batch = *peek → apply ke MongoDB → advance slot → simpan checkpoint*. Mirror
  di-key pada `_id = timesheets.id` dengan `replace_one(upsert=True)`/`delete_one`
  → idempoten.
- **Dua jebakan saat menyambung MongoDB di Boot 4:** (a) nama properti
  `spring.mongodb.uri` — prefix lama `spring.data.mongodb.uri` **diabaikan
  diam-diam**; (b) satu key `Criteria` tak bisa menampung dua ekspresi
  (`gte` lalu `lte` pada `work_date`) — kedua batas dirangkai ke satu ekspresi.
- **Bukti:** [decisions.md P9](file:///c:/dev/timesheet/docs/decisions.md),
  [MongoReportSource.criteria()](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/report/MongoReportSource.java#L208-L235),
  AT-06..AT-09 di [docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md) §3.

### 8. Keterbatasan yang diketahui (sebut jujur, jangan ditutupi)
- CDC (PRD §8) **opt-in dan bersifat lab** — satu worker, satu slot, tanpa
  penanganan DDL, tanpa monitoring selain `--status`.
- **Session store in-memory** (`HttpSession`) — cocok untuk satu instance lab;
  multi-instance butuh store bersama (JDBC/Redis) agar logout/deaktivasi tetap
  instan (FR-AUTH-02).
- **Frontend tanpa test otomatis** — `vitest` ditunda; test PRD (AT-01..AT-10)
  bersifat API/end-to-end.
- **Login tanpa rate limit/lockout** — pesan gagal generik mencegah enumerasi,
  bukan brute force.
- **User nonaktif tetap menyimpan timesheet** (dinonaktifkan, bukan dihapus).

---

## B. Tiga contoh penggunaan AI (dari PROMPT_LOG.md)

Satu `used`, satu `fixed`, satu **`rejected`** — dan satu catatan jujur.

### B1. `used` — P0 skeleton (PROMPT_LOG baris 5)
- **Prompt nyata:** *"okay okay, lets continue on (proceed with plan §5, phase P0
  — skeleton and gates)"*.
- **Ringkasan output AI:** scaffolding backend (Spring Boot 4.1.2, Java 25,
  `mvnw`/`mvnw.cmd`, Actuator, JPA, Flyway, Security, Validation, springdoc
  3.2.0, Testcontainers 2.x), frontend Vite + React + TS strict, `.env.example`
  bernilai fiktif, README skeleton — lalu **berhenti untuk review**.
- **Yang saya ubah:** sengaja menjaga scaffolding minimal (tanpa skema, auth,
  controller); gate P0 adalah membuktikan `/v3/api-docs` render **sebelum** kode
  auth, karena risiko integrasi nyata adalah Jackson 3 vs swagger-core (Jackson 2).
- **Commit:** `f31372e`.
- **Cara memvalidasi:** `.\mvnw.cmd test` jalan; `/actuator/health` = `UP`;
  `/v3/api-docs` & `/swagger-ui/index.html` render; frontend `npm run dev` jalan.

### B2. `fixed` — koreksi sebelum P1, dan V2 yang rusak (PROMPT_LOG baris 8)
- **Prompt nyata:** *"go ahead and correct what needs to be corrected, also, do
  i need to install vitest? …"*.
- **Ringkasan output AI:** menjawab **tidak** untuk vitest; lalu menemukan
  kerusakan nyata — setelah V1 ditulis ulang mengikuti PRD §4, `V2__seed.sql`
  masih menyisipkan `status` dan `projects (name, status)` sehingga Flyway akan
  **gagal**.
- **Yang saya ubah:** menulis ulang V2 ke `users (..., active)` dengan
  `true/true/false` dan `projects (code, name, active)`, hash BCrypt yang sudah
  terverifikasi tidak diubah. Sebelum mengedit migrasi, saya cek apakah aturan
  "jangan edit migrasi yang sudah diterapkan" berlaku — ternyata tidak, karena
  `flyway_schema_history` masih 0 baris.
- **Commit:** `e41bb6c`.
- **Cara memvalidasi:** `.\mvnw.cmd -B test` → `Successfully validated 2 migrations`,
  `Migrating … "1 - init"` → `"2 - seed"`, `Successfully applied 2 migrations`,
  `Tests run: 1, Failures: 0`, `BUILD SUCCESS` di PostgreSQL 17.12; lalu `psql`
  memastikan DB dev tetap bersih.

### B3. `rejected` — **TODO: tidak ada baris ini di PROMPT_LOG.md**
- **Temuan:** **tidak ada** baris dengan verdict `rejected` di
  [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md). Kolom Verdict hanya
  bernilai `used` atau `fixed`.
- **Kandidat terdekat (tetap tercatat `used`):** baris 1 (pemilihan framework)
  menyebut *"rejected several version claims carried over from the first draft"* —
  jadi **klaim versi** yang ditolak, tetapi **barisnya** ber-verdict `used`.
  Contoh klaim yang ditolak: 4.1.3 hanya SNAPSHOT (pin 4.1.2),
  `spring-boot-starter-web` → `-webmvc`, "Quarkus tidak punya bcrypt" (salah).
- **TODO:** bila Anda ingin contoh `rejected` yang eksplisit, tambahkan satu baris
  baru ke `PROMPT_LOG.md` dengan verdict `rejected` beserta commit + cara
  validasinya. **Di sini sengaja ditandai TODO, tidak dikarang.**

---

## C. Cara memverifikasi semua angka di atas dalam 60 detik

```
cd backend ;  .\mvnw.cmd test     # harapan: Tests run: 66, Failures: 0, Errors: 0, Skipped: 0
cd ..\frontend ; npm run lint ; npm run build
```

Hasil eksekusi nyata yang dipakai dokumen-dokumen ini ada di
[docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md).
