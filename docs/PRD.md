# Mini Project Timesheet

**Product Requirements Document · Versi 1.0 · 23 November 2026 · Final**

Aplikasi Timesheet digunakan untuk mencatat aktivitas kerja dan melihat total durasi per periode. User mengelola catatannya sendiri. Admin mengelola akun dan dapat melihat rekap dari beberapa user.

## 1. Ruang lingkup

| Bagian | Hasil yang diharapkan |
| --- | --- |
| Fitur inti | Login/logout, User Management, CRUD Timesheet, dan Rekap Timesheet dari PostgreSQL. |
| Tech stack inti | React + TypeScript, Java dengan Spring Boot atau Quarkus, dan PostgreSQL. Backend menggunakan Presentation/API, Service/Logic, dan Persistence. |
| Input durasi | Durasi dicatat dalam menit per aktivitas. |
| Fitur opsional | CDC dari PostgreSQL ke MongoDB dengan worker Python. Lihat bagian 8. |
| Di luar scope | Approval timesheet, payroll, kalender kerja, integrasi HR, SSO perusahaan, dan deployment production. |

Batas jam harian, pembatasan input tanggal lampau, bentrok jadwal, dan aturan lembur di luar scope mini project.

## 2. Role dan hak akses

| Operasi | User | Admin |
| --- | --- | --- |
| Login dan logout | Ya | Ya |
| Tambah, lihat, ubah, dan hapus timesheet sendiri | Ya | Ya |
| Baca timesheet milik user lain | Tidak | Ya, untuk rekap dan pemeriksaan |
| Ubah atau hapus timesheet milik user lain | Tidak | Tidak |
| Lihat rekap pribadi | Ya | Ya |
| Lihat rekap lintas user | Tidak | Ya |
| Buat, ubah, dan nonaktifkan akun | Tidak | Ya |

Backend memeriksa hak akses pada setiap request. Saat user menambah timesheet, backend memakai ID dari sesi login sebagai pemilik entri. Pemeriksaan yang sama berlaku saat user membuka detail atau memakai filter user.

## 3. Functional Requirements

| ID | Fitur | Acceptance criteria |
| --- | --- | --- |
| FR-AUTH-01 | Login | Akun aktif bisa login dan melihat menu sesuai role. Tolak akun nonaktif. Gunakan pesan gagal yang sama untuk email yang belum terdaftar dan password yang salah. |
| FR-AUTH-02 | Logout dan sesi | Saat user logout atau akun dinonaktifkan, backend menolak akses berikutnya sesuai mekanisme sesi di README. |
| FR-USER-01 | Buat user | Admin membuat akun dengan nama, email, role, dan kredensial awal. Backend menolak email duplikat. |
| FR-USER-02 | Ubah dan nonaktifkan user | Admin mengubah nama, role, atau status. Timesheet tetap terhubung ke akun nonaktif. |
| FR-TIME-01 | Tambah timesheet | User mengisi tanggal, project, aktivitas, durasi dalam menit, dan catatan opsional. Form menampilkan konfirmasi simpan atau error pada field terkait. |
| FR-TIME-02 | Lihat timesheet | Daftar mendukung pagination serta filter periode dan project. Backend memeriksa hak akses saat user membuka detail. |
| FR-TIME-03 | Ubah timesheet | User mengubah entri miliknya. Rekap dari PostgreSQL memakai durasi baru setelah data valid tersimpan. |
| FR-TIME-04 | Hapus timesheet | User dapat menghapus entri miliknya. Rekap dari PostgreSQL langsung menyesuaikan total setelah penghapusan berhasil. |
| FR-REPORT-01 | Rekap Timesheet | Rekap menampilkan jumlah entri dan total durasi per user dan project sesuai filter. Tampilkan total dalam menit dan format jam-menit. |
| FR-REPORT-02 | Hak akses rekap | User melihat rekap sendiri. Admin dapat memfilter rekap berdasarkan user. Backend menerapkan filter sesuai role. |

## 4. Data dan aturan rekap

| Tabel PostgreSQL | Kolom utama | Aturan |
| --- | --- | --- |
| `users` | `id`, `name`, `email`, `password_hash`, `role`, `active`, `created_at`, `updated_at` | Email unik. Gunakan library autentikasi framework untuk hashing password. |
| `projects` | `id`, `code`, `name`, `active` | Kode project unik. Siapkan data melalui seed. User memilih project aktif saat mengisi timesheet. |
| `timesheets` | `id`, `user_id`, `project_id`, `work_date`, `activity`, `duration_minutes`, `notes`, `created_at`, `updated_at` | Gunakan foreign key untuk user dan project. `duration_minutes` harus berupa integer positif saat tambah dan ubah. |

