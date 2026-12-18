# Pantalla de inicio del GX3 Bridge: diseño

Fecha: 2026-12-17. Estado: borrador para aprobación. Mockups de las opciones: artifact "GX3 Bridge: opciones de pantalla de inicio".

## Intención

La pantalla de la unidad del GX3 Pro hoy abre Android Auto directamente y solo muestra pantallas de estado. El dueño quiere una pantalla de inicio propia, con su auto como protagonista, que muestre lo útil del teléfono y que permita reproducir YouTube y otras apps cuando el auto esté estacionado. Es una app personal, sin fines comerciales, para un solo auto (Geely GX3 Pro) y un solo teléfono (Realme RMX2103, Android 11), conectados por Wi-Fi Direct.

## Metas

- Pantalla de inicio "dos modos" (opción E del artifact): conduciendo y estacionado.
- Conduciendo: velocidad (GPS del teléfono), próximo giro, "Ahora suena", clima, batería, notificaciones y llamadas, garaje, "¿dónde me estacioné?" y un acceso grande a Android Auto.
- Estacionado: atajos a apps y videos locales; después YouTube y apps del teléfono dentro de la pantalla.
- El auto del GX3 Pro aparece en la pantalla: render de G-Auto por defecto, foto propia opcional, cambiable desde ajustes.
- Se construye por etapas; cada etapa deja algo usable.

## No metas

- Netflix, Disney+, Max y Crunchyroll. Se ven en negro por protección de Android. No se promete nada hasta probarlo.
- Datos reales del auto (combustible, marcha, freno de mano): el protocolo no los trae.
- Soporte de otros autos o de QDLink.
- Distribución a terceros.

## Anti-metas

- Distraer al conductor: nada de video en marcha, texto grande, pocas tarjetas.
- Enviar datos del teléfono fuera de él. La única llamada de red es el clima (decisión del dueño, con interruptor).

## Restricciones

- La pantalla del auto es un flujo H.264 de una pantalla virtual del teléfono. El tamaño real del GX3 Pro no se conoce aún; se mide en la primera prueba y el diseño debe adaptarse (referencia: 1760×720 y 1920×720).
- La velocidad viene del GPS del teléfono, no del auto.
- Abrir otras apps (YouTube) en una pantalla propia exige un ayudante con permisos de shell, arrancado con Depuración inalámbrica. En el Realme, `WRITE_SECURE_SETTINGS` no se concede por adb inalámbrico, así que la viabilidad en este teléfono no está probada.
- Android Auto en modo desarrollador es no oficial y puede romperse con una actualización de Google.
- Código reutilizable: el proyecto original y DriveDeck son GPL-3.0; se reutiliza con atribución. G-Auto es código cerrado: solo referencia de comportamiento.
- El simulador de la PC (`tools/car-sim/car_sim.py`) es la forma de probar el diseño en casa.

## Enfoques considerados

1. **Solo tarjetas, sin ayudante (opciones A y C).** Barato y seguro. No reproduce YouTube.
2. **Todo con ayudante desde el inicio (B y D).** Cubre video, pero depende de un permiso que no sabemos si el teléfono concede, y es lo más caro.
3. **Dos modos por etapas (E).** Primero lo que no depende del ayudante; el video entra solo si la prueba lo justifica. Elegido por el dueño, que marcó A, C, E y B/D y pidió probar antes de decidir el ayudante.

## Diseño elegido: E por etapas

**Etapa 1, modo conduciendo, sin ayudante.**
Pantalla dibujada por la propia app sobre su pantalla virtual (se parte de `CarHomePresentation`). Contenido: reloj, velocidad, próximo giro (leído de la notificación de Maps o Waze), "Ahora suena" con controles, clima, batería, contador de notificaciones, acceso al garaje y el botón de Android Auto. El auto de A aparece en el fondo o como cabecera. Los toques del auto ya llegan como `SCREEN_EVENT`.
Datos: acceso a notificaciones del teléfono (música, giro, mensajes, llamadas), GPS (velocidad, estacionamiento), batería, clima con ubicación aproximada.

**Etapa 2, modo estacionado, sin ayudante.**
Se activa con velocidad cero durante unos segundos. Atajos grandes a apps y un reproductor de videos locales. Con velocidad sobre un umbral vuelve solo a conducir. Nota: el protocolo no entrega freno de mano, así que "estacionado" significa solo velocidad GPS cercana a cero.

**Etapa 3, apps y video, con ayudante.**
Se hace solo si antes se confirma en el auto, o por cable en casa, que el ayudante funciona en este teléfono y que YouTube se ve. Si funciona: riel de apps (B) y pantalla de cine (D), reutilizando el ayudante de DriveDeck. Si no funciona, el modo estacionado se queda con atajos y videos locales.

## Parte del diseño que decidió el dueño

- Cable USB eliminado; solo Wi-Fi Direct.
- Lista de datos en pantalla, clima con ubicación aproximada, imagen del auto y extras, según el plan del repo (`docs/PLAN-GX3.md`, sección 8).
- Probar en casa antes de aceptar el ayudante. Intentado: adb inalámbrico no concede el permiso; sin cable no se pudo probar.

## Decisiones mías (para revisar)

- Umbral y retardo del cambio de modo: por definir en el plan (propuesta: parado más de 5 segundos entra a estacionado; más de 8 km/h sale).
- Un solo diseño visual, sin temas, hasta que la etapa 1 funcione.
- Idioma de la interfaz: español.

## Queda para quien construya

- Medir el tamaño real de la pantalla del GX3 Pro en la primera prueba y ajustar la distribución.
- Cómo se activan los permisos (notificaciones, ubicación) desde el asistente inicial.
- Pruebas: el simulador cubre la renderización y el toque; la velocidad GPS y las notificaciones se simulan con datos falsos.
- Orden detallado de tareas: lo define el plan que sigue a este documento.
