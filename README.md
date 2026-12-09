# Mi Cobranza — App Android de Control de Boletas y Clientes

Aplicación Android construida con **Kotlin**, **Jetpack Compose**, **Firebase Firestore** y **Firebase AI Logic (Gemini Vision)**, diseñada especialmente para ser **muy fácil de usar por adultos mayores** con botones grandes, tipografía clara y alto contraste.

## Funcionalidades Principales

1. **Escaneo de boletas por fotografía (IA)**
   - Permite sacar una foto con la cámara o elegir una imagen guardada (usando Android Photo Picker sin permisos invasivos de almacenamiento).
   - Extrae automáticamente nombre del cliente, importe, número de boleta, dirección, zona y fecha de vencimiento.
   - Incluye carga manual rápida para editar o cargar sin fotografía.

2. **Cálculo automático del 18% y diferencia a rendir**
   - **Total cobrado (100%)**: Suma exacta de todas las boletas marcadas como *Cobrada* en el mes seleccionado.
   - **Mi ganancia (18%)**: Cálculo automático de la comisión del 18%.
   - **Diferencia a rendir (82%)**: Diferencia exacta a entregar a la empresa (`Total - 18%`).
   - Muestra por separado el monto de las boletas marcadas *Para devolver*.

3. **Control de boletas recibidas de la empresa**
   - Permite registrar cuántas boletas entregó la empresa en el mes.
   - Verifica en tiempo real: **Recibidas**, **Cobradas**, **Para devolver** y **Faltan controlar** (o sobrantes), con un aviso visual claro cuando el mes está cuadrado.

4. **Base de datos mensual de clientes**
   - Cada boleta escaneada o cargada crea o actualiza automáticamente al cliente en Firestore.
   - Organiza los clientes por **orden de visita (ruta)**, **zona/barrio**, **pendientes del mes** o **orden alfabético**, indicando si ya fueron cobrados en el mes actual.
   - Permite cargar una nueva boleta directamente desde la ficha del cliente para acelerar las cobranzas de los meses siguientes.

## Arquitectura del Proyecto

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Punto de entrada, App Check y control de sesión
├── auth/
│   └── GoogleAuthHelper.kt          # Inicio de sesión con Google (Credential Manager)
├── data/
│   ├── Models.kt                    # Modelos Firestore y motor de cálculo del 18%
│   ├── CollectionRepository.kt      # Acceso reactivo a Firestore por usuario
│   └── ReceiptScannerService.kt     # Lectura multimodal de boletas con Firebase AI Logic
├── firebase/
│   ├── AppCheckHelper.kt            # Configuración segura de Firebase App Check
│   └── FirestoreErrorHandler.kt     # Registro estructurado de errores de Firestore
├── viewmodel/
│   └── CollectionViewModel.kt       # Estado reactivo mensual y gestión de acciones
└── ui/
    ├── theme/                       # Paleta de alto contraste y fuentes Outfit + Lexend
    └── screens/                     # Resumen, Boletas, Clientes, Escáner y Navegación adaptativa
```

## Estructura de Base de Datos (Firestore)

Todos los datos se guardan de forma privada por usuario autenticado:
- `/users/{userId}/months/{YYYY-MM}` — Cantidad de boletas recibidas y porcentaje de comisión del mes.
- `/users/{userId}/receipts/{receiptId}` — Boletas fotografiadas o cargadas manualmente.
- `/users/{userId}/clients/{clientId}` — Directorio organizado de clientes con orden de visita, zona e historial.

## Seguridad y Pruebas de Reglas

Las reglas de seguridad (`firestore.rules`) aplican aislamiento estricto por usuario y validación de esquema. Se validan localmente con el emulador de Firestore ejecutando:

```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

## Historial de Progreso

Consultá [`CHANGELOG.md`](./CHANGELOG.md) para llevar el seguimiento detallado de cada avance subido a GitHub.
