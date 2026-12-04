#!/bin/bash
# Arranca el sistema completo del Hotel Colibri en macOS:
#   - Servicio SOAP de divisas  (puerto 8001)
#   - Servicio SOAP de pagos    (puerto 8002)
#   - API REST                  (puerto 8080)
# Cada servicio se abre en su propia ventana de Terminal.
#
# Uso (desde la raiz del proyecto):
#   bash iniciar.sh
#
# Pide el usuario y la contrasena de MySQL y los pasa a la API como variables de entorno
# (DB_USERNAME y DB_PASSWORD). No se guardan en el proyecto. Si esas variables ya existen
# en la sesion, se usan sin preguntar.
#
# La primera vez, macOS pide permiso para que la terminal controle Terminal.app: hay que aceptarlo.

set -euo pipefail

RAIZ="$(cd "$(dirname "$0")" && pwd)"
SOAP="$RAIZ/soap"
API="$RAIZ/api"

echo ""
echo "=== Hotel Colibri ==="

# ---------------------------------------------------------------- 1. Credenciales de MySQL
if [ -z "${DB_USERNAME:-}" ]; then
    read -r -p "Usuario de MySQL [root]: " DB_USERNAME
    DB_USERNAME="${DB_USERNAME:-root}"
else
    echo "Usuario de MySQL tomado de DB_USERNAME: $DB_USERNAME"
fi

if [ -z "${DB_PASSWORD+x}" ]; then
    read -r -s -p "Contrasena de MySQL: " DB_PASSWORD
    echo ""
else
    echo "Contrasena de MySQL tomada de DB_PASSWORD."
fi

# Aviso temprano si MySQL no esta escuchando (la API fallaria al arrancar)
if ! nc -z -G 2 localhost 3306 >/dev/null 2>&1; then
    echo "AVISO: no se pudo conectar a MySQL en localhost:3306. Verifique que el servidor este encendido."
fi

# ---------------------------------------------------------------- 2. Entorno de Python (solo la primera vez)
PYTHON="$SOAP/.venv/bin/python"
if [ ! -x "$PYTHON" ]; then
    if ! command -v python3.11 >/dev/null 2>&1; then
        echo "ERROR: no se encontro python3.11. Instalelo con: brew install python@3.11" >&2
        exit 1
    fi
    echo "Creando el entorno virtual de Python 3.11 en soap/.venv (solo la primera vez)..."
    python3.11 -m venv "$SOAP/.venv"
    "$PYTHON" -m pip install --disable-pip-version-check -q -r "$SOAP/requirements.txt"
fi

# ---------------------------------------------------------------- 3. Arranque de los servicios
# Las ventanas nuevas de Terminal no heredan las variables de este script. Las credenciales se pasan
# en un archivo temporal que solo puede leer el usuario actual (chmod 600); la ventana de la API lo
# lee y lo borra al instante, asi la contrasena nunca aparece en la linea de comandos.
CREDENCIALES="$(mktemp -t hotel_colibri)"
chmod 600 "$CREDENCIALES"
printf 'export DB_USERNAME=%q\nexport DB_PASSWORD=%q\n' "$DB_USERNAME" "$DB_PASSWORD" > "$CREDENCIALES"
# Respaldo: si la ventana de la API no llegara a abrirse, el archivo se borra de todos modos.
( sleep 120; rm -f "$CREDENCIALES" ) >/dev/null 2>&1 &

# Abre una ventana de Terminal con un titulo y ejecuta el comando dentro de ella.
abrir_ventana() {
    local titulo="$1" comando="$2" script
    script="printf '\\033]0;%s\\007' $(printf '%q' "$titulo"); $comando"
    # Escapa \ y " para meter el comando dentro de una cadena de AppleScript
    script="${script//\\/\\\\}"
    script="${script//\"/\\\"}"
    osascript -e "tell application \"Terminal\" to do script \"$script\"" >/dev/null
}

abrir_ventana "Hotel Colibri - Divisas :8001" "cd $(printf '%q' "$SOAP") && $(printf '%q' "$PYTHON") divisas_service.py"
abrir_ventana "Hotel Colibri - Pagos :8002" "cd $(printf '%q' "$SOAP") && $(printf '%q' "$PYTHON") pagos_service.py"
abrir_ventana "Hotel Colibri - API :8080" "source $(printf '%q' "$CREDENCIALES"); rm -f $(printf '%q' "$CREDENCIALES"); cd $(printf '%q' "$API") && sh ./mvnw spring-boot:run"
osascript -e 'tell application "Terminal" to activate' >/dev/null

echo ""
echo "Se abrieron tres ventanas: Divisas (8001), Pagos (8002) y API (8080)."
echo "  WSDL divisas : http://localhost:8001/?wsdl"
echo "  WSDL pagos   : http://localhost:8002/?wsdl"
echo "  Swagger UI   : http://localhost:8080/swagger-ui.html"
echo "Para detener un servicio, presione Ctrl+C en su ventana."
