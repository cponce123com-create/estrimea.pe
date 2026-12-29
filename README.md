# Estrimea

App para Android 8 o superior, en Kotlin, que acompaña un live de TikTok: lee los comentarios en voz alta, agradece los regalos y cuenta cómo va la transmisión.

## Qué hace

- Lee el chat de cualquier persona que esté en vivo, solo con su nombre de usuario y sin contraseña.
- Usa ocho voces peruanas que se generan en el celular, sin internet ni límite. Cada persona conserva la suya.
- Reconoce el ánimo de cada comentario y lo expresa: alegre, emocionada, triste, cariñosa, seria, molesta o con risa.
- En las respuestas con arroba dice quién le responde a quién.
- Dice los regalos en español y los convierte en una botonera: siete botones por precio (1, 5, 10, 20, 30, 50 y 100 monedas, que se pueden cambiar) y, como opción avanzada, un sonido para cada regalo de TikTok: un efecto de la app, tu voz, un archivo o silencio, solo en ese tipo de live o en todos.
- Tiene siete tipos de live que se cambian con un botón: Clásico, Batallas, Podio, Chupi Stream, Venta, En la calle y Rockola. Cada uno trae sus cronómetros, sus botones en la ventana flotante y su propia botonera.
- Contesta en voz alta las preguntas de siempre (de dónde eres, cuánto cuesta, si haces envíos) con lo que tú escribas.
- Hace sorteos, ruleta, turnos, pedidos musicales y anota quién apartó cada producto.
- Pone efectos a cada momento de la batalla, con música de suspenso en los últimos 30 segundos, y deja grabar cada frase con la propia voz.
- En el modo Venta contesta con el catálogo, anota pedidos con su total, junta las preguntas que no supo contestar, lanza ofertas con cuenta regresiva y dice un comercial cada cierto tiempo.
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
| `pc/` | Estrimea PC, el programa de Windows para TikTok LIVE Studio y OBS |
| `herramientas/` | Descarga de las voces, firma y prueba en un celular virtual |

## Estrimea PC

Programa de Windows, en Node y sin librerías, que muestra alertas con video, sonido y voz en TikTok LIVE Studio u OBS. Corre en la propia PC: no usa servidor. Cada cambio en `pc/` ejecuta **Armar Estrimea PC** en **Actions**, que lo arma, lo abre en un Windows real y lo deja en **Artifacts**.

| Archivo de `pc/src` | Para qué sirve |
| --- | --- |
| `live.js`, `enchufe.js`, `proto.js` | Conexión con TikTok, igual que `TikTokLive.kt` |
| `cerebro.js` | Qué alerta le toca a cada regalo, meta, ranking y chat |
| `batalla.js` | Mensajes de batalla y narrador, igual que `Batalla.kt` |
| `tienda.js`, `listas-tienda.js` | Catálogo, pedidos y respuestas, igual que `Tienda.kt` y `Contesta.kt` |
| `texto.js`, `listas.js` | Insultos, nombres y pronunciación, igual que en la app |
| `voz.js` | Las ocho voces, en un proceso aparte para que un fallo no apague las alertas |
| `servidor.js`, `datos.js` | Panel, enlaces y ajustes |

`pc/web/capa.*` es lo que se ve en el live y `pc/web/panel.*`, el panel. LIVE Studio no acepta `localhost`: el enlace usa `localtest.me`, un nombre público y ajeno que apunta a la propia PC. Si algún día se compra un dominio, conviene cambiarlo por uno propio en `NOMBRES` (`servidor.js`).

## Compilar la app

Cada cambio ejecuta "Compilar APK" en la pestaña **Actions**. Al terminar, el archivo queda en **Artifacts**.

Android solo deja instalar una versión encima de otra si las dos llevan la misma firma. La llave no está en el repositorio: vive en `Estrimea-firma.zip`, que hay que guardar en un lugar privado y con copia. Sin ella no se puede actualizar la app.

Para que Actions entregue el APK ya firmado, crea en **Settings > Secrets and variables > Actions** un secreto llamado `FIRMA` y pega el contenido de `FIRMA.txt`, que viene en ese zip. Hazlo solo con el repositorio en privado. `herramientas/firmar.sh` firma un APK a mano.

Con cada versión nueva, sube de uno en uno `versionCode` en `app/build.gradle.kts` y `NUMERO` en `Informe.kt`.

