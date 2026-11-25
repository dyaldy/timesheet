# Demo runbook — Timesheet

Panduan langkah demi langkah untuk 10 menit demo. Setiap langkah punya:
**klik UI**, **perintah API/PowerShell**, **cek PostgreSQL**, **hasil yang
diharapkan**, dan **fallback** bila meleset.

> **Catatan kejujuran.** Repositori ini **tidak** memuat skrip API (tidak ada
> berkas `*.ps1`/`*.sh` untuk memanggil endpoint). Perintah API di bawah
> **disusun** dari kontrak endpoint di [README §API contract](file:///c:/dev/timesheet/README.md#L105-L138)
> dan [PRD §5](file:///c:/dev/timesheet/docs/PRD.md#L71-L86); itu bukan skrip
> yang ada di repo. Perintah `psql`, `docker`, `mvnw`, dan `npm` di bawah **ada**
> di README.

Lingkungan acuan (dari [docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md)):
Temurin `openjdk 25.0.5`, Node `v26.13.0`, npm `11.20.0`, Docker `29.9.2`,
container `timesheet-postgres` (`postgres:17`) dan `timesheet-mongo`
(`mongo:7`).

---

## 0. Prasyarat & menyalakan aplikasi

```
# 1. Database (PostgreSQL 17 + MongoDB 7, sesuai docker-compose.yml)
docker compose up -d

# 2. Backend :8080 — Flyway menerapkan V1 lalu V2 otomatis
cd backend
.\mvnw.cmd spring-boot:run

# 3. Frontend :5173 (shell lain)
cd frontend
npm install
npm run dev
```

**Cek:** `http://localhost:8080/actuator/health` → `{"status":"UP"}`;
`http://localhost:5173` menampilkan halaman landing.

**Fallback:** bila `/actuator/health` bukan `UP`, tunggu container healthy
(`docker compose ps`), lalu ulangi. Bila frontend bilang "could not reach the
server", hampir pasti backend tidak jalan di `:8080` (lihat PROMPT_LOG baris 15).
Jika `APP_CORS_ALLOWED_ORIGINS` tidak memuat origin Vite, halaman melaporkan
konfigurasi hilang, bukan memanggil API.

---

## 1. Reset DB ke kondisi seed

**Konfirmasi keadaannya dulu** (skenario CDC di `docs/test-results.md` §3
mengosongkan tabel `timesheets` lalu mengisinya dengan baris fiktifnya sendiri):

```
docker exec timesheet-postgres psql -U timesheet -d timesheet -c ^
  "select count(*) as timesheets from timesheets;"
```

**Reset cepat (mengembalikan "0 timesheets" seperti seed):**

```
docker exec timesheet-postgres psql -U timesheet -d timesheet -c ^
  "delete from timesheets;"
```

**Reset penuh (seed = kondisi awal persis, menghapus volume):**

```
docker compose down -v
docker compose up -d
# lalu jalankan ulang backend; Flyway menerapkan 1 - init lalu 2 - seed
```

> `down -v` **destruktif** (menghapus volume data), tetapi aman di sini karena
> seluruh data adalah data fiktif dari seed. Jangan jalankan bila ada data yang
> ingin dipertahankan.

**Cek:** `select count(*) from timesheets;` → `0`.

---

## 2. Verifikasi seed (psql)

```
docker exec timesheet-postgres psql -U timesheet -d timesheet -c ^
  "select id, email, role, active from users order by id;"
docker exec timesheet-postgres psql -U timesheet -d timesheet -c ^
  "select id, code, name, active from projects order by id;"
```

**Harapan:** 3 user (`admin@example.com` ADMIN aktif, `budi@example.com` USER
aktif, `siti@example.com` USER **nonaktif**), 3 project (APOLLO & INTERNAL
aktif, LEGACY nonaktif).

**Catat id APOLLO** dari keluaran di atas (mestinya `1`) — dipakai di langkah
berikutnya. Sumber: [V2__seed.sql](file:///c:/dev/timesheet/backend/src/main/resources/db/migration/V2__seed.sql).

---

## 3. Login sebagai Budi lewat UI

Buka `http://localhost:5173`, klik **Sign in**, isi:

- Email: `budi@example.com`
- Password: `Password123!`

**Harapan:** masuk ke `/dashboard`; header menampilkan nama `Budi Santoso`,
peran `USER`, menu **Dashboard / Timesheets / Reports** (tanpa **Users**).

> Kata sandi seed adalah nilai pengembangan lokal yang fiktif, diminta dicetak
> demi kemudahan demo. Tiga akun seed memakai kata sandi yang sama; hash-nya
> BCrypt asli di `V2__seed.sql`.

**Fallback:** password salah / akun nonaktif / email tak dikenal → **satu pesan
401 yang sama** (`Invalid email or password`). Itu memang perilakunya
(FR-AUTH-01), bukan bug.

---

## 4. Siapkan shell PowerShell untuk panggilan API

Cookie sesi dan CSRF harus dibawa. Blok ini **disusun** dari kontrak endpoint
(bukan skrip repo). Butuh **PowerShell 7+** (`-SkipHttpErrorCheck`).

```powershell
$base = 'http://localhost:8080'
$session = New-Object Microsoft.PowerShell.Commands.WebRequestSession

# GET pertama agar backend menulis cookie XSRF-TOKEN
Invoke-WebRequest "$base/api/me" -WebSession $session -SkipHttpErrorCheck | Out-Null
$csrf = ($session.Cookies.GetCookies($base) | ? Name -eq 'XSRF-TOKEN').Value

function Login($email, $password) {
  $body = @{ email = $email; password = $password } | ConvertTo-Json
  Invoke-RestMethod "$base/api/auth/login" -Method Post -WebSession $session `
    -Headers @{ 'X-XSRF-TOKEN' = $csrf } -ContentType 'application/json' -Body $body
}

# Ambil daftar project aktif (untuk mendapat id APOLLO)
$projects = Invoke-RestMethod "$base/api/projects" -WebSession $session
$projects | Format-Table
$apolloId = ($projects | ? code -eq 'APOLLO').id

Login 'budi@example.com' 'Password123!'
```

**Harapan:** `$projects` hanya memuat APOLLO dan INTERNAL (LEGACY nonaktif
tidak muncul); `Login` mengembalikan profil Budi **tanpa** `passwordHash`.

**Fallback:** bila `$csrf` kosong, ulangi `Invoke-WebRequest` tadi sekali lagi
(cookie ditulis saat token diakses). Bila login 403, header `X-XSRF-TOKEN` belum
terkirim.

---

## 5. Tambah entri A = 90 menit (lewat UI)

Klik **Timesheets → New entry**, isi:

- Work date: `2026-11-20`
- Project: `APOLLO — Apollo Redesign`
- Activity: `Demo entry A`
- Duration: `90`
- Notes: (boleh kosong)

Klik **Save entry**.

**Cek PostgreSQL:**

```
docker exec timesheet-postgres psql -U timesheet -d timesheet -c ^
  "select id, user_id, project_id, work_date, activity, duration_minutes from timesheets order by id;"
```

**Harapan:** satu baris, `user_id` = id **Budi** (dari sesi, bukan body),
`duration_minutes` = `90`, `work_date` = `2026-11-20`. UI menampilkan baris itu
di tabel "Timesheets".

**Fallback:** durasi kosong/0/negatif/pecahan ditolak **di klien** dengan pesan
`Enter a whole number of minutes greater than 0` sebelum request dikirim.

---

## 6. Tambah entri B = 30 menit (lewat API)

```powershell
$entryB = Invoke-RestMethod "$base/api/timesheets" -Method Post -WebSession $session `
  -Headers @{ 'X-XSRF-TOKEN' = $csrf } -ContentType 'application/json' `
  -Body (@{
    workDate = '2026-11-20'; projectId = $apolloId;
    activity = 'Demo entry B'; durationMinutes = 30; notes = 'via API'
  } | ConvertTo-Json)
$entryB
```

**Cek PostgreSQL:** ulangi query langkah 5.

**Harapan:** sekarang **dua** baris (90 dan 30), keduanya `user_id` = Budi.
Tidak ada field owner di body — mengirim `userId` apa pun akan **diabaikan**
karena `TimesheetRequest` tidak punya field itu.

---

## 7. Rekap setelah penambahan → total 120 = `2:00`

**UI:** klik **Reports**; biarkan filter kosong.

**API:**

```powershell
Invoke-RestMethod "$base/api/reports/timesheets" -WebSession $session | ConvertTo-Json -Depth 5
```

**Cek PostgreSQL** (total = SUM, tidak pernah disimpan/di-cache):

```
docker exec timesheet-postgres psql -U timesheet -d timesheet -c ^
  "select count(*) as entries, coalesce(sum(duration_minutes),0) as total_minutes from timesheets;"
```

**Harapan:** `totalEntries = 2`, `totalMinutes = 120`, `totalHoursMinutes = "2:00"`;
tiap baris `items` per (user, project) ikut menjumlah ke grand total.

---

## 8. Ubah entri A menjadi 60 menit

**UI:** di **Timesheets**, klik **View** pada entri A → **Edit entry** → ubah
Duration `90` → `60` → **Save changes**.

**API (alternatif):**

```powershell
Invoke-RestMethod "$base/api/timesheets/$($entryB.id - 1)" -Method Put -WebSession $session `
  -Headers @{ 'X-XSRF-TOKEN' = $csrf } -ContentType 'application/json' `
  -Body (@{ workDate='2026-11-20'; projectId=$apolloId; activity='Demo entry A';
             durationMinutes=60; notes=$null } | ConvertTo-Json)
```

**Cek PostgreSQL:** query langkah 5 → entri A kini `duration_minutes = 60`.
**Rekap:** `totalMinutes = 90`, `totalHoursMinutes = "1:30"` (90 = 60 + 30).

**Fallback:** aturan durasi yang sama berlaku saat update; `90 → 60` lolos,
`0`/negatif/pecahan ditolak `400`.

---

## 9. Hapus entri B

**UI:** buka entri B (**View**) → **Delete** → konfirmasi **Yes, delete**.

**API (alternatif):**

```powershell
Invoke-RestMethod "$base/api/timesheets/$($entryB.id)" -Method Delete -WebSession $session `
  -Headers @{ 'X-XSRF-TOKEN' = $csrf } | Out-Null   # 204, tanpa body
```

**Cek PostgreSQL:** query langkah 5 → tersisa **satu** baris (A, 60 menit).
**Rekap:** `totalEntries = 1`, `totalMinutes = 60`, `totalHoursMinutes = "1:00"`.

Ini persis contoh PRD §6.1 (120 → 90 → 60 menit).

---

## 10. Filter tanggal & project pada daftar

**UI:** di **Timesheets**, isi **From** `2026-11-01`, **To** `2026-11-30`, pilih
**Project** `APOLLO` → daftar menyempit ke entri periode itu pada project itu.
Klik **Clear filters** untuk kembali.

**API:**

```powershell
Invoke-RestMethod "$base/api/timesheets?dateFrom=2026-11-01&dateTo=2026-11-30&projectId=$apolloId&page=0&size=20" -WebSession $session
```

**Harapan:** hanya entri dalam rentang **inklusif** yang muncul. Rentang
terbalik (`dateFrom` setelah `dateTo`) → **400**.

---

## 11. Periode kosong → total 0 & daftar kosong (200, bukan error)

**UI:** di **Reports**, isi **From** `2030-01-01`, **To** `2030-01-31`.

**API:**

```powershell
Invoke-RestMethod "$base/api/reports/timesheets?dateFrom=2030-01-01&dateTo=2030-01-31" -WebSession $session
```

**Harapan:** **200** dengan `totalEntries = 0`, `totalMinutes = 0`,
`totalHoursMinutes = "0:00"`, dan `items = []` — **bukan** 404 dan **bukan** 503
(lihat [decisions.md 2026-11-24](file:///c:/dev/timesheet/docs/decisions.md)).

---

## 12. Kasus gagal (pilih satu atau dua)

### 12a. Durasi 0 → 400

**UI:** **New entry**, Duration `0` → klik **Save entry** → pesan field
`Enter a whole number of minutes greater than 0` (dicegat klien); request tidak
terkirim.

**API (menembus validasi klien):**

```powershell
Invoke-WebRequest "$base/api/timesheets" -Method Post -WebSession $session `
  -Headers @{ 'X-XSRF-TOKEN' = $csrf } -ContentType 'application/json' `
  -Body (@{ workDate='2026-11-20'; projectId=$apolloId; activity='bad';
             durationMinutes=0 } | ConvertTo-Json) -SkipHttpErrorCheck |
  Select-Object StatusCode, Content
```

**Harapan:** `400` dengan pesan
`Duration must be a positive whole number of minutes`. Aturan ini dijaga di DTO
(`@Positive`/`@Digits`), di `TimesheetService.requireValidDuration`, **dan** oleh
CHECK constraint `ck_timesheets_duration_positive` di DB.

### 12b. Admin mengubah entri milik Budi → 403 (dan User → 404)

Login ulang sebagai admin di shell baru (atau lakukan lewat **UI** dengan
`admin@example.com`):

```powershell
# sesi admin (blok langkah 4 dengan kredensial admin)
Login 'admin@example.com' 'Password123!'

# Admin BACA entri Budi → 200, editable=false
Invoke-RestMethod "$base/api/timesheets/$($entryB.id - 1)" -WebSession $session | ConvertTo-Json

# Admin UBAH entri Budi → 403
Invoke-WebRequest "$base/api/timesheets/$($entryB.id - 1)" -Method Put -WebSession $session `
  -Headers @{ 'X-XSRF-TOKEN' = $csrf } -ContentType 'application/json' `
  -Body (@{ workDate='2026-11-20'; projectId=$apolloId; activity='x'; durationMinutes=45 } | ConvertTo-Json) `
  -SkipHttpErrorCheck | Select-Object StatusCode, Content
```

**Harapan:** `GET` → `200` dengan `editable: false` (UI menyembunyikan kontrol
Edit/Delete); `PUT` → **403** (`Only the entry's owner can change or delete it`).

**Kebalikannya:** User membaca entri user lain → **404** (bukan 403), agar
endpoint tidak menjadi oracle keberadaan baris. Tabel lengkap caller × operasi
ada di [decisions.md 2026-11-24](file:///c:/dev/timesheet/docs/decisions.md); buktinya
`com.example.timesheet.AT04AuthorizationTest` (5 test).

---

## 13. (Opsional, hanya bila ditanya) Pindah sumber rekap ke MongoDB

Default tetap PostgreSQL. Untuk mendemokan CDC (PRD §8, P9):

```powershell
cd cdc
.\.venv\Scripts\python.exe -m cdc_worker --reset --once   # isi proyeksi
$env:REPORT_SOURCE = 'mongo'
cd ..\backend
.\mvnw.cmd spring-boot:run
# GET /api/reports/timesheets → angka identik dengan saat REPORT_SOURCE=postgres
```

Bukti eksekusi nyata ada di [docs/test-results.md](file:///c:/dev/timesheet/docs/test-results.md) §3
(AT-06..AT-09 semuanya `ALL STEPS PASSED`). **Jangan** jadikan ini bagian demo
inti; scope inti tetap PostgreSQL.

---

## 14. Walkthrough kode — satu request, dari form sampai baris DB

Ikuti **satu** request "tambah timesheet" secara berurutan. Satu kalimat per
titik; **dari mana owner ID berasal** dijelaskan di langkah 4.

| # | Berkas / metode | Satu kalimat |
| --- | --- | --- |
| 1 | [TimesheetForm.tsx `validate()`](file:///c:/dev/timesheet/frontend/src/features/timesheets/TimesheetForm.tsx#L54-L71) | Memeriksa aturan lokal — termasuk `!/^\d+$/.test(duration)` sehingga "90" lolos, "0"/"-5"/"1.5" tidak. |
| 2 | [TimesheetForm.tsx `handleSubmit()`](file:///c:/dev/timesheet/frontend/src/features/timesheets/TimesheetForm.tsx#L73-L106) | Menyusun `TimesheetRequest` dan memanggil `createTimesheet`; error server ditampilkan apa adanya. |
| 3 | [features/timesheets/api.ts `createTimesheet()`](file:///c:/dev/timesheet/frontend/src/features/timesheets/api.ts#L45-L48) | `api.post(TIMESHEETS_PATH, request)` — path-nya `/api/timesheets`. |
| 4 | [api/client.ts `request()`](file:///c:/dev/timesheet/frontend/src/api/client.ts#L91-L126) | `credentials: 'include'` + header `X-XSRF-TOKEN`; respons gagal jadi `ApiError(status, message)`. |
| 5 | [SecurityConfig `securityFilterChain()`](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/config/SecurityConfig.java#L52-L83) | Sesi + CSRF + aturan rute diperiksa sebelum controller; tanpa sesi → 401, peran salah → 403. |
| 6 | [TimesheetController `create()`](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/controller/TimesheetController.java#L72-L78) | `@Valid @RequestBody TimesheetRequest` (validasi struktur), mendelegasikan, menetapkan **201**. |
| 7 | [TimesheetRequest](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/api/dto/request/TimesheetRequest.java#L32-L41) | `@NotNull`/`@Positive`/`@Digits(fraction=0)`; **tidak ada field owner** — `userId` di body tidak di-bind. |
| 8 | [TimesheetService `create()`](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L78-L90) | Dari sini owner ditentukan: `CurrentUserProvider.requireCurrent()` — **bukan** dari body. |
| 9 | [CurrentUserProvider `requireCurrent()`](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/CurrentUserProvider.java#L40-L56) | Membaca principal dari `SecurityContextHolder`, lalu **membaca ulang `active` dari DB tiap request** (FR-AUTH-02). |
| 10 | [TimesheetService `requireValidDuration()`](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/service/TimesheetService.java#L226-L232) & `requireActiveProject()` | Validasi durasi & project diulang di Service, di samping DTO dan DB CHECK. |
| 11 | [TimesheetRepository](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/repository/TimesheetRepository.java) | `saveAndFlush(entry)` (turunan `JpaRepository`) menulis & mem-flush baris. |
| 12 | [TimesheetEntity](file:///c:/dev/timesheet/backend/src/main/java/com/example/timesheet/persistence/entity/TimesheetEntity.java) → tabel `timesheets` | JPA memetakan entity ke tabel; CHECK `ck_timesheets_duration_positive` menjaga di DB. |

**Jawaban "dari mana owner ID berasal" (satu kalimat, untuk review):** owner =
ID user dari **sesi login**, dibaca lewat `CurrentUserProvider.requireCurrent()`
(langkah 8–9); `TimesheetRequest` sengaja tidak punya field owner sehingga
`user_id` di body tidak mungkin dipakai menulis atas nama orang lain.

---

## 15. Ringkasan fallback umum

| Gejala | Kemungkinan sebab | Tindakan |
| --- | --- | --- |
| Halaman "could not reach the server" | Backend tidak jalan di `:8080` | Jalankan `.\mvnw.cmd spring-boot:run` |
| Semua tulis → 403 | Header `X-XSRF-TOKEN` tidak terkirim | Ulangi GET pemanasan; pastikan `$csrf` terisi |
| Daftar kosong padahal ada entri | Login sebagai user lain | Daftar selalu di-scope ke pemanggil |
| `Reports` total 503 | `REPORT_SOURCE=mongo` & Mongo mati / load belum selesai | Kembalikan ke `postgres`; itu jalur opsional |
| `psql: relation "timesheets" does not exist` | Flyway belum jalan | Nyalakan backend; migrasi berjalan saat startup |