- `work_date` memakai format `YYYY-MM-DD`. Filter `date_from` dan `date_to` bersifat inklusif. Tolak request jika tanggal awal melewati tanggal akhir.
- Hitung `SUM(duration_minutes)` untuk entri yang sesuai filter dan hak akses, lalu konversi total ke format jam-menit. Jika tidak ada entri, tampilkan total 0 dan daftar kosong.

## 5. Arsitektur dan kontrak API

Frontend React + TypeScript mengirim request ke backend Java. Backend memprosesnya melalui tiga layer sebelum mengakses PostgreSQL.

| Layer | Tanggung jawab |
| --- | --- |
| **Presentation/API** | Menerima request, memetakan DTO, memvalidasi struktur input, dan menentukan status HTTP. |
| **Service/Logic** | Menjalankan aturan bisnis, memeriksa izin, mengatur transaksi, dan memanggil repository. |
| **Persistence** | Memetakan entity dan menjalankan operasi database melalui repository. |

Gunakan parameterized query atau ORM. Tampilkan pesan validasi di web dan validasi setiap request di backend. Atur konfigurasi lewat environment variable dan cantumkan contoh dengan nilai fiktif di `.env.example`. Beri pesan error yang jelas tanpa menampilkan credential, stack trace, atau data user lain.

### Referensi endpoint

| Method dan path | Fungsi dan akses |
| --- | --- |
| `POST /api/auth/login` | Login akun aktif. |
| `POST /api/auth/logout` | Logout akun terautentikasi. |
| `GET /api/me` | Identitas dan role akun login. |
| `GET /api/users`, `POST /api/users` | Daftar dan buat user. Admin. |
| `PATCH /api/users/{id}` | Ubah nama, role, atau status. Admin. |
| `GET /api/projects` | Daftar project aktif. Akun terautentikasi. |
| `GET /api/timesheets`, `POST /api/timesheets` | Baca daftar sesuai izin atau catat aktivitas sendiri. |
| `GET /api/timesheets/{id}` | Baca detail sesuai izin. |
| `PUT /api/timesheets/{id}`, `DELETE /api/timesheets/{id}` | Ubah atau hapus entri. Pemilik. |
| `GET /api/reports/timesheets` | Rekap sesuai filter dan izin. |

Dokumentasikan request dan response schema di OpenAPI. Gunakan `200` untuk baca, login, atau ubah, `201` untuk resource baru, dan `204` untuk hapus atau logout. Petakan `400` untuk input tidak valid, `401` untuk akses tanpa autentikasi, `403` untuk akses terlarang, `404` untuk resource tidak ditemukan, `409` untuk konflik email, dan `503` jika sumber rekap tidak tersedia atau belum siap.

## 6. Acceptance Tests

Gunakan data fiktif. Untuk setiap test, catat langkah, expected result, actual result, dan status Pass/Fail. Tandai test yang belum dijalankan.

| ID | Kebutuhan | Skenario |
| --- | --- | --- |
| AT-01 | FR-AUTH-01/02 | Login akun aktif. Coba password salah dan akun nonaktif. Periksa akses setelah logout dan setelah akun dinonaktifkan. |
| AT-02 | FR-USER-01/02 | Admin membuat, mengubah, dan menonaktifkan akun. Email duplikat ditolak. Pastikan API admin menolak request dari role User. |
| AT-03 | FR-TIME-01/02/03/04 | Jalankan CRUD. Pastikan durasi 90 menit diterima saat tambah dan ubah. Durasi kosong, 0, negatif, dan pecahan ditolak. |
| AT-04 | FR-TIME-02/03/04 dan FR-REPORT-02 | Periksa hak akses dengan akun seed dari kedua role. User hanya mengakses entri sendiri melalui daftar, detail, dan filter rekap. Admin dapat membaca lintas user, sedangkan operasi ubah dan hapus tetap memerlukan kepemilikan entri. |
| AT-05 | FR-REPORT-01 | Jalankan contoh pengujian rekap di bawah. Periksa filter tanggal dan project, tanggal batas, rentang terbalik, serta hasil kosong. |
| AT-10 | Setup dan dokumentasi | Mulai dari setup baru. Ikuti README untuk menjalankan migration, seed, aplikasi, dan test. |

