# Hotel Colibrí: sistema de reservas con servicios SOAP y una API REST

Proyecto final de la materia **Arquitectura Orientada a Servicios**. Una API REST (Spring Boot)
gestiona habitaciones, huéspedes y reservas, y actúa como fachada sobre dos servicios SOAP
(Python) que ya tenía el hotel: el de divisas y el de pagos y facturación.

```
Cliente (Postman / Swagger UI)
      │  HTTP + JSON-LD (schema.org)
      ▼
API REST del hotel  :8080   Java 21 · Spring Boot · MySQL
      │  SOAP 1.1 + XML (clientes generados con wsimport a partir de los WSDL)
      ├──► Servicio de divisas  :8001   soap/divisas_service.py
      └──► Servicio de pagos    :8002   soap/pagos_service.py
```

## Integrantes

- Angel De Granda
- Sergio Alvarado
- Fernanda León

## Estructura del repositorio

```
├── soap/                     servicios SOAP en Python
│   ├── divisas_service.py
│   ├── pagos_service.py
│   ├── requirements.txt
│   └── ejemplos/             un sobre SOAP por caso, incluidos los Faults
├── api-rest/                 proyecto Spring Boot
│   └── src/main/resources/wsdl/   divisas.wsdl y pagos.wsdl
├── docs/
│   └── hotel-colibri.postman_collection.json
├── .env.example              plantilla de credenciales de MySQL
└── README.md
```

## Requisitos

| Herramienta | Versión | Para qué |
|---|---|---|
| Java (JDK) | 21 o posterior | API REST |
| Maven | incluido (Maven Wrapper `mvnw`) | compilar y ejecutar la API |
| MySQL | 8 o posterior | base de datos de la API |
| Python | **3.11** | servicios SOAP (spyne 2.14 no funciona con Python 3.12 o posterior) |
| spyne y lxml | según `soap/requirements.txt` | servicios SOAP |
| Postman | cualquiera reciente | pruebas |

## Base de datos

1. Tener MySQL en marcha en `localhost:3306`.
2. Copiar `.env.example` como `.env` en la raíz del proyecto y poner el usuario y la contraseña
   de MySQL:
   ```
   DB_USERNAME=root
   DB_PASSWORD=tu_contrasena
   ```
   El `.env` está en el `.gitignore`: las credenciales nunca se suben al repositorio.
3. No hay que crear nada más. La base `hotel_colibri` se crea sola al arrancar la API
   (`createDatabaseIfNotExist=true`), las tablas las genera JPA y al arrancar se cargan las
   habitaciones 101 (SENCILLA), 102 (DOBLE) y 201 (SUITE) y la huésped Ana Torres.

## Cómo arrancar los tres servicios

Cada servicio va en su propia terminal. Primero los SOAP y después la API.

### 1. Servicios SOAP

La primera vez, crear el entorno virtual e instalar las dependencias:

```powershell
cd soap
py -3.11 -m venv .venv
.venv\Scripts\python.exe -m pip install -r requirements.txt
```

Después, cada servicio en su terminal:

```powershell
cd soap
.venv\Scripts\python.exe divisas_service.py   # http://localhost:8001/?wsdl
```

```powershell
cd soap
.venv\Scripts\python.exe pagos_service.py     # http://localhost:8002/?wsdl
```

> **Nota:** si el servicio arrancó bien, la terminal se queda sin regresar al prompt y muestra
> `Servicio Divisas escuchando en http://127.0.0.1:8001` (o `Servicio Pagos ... 8002`). Esa
> terminal no se cierra ni se usa para otra cosa mientras se hacen las pruebas. Para comprobar
> que están arriba, abrir `http://localhost:8001/?wsdl` y `http://localhost:8002/?wsdl` en el
> navegador: cada uno debe mostrar un XML. Si la API responde
> `503 El servicio de divisas no está disponible`, es que el servicio de divisas no está
> corriendo.

Más detalles en [soap/README.md](soap/README.md).

