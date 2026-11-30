# Skrip Presentasi — Timesheet Review Teknis (30 menit)

> **Cara pakai:** buka dokumen ini di layar kedua (atau cetak). Setiap segmen punya
> **LAYAR** (apa yang terbuka), **AKSI** (apa yang diklik/highlight), dan **KATA**
> (apa yang Anda ucapkan). Kata dalam kurung siku `[...]` = isyarat non-verbal.

---

## Persiapan sebelum mulai (H-5 menit)

### A. Jendela & aplikasi

**Siapkan 5 jendela di taskbar, urut dari kiri:**

1. **Browser tab 1** — `http://localhost:5173` (frontend, sudah login sebagai `budi@example.com`)
2. **Browser tab 2** — `http://localhost:8080/swagger-ui/index.html` (kontrak API)
3. **IDE** — buka `TimesheetService.java`, cursor di metode `create()`
4. **Terminal** — terminal yang akan dipakai demo. **Jangan ditutup selama presentasi.**
5. **Slide** — `presentation.html` di browser tab 3 (untuk slide arsitektur & keputusan)

### B. Bersihkan tabel timesheets

```
docker exec timesheet-postgres psql -U timesheet -d timesheet -c "delete from timesheets;"
```

Harapan: `DELETE n`. Cek lanjutan: `select count(*) from timesheets;` harus `0`.
Jangan hapus tabel `users`/`projects` — seed-nya yang dipakai untuk login dan pilih project.

### C. Siapkan sesi login di terminal (WAJIB — sekali saja)

> **Penting.** Variabel PowerShell (`$s`, `$csrf`, `$admin`, `$csrfAdmin`, `$apolloId`)
> hanya hidup di terminal tempat Anda membuatnya. Kalau terminal ditutup, atau
> backend di-restart, semua sesi hangus dan panggilan API balas
> `Authentication required`. Jalankan ulang blok ini bila itu terjadi.

Cara tercepat — jalankan skrip bantu [setup-demo-session.ps1](setup-demo-session.ps1)
dengan **dot-sourcing** (perhatikan titik di depan, itu wajib):

```powershell
cd c:\dev\timesheet\docs\presentation
. .\setup-demo-session.ps1
```

Harapan: tiga baris hijau (`Budi`, `Admin`, `apolloId = 1`).

**Alternatif — salin manual** blok ini ke terminal (hasil sama):

```powershell
$base = 'http://localhost:8080'

function Login-Demo($email, $password) {
  $sess = New-Object Microsoft.PowerShell.Commands.WebRequestSession
  try { Invoke-WebRequest "$base/api/me" -WebSession $sess | Out-Null } catch {}
  $tok = ($sess.Cookies.GetCookies($base) | Where-Object Name -eq 'XSRF-TOKEN').Value
  $body = @{ email = $email; password = $password } | ConvertTo-Json
  Invoke-RestMethod "$base/api/auth/login" -Method Post -WebSession $sess `
    -Headers @{ 'X-XSRF-TOKEN' = $tok } -ContentType 'application/json' -Body $body | Out-Null
  [pscustomobject]@{ Session = $sess; Csrf = $tok }
}

$loginBudi  = Login-Demo 'budi@example.com'  'Password123!'
$loginAdmin = Login-Demo 'admin@example.com' 'Password123!'

$s         = $loginBudi.Session
$csrf      = $loginBudi.Csrf
$admin     = $loginAdmin.Session
$csrfAdmin = $loginAdmin.Csrf

