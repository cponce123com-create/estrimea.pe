# Estrimea

App para Android 8 o superior, en Kotlin, que acompaña un live de TikTok: lee los comentarios en voz alta, agradece los regalos y cuenta cómo va la transmisión.

## Qué hace

- Lee el chat de cualquier persona que esté en vivo, solo con su nombre de usuario y sin contraseña.
- Usa 24 voces naturales que se generan en el celular, sin internet ni límite, con pronunciación latina. Cada persona conserva la suya.
- Reconoce el ánimo de cada comentario y lo expresa: alegre, emocionada, triste, cariñosa, seria, molesta o con risa.
- Si quieres, usa voces de Perú, México, Colombia y otros países por internet, con tu propia llave gratuita de Azure Speech.
- En las respuestas con arroba dice quién le responde a quién.
- Dice los regalos en español y permite ponerles un audio recortado en la app, uno por uno o por precio.
- Tiene seis tipos de live que se cambian con un botón: Clásico, Batallas, Podio, Chupi Stream, Venta y En la calle. Cada uno trae sus cronómetros, juegos y audios.
- Contesta en voz alta las preguntas de siempre (de dónde eres, cuánto cuesta, si haces envíos) con lo que tú escribas.
- Hace sorteos, ruleta, retos por regalo, turnos, pedidos musicales y anota quién apartó cada producto.
- Muestra el resumen del live con las monedas solo en tu pantalla. En voz alta no las dice, salvo que lo actives.
- Narra las batallas: marcador, tiempo, quién más aporta, retos, tarjetas y resultado. Los potenciadores llevan el nombre que tú elijas. El público puede predecir quién gana y votar un castigo.
- Hace trivia y votaciones que se responden en el chat, y celebra metas de público, seguidores y taps.
- Salta los comentarios con insultos, también si vienen con letras cambiadas o separadas.
- Da informes cada cierto tiempo: público, seguidores, compartidos, taps, comentarios y regalos.
- Muestra una burbuja encima de otras apps. Arrastrarla arriba cierra todo; abajo, la oculta.
- Se calla durante las llamadas y retoma la lectura si el celular la cierra.
- Exporta y recupera el perfil, con ajustes y audios.
- Pide un PIN semanal a quien recién la instala, si se configura el servidor.

## Carpetas

| Carpeta | Contenido |
| --- | --- |
| `app/` | La app |
| `servidor/` | El candado con PIN y el panel de administración |
| `herramientas/` | Descarga de las voces, firma y prueba en un celular virtual |

## Compilar la app

Cada cambio ejecuta "Compilar APK" en la pestaña **Actions**. Al terminar, el archivo queda en **Artifacts**.

Android solo deja instalar una versión encima de otra si las dos llevan la misma firma. La llave no está en el repositorio: vive en `Estrimea-firma.zip`, que hay que guardar en un lugar privado y con copia. Sin ella no se puede actualizar la app.

Para que Actions entregue el APK ya firmado, crea en **Settings > Secrets and variables > Actions** un secreto llamado `FIRMA` y pega el contenido de `FIRMA.txt`, que viene en ese zip. Hazlo solo con el repositorio en privado. `herramientas/firmar.sh` firma un APK a mano.

Con cada versión nueva, sube de uno en uno `versionCode` en `app/build.gradle.kts` y `NUMERO` en `Informe.kt`.

## Audios de fábrica

La app puede traer audios para los regalos. Cada persona puede cambiarlos, quitarlos o apagarlos todos.

1. En la app, pon los audios en la pestaña **Regalos** y toca **Exportar mis audios**.
2. Ejecuta `python3 herramientas/poner_audios.py "Audios Estrimea AAAA-MM-DD.zip"`. Los deja en `app/src/main/assets/regalos/`.
3. Ejecuta `python3 herramientas/poner_audios.py --parejo` para que todos suenen igual de fuerte.
4. Sube la versión y compila.

## Audios por tipo de live

En la pestaña **Regalos** se elige para qué tipo de live es cada audio. Se guardan con el número del regalo más un salto (`Sonidos.clave`), así viajan en el perfil y también pueden venir de fábrica.

