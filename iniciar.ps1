# Arranca el sistema completo del Hotel Colibri:
#   - Servicio SOAP de divisas  (puerto 8001)
#   - Servicio SOAP de pagos    (puerto 8002)
#   - API REST                  (puerto 8080)
# Cada servicio se abre en su propia ventana de PowerShell.
#
# Uso (desde la raiz del proyecto):
#   powershell -ExecutionPolicy Bypass -File .\iniciar.ps1
#
# Pide el usuario y la contrasena de MySQL y los pasa a la API como variables de entorno
# (DB_USERNAME y DB_PASSWORD). No se guardan en ningun archivo. Si esas variables ya existen
# en la sesion, se usan sin preguntar.

$ErrorActionPreference = 'Stop'
$raiz = $PSScriptRoot
$soap = Join-Path $raiz 'soap'
$api = Join-Path $raiz 'api'

Write-Host ''
Write-Host '=== Hotel Colibri ===' -ForegroundColor Cyan

# ---------------------------------------------------------------- 1. Credenciales de MySQL
# Se recuerda si este script las definio, para quitarlas de la sesion al terminar.
$definioUsuario = $false
$definioClave = $false

if ([string]::IsNullOrWhiteSpace($env:DB_USERNAME)) {
    $definioUsuario = $true
    $usuario = Read-Host 'Usuario de MySQL [root]'
    if ([string]::IsNullOrWhiteSpace($usuario)) { $usuario = 'root' }
    $env:DB_USERNAME = $usuario.Trim()
} else {
    Write-Host "Usuario de MySQL tomado de DB_USERNAME: $env:DB_USERNAME"
}

if ($null -eq $env:DB_PASSWORD) {
    # Una contrasena vacia deja la variable sin definir; la API usa entonces '' (ver application.properties).
    $definioClave = $true
    $seguro = Read-Host 'Contrasena de MySQL' -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($seguro)
    try {
        $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }
} else {
    Write-Host 'Contrasena de MySQL tomada de DB_PASSWORD.'
}

# Aviso temprano si MySQL no esta escuchando (la API fallaria al arrancar)
$tcp = New-Object Net.Sockets.TcpClient
try {
    if (-not $tcp.ConnectAsync('localhost', 3306).Wait(1500)) { throw 'timeout' }
} catch {
    Write-Warning 'No se pudo conectar a MySQL en localhost:3306. Verifique que el servidor este encendido.'
} finally {
    $tcp.Dispose()
}

# ---------------------------------------------------------------- 2. Entorno de Python (solo la primera vez)
$python = Join-Path $soap '.venv\Scripts\python.exe'
if (-not (Test-Path $python)) {
    Write-Host 'Creando el entorno virtual de Python 3.11 en soap\.venv (solo la primera vez)...'
    & py -3.11 -m venv (Join-Path $soap '.venv')
    if ($LASTEXITCODE -ne 0) {
        throw 'No se pudo crear el entorno virtual. Instale Python 3.11 (winget install Python.Python.3.11).'
    }
    & $python -m pip install --disable-pip-version-check -q -r (Join-Path $soap 'requirements.txt')
    if ($LASTEXITCODE -ne 0) { throw 'No se pudieron instalar las dependencias de soap\requirements.txt.' }
}

# ---------------------------------------------------------------- 3. Arranque de los servicios
# Cada ventana hereda las variables de entorno de este proceso (incluidas DB_USERNAME y DB_PASSWORD),
# asi que la contrasena nunca aparece en la linea de comandos.
function Iniciar-Ventana([string]$titulo, [string]$carpeta, [string]$comando) {
    $script = "`$Host.UI.RawUI.WindowTitle = '$titulo'; Set-Location -LiteralPath '$carpeta'; $comando"
    Start-Process powershell -ArgumentList '-NoExit', '-ExecutionPolicy', 'Bypass', '-Command', $script
}

Iniciar-Ventana 'Hotel Colibri - Divisas :8001' $soap "& '$python' divisas_service.py"
Iniciar-Ventana 'Hotel Colibri - Pagos :8002' $soap "& '$python' pagos_service.py"
Iniciar-Ventana 'Hotel Colibri - API :8080' $api '.\mvnw.cmd spring-boot:run'

# Las ventanas ya recibieron su copia; se quitan de esta sesion para no dejar la contrasena en memoria.
if ($definioUsuario) { Remove-Item Env:DB_USERNAME -ErrorAction SilentlyContinue }
if ($definioClave) { Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue }

Write-Host ''
Write-Host 'Se abrieron tres ventanas: Divisas (8001), Pagos (8002) y API (8080).' -ForegroundColor Green
Write-Host '  WSDL divisas : http://localhost:8001/?wsdl'
Write-Host '  WSDL pagos   : http://localhost:8002/?wsdl'
Write-Host '  Swagger UI   : http://localhost:8080/swagger-ui.html'
Write-Host 'Para detener un servicio, cierre su ventana o presione Ctrl+C en ella.'
