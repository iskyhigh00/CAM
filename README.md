# Cámara (reemplazo de V380 Pro)

App Android para ver una cámara IP por RTSP/ONVIF, sin la nube de V380.

- Video en vivo y audio (libVLC), vertical y horizontal.
- Foto y grabación a la galería.
- Búsqueda de cámaras en la red local (ONVIF + puerto 554).
- Movimiento PTZ por ONVIF (si la cámara lo soporta).

## Importante
- Muchas cámaras V380 solo hablan su protocolo propietario. Funciona solo si la tuya expone RTSP/ONVIF
  (en V380 Pro: ajustes de la cámara → activar ONVIF/RTSP; usuario `admin` y la contraseña del dispositivo).
- Acceso remoto: no hay P2P. Usa una VPN (Tailscale/WireGuard) hacia tu casa, o abre/redirige el puerto 554 con DDNS (menos seguro).
- No incluye audio bidireccional (hablar a la cámara).

## Compilar
GitHub Actions genera el APK firmado (artefacto `cam-apk`). Local: Android Studio o `gradle assembleRelease`.