$projects = Invoke-RestMethod "$base/api/projects" -WebSession $s
$apolloId = ($projects | Where-Object code -eq 'APOLLO').id
```

### D. Verifikasi sesi (wajib sebelum mulai)

```powershell
Invoke-RestMethod "$base/api/me" -WebSession $s     | ConvertTo-Json   # harus Budi
Invoke-RestMethod "$base/api/me" -WebSession $admin | ConvertTo-Json   # harus Admin
"apolloId = $apolloId"
```

Harapan: dua profil (tanpa `passwordHash`) dan `apolloId = 1`.
Kalau muncul `Authentication required`, bagian C belum berhasil — ulangi bagian C.

**Login UI sebagai Budi** di browser sebelum mulai, biar header sudah menampilkan `Budi Santoso`.

---

## SEGMEN 1 — Ringkasan & Arsitektur (0–5 menit)

### LAYAR
Slide 1 (judul + agenda) → slide 2 (arsitektur)

### KATA — pembuka (30 detik)

> "Selamat siang. Saya akan mempresentasikan aplikasi Timesheet — pencatat jam
> kerja dengan login, manajemen user, CRUD timesheet, dan rekap total durasi.
> Stack-nya React + TypeScript di frontend, Spring Boot 4 di backend, PostgreSQL 17
> sebagai database utama, plus CDC opsional ke MongoDB.
>
> 30 menit dibagi empat: lima menit ringkasan arsitektur, sepuluh menit demo dan
> baca kode, lima menit keputusan teknis, lalu sepuluh menit tanya jawab."

### AKSI
Tekan `→` ke slide 2 (arsitektur).

### KATA — arsitektur (4 menit)

> "Arsitektur backend-nya tiga lapis, tidak ada yang dilewati — sesuai aturan PRD."

**[tunjuk kolom 2 — Presentation/API]**
> "Lapis pertama, Presentation. Controller menerima request, validasi struktur
> input lewat anotasi DTO seperti `@Positive` dan `@Digits`, lalu menentukan HTTP
> status code. Tidak ada logic bisnis di sini, tidak ada panggilan repository
> langsung."

**[tunjuk kolom 3 — Service/Logic]**
> "Lapis kedua, Service. Di sinilah aturan bisnis berjalan: owner diambil dari
> sesi login, durasi dicek ulang, project diverifikasi aktif, dan otorisasi
> diperiksa pada setiap operasi."

**[tunjuk kolom 4 — Persistence]**
> "Lapis ketiga, Persistence. Entity dan repository saja — menulis dan membaca
> ke database, tidak ada logic bisnis."

**[tunjuk kotak footer merah]**
> "Dua hal penting di diagram ini. Pertama, owner ID datang dari sesi login di
> lapis Service — bukan dari body request. DTO `TimesheetRequest` sengaja tidak
> punya field owner, jadi `userId` di body tidak bisa dipakai menulis atas nama
> orang lain.
>
> Kedua, durasi dicek di tiga tempat: DTO, Service, dan constraint CHECK di
> database. Otorisasi juga dua lapis — di rute dan lagi di Service."

### KATA — transisi (15 detik)

> "Sekarang saya tunjukkan langsung di aplikasi."

---

## SEGMEN 2 — Demo + Baca Kode (5–15 menit)

### Bagian A: Demo AT-05 (6 menit)

#### LAYAR
Alt+Tab ke browser tab 1 (frontend, sudah login sebagai Budi).

#### KATA + AKSI — langkah 1: tambah 90 menit

> "Skenarionya persis PRD §6.1. Saya tambah dua entri di tanggal yang sama,
> lalu ubah yang pertama, lalu hapus yang kedua."

**[klik Timesheets di menu → New entry]**

> "Entri pertama, 90 menit. Project APOLLO, aktivitas 'Demo entry A'."

**[isi form: work_date 2026-11-20, project APOLLO, activity "Demo entry A", duration 90 → klik Save entry]**

> "Tersimpan. Total rekap sekarang 90 menit, atau 1 jam 30 menit."

#### KATA + AKSI — langkah 2: tambah 30 menit via API

**[Alt+Tab ke terminal]**

> "Entri kedua saya tambah lewat API, bukan UI — biar terlihat kontraknya juga."

**[ketik/paste — variabel `$s`, `$csrf`, `$apolloId` dari Persiapan C:]**
```powershell
$body = @{ workDate='2026-11-20'; projectId=$apolloId; activity='Demo entry B'; durationMinutes=30 } | ConvertTo-Json
$entryB = Invoke-RestMethod "$base/api/timesheets" -Method Post -WebSession $s `
  -Headers @{ 'X-XSRF-TOKEN'=$csrf } -ContentType 'application/json' -Body $body
$entryB | ConvertTo-Json
```

> "Response 201 Created. Sekarang dua entri: 90 dan 30. Total 120 menit, 2 jam."

*(Simpan `$entryB.id` — dipakai di bonus AT-04 untuk baca/ubah entri milik Budi sebagai admin.)*

#### KATA + AKSI — langkah 3: rekap

**[Alt+Tab ke frontend → klik Reports]**

> "Rekapnya: totalEntries 2, totalMinutes 120, totalHoursMinutes '2:00'.
> Total ini dihitung ulang dengan SUM setiap request — tidak pernah disimpan
> atau di-cache."

