# Hasil Test (Test Results) — hasil eksekusi nyata

> Berkas ini dibuat dan **diisi dari eksekusi nyata** yang dijalankan pada
> **2026-11-25** di mesin development ini. Semua angka di bawah disalin dari
> output perintah yang benar-benar dijalankan pada sesi ini.
>
> **Lingkungan eksekusi (terverifikasi pada sesi ini):**
> Temurin `openjdk 25.0.5` · Node `v26.13.0` · npm `11.20.0` · Docker
> `29.9.2` · container `timesheet-postgres` (`postgres:17`, healthy) dan
> `timesheet-mongo` (`mongo:7`, healthy).

***

## 1. Backend — suite otomatis (dijalankan)

Perintah (dari `backend/`):

```
.\mvnw.cmd -B test
```

**Hasil (verbatim):**

```
[INFO] Results:
[INFO]
[INFO] Tests run: 66, Failures: 0, Errors: 0, Skipped: 0
[INFO]
[INFO] BUILD SUCCESS
[INFO] Total time:  41.638 s
[INFO] Finished at: 2026-11-25T13:53:45+07:00
```

**Rincian per kelas (verbatim dari output):**

| Kelas                                                  | Hasil                                                                      | Status |
| ------------------------------------------------------ | -------------------------------------------------------------------------- | ------ |
| `com.example.timesheet.AT01AuthTest`                   | `Tests run: 9, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 15.95 s`  | Pass   |
| `com.example.timesheet.AT02UserAdminTest`              | `Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.183 s` | Pass   |
| `com.example.timesheet.AT03TimesheetDurationTest`      | `Tests run: 22, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 2.041 s` | Pass   |
| `com.example.timesheet.AT04AuthorizationTest`          | `Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.630 s`  | Pass   |
| `com.example.timesheet.AT05ReportTest`                 | `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.802 s`  | Pass   |
| `com.example.timesheet.AT09MongoReportTest`            | `Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 6.505 s`  | Pass   |
| `com.example.timesheet.AT09MongoReportUnavailableTest` | `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 2.899 s`  | Pass   |
| `com.example.timesheet.ProjectApiTest`                 | `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.096 s`  | Pass   |
| `com.example.timesheet.TimesheetApplicationTests`      | `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 2.255 s`  | Pass   |

Total 66 = 9+12+22+5+8+6+1+2+1. `AT09MongoReportTest` dan
`AT09MongoReportUnavailableTest` benar-benar menyentuh MongoDB `localhost:27017`
(pada sesi ini MongoDB terhubung), jadi jalur rekap `MongoReportSource` ikut teruji.

***

## 2. Frontend — lint dan build (dijalankan)

Perintah (dari `frontend/`): `npm run lint` lalu `npm run build`.

**Lint (verbatim):**

```
> oxlint

Found 0 warnings and 0 errors.
Finished in 107ms on 30 files with 116 rules using 12 threads.
```

**Build (verbatim):**

```
> tsc -b && vite build
vite v8.3.8 building client environment for production...
✓ 49 modules transformed.
dist/index.html                   1.04 kB │ gzip:   0.55 kB
dist/assets/index-CjqUJB_g.css   24.40 kB │ gzip:   5.35 kB
dist/assets/index-CprDab7V.js   356.71 kB │ gzip: 108.00 kB
✓ built in 255ms
```

`tsc -b` berjalan dalam mode strict (tanpa error) lalu `vite build` sukses.

***

## 3. CDC — skenario AT-06..AT-09 (dijalankan)

Perintah (dari `cdc/`, kedua container up):

```
.\.venv\Scripts\python.exe -B scripts\at06_initial_load_with_changes.py
.\.venv\Scripts\python.exe -B scripts\at07_restart_after_outage.py
.\.venv\Scripts\python.exe -B scripts\at08_replay_after_write_before_checkpoint.py
.\.venv\Scripts\python.exe -B scripts\at09_compare_reports.py
```