## Audios de fábrica

La app puede traer audios para los regalos. Cada persona puede cambiarlos, quitarlos o apagarlos todos.

1. En la app, pon los audios en **Sonidos** y toca **Exportar mis audios**.
2. Ejecuta `python3 herramientas/poner_audios.py "Audios Estrimea AAAA-MM-DD.zip"`. Los deja en `app/src/main/assets/regalos/`.
3. Ejecuta `python3 herramientas/poner_audios.py --parejo` para que todos suenen igual de fuerte.
4. Sube la versión y compila.

## Audios por tipo de live

En **Sonidos** se elige para qué tipo de live es cada audio. Se guardan con el número del regalo más un salto (`Sonidos.clave`), así viajan en el perfil y también pueden venir de fábrica. Lo que se elige para un regalo manda sobre los botones por monedas: primero lo de ese tipo de live, después lo de todos (`Sonidos.para`). Los botones de la botonera usan los números de `Nivel.IDS`; cambiar sus monedas no toca los audios. Un botón vacío usa el de más abajo.

## Dibujos

`herramientas/dibujos.py` crea las ilustraciones de los tipos de live y los iconos de `res/drawable`.

## Efectos y grabadora

`herramientas/efectos.py` crea los 29 efectos de `assets/efectos` desde cero, sin grabaciones ajenas. Cada momento (`Sonidos.DE_JUEGOS`) tiene un efecto de serie (`Sonidos.DE_SERIE`) y hasta tres grabaciones de la persona, que se guardan como otro audio más (`Sonidos.voz`). `Dicho.resto` es lo que la app agrega después de su voz: nombres y puntos.

## Rockola

`Rockola.kt` lleva el repertorio, los pedidos y la cola, y `Tocador.kt` reproduce los MP3 y baja la música cuando habla la voz. Un regalo dentro del rango elegido (de 20 a 30 monedas al principio) da derecho a una canción; la persona escribe el número o el nombre, y si no elige en un minuto se le pone una al azar. Las canciones se copian a la app y no van en el perfil. Las monedas nunca se dicen en voz alta: la app nombra los regalos que valen eso.

## Sorteo

Dentro de `Animador` (`TipoLive.kt`). Puede ser entre quienes escriban una palabra o entre todos los que están en el live. TikTok avisa cuando alguien entra, pero no da la lista completa ni avisa cuando se va: por eso cuentan los que entraron, escribieron, dieron taps o mandaron regalos en los últimos minutos (`vio`, `sorteo_min`). Se nombra hasta a 30, y quien gana no vuelve a entrar en ese live. `Dicho.aSuTurno` hace que la fanfarria suene con el nombre del ganador y no al empezar.

## Hinchas, karaoke, trivia, consultas y aventura

- `Hinchas.kt`: dos equipos (`assets/equipos.txt`, solo nombres, colores y apodos; los escudos son de cada club), para quién es cada regalo, goles cada tantas monedas, partido con reloj y la barra cuando alguien alienta o saluda en el chat.
- `Cola` (`Dinamicas.kt`): la fila de karaoke y de consultas, con los regalos primero, y la nota del público.
- `Ruta` (`Dinamicas.kt`): paradas del paseo, votación del rumbo y dónde van.
- `Ordenes` (`Dinamicas.kt`): lo que quien transmite escribe en su chat («siguiente canción», «lanza la publicidad»). Solo cuenta si llega del usuario que transmite.
- `PantallaTipos.kt`: sus pantallas y ajustes.

La trivia separa los temas en `assets/trivia.txt` con líneas `##tema`; el cálculo se inventa en el momento.

## Modo Venta

Empieza por **Mi negocio**: nombre, qué vende, logo y WhatsApp. Con eso y el catálogo, `Cartel.kt` dibuja un catálogo publicitario con todos los productos disponibles y `Catalogos.kt` lo entrega como imágenes o PDF para compartir, o lo guarda en la galería. La misma pantalla arma dos carteles más (`Pieza`): el de **Oferta**, con un producto y su rebaja, y el de **Hoy en vivo**, con el día, la hora y la cuenta. Todos llevan al pie «Hecho con Estrimea», que se puede apagar. Cada producto puede llevar su foto. El WhatsApp solo sale en los carteles: no se dice en el live ni va en el perfil exportado. Las letras (`assets/letras`) son Anton y Outfit, con licencia SIL OFL.