#### KATA + AKSI — langkah 4: ubah 90 → 60

**[klik Timesheets → klik View di entri A → Edit → ubah Duration 90 jadi 60 → Save changes]**

> "Ubah entri pertama dari 90 ke 60. Sekarang total 90 menit — 60 ditambah 30."

#### KATA + AKSI — langkah 5: hapus entri B

**[klik View di entri B → Delete → Yes, delete]**

> "Hapus entri kedua. Total sekarang 60 menit, 1 jam. Ini persis contoh PRD:
> 120 → 90 → 60."

#### KATA + AKSI — bonus AT-04 (45 detik)

> "Sekalian saya tunjukkan otorisasi. Admin boleh baca entri siapa saja, tapi
> tidak boleh ubah."

**[Alt+Tab ke terminal — variabel `$admin` dan `$csrfAdmin` dari Persiapan C]**

> "Sesi admin sudah saya siapkan terpisah di Persiapan C — jadi Budi dan Admin
> bisa saya panggil berdampingan tanpa login ulang."

```powershell
# Admin BACA entri milik Budi → 200, editable=false
Invoke-RestMethod "$base/api/timesheets/$($entryB.id)" -WebSession $admin | ConvertTo-Json
```
> "Admin baca entri Budi — 200, tapi `editable: false`."

```powershell
# Admin UBAH entri milik Budi → 403 Forbidden
try {
  Invoke-WebRequest "$base/api/timesheets/$($entryB.id)" -Method Put -WebSession $admin `
    -Headers @{ 'X-XSRF-TOKEN'=$csrfAdmin } -ContentType 'application/json' `
    -Body (@{ workDate='2026-11-20'; projectId=$apolloId; activity='x'; durationMinutes=45 } | ConvertTo-Json) | Out-Null
  "STATUS 200 — tidak terduga"
} catch {
  "STATUS " + [int]$_.Exception.Response.StatusCode
}
```
> "Admin ubah — 403 Forbidden. Sebaliknya, user biasa baca entri orang lain
> dapat 404, bukan 403 — supaya endpoint tidak jadi oracle keberadaan baris."

> **Catatan PowerShell.** `-SkipHttpErrorCheck` hanya ada di PowerShell 7+.
> Di PowerShell 5.1, pakai pola `try`/`catch` di atas untuk melihat statusnya
> (403 dilempar sebagai exception, bukan dikembalikan sebagai respons).

### Bagian B: Baca Kode (4 menit)

#### LAYAR
Alt+Tab ke IDE — `TimesheetService.java`, cursor di `create()`.

#### KATA + AKSI — telusuri satu request

> "Saya telusuri satu request 'tambah timesheet' dari form sampai baris database."

**[scroll ke metode `create()`, highlight baris pertama]**

> "Controller menerima `@Valid TimesheetRequest` — validasi struktur anotasi.
> Lalu delegasi ke Service. Di sini, `create()`."

**[highlight baris `currentUserProvider.requireCurrent()`]**

> "Owner ditentukan di sini: `CurrentUserProvider.requireCurrent()` — membaca
> principal dari SecurityContext, lalu membaca ulang kolom `active` dari database
> di setiap request. Jadi kalau akun dinonaktifkan, request berikutnya langsung
> ditolak. Itu FR-AUTH-02."

**[highlight `requireValidDuration(entry.durationMinutes())` dan `requireActiveProject()`]**

> "Durasi dan project dicek ulang di Service, di samping validasi DTO dan
> constraint DB. Tiga lapis pertahanan."

**[Ctrl+click ke `TimesheetRepository` → tunjukkan `saveAndFlush`]**

> "Terakhir, repository menulis baris ke tabel `timesheets`. Constraint
> `ck_timesheets_duration_positive` di PostgreSQL menjaga satu lapis lagi."

#### KATA — transisi (10 detik)

> "Itu demo dan alur kode. Sekarang keputusan teknis yang saya ambil."

---

## SEGMEN 3 — Keputusan Teknis (15–20 menit)

### LAYAR
Alt+Tab ke slide 4.

### KATA + AKSI — 5 keputusan (5 menit)

