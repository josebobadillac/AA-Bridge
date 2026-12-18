# Plan GX3 Bridge: app específica para el Geely GX3 Pro

Documento de trabajo. Estado a 2026-12-17. Cada afirmación dice de dónde sale.

## 1. Principio

La app es solo para un auto (Geely GX3 Pro) y un teléfono, por Wi-Fi Direct, sin fines comerciales y sin enviar datos fuera del teléfono. Todo lo que sobre de la versión genérica se quita, y lo que quede se ajusta a ese auto.

## 2. Qué es G-Auto y qué podemos usar de él

- G-Auto 1.9.0 es un fork de otra persona (`renato273`). Su repo `G-Auto-releases` es solo de descargas y la nota de la versión 1.4.1 dice que el código fuente sigue privado. No hay código que copiar.
- Su fork público `renato273/CarAALink` es una copia antigua del proyecto original y no tiene el garaje.
- El proyecto original `JObersi10/CarAALink` (GPL-3.0, público) sí tiene, y podemos reutilizar legalmente: `CarHomePresentation` (pantalla de inicio en el auto), `WeatherProvider`, `MediaListenerService` y `NowPlayingInfo` (reproductor), `CarFeatures` (GPS al auto), `HeadUnitServerAccessibilityService` (iniciar solo el servidor de Android Auto), espejo de pantalla del teléfono con `MediaProjection` y `OnboardingActivity`.
- Decompilar el APK de G-Auto sirve para ver cómo se comporta y qué muestra, no para copiar código: su fuente es privada y no hay base para reutilizarla. Lo que quiera de G-Auto lo reimplemento desde cero.
- La imagen del GX3 Pro que te gusta es un render PNG de 900×500 incluido en G-Auto (`drawable/car_gx3`). Para uso personal sirve. Si no quieres depender de ella, G-Auto permite subir una foto propia (7 toques sobre la foto del auto) y nosotros haremos lo mismo.

## 3. Todo lo que tiene G-Auto 1.9.0 (según sus notas de versión)

| Función | Detalle | ¿Lo traemos? |
|---|---|---|
| Dashboard en el auto | Reloj grande, fondo con foto del auto, tarjetas grandes. Reloj de reposo con fecha y batería | Sí, es la pantalla de inicio |
| Atajos a apps | Se configuran en el teléfono; abrir Maps u otras apps desde el auto. Necesita "Mostrar sobre otras apps" | Sí |
| Ahora suena | Tarjeta horizontal con carátula, título, artista, progreso, anterior/play/siguiente, volumen | Sí |
| Próximo giro | Icono y flecha de Maps o Waze, leídos de su notificación | Sí |
| Notificaciones y llamadas | Lista de pendientes en el auto, marcar leído, responder por voz, contestar y colgar, tarjeta de llamada | Sí, con cuidado de privacidad |
| Clima | Open-Meteo con ubicación aproximada (hace una llamada a internet) | Opcional, apagado por defecto |
| Batería baja | Aviso con 15% o menos sin cargar | Sí |
| "¿Dónde me estacioné?" | Guarda la posición al apagar y la muestra en el auto | Sí |
| Reanudar música | Al conectar el audio Bluetooth del auto, una vez | Sí |
| Mi carro (garaje) | Combustible, servicios, seguro, patente, RTV, licencia, llantas, recordatorios, respaldo | Sí, pero para un solo auto y sin multi-auto |
| Perfiles por auto | Resolución, orientación, llenado, acento, densidad | No, un solo perfil fijo |
| Permisos con semáforo | Notificaciones, superponer, batería, autostart | Sí |
| Glass real | Fondo desenfocado (Android 12+) | No, tu teléfono tiene Android 11 |
| WakeLock en la sesión | Menos tirones | Sí |
| Aviso de privacidad | Pantalla propia | Sí, adaptado a esta app |
| Auto-actualización desde GitHub | Llama a internet | No |

## 4. La pregunta del combustible

Respuesta corta: el protocolo del auto no lo da. Según las notas del proyecto original, "CarbitLink's own protocol gives us no real speed/gear/parking-brake data". Lo único que el auto manda al teléfono es la información del equipo (nombre, tipo de pantalla, bluetooth) y las pulsaciones táctiles y de teclas.

Lo que sí es posible, de más a menos fácil:

1. **Registro manual** (lo que hace G-Auto): cargas de gasolina con litros, precio y total; calcula km/l, costo por km y gasto mensual. Sin hardware. El dato es lo que tú escribes.
2. **Estimación del tanque sin hardware**: con las cargas registradas y la distancia recorrida medida por el GPS del teléfono, se estima el combustible restante y la autonomía. Es una estimación, con error que crece entre cargas. No se probó todavía.
3. **Lectura real por OBD-II**: un adaptador ELM327 con Bluetooth (compra aparte) permitiría leer velocidad, RPM, temperatura y voltaje, y el nivel de combustible si el GX3 Pro responde el PID `0x2F`. Muchos autos no lo responden. Antes de comprar nada hay que probar el auto con una app genérica de OBD. Todo quedaría local entre el adaptador y el teléfono.
4. **Que el auto lo mande**: no hay evidencia de que pueda. Hay que mirar el `CLIENT_INFO` real de tu GX3 Pro en la primera prueba, porque nunca se capturó uno de este modelo.

