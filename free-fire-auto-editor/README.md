# Free Fire Auto Editor

Aplicación Android para importar partidas, sugerir momentos con destellos rojos, ajustar manualmente el clip y exportarlo en vertical con controles de brillo, contraste y color.

## Compilar APK
El workflow de GitHub Actions **Build Android APK** compila una APK debug y la publica como artefacto descargable durante 14 días.

- Ir a Actions.
- Ejecutar **Build Android APK** con Run workflow, o esperar al workflow tras un cambio en esta carpeta.
- Abrir la ejecución completada y descargar el artefacto `free-fire-auto-editor-debug-apk`.
- Dentro está `app-debug.apk`, instalable en Android.

La detección roja es orientativa y requiere revisión manual. El original no se modifica.