**[tunjuk keputusan 1]**
> "Pertama, kenapa Spring Boot bukan Quarkus. Aturan proyek minta sesi sisi-server.
> FR-AUTH-02 mengharuskan akun nonaktif ditolak di request berikutnya — Spring
> Security dengan HttpSession bisa mencabut sesi di server. Cookie identitas
> Quarkus tidak bisa kedaluwarsa lebih awal. Bukan karena bcrypt — keduanya punya."

**[tunjuk keputusan 2]**
> "Kedua, 404 atau 403 untuk entri milik orang lain. Aturannya: 404 kalau baris
> tidak terlihat pemanggil, 403 kalau terlihat tapi tidak boleh. User baca entri
> orang lain dapat 404 — tidak jadi oracle id. Admin ubah entri orang lain dapat
> 403 — admin boleh baca semua, tidak boleh ubah."

**[tunjuk keputusan 3]**
> "Ketiga, durasi divalidasi di tiga lapis: DTO, Service, dan CHECK constraint
> database. Menolak kosong, nol, negatif, dan pecahan. Frontend juga menolak
> sebelum request dikirim."

**[tunjuk keputusan 4]**
> "Keempat, CDC memakai psycopg 3, bukan psycopg 2. PRD bilang 'dapat menggunakan'
> — boleh, bukan wajib. psycopg 2 tidak ada wheel untuk Python 3.15. psycopg 3
> tidak punya klien replikasi, jadi wal2json dibaca lewat fungsi SQL. Ini dicatat
> di decisions.md."

**[tunjuk keputusan 5]**
> "Kelima, sumber rekap adalah properti, bukan cabang kode. Ada port `ReportSource`
> dengan dua implementasi — PostgresReportSource default, MongoReportSource saat
> CDC aktif. Tapi keputusan izin tidak ikut pindah: scope ditetapkan di Service
> dulu, baru diserahkan ke sumber. Jadi pindah sumber tidak memperluas data siapa pun."

### KATA — transisi (10 detik)

> "Itu keputusan utama. Detail lengkap di docs/decisions.md. Sekarang tanya jawab."

---

## SEGMEN 4 — Tanya Jawab (20–30 menit)

### LAYAR
Bebas — tergantung pertanyaan. Siapkan:
- IDE di kode yang relevan
- `PROMPT_LOG.md` di browser
- `docs/decisions.md` di browser
- Terminal siap jalankan `.\mvnw.cmd test` kalau diminta

### Antisipasi pertanyaan + jawaban siap

**Q: "Bagaimana cara kerja sesi login?"**
> "Spring Security HttpSession. Saat login berhasil, `HttpSession` dibuat di sisi
> server dengan ID disimpan di cookie JSESSIONID. Setiap request, `CurrentUserProvider`
> membaca principal dari SecurityContext dan membaca ulang kolom `active` dari
> database — jadi deaktivasi langsung berlaku di request berikutnya. Mekanismenya
> didokumentasikan di README bagian Session mechanism."

**Q: "Kenapa 404, bukan 403, untuk user baca entri orang lain?"**
> "Supaya endpoint tidak jadi oracle. Kalau user dapat 403, dia tahu baris itu ada
> milik orang lain. Dengan 404, tidak terbedakan dari id yang benar-benar tidak ada.
> Tapi admin dapat 403 saat ubah entri orang lain — karena admin memang boleh baca
> semua, jadi menulis baris orang lain adalah kegagalan otorisasi biasa."

**Q: "Apakah password disimpan aman?"**
> "BCrypt lewat `BCryptPasswordEncoder` Spring Security. Tidak pernah plaintext,
> tidak pernah di-log, tidak pernah di-return di response. Hash seed ada di
> V2__seed.sql, bukan plaintext."

**Q: "Bagaimana kalau dua user tambah timesheet bersamaan?"**
> "Setiap request transaksi terpisah. `saveAndFlush` menulis dan flush langsung,
> jadi baris terlihat segera. Tidak ada race condition di level aplikasi karena
> setiap entri independent — tidak ada agregasi yang ditulis, total selalu dihitung
> ulang via SUM."

**Q: "Kenapa tidak pakai JWT?"**
> "Aturan proyek eksplisit: sesi sisi-server. JWT stateless — sekali token terbit,
> tidak bisa dicabut sebelum kedaluwarsa. FR-AUTH-02 butuh pencabutan instan saat
> akun dinonaktifkan. HttpSession bisa."

