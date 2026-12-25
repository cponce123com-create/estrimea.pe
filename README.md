# Estrimea

App para Android 8 o superior, en Kotlin, que acompaña un live de TikTok: lee los comentarios en voz alta, agradece los regalos y cuenta cómo va la transmisión.

## Qué hace

- Lee el chat de cualquier persona que esté en vivo, solo con su nombre de usuario y sin contraseña.
- Usa 24 voces naturales que se generan en el celular, sin internet ni límite. Cada persona conserva la suya.
- En las respuestas con arroba dice quién le responde a quién.
- Dice los regalos en español y permite ponerles un audio recortado en la app, uno por uno o por precio.
- Da informes cada cierto tiempo: público, seguidores, compartidos, taps, comentarios y regalos.
- Muestra una burbuja encima de otras apps.
- Exporta y recupera el perfil, con ajustes y audios.
- Pide un PIN semanal a quien recién la instala, si se configura el servidor.

## Carpetas

| Carpeta | Contenido |
| --- | --- |
| `app/` | La app |
| `servidor/` | El candado con PIN y el panel de administración |
| `herramientas/` | Descarga del motor y del modelo de voz |

## Compilar la app

Cada cambio ejecuta "Compilar APK" en la pestaña **Actions**. Al terminar, el archivo queda en **Artifacts**.

Para que el APK se pueda instalar encima del anterior, hay que firmarlo siempre con la misma llave. No está en el repositorio: guárdala como secreto con el nombre `LLAVE_FIRMA` en **Settings > Secrets and variables > Actions**, convertida a base64.

Con cada versión nueva, sube de uno en uno `versionCode` en `app/build.gradle.kts` y `NUMERO` en `Informe.kt`.

## Poner en marcha el candado

1. En Neon, crea un proyecto y copia su dirección de conexión.
2. En Render, elige **New > Blueprint** y este repositorio. Render lee `render.yaml`.
3. Cuando lo pida, pega la dirección de Neon en `DATABASE_URL` y escribe una clave de al menos 10 caracteres en `ADMIN_CLAVE`. Esa clave abre tu panel.
4. Abre la dirección que te da Render y entra. Completa tu usuario de TikTok y el enlace de tu equipo.
5. Escribe esa dirección en `app/src/main/res/values/servidor.xml` y vuelve a compilar. Si se deja vacía, la app abre sin PIN.

El PIN cambia los lunes a medianoche de Lima. Quien ya entró no lo necesita más, ni siquiera al actualizar. Si desinstala la app, sí.

TikTok no permite comprobar si alguien siguió una cuenta: el panel muestra quién tocó el botón **Seguir**.

`npm test` dentro de `servidor/` prueba todo el recorrido. Necesita una base de datos vacía en `DATABASE_URL`.

## Archivos de la app

Están en `app/src/main/java/pe/botonera/live/chat/`.

| Archivo | Para qué sirve |
| --- | --- |
| `TikTokLive.kt` | Busca el live, se conecta y recibe lo que pasa |
| `Socket.kt`, `Proto.kt` | Conexión y formato de los mensajes |
| `Filtro.kt`, `Respuestas.kt` | Qué se lee, cómo se limpia y quién le responde a quién |
| `Regalos.kt`, `Imagenes.kt`, `PanelRegalos.kt` | Lista de regalos |
| `Sonidos.kt`, `SonidoActivity.kt`, `OndaView.kt` | Audios de los regalos y su editor |
| `Estadisticas.kt`, `Resumidor.kt` | Datos del live e informes |
| `Lector.kt`, `VozNatural.kt`, `VozSistema.kt`, `Parlante.kt` | Cola de lectura, voces y reproducción |
| `Perfil.kt` | Exportar y recuperar |
| `Puerta.kt`, `PuertaActivity.kt` | Candado con PIN |
| `Motor.kt`, `Ajustes.kt` | Une todo y recuerda los ajustes |
| `ServicioFlotante.kt`, `Fotos.kt` | Burbuja, panel, notificación y fotos de perfil |
| `MainActivity.kt`, `Tema.kt` | Pantallas |
| `Informe.kt` | Informe de errores |

`com/k2fsa/sherpa/onnx/Tts.kt` pertenece al motor de voz. No cambies su nombre ni sus campos: el motor los busca así.

## Conexión con TikTok

No es oficial y puede dejar de funcionar si TikTok cambia algo. La firma que exige TikTok la da Euler Stream (`api.eulerstream.com`), que recibe el número de sala del live. La llave es opcional y sube el límite de conexiones.

## Licencias de terceros

- Voces: Supertonic 3, de Supertone Inc., con licencia OpenRAIL-M. `voces.bin` incluye las 10 voces del modelo y 14 mezclas hechas con `herramientas/mezclar_voces.py`. Quien reciba la app debe respetar las restricciones de uso de esa licencia: https://huggingface.co/Supertone/supertonic-3
- Motor: sherpa-onnx (Apache 2.0) y ONNX Runtime (MIT), compilados para Android por el paquete `@siteed/sherpa-onnx.rn` (MIT).