### 2. API REST

**Desde VS Code:** *Run and Debug → Spring Boot-ApiRestApplication<api-rest>*. Esta
configuración (`.vscode/launch.json`) lee las credenciales del `.env`.

**Desde la terminal (PowerShell):**

```powershell
cd api-rest
$env:DB_USERNAME="root"; $env:DB_PASSWORD="tu_contrasena"
.\mvnw.cmd spring-boot:run
```

La API queda en `http://localhost:8080`. Al compilar, Maven genera los clientes SOAP con
wsimport a partir de los WSDL de `api-rest/src/main/resources/wsdl/`.

## Cómo probar

- **Swagger UI (OpenAPI):** `http://localhost:8080/swagger-ui.html`. La especificación en JSON
  está en `http://localhost:8080/v3/api-docs`.
- **Postman:** importar `docs/hotel-colibri.postman_collection.json` con *File → Import*. La
  carpeta *Casos de prueba* tiene los 18 casos de la sección 8 en orden, cada uno con sus pruebas
  automáticas y su respuesta guardada como ejemplo. Para que los resultados coincidan con los
  ejemplos:
  - empezar sin reservas en la base;
  - arrancar el servicio de pagos justo antes, porque guarda los pagos en memoria;
  - antes del caso 18, detener el servicio de divisas.
- **Servicios SOAP directamente:** en `soap/ejemplos/` hay un sobre por operación y por Fault. Se
  envían por `POST` a `http://localhost:8001/` o `http://localhost:8002/` con la cabecera
  `Content-Type: text/xml; charset=utf-8`. Los de pagos se ejecutan en orden, con el servicio
  recién arrancado.

### Recursos de la API

| Capacidad | Método y URI |
|---|---|
| Habitaciones | `POST` / `GET /api/v1/habitaciones` (`?activa=`) · `GET` / `PUT` / `DELETE /api/v1/habitaciones/{id}` (`DELETE` desactiva) |
| Habitaciones disponibles | `GET /api/v1/habitaciones/disponibles?entrada=&salida=&huespedes=` |
| Huéspedes | `POST` / `GET /api/v1/huespedes` · `GET` / `PUT /api/v1/huespedes/{id}` |
| Reservas | `POST` / `GET /api/v1/reservas` (`?estado=&huespedId=`) · `GET /api/v1/reservas/{id}` |
| Monedas | `GET /api/v1/divisas` |
| Cotización | `GET /api/v1/reservas/{id}/cotizacion?moneda=USD` |
| Pagar | `POST /api/v1/reservas/{id}/pago` · `{"moneda":"USD","tokenTarjeta":"tok_aprobada"}` |
| Facturar | `POST /api/v1/reservas/{id}/factura` · `{"rfc":"XAXX010101000","razonSocial":"Público en general"}` |
| Cancelar | `POST /api/v1/reservas/{id}/cancelacion` |
| Registrar llegada | `POST /api/v1/reservas/{id}/llegada` |
| Registrar salida | `POST /api/v1/reservas/{id}/salida` |

Los errores se responden con ProblemDetail (RFC 9457), sin trazas internas.

## Uso de inteligencia artificial

Durante el desarrollo de este proyecto usamos herramientas de IA generativa como apoyo. Todo el código generado fue revisado, probado y ajustado por el equipo, y cada integrante puede explicar y modificar cualquier parte del proyecto.

| Herramienta | Para qué se usó |
|---|---|
| **Claude Code** (Anthropic) | Generar el código a partir de esas instrucciones: servicios SOAP en Python con spyne (`soap/`), entidades JPA, repositorios, servicios, controladores, manejo de errores con ProblemDetail, cliente SOAP con wsimport y la colección de Postman. |
| **Claude Code** (Anthropic) | En la etapa final: ejecutar los 18 casos de prueba de punta a punta, completar la colección de Postman con los casos del ciclo de vida y sus respuestas de ejemplo, y redactar este README. |