**Q: "Apakah ada rate limiting di login?"**
> "Tidak ada. Pesan gagal generik mencegah enumerasi email, tapi tidak mencegah
> brute force. Ini dicatat sebagai batasan yang diketahui di slide terakhir."

**Q: "Bisa tunjukkan tes berjalan?"**
**[Alt+Tab ke terminal]**
> "Bisa. Ini 66 tes, mencakup AT-01 sampai AT-09."
```powershell
cd c:\dev\timesheet\backend
.\mvnw.cmd test
```
> "Harapannya: Tests run 66, Failures 0."

*(Setelah ini terminal Anda berada di `backend\`. Kalau masih perlu panggilan API, variabel `$s` dkk tetap hidup — `cd` tidak menghapus variabel. Yang menghapus variabel hanya menutup terminal atau restart backend.)*

**Q: "Bagaimana CDC bekerja?"**
> "PostgreSQL dijalankan dengan `wal_level=logical` dan plugin wal2json. Worker
> Python membaca slot replikasi lewat fungsi SQL `pg_logical_slot_peek_changes`,
> decode JSON, lalu upsert/delete ke MongoDB. Slot dibuat sebelum snapshot, tiap
> batch: peek → apply → advance slot → simpan checkpoint. Idempoten karena
> mirror di-key pada `_id = timesheets.id`. Ini opsional — default tetap PostgreSQL."

**Q: "Apa batasan yang diketahui?"**
**[Alt+Tab ke slide 5]**
> "Empat utama: CDC bersifat lab — satu worker, satu slot. Sesi di memori —
> cukup untuk satu instance, multi-instance butuh store bersama. Frontend tanpa
> tes otomatis — tes PRD sifatnya API/end-to-end. Login tanpa rate limit."

**Q: "Bagaimana prompt log AI Anda?"**
**[Alt+Tab ke browser → PROMPT_LOG.md]**
> "Setiap prompt dicatat dengan model, output, dan verdict — `used` atau `fixed`.
> Tidak ada baris `rejected`. Contoh `fixed`: V2 seed awal masih menyisipkan
> kolom `status` yang tidak ada di skema V1 — diperbaiki sebelum migrasi jalan."

### KATA — penutup

> "Sekian. Kalau tidak ada pertanyaan lain, terima kasih."

---

## Ringkasan AKSI per segmen

| Segmen | Layar utama | Klik/aksi kunci |
|---|---|---|
| 1 (0–5) | Slide 1→2 | `→` pindah slide |
| 2A (5–11) | Frontend + terminal | New entry → Save → Reports → View → Edit → Delete; 2x Invoke-RestMethod |
| 2B (11–15) | IDE | `TimesheetService.create()` → highlight `requireCurrent` → `requireValidDuration` → Ctrl+click `TimesheetRepository` |
| 3 (15–20) | Slide 4 | Tunjuk 5 keputusan |
| 4 (20–30) | Bebas | Siap: IDE, PROMPT_LOG, decisions.md, terminal |

## Jika terjadi kesalahan teknis

| Gejala | Penyebab | Tindakan |
|---|---|---|
| `Authentication required` saat panggil API | Sesi hilang — terminal baru, atau backend di-restart | Jalankan ulang **Persiapan C**, lalu **D** |
| `Object reference not set to an instance of an object` | Nama variabel salah (mis. `$s` vs `$session`) | Pastikan `$s`/`$csrf`/`$admin`/`$csrfAdmin` berasal dari **Persiapan C** |
| Semua tulis balas 403 | Token CSRF salah/kosong | Pakai `$csrf` untuk Budi, `$csrfAdmin` untuk admin |
| `Invoke-WebRequest` error "parameter SkipHttpErrorCheck" | Anda di PowerShell 5.1 | Pakai pola `try`/`catch` (lihat bonus AT-04) |
| API balas 404 padahal id benar | Serial tidak reset setelah `delete` | Ambil id dari `$entryB.id`, jangan hardcode `1` |
| Frontend "could not reach server" | Backend mati | `cd backend; .\mvnw.cmd spring-boot:run` |
| `mvnw test` lambat/gagal | Testcontainers butuh Docker | Pastikan `docker compose up -d` jalan |
| Demo entri tidak muncul | Anda login sebagai user lain | Daftar selalu di-scope ke pemanggil |
| Lupa urutan demo | — | Lihat tabel slide 3: 90+30 → 120 → 90 → 60 |
