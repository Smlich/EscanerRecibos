# Registro de Progreso (CHANGELOG)

Todos los cambios relevantes de **Mi Cobranza** se documentan en este archivo para mantener un historial claro en GitHub.

## [1.0.0] - 2026-12-08

### Agregado
- **Identidad y diseño accesible**: Paleta de alto contraste (verde esmeralda, ámbar cálido y crema), fuentes `Outfit` y `Lexend` instaladas localmente, e ícono adaptativo personalizado.
- **Autenticación y respaldo en la nube**: Inicio de sesión con Google mediante Jetpack Credential Manager y sincronización privada por usuario en Cloud Firestore.
- **Escaneo de boletas con IA**: Captura de fotos con cámara (`FileProvider`) y galería (`Photo Picker`) procesadas con Firebase AI Logic (`gemini-4-hydrogen` con respaldo automático a `gemini-3.5-flash-lite`) para extraer cliente, importe, número de boleta, dirección y zona.
- **Calculadora mensual del 18%**: Resumen grande y claro con *Total cobrado (100%)*, *Mi ganancia (18%)* y *Diferencia a rendir (82%)*.
- **Control de boletas recibidas**: Registro de la cantidad de recibos entregados por la empresa cada mes con verificación automática de *Cobradas*, *Para devolver* y *Faltantes*.
- **Base de datos de clientes**: Creación y actualización automática de clientes al cargar boletas, con orden de visita, búsqueda, filtros por zona/pendientes y carga rápida para meses futuros.
- **Seguridad verificada**: Reglas zero-trust en `firestore.rules` y suite de pruebas automatizadas en `firestore.test.js`.
