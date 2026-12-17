# GX3 Bridge

Fork personal, sin fines comerciales, para usar Android Auto en un Geely GX3 Pro
(pantalla CarbitLink / EasyConnection) por Wi-Fi Direct.

El teléfono corre una sesión local de Android Auto y la envía al auto. Los toques
de la pantalla del auto vuelven a Android Auto.

## Privacidad

- La app no contacta ningún servidor: sin actualizaciones automáticas, sin analíticas, sin enlaces externos.
- Los únicos sockets son locales: `127.0.0.1:5277` (Android Auto) y la interfaz `p2p*` hacia el auto.
- `INTERNET` sigue en el manifest porque Android la exige para cualquier socket, también los locales.
- Los logs quedan en `/sdcard/Android/data/dev.jose.gx3bridge/files/logs/` y solo salen por `adb pull`.
- `allowBackup=false`.

## Compilar

Requiere JDK 17 y Android SDK (platform 34, build-tools 35).

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk ANDROID_HOME=$HOME/Android/Sdk ./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Logs

```bash
adb logcat
adb pull /sdcard/Android/data/dev.jose.gx3bridge/files/logs/
```

Protocolo: `docs/CarbitLink-Protocol.md`. Origen del certificado: `app/src/main/assets/aa/PROVENANCE.md`.

## Créditos y licencia

Basado en AA Bridge (alimorgaan) y CarAALink (JObersi10). GPL-3.0, ver `LICENSE`.
Android Auto es marca de Google LLC; este proyecto no está afiliado a Google ni a CarbitLink.