### Contoh pengujian rekap

Gunakan satu user, satu project, dan tanggal yang sama pada ketiga langkah.

| Aksi | Total rekap |
| --- | ---: |
| Tambah dua entri dengan durasi 90 dan 30 menit. | 120 menit |
| Ubah durasi entri pertama menjadi 60 menit. | 90 menit |
| Hapus entri kedua. | 60 menit |

## 7. Deliverables

1. Repository berisi source code frontend dan backend Java, migration, serta seed.
2. README berisi versi dependency, langkah setup, konfigurasi, akun seed, dan perintah untuk menjalankan aplikasi serta test.
3. Kontrak API dan ringkasan model data.
4. Hasil functional testing untuk AT-01 sampai AT-05 dan AT-10, catatan keputusan teknis, serta keterbatasan yang sudah diketahui.
5. Prompt log atau export chat yang relevan. Sertakan contoh prompt asli, tool/model, ringkasan output AI, perubahan yang dilakukan, dan cara memvalidasi hasilnya.
6. Jika mengerjakan CDC, sertakan source code worker, cara menjalankannya, dan hasil AT-06 sampai AT-09.

## 8. CDC Opsional

Change Data Capture (CDC) menyinkronkan perubahan timesheet dari PostgreSQL ke MongoDB. PostgreSQL tetap menjadi sumber data utama. Worker Python mengisi collection `timesheet_projection` di MongoDB dari snapshot awal, lalu mengikuti perubahan yang sudah commit. Gunakan ID timesheet sumber sebagai `_id`. Batasi stream ke data timesheet seperti ID user/project, tanggal, aktivitas, durasi, catatan, dan posisi event. Nama user dan project dapat dibaca dari PostgreSQL. Simpan credential dan data sesi di sistem asal.

Rancangan lab dapat menggunakan WAL logical decoding, wal2json, Psycopg 2, dan PyMongo. Setelah sinkronisasi selesai, endpoint rekap dapat membaca MongoDB dengan response schema dan aturan akses yang sama. Bandingkan hasilnya dengan rekap dari PostgreSQL.

| ID | Acceptance criteria CDC |
| --- | --- |
| FR-CDC-01 | Initial load menyalin data awal dan menangkap perubahan yang terjadi selama snapshot. |
| FR-CDC-02 | INSERT, UPDATE, dan DELETE yang sudah commit diterapkan. Transaksi rollback tidak mengubah proyeksi. |
| FR-CDC-03 | Setelah restart, worker melanjutkan dari checkpoint terakhir yang berhasil ditulis. Simpan checkpoint setelah perubahan terkait berhasil diterapkan di MongoDB. Event replay tidak boleh membuat duplikasi atau mengubah hasil akhir. |
| FR-CDC-04 | ID, durasi, dan hasil rekap dari MongoDB sesuai dengan PostgreSQL setelah sinkronisasi. Worker mencatat posisi proses, status initial load, dan kegagalan tanpa mengekspos credential atau data sesi. |

| ID | Skenario CDC |
| --- | --- |
| AT-06 | Jalankan initial load sambil membuat perubahan. Periksa INSERT, UPDATE, DELETE, dan rollback. |
| AT-07 | Hentikan worker atau MongoDB, buat perubahan, lalu jalankan kembali. Pastikan data lengkap dan bebas duplikasi. |
| AT-08 | Ulangi event setelah penulisan berhasil namun checkpoint belum tersimpan. Periksa hasil akhir, termasuk urutan update lalu delete. |
| AT-09 | Bandingkan rekap PostgreSQL dan MongoDB setelah sinkronisasi dengan filter dan akun yang sama. |

## 9. Setup lab

Siapkan akun dan project melalui seed untuk menjalankan aplikasi dan test di lab. Catat versi dependency dan konfigurasi di README. Jika mengambil CDC, konfirmasi konfigurasi PostgreSQL dan MongoDB serta cara menguji perpindahan sumber rekap dengan lead.

### Referensi teknis CDC

- [PostgreSQL Logical Decoding](https://www.postgresql.org/docs/current/logicaldecoding-explanation.html)
- [wal2json](https://github.com/eulerto/wal2json)
- [Psycopg 2 Replication Support](https://www.psycopg.org/docs/extras.html#replication-support-objects)
- [PyMongo Replace dan Upsert](https://www.mongodb.com/docs/languages/python/pymongo-driver/current/crud/replace/)