**Hasil (verbatim):**

| Skenario                                                                  | Verdict (verbatim)                                             | Status |
| ------------------------------------------------------------------------- | -------------------------------------------------------------- | ------ |
| AT-06 — initial load sambil ada perubahan (INSERT/UPDATE/DELETE/rollback) | `AT-06: ALL STEPS PASSED` (STEP 1–7 semuanya `result  : PASS`) | Pass   |
| AT-07 — MongoDB mati lalu hidup lagi                                      | `AT-07: ALL STEPS PASSED`                                      | Pass   |
| AT-08 — tulis sukses tapi checkpoint belum tersimpan                      | `AT-08: ALL STEPS PASSED`                                      | Pass   |
| AT-09 — bandingkan kedua rekap (filter & akun sama)                       | `AT-09: ALL STEPS PASSED`                                      | Pass   |

Cuplikan AT-06 yang menentukan (verbatim): STEP 1 `expected: 2 / actual: 2`,
STEP 5 `expected: ('AT-06 updated during snapshot', 75) / actual: ('AT-06 updated during snapshot', 75)`,
STEP 7 `expected: (0, 0) / actual: (0, 0)` — rollback tidak pernah masuk ke Projection
maupun PostgreSQL.

Catatan eksekusi: percobaan pertama AT-07 gagal **bukan karena test**, melainkan
karena sandbox memblokir penulisan bytecode Python ke `C:\Python315\Lib`
(saat skrip memanggil `docker stop/start`). Menjalankan ulang dengan
`python -B` (bytecode dimatikan) membuat AT-07..AT-09 lulus. Ini murni masalah izin
lingkungan, bukan logika aplikasi.

> **Efek samping:** skenario CDC mengosongkan tabel `timesheets` lalu mengisi baris
> fiktif miliknya (`delete from timesheets`, `insert ...`). Setelah menjalankannya,
> DB dev tidak lagi berisi "0 timesheets" seperti seed awal. Untuk mengembalikan
> keadaan seed, lihat `docs/presentation/demo-runbook.md` §Reset.

***

## 4. Yang tidak dijalankan / tidak ada

- **Test otomatis frontend: tidak ada.** `README.md` §"Test" menyatakan
  "The frontend has no test runner yet"; `vitest` sengaja ditunda sampai fase
  yang menambah test frontend pertama (`docs/decisions.md`, 2026-11-23, koreksi P0).
  Karena itu tidak ada baris status test frontend di tabel mana pun.
- **Tidak ada baris berstatus "Not run"** pada AT-01..AT-10: seluruhnya kini
  tercatat dengan hasil **Pass** dari eksekusi nyata di atas.
- **Catatan lingkungan (bukan kegagalan test).** `README.md` §"Test": di sandbox
  terbatas, penulisan `~/.testcontainers.properties` oleh Testcontainers bisa
  membuat `.\mvnw.cmd test` keluar non-zero walaupun semua test lulus. Pada sesi
  ini `.\mvnw.cmd test` selesai `BUILD SUCCESS` (exit 0) sehingga catatan tersebut
  tidak muncul.

## 5. Cara memverifikasi ulang

```
cd backend
.\mvnw.cmd test          # harapan: Tests run: 66, Failures: 0, Errors: 0, Skipped: 0

cd ../frontend
npm run lint             # harapan: Found 0 warnings and 0 errors.
npm run build            # harapan: tsc -b && vite build -> ✓ built

cd ../cdc
docker compose up -d
.\.venv\Scripts\python.exe -B scripts\at06_initial_load_with_changes.py
.\.venv\Scripts\python.exe -B scripts\at07_restart_after_outage.py
.\.venv\Scripts\python.exe -B scripts\at08_replay_after_write_before_checkpoint.py
.\.venv\Scripts\python.exe -B scripts\at09_compare_reports.py
```