Cada producto puede llevar su stock, en total o por sabor o talla: los pedidos lo descuentan y las cancelaciones lo devuelven. Los combos se escriben «3 por 10» o «desde 12 a 8» y el total se calcula con lo que más conviene. Cuando alguien escribe «ya te yapeé», su pedido queda por confirmar: solo quien vende puede darlo por pagado. **Mostrar** elige el producto en pantalla, al que se refieren «¿cuánto cuesta?» y «mío». **Cierre de ventas** junta lo pedido por cliente para enviarlo por WhatsApp; nunca se dice en voz alta.

El comercial nombra siempre todos los productos disponibles: si son más de seis, junta los que cuestan igual. Al final va, por turnos, un anuncio propio o un recordatorio de pagos y envíos.

Todo se prepara antes del live, sin conexión: el catálogo (uno por uno o una lista pegada), los datos del negocio y un ensayo en el que quien vende escribe como cliente y oye la respuesta. El ensayo no anota pedidos.

`Tienda.kt` entiende los comentarios comparándolos con el catálogo; no usa internet ni inventa: si algo no está escrito, no lo dice. Los pedidos quedan solo en el celular y no van en el perfil.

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
| `Regalos.kt`, `Imagenes.kt`, `PanelRegalos.kt`, `RegaloActivity.kt` | Botonera, lista de regalos y qué suena con cada uno |
| `Sonidos.kt`, `SonidoActivity.kt`, `OndaView.kt` | Audios de los regalos y su editor |
| `Batalla.kt`, `Registro.kt` | Narrador de batallas y registro de lo que envía TikTok durante cada una |
| `Juegos.kt`, `PantallaJuegos.kt` | Trivia, votación y metas |
| `TipoLive.kt` | Tipos de live, cronómetros, brindis, sorteo, ruleta, turnos y apartados |
| `Hinchas.kt`, `Dinamicas.kt`, `PantallaTipos.kt` | Hinchas, karaoke, consultas, aventura y órdenes por el chat |
| `Contesta.kt` | Respuestas automáticas |
| `Rockola.kt`, `Tocador.kt`, `PantallaRockola.kt` | Repertorio, pedidos por regalo, cola y reproductor |
| `Tienda.kt`, `PantallaVenta.kt` | Catálogo, pedidos, preguntas, oferta y comercial |
| `MomentoActivity.kt`, `Grabadora.kt` | Efecto y voz propia de cada momento |
| `Estadisticas.kt`, `Resumidor.kt` | Datos del live e informes |
| `Emocion.kt` | Ánimo de cada comentario, pronunciación latina y números en palabras |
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

## Nombres de los potenciadores

Se cambian en la app (**Más > Potenciadores**) o, para todos, en el panel del servidor. El nombre que alguien pone en su celular vale más que el del panel.

## Conexión con TikTok

No es oficial y puede dejar de funcionar si TikTok cambia algo. La firma que exige TikTok la da Euler Stream (`api.eulerstream.com`), que recibe el número de sala del live. La llave es opcional y sube el límite de conexiones.

## Licencias de terceros

- Voces: Pocket TTS en español, de Kyutai (CC BY 4.0), convertido por `sunpebble/voices` (Hugging Face) con el codificador de `myned-ai/pocket-tts-greek` (CC BY 4.0). El modelo está en la rama `modelo-voz` y `herramientas/preparar_voces.py` lo trae. Los usos prohibidos incluyen engañar o hacerse pasar por alguien.
- Las ocho voces (`assets/voces/voz_N.bin`, calculadas con `herramientas/calcular_voces.py`) salen de fragmentos de *Crowdsourced high-quality Peruvian Spanish speech data set*, de Google, OpenSLR 73 (CC BY-SA 4.0), unidos y pasados a 24 kHz. Las grabaciones están en la rama `modelo-voz`, carpeta `peru`. Esos archivos y los `.bin` mantienen esa licencia. Los nombres que muestra la app son inventados.
- Motor: sherpa-onnx (Apache 2.0) y ONNX Runtime (MIT), compilados para Android por el paquete `@siteed/sherpa-onnx.rn` (MIT).
- Iconos: Material Icons, de Google (Apache 2.0).
