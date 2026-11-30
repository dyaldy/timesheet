# setup-demo-session.ps1
# Menyiapkan sesi login untuk demo (Budi + Admin) dan id project APOLLO.
#
# CARA PAKAI (perhatikan titik di depan — DOT-SOURCING itu wajib):
#   cd c:\dev\timesheet\docs\presentation
#   . .\setup-demo-session.ps1
#
# Tanpa titik, variabelnya hilang begitu skrip selesai.
# Prasyarat: backend jalan di http://localhost:8080 dan seed sudah dimuat.

$base = 'http://localhost:8080'

function Login-Demo($email, $password) {
  $sess = New-Object Microsoft.PowerShell.Commands.WebRequestSession
  # GET pertama supaya backend menulis cookie XSRF-TOKEN (401 itu wajar)
  try { Invoke-WebRequest "$base/api/me" -WebSession $sess | Out-Null } catch {}
  $tok = ($sess.Cookies.GetCookies($base) | Where-Object Name -eq 'XSRF-TOKEN').Value
  if (-not $tok) {
    try { Invoke-WebRequest "$base/api/me" -WebSession $sess | Out-Null } catch {}
    $tok = ($sess.Cookies.GetCookies($base) | Where-Object Name -eq 'XSRF-TOKEN').Value
  }
  $body = @{ email = $email; password = $password } | ConvertTo-Json
  Invoke-RestMethod "$base/api/auth/login" -Method Post -WebSession $sess `
    -Headers @{ 'X-XSRF-TOKEN' = $tok } -ContentType 'application/json' -Body $body | Out-Null
  [pscustomobject]@{ Session = $sess; Csrf = $tok }
}

$loginBudi  = Login-Demo 'budi@example.com'  'Password123!'
$loginAdmin = Login-Demo 'admin@example.com' 'Password123!'

# Variabel yang dipakai di skrip presentasi:
$s         = $loginBudi.Session     # sesi Budi
$csrf      = $loginBudi.Csrf        # token CSRF Budi
$admin     = $loginAdmin.Session    # sesi Admin
$csrfAdmin = $loginAdmin.Csrf       # token CSRF Admin

$projects = Invoke-RestMethod "$base/api/projects" -WebSession $s
$apolloId = ($projects | Where-Object code -eq 'APOLLO').id

Write-Host "Sesi demo siap." -ForegroundColor Green
Write-Host ("  Budi  : " + (Invoke-RestMethod "$base/api/me" -WebSession $s).email) -ForegroundColor Green
Write-Host ("  Admin : " + (Invoke-RestMethod "$base/api/me" -WebSession $admin).email) -ForegroundColor Green
Write-Host ("  apolloId = " + $apolloId) -ForegroundColor Green
