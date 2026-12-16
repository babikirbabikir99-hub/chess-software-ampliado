# Ajedrez Studio

Proyecto de Ingeniería de Software II. Dos personas entran en una sala de ajedrez con un código compartido, juegan desde el navegador y pueden reproducir el historial. El backend valida las jugadas y las guarda en SQLite. 

## Ejecutar en IntelliJ IDEA

1. Abre el `pom.xml` de la raíz como proyecto Maven. Selecciona un **JDK 21 o posterior** y espera a que se importen los tres módulos.
2. En `chess-frontend`, ejecuta `software.ulpgc.chess.launcher.StudioMain`. Usa la raíz del proyecto como directorio de trabajo para abrir su carpeta `data`.
3. Abre [el tablero local](http://localhost:5180). El botón **Stop** de IntelliJ detiene el frontend, la API y el canal de presencia.

Puedes ejecutar `software.ulpgc.chess.backend.config.BackendMain` y `software.ulpgc.chess.frontend.config.FrontendMain` por separado. Ambos se sirven por HTTP local.

### Ejecutar sin IntelliJ

Desde la raíz, compila con Maven y ejecuta el JAR que incluye SQLite JDBC.

```powershell
mvn clean verify
java -jar chess-frontend/target/chess-frontend-1.0.0.jar
```

Para ejecutar las dos aplicaciones de forma independiente, abre una terminal por comando desde la raíz después de compilar.

```powershell
java -cp chess-frontend/target/chess-frontend-1.0.0.jar software.ulpgc.chess.backend.config.BackendMain
java -cp chess-frontend/target/chess-frontend-1.0.0.jar software.ulpgc.chess.frontend.config.FrontendMain
```

Para probar el motor desde la consola, ejecuta el mismo JAR con `--console`. Este modo permite practicar en memoria. Si quieres conservar la partida, créala en el tablero web. Puedes pasar como segundo argumento una posición FEN inicial.

```powershell
java -jar chess-frontend/target/chess-frontend-1.0.0.jar --console
java -jar chess-frontend/target/chess-frontend-1.0.0.jar --console "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 2"
```

Maven descarga sus complementos, JUnit 5 para las pruebas, SQLite JDBC para las partidas y Java-WebSocket para la presencia. El tablero usa HTML, CSS y JavaScript nativo.

| Variable | Valor predeterminado |
| --- | --- |
| `CHESS_BACKEND_HOST` | `127.0.0.1` |
| `CHESS_BACKEND_PORT` | `8090` |
| `CHESS_PRESENCE_PORT` | `8092`, escucha WebSocket en el backend |
| `CHESS_PRESENCE_URL` | `ws://localhost:8092/presence`, dirección que usa el navegador |
| `CHESS_STORAGE_TIMING` | `false`. Con `true`, cada consulta o escritura de una sala registra su duración en la consola. |
| `CHESS_FRONTEND_ORIGIN` | `http://localhost:5180` |
| `CHESS_DATA_DIR` | `data`, relativo al directorio de trabajo |
| `CHESS_FRONTEND_HOST` | `127.0.0.1` |
| `CHESS_FRONTEND_PORT` | `5180` |
| `CHESS_API_URL` | `http://localhost:8090` |

Para permitir dos equipos en la misma red local, configura los dos hosts como `0.0.0.0` y usa la IP del equipo en el origen del frontend, la URL de la API y la URL WebSocket. Emplea los puertos de la tabla y abre el mismo origen del frontend en ambos navegadores.

## Jugar y consultar una partida

1. Escribe un alias, pulsa **Crear sala** y comparte el código o el enlace.
2. El segundo usuario abre el enlace, escribe su alias y pulsa **Unirme**. Para hacer la prueba en un solo equipo, usa una ventana normal y una privada.
3. Pulsa una pieza propia y su casilla de destino cuando sea tu turno. Para enrocar, mueve el rey dos casillas hacia la torre. En la última fila se abre el selector de promoción.
4. Selecciona una jugada en **Historial** para ver la posición correspondiente. Pulsa **En directo** para volver al tablero actual. También puedes abrir la partida como espectador con **Ver sala**.

La aportación del proyecto es la reproducción interactiva de las partidas. Los jugadores pueden revisar una posición anterior sin cambiar el tablero compartido.

### Conexión del rival

En una sala de dos jugadores, el tablero indica si el rival está conectado. Puedes cerrar su última pestaña y volver a abrir la sala en el mismo navegador para comprobar el aviso y la reconexión. Tras una caída de red abrupta, el aviso puede tardar varios segundos mientras el servidor confirma la pérdida de conexión. El turno y el reloj siguen su curso.

El puerto de salida `RoomGateway` conserva HTTP para las acciones de la partida. `RoomPresence` abre el WebSocket de presencia y se suscribe enviando el código de sala y el UUID del asiento separados por un espacio en el primer mensaje. `RoomPresenceSocket` comprueba el origen y valida el asiento mediante `ChessRooms`. Envía dos indicadores separados por espacio, primero blancas y después negras. Cada indicador es `1` si queda abierta alguna conexión del jugador y `0` en caso contrario. Si el propio canal cae, el tablero vuelve a comprobar la presencia al reconectar.

## Jugar contra la máquina, reloj y tema

Pulsa **Jugar contra la máquina** y elige una dificultad. **Fácil** elige una jugada legal al azar. **Media** compara las posiciones tras una jugada y prioriza material y centro. **Difícil** anticipa hasta tres medias jugadas mediante búsqueda con poda alfa-beta. Los tres niveles usan las mismas reglas que las salas entre personas.

Antes de crear cualquier partida elige **Sin reloj**, **1 min**, **3 min**, **5 min** o **10 min** por jugador. El reloj comienza cuando hay dos jugadores. Corre solo para el bando en turno, incluso si cierras el navegador o consultas el historial. Al agotarse, ese bando pierde. La aplicación declara tablas si su rival solo conserva el rey. Los tiempos se guardan en SQLite y el servidor decide el resultado.

El interruptor **Modo oscuro** cambia entre tema oscuro y claro. El navegador conserva el valor booleano `chess-studio-dark` como `true` o `false` en su almacenamiento local.

## Estructura y dependencias

```text
pom.xml                    Maven padre, Java 21 y JUnit 5
chess-core/
  core/model/               Tablero, posición, casillas, piezas y movimientos
  core/history/             Jugada registrada y posición resultante
  core/rules/               Legalidad, cambios de posición, jaque y tablas
  core/notation/            Contrato Deserializer e implementación FEN
chess-backend/
  backend/domain/           Sala y jugador
  backend/application/
    port/in/                ChessRooms, operaciones que ofrece la aplicación
    port/out/               RoomStore, contrato de almacenamiento
    service/                RoomService, ejecución de los casos de uso
  backend/adapter/
    in/web/                 Peticiones HTTP y presencia WebSocket
    out/persistence/        SQLite, importación de partidas y medición opcional
  backend/config/           BackendMain, configuración y ensamblaje
chess-frontend/
  frontend/ui/console/      ConsoleGame, entrada por consola
  frontend/application/port/ GameService, contrato para la consola
  frontend/adapter/local/   LocalGameService, práctica local con el motor compartido
  frontend/config/         FrontendMain, servidor de recursos web
  launcher/                StudioMain, arranque conjunto
  src/main/resources/web/  Frontend web con UI, casos de uso y adaptadores HTTP y WebSocket
```

- **Núcleo.** `chess-core` contiene las reglas compartidas por el backend y por la consola. `MoveLegality` valida la jugada, `PositionTransition` calcula la posición siguiente y `DrawRules` detecta tablas.
- **Backend.** `RoomHttpHandler` traduce las peticiones HTTP al puerto `ChessRooms`, y `RoomPresenceSocket` lo consulta para validar los asientos. `RoomService` coordina sesión, turno y reglas. Para guardar una partida usa el puerto `RoomStore`, que implementa `SqliteRoomStore`.
- **Frontend web.** `dom-view.js` traduce los clics. `RoomSession` recibe un `RoomGateway` para operar con la sala. El arranque del navegador le entrega `HttpRooms` y conecta `RoomPresence` para mostrar el estado del rival.
- **Composición.** `BackendMain` conecta los adaptadores con los puertos. `StudioMain` arranca el frontend y el backend desde IntelliJ. La dependencia Maven del frontend hacia el backend se usa en ese lanzador.

```text
Navegador → HTTP para salas y jugadas → RoomHttpHandler → ChessRooms
Navegador → WebSocket para presencia → RoomPresenceSocket → ChessRooms

RoomService → implementa ChessRooms y usa chess-core
RoomService → RoomStore ← SqliteRoomStore → chess.db

ConsoleGame → GameService ← LocalGameService → chess-core
```

## Base de datos e historial

El servidor abre **`data/chess.db`** y crea las tablas si faltan. La tabla `rooms` guarda el código, la fecha y los jugadores con sus UUID de sesión. La tabla `moves` guarda las jugadas ordenadas por sala y número, con origen, destino, fecha y promoción. `room_options` guarda la dificultad y el reloj cuando se activan. Las partidas anteriores conservan su modalidad sin reloj. La lectura reconstruye cada posición para que se pueda reproducir la partida.

Cada actualización de sala y jugadas se guarda en una transacción. Si una escritura falla, SQLite revierte el cambio completo. Usa una instancia de backend por archivo de base de datos. Los archivos de datos están excluidos por Git.

Si el directorio contiene partidas antiguas `CODIGO.txt`, el arranque las importa a SQLite con su código y su historial. La importación conserva los archivos de origen como copia y omite los códigos que ya existen en la base. Las partidas nuevas se guardan en SQLite. El código de sala permite consultar la partida, mientras que el UUID del asiento autoriza las jugadas.

## Contrato HTTP

| Método y ruta | Entrada | Respuesta de éxito |
| --- | --- | --- |
| `POST /api/rooms` | `name` (hasta 30 caracteres), `minutes` opcional (0, 1, 3, 5 o 10), `difficulty` opcional (`FACIL`, `MEDIA` o `DIFICIL`) | `201`, asiento de blancas y sala |
| `POST /api/rooms/{code}/join` | `name` | `200`, asiento de negras y sala |
| `GET /api/rooms/{code}` | Código de sala | `200`, estado e historial |
| `POST /api/rooms/{code}/moves` | `Authorization: Bearer <UUID>`, más `from`, `to`, `ply` y `promotion` opcional | `200`, estado e historial actualizados |

Los POST envían `application/x-www-form-urlencoded`. Las respuestas son `text/plain; charset=UTF-8`. Cada fila del mensaje contiene campos separados por tabuladores.

```text
SESSION    <uuid>       <White o Black>
ROOM       <código>     <fecha>       <estado>    <turno>      <blancas>   <negras o vacío>   <dificultad>   <ms blancas>   <ms negras>
INITIAL    <64 símbolos de la posición inicial>
MOVE       <origen>     <destino>     <fecha>     <tablero>    <promoción o vacío>
```

El historial enumera el tablero de `a8` a `h1`, con un carácter por casilla. Las piezas blancas se representan en mayúsculas y las negras en minúsculas. `ply` indica el total de jugadas que ya conoce el navegador. Si cambió, el servidor rechaza la petición. La promoción admite `Q`, `R`, `B` y `N`. El valor predeterminado es dama.

Los tres campos adicionales de `ROOM` se dejan vacíos si se crea una sala sin reloj y sin máquina. Tras un movimiento humano contra la máquina, la respuesta incluye también la jugada del rival, salvo si terminó la partida. `TIMEOUT` indica que perdió el bando en turno y `DRAW_TIMEOUT` que hay tablas por tiempo.

Los errores devuelven un mensaje legible. `400` cubre datos o jugadas inválidas, `403` una sesión inválida, `404` una sala inexistente, `405` un método incorrecto y `409` los conflictos de sala. `500` indica un fallo de almacenamiento. El frontend consulta la sala cada 1,5 segundos e indica si pierde conexión.

## Reglas y límites

Se aplican las reglas de movimiento, captura, bloqueo, protección del rey, enroque en ambos flancos, captura al paso y promoción. La partida termina por mate, ahogado, repetición quíntuple, 75 jugadas por bando sin captura ni movimiento de peón o los casos de material insuficiente implementados. Estos últimos cubren rey contra rey, rey y caballo contra rey y posiciones donde solo quedan reyes y alfiles de casillas del mismo color.

Quedan fuera las reclamaciones de tablas por triple repetición o 50 jugadas, demás posiciones muertas, abandono, tablas por acuerdo y procedimientos de torneo. El reloj por jugador está disponible según los tiempos indicados arriba. El servidor sin configuración adicional está pensado para ejecutarse en local.

## Pruebas y entrega

| Práctica | Aplicación y comprobación |
| --- | --- |
| 1 · Java y refactorización | Depura `ChessRules.play` en `ChessRulesTest`. El sucesor legal se calcula una vez y la posición original sigue intacta. |
| 2 · Entrada y salida | Prueba la entrada FEN por consola y el historial de jugadas ordenado. El contrato de salas conserva el formato de texto tabulado. |
| 3 · Cliente HTTP | `HttpRooms` valida sesión, sala, reloj e historial. Los errores HTTP se distinguen de los fallos de conexión. |
| 4 · Servicio | `RoomHttpHandlerTest` comprueba que la vista pública de la sala excluye la sesión privada y verifica errores de petición. |
| 5 · Descubrimiento | `GET /health` comprueba que la API responde. La cabecera `X-Node` identifica la instancia mediante `CHESS_NODE`. El laboratorio inferior balancea el contenido web. |
| 6 · Persistencia | `SqliteRoomStore` conserva el historial. Al reabrir la sala se reconstruye la partida con sus jugadas ya validadas. |
| 7 · Automatización | JUnit cubre límites y contratos HTTP con puertos efímeros. GitHub Actions ejecuta las pruebas y empaqueta el JAR. |

Con Java 21, Maven y Node 24, ejecuta las pruebas desde la raíz.

```powershell
mvn -B -ntp clean verify
node --test .\chess-frontend\src\test\js\http-client.test.mjs
```

Cada solicitud de cambios a `main` y cada envío a esa rama ejecutan la verificación. El artefacto `chess-studio` contiene el JAR ejecutable. Crear una etiqueta nueva `v*` activa además la publicación del JAR verificado en GitHub Releases. Para probar los cambios basta con abrir la solicitud.

## Laboratorio opcional de balanceo

Esta variante usa Docker Compose con soporte de `configs.content`. Elige este montaje con el puerto 5180 libre y el lanzador conjunto apagado. Consul en modo de desarrollo comprueba `/config` y NGINX descubre por DNS SRV dos réplicas web sin estado. Se mantiene una sola API para coordinar las salas, el reloj y los WebSocket y las escrituras SQLite.

En la primera terminal, compila y deja encendida la API.

```powershell
mvn -B -ntp clean verify
java -cp .\chess-frontend\target\chess-frontend-1.0.0.jar software.ulpgc.chess.backend.config.BackendMain
```

En otra terminal, desde la misma raíz, prueba el reparto y la retirada de un nodo.

```powershell
$lab = @('-p', 'balance-chess', '-f', 'compose.balance.yaml')
docker compose @lab config --quiet
docker compose @lab up -d --wait --wait-timeout 90
docker compose @lab ps
curl.exe -i http://localhost:8090/health
function Test-ChessWeb {
    1..6 | ForEach-Object { curl.exe -si http://localhost:5180/config | Select-String 'HTTP/|X-Node' }
}
Test-ChessWeb
docker compose @lab stop web-a
Start-Sleep -Seconds 8
Test-ChessWeb
docker compose @lab start web-a
Start-Sleep -Seconds 8
Test-ChessWeb
docker compose @lab down
```

Espera respuestas `200` con dos direcciones en `X-Node`, después una y finalmente dos. Las sondas también generan solicitudes. Durante el cambio puede haber un error transitorio hasta que se actualice el DNS. Si persiste, revisa `docker compose @lab logs --tail 60 nginx consul web-a web-b` antes de apagar el laboratorio. Para terminar la API pulsa **Ctrl+C** en la primera terminal.

## Verificación y capturas

`mvn clean verify` ejecuta las pruebas JUnit de reglas, consola, lectura FEN, persistencia, importación idempotente y reversión de transacciones, legalidad de la máquina y agotamiento del reloj tras reiniciar.

`RoomPresenceSocketTest` comprueba conexiones WebSocket reales, el cierre y reapertura de un asiento y el caso de varias pestañas del mismo jugador.

1. Abre el tablero en dos sesiones de navegador. Crea una sala en una y únete con su código en la otra.
2. Juega `d2 → d4`, `d7 → d5` y `c1 → f4`. Las tres jugadas deben aparecer en ambos historiales. Puedes seleccionar la segunda y volver a **En directo**.
3. En una sala nueva con ambos jugadores, intenta `e2 → e5`. El servidor devuelve HTTP `400` y el tablero muestra «Movimiento ilegal para esa pieza o para su rey». El historial permanece vacío.
4. Reinicia el backend con el mismo `CHESS_DATA_DIR`. Abre la primera sala con su código y comprueba que conserva las tres jugadas.

`RoomServiceTest` demuestra el cambio de adaptador con una implementación de `RoomStore` en memoria. Para probar el frontend sin HTTP, construye `RoomSession` con un objeto que implemente `RoomGateway` y devuelva una sala de prueba. El código de interacción usa ese objeto en lugar de `HttpRooms`.

![Sala creada](docs/capturas/sala.png)

![Tablero con dos jugadores](docs/capturas/tablero.png)

![Historial en modo reproducción](docs/capturas/historial.png)

[Selector de promoción](docs/capturas/promocion.png) · [Tablero en móvil](docs/capturas/movil.png)

## Guion para la exposición

- **Singleton.** `ChessRules.instance()` devuelve la única instancia del motor de reglas. El motor carece de estado de partida y puede compartirse.
- **Decorator.** `TimedRoomStore` envuelve un `RoomStore` y mide sus operaciones. Actívalo con `CHESS_STORAGE_TIMING=true` para ver qué añade sin modificar SQLite ni las reglas.
- **Command.** `ConsoleGame` convierte `ayuda`, `salir` y los movimientos escritos en objetos que cumplen el contrato `Command`. El comando `Play` guarda una jugada y sabe cómo ejecutarla mediante el puerto `GameService`.

1. **Arranque.** Ejecuta `StudioMain` y abre una sala en dos sesiones de navegador.
2. **Una jugada.** Mueve el peón de `e2` a `e4`. Enseña cómo `RoomHttpHandler` llama a `RoomService.play`, cómo se valida el turno y cómo `ChessRules.play` devuelve una posición nueva.
3. **Persistencia.** Señala que `RoomService` pide guardar la sala mediante `RoomStore`. Enseña el archivo `chess.db` y el historial de la sala. Evita mostrar UUID de sesión en la exposición.

| SOLID | Ejemplo en el código |
| --- | --- |
| S · Responsabilidad única | El adaptador HTTP traduce peticiones, `ChessRules` aplica las reglas y `SqliteRoomStore` guarda los datos. |
| O · Abierto a extensión | Un almacenamiento nuevo se añade implementando `RoomStore` y conectándolo en `BackendMain`. |
| L · Sustitución | La prueba del servicio sustituye SQLite por un almacenamiento en memoria que cumple `find` y `save`. |
| I · Segregación | `RoomStore` expone almacenamiento. `ChessRooms` declara las operaciones que usa la entrada HTTP. |
| D · Inversión | `RoomService` recibe un `RoomStore`. El adaptador de SQLite implementa ese puerto del núcleo de la aplicación. |