Velocidad: el teléfono ya la obtiene por GPS (`CarFeatures` se la devuelve al auto). Eso basta para mostrarla en la pantalla de inicio.

## 5. Qué más se puede hacer (ideas, ordenadas por valor)

- Botones del volante: el auto manda teclas por el canal Mirror (hoy solo se usan HOME y BACK). Falta ver los códigos reales con el sniffer y mapearlos (siguiente, pausa, voz).
- Iniciar solo el servidor de Android Auto tras reiniciar el teléfono, con el servicio de accesibilidad del proyecto original. Evita el toque manual de cada mañana.
- Espejo de pantalla del teléfono en el auto, con toques reenviados.
- Enviar GPS y velocidad reales a Android Auto, no solo el modo noche.
- Llamadas por el Bluetooth del auto con la dirección que trae `CLIENT_INFO` (hipótesis, sin probar).
- Fondo propio, acento de color, reloj de reposo con fecha y batería.
- Recordatorios del auto: seguro, patente, revisión, llantas, servicio por fecha o km, con alarma en el teléfono.
- Estadísticas del viaje por GPS: distancia, tiempo, velocidad promedio.

## 6. Qué se quita para quedar solo con el GX3 Pro

- QDLink (`QdTransport`), porque el GX3 Pro usa CarbitLink.
- Soporte de varios autos y perfiles por auto.
- Cable USB y ADB-sobre-AOA (`AdbTransport`, filtros de accesorio, receptor de conexión USB). Decidido: se quita el cable, sin plan B.
- Textos y traducciones que no uso (árabe, francés, filipino...).
- El nombre genérico "AA Bridge" y los créditos en pantalla, dejando la atribución GPL en el README y en Acerca de.

## 7. Fases

**Fase 0 (hecha).** Fork limpio sin salidas a internet, build funcionando, tests en verde, modo simulador en la PC con video, toque y logs.

**Fase 1: primera prueba real y datos del auto.** Una salida al auto con el sniffer activado para guardar: el `CLIENT_INFO` completo, el `CONFIG_CAPTURE` real (tamaño de pantalla), los códigos de las teclas del volante y cualquier mensaje PXC desconocido. Con eso fijamos la resolución del GX3 Pro y confirmamos si el auto da datos extra.

**Fase 2: diseño de la pantalla de inicio** (la que vamos a diseñar juntos). Se prototipa en el simulador.

**Fase 3: datos del teléfono en la pantalla.** Ahora suena, próximo giro, notificaciones, batería, estacionamiento.

**Fase 4: Mi carro.** Garaje con combustible, servicios y recordatorios, y su resumen en la pantalla de inicio.

**Fase 5: opcionales.** OBD-II, clima, espejo de pantalla, inicio automático del servidor, botones del volante.

**Fase 6: limpieza para un solo auto.** Quitar QDLink, multi-auto y lo que sobre.

## 8. Decisiones tomadas (2026-12-17)

1. **Cable USB: se quita ya.** Solo Wi-Fi Direct. Se eliminan `AdbTransport`, el filtro de accesorio USB y el receptor de conexión por cable. Riesgo aceptado: sin plan B si el inalámbrico falla.
2. **En la pantalla del auto:** Ahora suena, próximo giro, notificaciones y llamadas, batería baja y "¿dónde me estacioné?". Requiere acceso a las notificaciones del teléfono; todo se queda local.
3. **Combustible: solo mirar qué manda el auto.** En la primera salida se guarda el `CLIENT_INFO` real del GX3 Pro. No se construye registro, estimación ni OBD-II todavía; se decide con lo que aparezca.
4. **Extras incluidos:** garaje (Mi carro), inicio automático del servidor de Android Auto, botones del volante y clima.
5. **Clima: ubicación aproximada, como G-Auto.** Es la única llamada a internet de la app: envía la posición redondeada (unos 1 km) a `api.open-meteo.com`. Se deja con interruptor en ajustes para apagarlo. Esta decisión relaja la regla de que ningún dato sale del teléfono, y queda anotada a propósito.
6. **Imagen del auto:** render del GX3 Pro de G-Auto por defecto, foto propia opcional, y cambiable desde ajustes.

## 8b. Decisiones que siguen abiertas

- Diseño de la pantalla de inicio: distribución, tamaños, colores y qué tarjetas van arriba.
- Qué hacen las tarjetas al tocarlas (abrir Android Auto, abrir Maps, panel de música).
- Alcance exacto del garaje: qué campos y recordatorios entran primero.

## 9. Límites a tener presentes

- La pantalla del auto se dibuja como video H.264: todo lo que pongamos pasa por el encoder. Una pantalla de inicio estática gasta muy poco ancho de banda.
- El teléfono es un Android 11 (Realme RMX2103): no hay desenfoque real de fondo.
- Android Auto en modo desarrollador no es oficial y una actualización de Google puede romperlo.
- El servidor de Android Auto se apaga al reiniciar el teléfono.