## Trivia

Las preguntas están en `app/src/main/assets/trivia.txt`, una por línea: la pregunta, un signo igual y las respuestas válidas separadas por comas.

## Poner en marcha el candado

1. En Neon, crea un proyecto y copia su dirección de conexión.
2. En Render, elige **New > Blueprint** y este repositorio. Render lee `render.yaml`.
3. Cuando lo pida, pega la dirección de Neon en `DATABASE_URL` y escribe una clave de al menos 10 caracteres en `ADMIN_CLAVE`. Esa clave abre tu panel.
4. Abre la dirección que te da Render y entra. Completa tu usuario de TikTok y el enlace de tu equipo.
5. Escribe esa dirección en `app/src/main/res/values/servidor.xml` y vuelve a compilar. Si se deja vacía, la app abre sin PIN.

El PIN cambia los lunes a medianoche de Lima. Quien ya entró no lo necesita más, ni siquiera al actualizar. Si desinstala la app, sí.

TikTok no permite comprobar si alguien siguió una cuenta: el panel muestra quién tocó el botón **Seguir**.

El aviso de privacidad está en `/privacidad` y también dentro de la app. Si cambia uno, cambia el otro.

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
| `Batalla.kt`, `Registro.kt` | Narrador de batallas y registro de lo que envía TikTok durante cada una |
| `Juegos.kt`, `PantallaJuegos.kt` | Trivia, votación y metas |
| `TipoLive.kt` | Tipos de live, cronómetros, brindis, sorteo, ruleta, turnos y apartados |
| `Contesta.kt` | Respuestas automáticas |
| `Estadisticas.kt`, `Resumidor.kt` | Datos del live e informes |
| `Emocion.kt` | Ánimo de cada comentario, pronunciación latina y números en palabras |
| `VozNube.kt` | Voces latinas de Azure Speech |
| `Potenciadores.kt` | Nombres de los potenciadores de las batallas |
| `Lector.kt`, `VozNatural.kt`, `VozSistema.kt`, `Parlante.kt` | Cola de lectura, voces y reproducción |
| `Perfil.kt` | Exportar y recuperar |
| `Puerta.kt`, `PuertaActivity.kt` | Candado con PIN |
| `Motor.kt`, `Ajustes.kt` | Une todo y recuerda los ajustes |
| `ServicioFlotante.kt`, `Fotos.kt` | Burbuja, panel, notificación y fotos de perfil |
| `MainActivity.kt`, `Tema.kt` | Pantallas |
| `Cuidado.kt` | Guía de batería por marca y aviso de privacidad |
| `Informe.kt` | Informe de errores |

`com/k2fsa/sherpa/onnx/Tts.kt` pertenece al motor de voz. No cambies su nombre ni sus campos: el motor los busca así.

## Voces por internet

Cada persona pone su propia llave de Azure Speech en la pestaña **Voces**. El plan Free F0 da 500 000 letras al mes y 20 frases por minuto. La llave se guarda solo en ese celular, no va en el perfil exportado y nunca debe subirse a este repositorio. Si Azure falla o se acaba el cupo, leen las voces del celular.

## Nombres de los potenciadores

Se cambian en la app (**Juegos > Potenciadores**) o, para todos, en el panel del servidor. El nombre que alguien pone en su celular vale más que el del panel.

## Conexión con TikTok

No es oficial y puede dejar de funcionar si TikTok cambia algo. La firma que exige TikTok la da Euler Stream (`api.eulerstream.com`), que recibe el número de sala del live. La llave es opcional y sube el límite de conexiones.

## Licencias de terceros

- Voces: Supertonic 3, de Supertone Inc., con licencia OpenRAIL-M. `voces.bin` incluye las 10 voces del modelo y 14 mezclas hechas con `herramientas/mezclar_voces.py`. Quien reciba la app debe respetar las restricciones de uso de esa licencia: https://huggingface.co/Supertone/supertonic-3
- Motor: sherpa-onnx (Apache 2.0) y ONNX Runtime (MIT), compilados para Android por el paquete `@siteed/sherpa-onnx.rn` (MIT).
