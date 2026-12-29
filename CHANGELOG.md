# Cambios

Los cambios de VSim 2 que se notan al usarlo, del más nuevo al más antiguo. El formato sigue
[Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/). Las versiones publicadas están en
[GitHub Releases](https://github.com/almejo/vsim2/releases); antes de la 0.1, cada sección es un conjunto de
funciones, con las fechas en que se hizo. El detalle de cada función está en
[docs/funciones.md](docs/funciones.md). El primer párrafo de cada versión publicada (bajo su título, antes de
«Agregado») es su «Resumen» de 2 a 4 líneas: es el texto que `packaging/release-notes.sh` pone en la página de la release.

## Versión 0.12 — 2026-12-29

Computadores de verdad dentro del circuito: una Game Boy armada con piezas (también con su CPU hecha de compuertas, o
con todo su chip en una sola pieza), una CPU 6502 y una CPU RISC-V que corre Linux, cada una con su ejemplo. Pantalla de
píxeles y Control de juego, que en Linux se juega también con un control de verdad. Los circuitos que no estás mirando
se pausan solos.

### Agregado

- En Linux, un control de verdad (PlayStation, Xbox y otros, por USB o Bluetooth) mueve el Control de juego del circuito que estás mirando: lo conectas y juegas, sin configurar nada ni hacer clic en la pieza (en la versión Snap, una vez: `sudo snap connect vsim2:joystick`). Ver [Control de juego](docs/funciones/componentes.md#control-de-juego).
- CPU RISC-V (RV32IMAC), en Computadoras ▸ RISC-V: un procesador de 32 bits con las instrucciones de la especificación oficial (básicas, multiplicar y dividir, atómicas y comprimidas), modo máquina y usuario, excepciones e interrupciones `EXT`, `TMR` y `SFT`. Un acceso al bus por ciclo, con escritura por bytes, y alcanza para correr Linux. Su cara muestra la instrucción, el bus, los 32 registros y el estado, y tiene los botones de las CPU; Propiedades agrega los registros de control. Avisa en Problemas las lecturas sin respuesta y las excepciones sin rutina. Ver [CPU RISC-V](docs/funciones/componentes.md#cpu-risc-v-rv32imac).
- Ejemplo «Un computador con RISC-V» (Archivo ▸ Ejemplos ▸ «Computadoras»): CPU, 64 MB de RAM, consola y temporizador, con todos los cables a la vista. Un programa propio te saluda por tu nombre, y una nota dice cómo descargar Linux y correrlo en ese mismo computador. Y un consejo del día, «Corre Linux en tu circuito».
- CPU 6502 (W65C02S), en Computadoras ▸ 6502: el procesador de las computadoras de los 80, con los pines de su hoja de datos, sus 70 instrucciones con sus ciclos reales y un acceso al bus en cada ciclo. Un solo bus `D` para leer y escribir, que funciona con una RAM y una ROM de VSim sin choques; interrupciones por `IRQB` y `NMIB`, pausa con `RDY`, y «Todos los pines» para `SOB`, `BE`, `VPB` y `MLB`. Su cara muestra la instrucción, cómo se arma la dirección, lo que hace el bus, los registros y las banderas, y tiene los botones de las CPU. Avisa en Problemas las lecturas sin respuesta, los códigos reservados y las entradas sueltas. Ver [CPU 6502](docs/funciones/componentes.md#cpu-6502-w65c02s).
- Ejemplo «Un computador con 6502» (Archivo ▸ Ejemplos ▸ «Computadoras»): CPU, ROM, RAM, Terminal y un botón que interrumpe, con todos los cables a la vista. Y un consejo del día, «Arma un computador con un 6502».
- DMG-CPU, en Computadoras ▸ Game Boy: el chip de la Game Boy en una sola pieza, que hace lo que hacen juntos el Núcleo, el Video, el Sistema y el Sonido. Afuera quedan el cartucho, la RAM de trabajo (la elige la salida `CS`), la pantalla y el control. Tiene tres caras («Con pestañas», «Completa» y «Compacta»), los botones `|◀ ⏸ ▶ ▶|`, volumen y silencio en la cara y, en Propiedades, una pestaña por bloque con lo mismo que las piezas sueltas. La opción «BIOS» está a la vista y todavía no se puede usar.
- Ejemplo «Game Boy con DMG-CPU» (Archivo ▸ Ejemplos ▸ «Computadoras»): el chip con su cartucho, RAM de trabajo, pantalla, control, pulsador de reinicio y reloj, con todos los cables a la vista y un programa propio que mueve una cara con las flechas y suena con A. Y un consejo del día, «Un Game Boy con una sola pieza».
- Ejemplo «Game Boy por dentro» (Archivo ▸ Ejemplos ▸ «Computadoras»): la consola de «Game Boy» con la CPU hecha de registros, sumadores, memorias y compuertas, que se abre nivel por nivel con doble clic. Es para mirar, no para jugar: da unos 2 cuadros por segundo. El cartucho viene vacío. Y un consejo del día, «Abre una CPU hasta sus compuertas».
- Botones en la cara del Núcleo Game Boy: `|◀` `⏸` `▶` `▶|`. `▶|` corre hasta que el procesador empiece la siguiente instrucción y `|◀` vuelve a la anterior (con la historia activada), cada uno con su franja «Detener (Esc)» si tarda; `⏸` y `▶` son los de la barra. «Mostrar botones» los quita. Consejo del día «Avanza de a una instrucción». Ver [Botones de una pieza de CPU](docs/funciones/simulacion-y-paso-a-paso.md#botones-de-una-pieza-de-cpu).
- Núcleo Game Boy (SM83): las entradas y salidas que necesita el video y el sistema de la Game Boy: el pin `DMA` (1 mientras el video copia a su memoria de sprites: el núcleo suelta `A`, `DO`, `RD` y `WR` en ese mismo instante y sigue ejecutando) y el pin `BOOT` (1 con «Arranque» «Desde 0000»); la propiedad «RAM alta interna» (127 bytes en FF80–FFFE e IE en FFFF dentro del núcleo, que siguen funcionando durante el DMA; «No» por omisión, así «Una CPU que saluda» no cambia); el problema «usó el bus durante el DMA» (con «Leer FF», una advertencia); la marca «bus suelto: DMA» y las líneas «(adentro)» en la cara, y en Propiedades el contenido del chip sin el chip alrededor (sus paneles, sin contorno, pines ni título), la RAM alta como la grilla de las memorias (toda a la vista, en vivo) e IE con sus cinco bits con nombre.
- RAM y ROM de hasta 32M palabras (antes 16M): 128 MB con palabras de 32 bits. Logisim llega a 16M, así que una de 32M
  queda fuera al exportar y el informe lo dice.
- Los archivos binarios se cargan también en memorias de 16, 24, 32 o más bits (antes solo de 8): los bytes se juntan
  en palabras, con el byte menor primero o, si lo eliges al abrir el archivo, con el mayor primero.
- RAM: propiedad «Escritura por bytes» (apagada al comienzo), para palabras de 16, 32 y 64 bits: `WE` tiene un bit por cada byte y solo se escriben los bytes elegidos.
- Núcleo Game Boy (SM83), en Computadoras ▸ Game Boy: el núcleo del procesador de la Game Boy, con sus instrucciones y ciclos reales, un acceso al bus por flanco de reloj (una RAM de VSim que escribe por flanco, de subida o de bajada, una ROM o una Terminal con el mismo reloj funcionan sin más), «Arranque», «Lectura sin respuesta», un panel con la instrucción, el acceso al bus de este ciclo (`RD 0006 → 48`, `WR FFFC ← 0A`) y el que sigue (`sigue: RD 0007`), los registros y las banderas, que se lee derecho también con la pieza girada (los paneles se apilan en el cuerpo alto), y problemas con la dirección. Ver [Núcleo Game Boy](docs/funciones/componentes.md#núcleo-game-boy-sm83).
- Video Game Boy, en Computadoras ▸ Game Boy, después del núcleo: el video de la Game Boy (su PPU) con su VRAM, su OAM y los registros FF40–FF4B. Hace un ciclo de máquina por flanco, como el núcleo, con los tiempos reales (154 líneas de 114 ciclos, los modos 2, 3, 0 y 1), dibuja el fondo, la ventana y hasta 10 sprites por línea en una Pantalla de píxeles de 160 × 144 (8 píxeles por escritura, en el mismo reloj), pide las interrupciones del cuadro y de la línea, y copia a la OAM por DMA (FF46) tomando el bus. Como en la consola, la VRAM y la OAM se bloquean mientras el video las usa; la primera vez se avisa en Problemas. Su cara muestra la línea (LY), el modo, una barra de las 154 líneas, el último acceso y el que sigue, el avance del DMA y dos luces de interrupción; en Propiedades, la misma cara, la leyenda de sus colores y una pestaña «Registros» con el valor y el significado de FF40–FF4B.
- Sistema Game Boy, en Computadoras ▸ Game Boy: el temporizador (`DIV`, `TIMA`, `TMA`, `TAC`, con su desborde de un ciclo), las cinco banderas de interrupción `IF` (`IRQ` hacia el núcleo, `IACK` de vuelta, `INT` del video), los botones en `FF00` desde el bus del Control de juego y el interruptor de la BIOS (`FF50`, con `BOOT` y `BIOS`). Contesta solo sus direcciones y deja `DI` en Z en las demás; su cara muestra los registros, las banderas, el último acceso y los botones, y Propiedades muestra su contenido sin el chip alrededor y explica cada registro y cada color. Un `CLK`, un `RST` o un acceso indefinidos se avisan en Problemas; `RD` y `WR` en Z (el bus suelto durante el DMA) no son un problema.
- Cartucho Game Boy, en Computadoras ▸ Game Boy, después del sistema: la ROM del juego, su controlador de bancos y su RAM en una pieza que decodifica sus propias direcciones (`0000`–`7FFF` y `A000`–`BFFF`), con los pines `CLK`, `RST`, `A`, `DI`, `RD`, `WR` y `DO`. La imagen se abre, se enlaza y se recarga como la de una memoria; el controlador sale de la cabecera (o se fuerza en «Controlador») y soporta ROM sola, MBC1, MBC3 sin reloj y MBC5. Su cara tiene la forma de un cartucho y muestra el título, los bancos, la RAM, el modo, la última escritura y el archivo; Propiedades agrega la cabecera y los registros del controlador. Avisa en Problemas si falta la imagen o el controlador no se soporta. La tabla de direcciones de la Game Boy le asigna la ROM y la RAM del cartucho.
- Sonido Game Boy, en Computadoras ▸ Game Boy, después del sistema: el chip de sonido con sus cuatro canales (dos pulsos, el primero con barrido, una onda y un ruido), sus registros `FF10`–`FF3F`, el secuenciador de `DIV` y una muestra de sonido cada 1 048 576 ÷ 44 100 ciclos de tiempo simulado que la computadora toca por los parlantes (solo el circuito de la pestaña activa; con «Play hacia atrás» suena al revés). La cara muestra el osciloscopio de cada canal, un parlante que silencia la pieza y una barra de volumen de siete pasos; Propiedades, los osciloscopios en vivo, un «suena» y un volumen por canal, los registros explicados y la RAM de onda. Silenciar o cambiar un volumen solo cambia lo que suena (se guarda con el circuito, un paso de deshacer cada vez). Problemas avisa de `CLK`, `RST`, `DIV` o un acceso indefinidos.
- «Sonido continuo» en el Sonido Game Boy y en el DMG-CPU (activado de fábrica; se apaga en Propiedades o con un clic en la cara): la simulación va a una parte fija de la velocidad real de la Game Boy, la que tu máquina sostiene, y el sonido se estira a esa velocidad sin cambiar de tono ni cortarse. Mientras se oye, la velocidad que elegiste espera; el selector muestra, por ejemplo, «♪ ×0,76», y elegir otra velocidad a mano la deja mandar. Con la pieza en silencio (parlante apagado o volumen general en 0) no frena la simulación: va a la velocidad elegida y su interruptor queda gris.
- Ejemplo «Una CPU que saluda» (Archivo ▸ Ejemplos ▸ «Computadoras»): un Núcleo Game Boy con una ROM, una RAM y una Terminal, un decodificador de direcciones y un programa propio que escribe «HOLA» con una subrutina (la pila se ve en la RAM) y cuenta de 0 a 9. Y un consejo del día, «Mira una CPU pensar».
- Ejemplo «Game Boy» (Archivo ▸ Ejemplos ▸ «Computadoras»): la consola entera armada con piezas (Núcleo, Video, Sistema, Sonido, Cartucho, RAM, Pantalla de píxeles y Control de juego). El cartucho viene vacío y no se incluye ningún juego: cargas tu propia ROM en el Cartucho y pulsas ▶.
- Pantalla de píxeles (Entrada/Salida, después de la UART): una pantalla en la que dibuja cualquier circuito, de 8 × 8 a 640 × 480 píxeles y hasta 65 536 colores. «Entrada: En orden» escribe como una máquina de escribir (de 1 a 8 píxeles por flanco de `CLK`, con `WE`, `CLR` e `INI`) y «Por coordenadas» escribe un píxel en `X`, `Y`. Seis perfiles («Para empezar» de 32 × 32 en blanco y negro, «CHIP-8», «Game Boy», «16 colores», «256 colores» y «Color directo»), paletas según los bits por píxel, «Paleta propia» con un cuadrito de color por número, «Tamaño en la hoja» (de «Chica» a «Muy grande») y «Mostrar el cursor». Lo que no se esconde: un píxel escrito con Z o en conflicto se dibuja rayado, y lo escrito fuera de la imagen se cuenta en una marca; el globo de cada píxel dice su columna, fila, número y color. Funciona con «Volver atrás» y «Play hacia atrás», no se guarda en el archivo y no se espeja. La IA lee su tamaño, su cursor, sus escrituras y los puntos fuera; los píxeles los ve si pide una imagen.
- Control de juego (Entrada/Salida, después de la Pantalla de píxeles): cuatro flechas, A, B, Select y Start, cada uno en 1 mientras está apretado, por un bus de 8 bits o un pin por botón. Se juega con el mouse o con el teclado (flechas, X = A, Z = B, Enter = Start, Retroceso = Select, Esc para salir), con varios botones a la vez; Esc, perder el foco, cambiar de pestaña o «Reiniciar» lo sueltan todo. No se espeja, no se exporta a Logisim y la tabla de verdad lo rechaza con su razón. La IA lo aprieta con `vsim_set_inputs`.
- Ejemplos «Dibujo en la pantalla» (un reloj, un contador y una ROM dibujan una cara en una pantalla de 32 × 32) y «Mueve el punto» (el Control de juego mueve un punto con un registro y un sumador por eje), en Archivo ▸ Ejemplos, después de «Hola, terminal».
- Consejo del día «Dibuja con la Pantalla de píxeles».
- Memorias con archivos binarios: una RAM o una ROM de 8 bits puede cargar, enlazar o importar un archivo binario (`.gb`, `.bin`, `.rom`, o cualquiera que no sea texto, detectado solo; se puede elegir «Texto» o «Binario» a mano), un byte por palabra desde la dirección 0. Un archivo que no cabe, o una memoria de otro ancho, es un problema que se explica y nunca se corta. La cara de la memoria muestra bajo el título el nombre de su archivo («cartucho.gb · binario»), que se guarda con el circuito.

### Cambiado

- VSim recuerda la última carpeta usada también después de cerrarlo: Abrir, Guardar, «Guardar como…» e Importar parten en la carpeta del circuito o, si no tiene archivo, en la última que usaste. Los archivos de memoria y los componentes recuerdan cada uno la suya. Ver [Abrir y guardar](docs/funciones/importar-y-exportar.md#abrir-y-guardar).
- El panel de formas de onda se cierra con una ✕ al final de su encabezado, como los demás; antes era un botón «Ocultar» en medio de la barra. Su ayuda dice cómo volver a abrirlo, y en el modo presentación el alfiler queda junto a la ✕. Ver [Formas de onda](docs/funciones/formas-de-onda.md).
- Un circuito que no está a la vista se detiene solo y continúa cuando vuelves, si estaba corriendo: el que miras corre más rápido con otros circuitos pesados abiertos. El ícono de su pestaña dice si corre, si está en pausa o si espera a que vuelvas, y con un clic lo cambias. Simulación ▸ «Seguir simulando en segundo plano» deja seguir a uno, y Preferencias ▸ Simulación ▸ «Simular todos los circuitos abiertos», a todos. Consejo del día «Un circuito que sigue solo». Ver [Pausa en segundo plano](docs/funciones/simulacion-y-paso-a-paso.md#pausa-en-segundo-plano).
- Las piezas de la Game Boy y el Control de juego tienen un ícono propio, simple, en la paleta, la inserción rápida, el árbol del circuito y Propiedades: un chip con su nombre o su seña, un cartucho y un control. Antes era la pieza entera achicada y se veía como una caja gris. Ver [Íconos](docs/funciones/interfaz-preferencias-y-sesion.md#íconos-barra-de-herramientas-y-cursores).
- En Propiedades, la cara del Núcleo Game Boy sigue el tamaño de la interfaz y se achica en un panel angosto en vez de cortarse; para un lector de pantalla se llama por el tipo de pieza, tu etiqueta y su estado. Ver [Núcleo Game Boy](docs/funciones/componentes.md#núcleo-game-boy-sm83).
- Mientras la simulación corre, el circuito vuelve a dibujar solo lo que cambió (los cables, las piezas y los valores que se ven distintos; de una Pantalla de píxeles, las filas escritas) y no toda la hoja. En nuestras mediciones con circuitos grandes, dibujar cada cambio costó en promedio menos de la mitad que dibujar la hoja entera; en los circuitos chicos la ganancia es menor. Se sigue dibujando todo cuando hay algo más que se mueve en la hoja, como un problema que late, la lupa o una pieza que se arrastra.
- La simulación a «Máxima» es más rápida en los circuitos con reloj, memorias y buses: en nuestras mediciones sin ventana, un procesador RISC-V hecho con piezas corre cerca de un 15 % más rápido, con los mismos valores en los mismos tiempos.
- Los instaladores arrancan VSim con otro recolector de memoria de Java (el paralelo): en nuestras mediciones con la ventana abierta, la simulación a «Máxima» corre entre un 20 y un 35 % más rápido. El jar también: al abrirlo a mano, VSim se vuelve a abrir solo con ese recolector ([Instalar](docs/instalar.md#cualquier-sistema-el-jar)).

### Arreglado

- Si faltan archivos de la última sesión o de la línea de comandos, VSim abre primero su ventana (vacía si no queda ninguno que abrir) y después lo avisa encima de ella, con todos en un solo mensaje. Antes el aviso salía solo, podía quedar detrás de otras ventanas y fuera de la barra de tareas, y VSim parecía no arrancar.
- Cambiar «Mostrar registros» en el Núcleo Game Boy o en la CPU 6502 (y «Todos los pines» en la 6502) mientras la simulación corre ya no reinicia el procesador: sigue en la misma instrucción, con sus registros. Lo mismo con un flip-flop al cambiar «Mostrar Q̅», «CLR y PRE» o «Retardo»: conserva su bit.
- En Propiedades, los textos de las piezas de la Game Boy sueltas ya no se cortan con el panel en su ancho habitual.
- La paleta, la inserción rápida y el árbol del circuito agrandan sus íconos con «Tamaño de la interfaz», y las filas de la paleta crecen con la letra: antes, a 200 %, las filas quedaban más bajas que los nombres.
- **Propiedades** parte desde arriba al elegir otra pieza: antes quedaba con el scroll donde estaba la anterior.
- Las letras de la Terminal y de la consola UART llenan su celda a cualquier zoom: antes, si la pieza se dibujaba por primera vez con el circuito muy alejado, quedaban chicas y separadas («s c h e d») hasta cerrar VSim.
- «Play hacia atrás» muestra en Problemas lo que de verdad pasaba en cada instante con un Núcleo Game Boy: si se detuvo porque nadie respondió a una lectura, el aviso aparece y desaparece al pasar por ese momento.
- En Windows, la ruta de un archivo enlazado se ve como en el resto del sistema (`C:\Users\…`), no con `/`.
- En macOS, Preferencias ▸ Atajos encuentra los atajos también por el nombre de la tecla («mayús»), no solo por su símbolo (⇧), y las pistas al colocar una pieza y al elegir figuras en el editor de formas escriben «⇧clic», con el mismo símbolo que los menús.
- Al encender la IA en un computador muy ocupado, VSim ya no confunde otro VSim que tarda en responder con «otro programa».
- Si la IA envía un pedido de más de 1 MB, recibe siempre la respuesta «demasiado grande»: antes VSim podía cortar la conexión sin explicar nada.

### Seguridad

- La biblioteca logback va en su versión 1.6.10 (y slf4j en 2.0.19): la 1.5.38 tenía una falla publicada en una parte que VSim no usa (recibir registros por la red).

## Versión 0.11 — 2026-12-18

Volver atrás en la simulación: retroceder por evento, flanco o ciclo, reproducir hacia atrás y arrastrar el «ahora» de
las formas de onda a cualquier instante guardado. Avanzar o retroceder hasta que cambie un cable (F9 y Mayús+F9).
Pausar ya es ir paso a paso, con ◀ ⏸ ▶ en la barra.

### Agregado

- Avanzar hasta que cambie un cable: con la simulación en pausa, Simulación ▸ «Avanzar hasta que cambie» (F9) y «Retroceder hasta que cambie» (Mayús+F9), también con clic derecho en un cable y con un botón en cada extremo de los pasos de la barra, simulan hasta el instante en que el cable elegido cambia y se detienen justo después (en un bus, cualquier bit). Si no hay cable elegido sigue vigilado el último que buscaste. El cable toma el nombre que su señal tiene en las formas de onda, y un nombre largo se acorta con «…» (el completo queda en el tooltip). Hacia adelante corre por tramos sin congelar la ventana y, si el cable nunca cambia, una franja dice que sigue buscando y Esc, tu ⏸ o su botón la detienen (también se detiene sola tras un millón de instantes con eventos); la franja solo se ve sobre su pestaña y sigue a la pestaña si cambia de ventana; hacia atrás usa la historia y, si no hay un cambio guardado, lo dice y no mueve la simulación. La IA también puede: `vsim_step` con `NEXT_WIRE_CHANGE` y `PREVIOUS_WIRE_CHANGE`, y `wireChange` en la respuesta. Con un consejo del día y una burbuja de «Qué hay de nuevo». Ver [Avanzar hasta que cambie un cable](docs/funciones/simulacion-y-paso-a-paso.md#avanzar-hasta-que-cambie-un-cable).
- Volver atrás en la simulación: Simulación ▸ «Guardar historia para volver atrás», de cada circuito (apagada al abrirlo; no se guarda en el archivo ni la comparten las pestañas) y tres acciones espejo de los avances, en el menú y como botones ◀ en la barra: «Retroceder al evento anterior» (F4), «Retroceder al flanco anterior» (Mayús+F4) y «Retroceder un ciclo de reloj» (Ctrl+Mayús+F4). Como los avances, funcionan con la simulación en pausa; deshabilitadas, nunca escondidas, dicen por qué. Avanzar después vuelve a simular con tus mismas entradas; cambiar una entrada descarta lo posterior y editar el circuito, «Reiniciar» o cambiar una memoria borran la historia, siempre con un aviso en la barra de estado. Mientras la historia está prendida, la barra de estado muestra cuánta memoria usa («Historia», una barrita y «12 / 64 MB»; los pasos guardados en su tooltip), y el límite de cada circuito se elige en Preferencias ▸ Simulación «Memoria para la historia» (64 MB), junto con «Una foto cada 100 000 eventos» (menos eventos: retroceder más rápido, pero más memoria y una simulación más lenta). Las formas de onda atenúan lo que viene después del momento actual. Con un consejo del día y una burbuja de «Qué hay de nuevo». Detalle en [Volver atrás](docs/funciones/simulacion-y-paso-a-paso.md#volver-atrás).
- La IA también puede volver atrás: `vsim_step` tiene los avances hacia atrás (`PREVIOUS_EVENT`, `PREVIOUS_CLOCK_EDGE`, `PREVIOUS_CLOCK_CYCLE`, con cantidad) y `vsim_simulation` enciende o apaga la historia (con tu límite de memoria) y la informa. Se rechaza con la razón si la historia está apagada, si no hay nada anterior o si la simulación corre. Detalle en [IA (MCP)](docs/funciones/ia-mcp.md#qué-puede-hacer-la-ia).
- El medidor «Historia» de la barra de estado va a la izquierda, junto al tiempo y la velocidad de la simulación y separado por una línea, en vez de al final junto al estado de la IA.
- Los avisos de la historia («se descartó la historia posterior», «se borró la historia…») ya no se pierden: la selección ya no los tapa en la barra de estado y además aparecen unos segundos en una franja arriba del circuito.
- Mantener apretada F4 (o sus variantes) retrocede parejo también en circuitos grandes: las repeticiones de la tecla que llegan mientras un retroceso trabaja se juntan en uno solo, sin acumular atraso, y cada retroceso se muestra antes de seguir con el siguiente.
- «Guardar historia para volver atrás» tiene también un botón en la barra de herramientas, justo antes de los ◀: queda hundido mientras el circuito de la pestaña guarda historia.
- Los botones ◀ de evento, flanco y ciclo van en espejo de los ▶ (◀ ciclo, ◀ flanco, ◀ evento | ▶ evento, ▶ flanco, ▶ ciclo), y «Guardar salida» de un Terminal, tras volver atrás, deja el archivo como estaba en ese instante, sin el futuro descartado y sin perder lo anterior.
- Play hacia atrás: en la barra, ◀ ⏸ ▶ («Reproducir hacia atrás», «Pausar», «Iniciar»), siempre uno marcado. Con la historia del circuito prendida, ◀ (también Simulación ▸ «Reproducir hacia atrás», Mayús+F5) hace correr la simulación al revés a la velocidad elegida, como una película: el circuito, los displays, el Terminal, el mapa de memoria y las formas de onda retroceden y lo posterior se ve atenuado. Se detiene solo en el paso más antiguo guardado con un aviso en la barra de estado y sobre el circuito; ⏸ deja la simulación en el instante que se ve, y tocar una entrada la pausa ahí y descarta lo posterior; editar o deshacer mientras retrocede queda igual que pausar primero. Sin historia, ◀ queda deshabilitado y dice por qué. Detalle en [Play hacia atrás](docs/funciones/simulacion-y-paso-a-paso.md#play-hacia-atrás).
- Formas de onda: con la historia del circuito prendida, la línea roja de «ahora» se arrastra por su manija, hacia atrás o hacia adelante, y el circuito muestra cada instante guardado; la simulación queda en pausa. Clic derecho en las ondas ▸ «Llevar la simulación a este instante (t = …)» va directo a uno, y lo grabado antes de la historia se ve rayado. Al seguir con ▶ o un avance la vista no salta: la línea avanza desde donde la soltaste hasta su lugar de siempre, y desde ahí corren las ondas. Detalle en [Arrastrar el momento actual](docs/funciones/formas-de-onda.md#arrastrar-el-momento-actual).
- Formas de onda: una línea roja, de un rojo apagado, con una manija en la regla, marca el momento actual de la simulación; va aparte del cursor, así que también se ve con la simulación corriendo al revés o con el cursor en otra parte. Con «Seguir» prendido, al volver atrás queda a la derecha un espacio donde se ve, atenuado, lo que viene después (antes quedaba fuera de la vista). Con la simulación corriendo al revés las ondas retroceden parejo, también entre un evento y otro, igual que al correr hacia adelante.
- Cada circuito puede tener su propia historia para volver atrás: en Propiedades, sin nada seleccionado, el grupo «Historia para volver atrás» tiene «Usar los valores de Preferencias» (marcado al comienzo) y, desmarcado, «Memoria (MB)» y «Eventos por foto» propios (explicados al pasar el mouse), que parten con los valores de Preferencias. Cada cambio es un paso de Deshacer, no borra la historia ni reinicia la simulación, y se guarda en el archivo solo si el circuito tiene valores propios (los demás se guardan igual que antes). Preferencias ▸ Simulación lo menciona, y la IA ve los dos valores que valen para el circuito en la respuesta de `vsim_simulation`.

### Cambiado

- La barra de herramientas tiene ◀ ⏸ ▶ en lugar de «Iniciar» y «Pausar»: funcionan como un selector, los tres siempre habilitados (◀ salvo sin historia) y uno marcado según lo que hace la simulación; «Reiniciar» va justo después. F5 sigue iniciando o pausando. Detalle en [Play hacia atrás](docs/funciones/simulacion-y-paso-a-paso.md#play-hacia-atrás).
- Pausar ya es ir paso a paso: no hay que prender «Paso a paso», que se fue del menú Simulación y de la barra. Con la simulación en pausa (la pauses tú, un «Punto de parada», un Terminal o un cortocircuito) los avances de evento, flanco y ciclo, y los retrocesos si el circuito guarda historia, están habilitados; corriendo quedan deshabilitados y su tooltip dice «Pausa la simulación primero». «Avanzar N t» también lo dice. El texto del paso («(+10) · flanco de subida · próximo: 45», con los miles escritos como en el «t = …» de al lado) aparece después de avanzar o retroceder, ahora en la barra de estado (en la de herramientas no cabía en una ventana de 1280 px), y se va al volver a correr. Si le habías puesto un atajo a «Paso a paso», esa tecla queda libre. Detalle en [Paso a paso](docs/funciones/simulacion-y-paso-a-paso.md#paso-a-paso).
- El tooltip de un botón deshabilitado de la barra dice primero su tecla y al final la razón: «Retroceder al evento anterior (F4) — Pausa la simulación primero».

### Seguridad

- Las bibliotecas Jackson (2.21.10) y logback (1.5.38) van en sus versiones nuevas: las anteriores tenían fallas de seguridad publicadas.

## Versión 0.10 — 2026-12-13

Máquinas de estado que pasan a flip-flops y compuertas en pasos explicados, con mapas de Karnaugh, y circuitos que se
leen como máquina («¿Qué máquina es?»); Moore ⇄ Mealy y «Comparar con» en el modo prueba. Además: minimapa con flechas
en el borde, el tutorial «Primeros pasos», importar Verilog (beta), espejar piezas, la pestaña activa más clara y
quitar varios canales de las formas de onda a la vez.

### Agregado

- Formas de onda, quitar varios canales a la vez: Ctrl+clic en los nombres (o en las ondas) agrega o saca un canal de lo elegido, Mayús+clic elige un tramo, Ctrl+A todos y Esc ninguno; Supr o Retroceso los quita en un solo paso de Deshacer, que los devuelve con su traza. La barra del panel dice «3 canales elegidos», y el clic derecho sobre uno de ellos ofrece «Quitar 3 canales» (lo que es para un solo canal queda apagado y dice por qué). Las teclas actúan solo con el foco en el panel de ondas, nunca sobre el circuito. Detalle en [Formas de onda](docs/funciones/formas-de-onda.md).
- Consejo del día: «Quita varios canales de una vez» (Ctrl+clic en los nombres y Supr), con el panel antes y después.
- Espejar piezas: M espeja la selección de izquierda a derecha y Mayús+M de arriba abajo (también sobre la pieza que flota al colocarla, pegarla o duplicarla), sin espejar los textos, que se siguen leyendo; con varias piezas se espeja el grupo con sus cables en un solo paso de deshacer. Editar y el clic derecho tienen un solo submenú «Rotar y espejar ▸» (Rotar ↻, Rotar ↺, Espejar ↔, Espejar ↕) en lugar de los dos ítems de rotar sueltos. Terminal, Teclado, UART 16550, Diagrama de tiempo, Display de 7 segmentos y Matriz LED no se espejan (el ítem queda apagado y el tooltip dice por qué). Propiedades dice la orientación («Girada 90°, espejada»). Detalle en [Rotar y espejar](docs/funciones/edicion.md#rotar-y-espejar).
- IA (MCP), piezas espejadas: `PlacePart` y `PlaceInstance` aceptan `mirrored` (espeja la pieza de izquierda a derecha dentro de su caja, antes de la rotación; sin el campo, todo queda como antes) y al leer el circuito una pieza espejada trae `mirrored: true`; si pide espejar una pieza que no se espeja (Terminal, Teclado, UART, displays, Matriz LED, Diagrama de tiempo), queda sin espejar y la respuesta lo avisa. Detalle en [IA (MCP)](docs/funciones/ia-mcp.md#qué-puede-hacer-la-ia).
- Máquinas de estado, ejemplos: «Portón» (cuatro estados y tres entradas: 5 variables al convertirlo, cada mapa de Karnaugh en dos mitades) y «Cerradura» (clave A-B-C-A, cinco estados y tres entradas: 6 variables, solo las ecuaciones explicadas y sin mapas) en Archivo ▸ Ejemplos ▸ «Máquinas de estado», con su nota, su explicación y dos pruebas cada uno. Detalle en [Ejemplos](docs/funciones/ejemplos.md).
- Karnaugh, tabla de verdad y expresiones: «Crear también como componente» ofrece dónde queda: «En «Componentes de este circuito»» (marcado por omisión) o «En «Mis componentes»». En el primero el componente queda en el puntero como al convertir una máquina de estados: un clic lo deja, Escape cancela y deshacer lo saca todo de una vez; no se escribe nada en la biblioteca global. Detalle en [Tabla de verdad, Karnaugh y expresiones](docs/funciones/tabla-de-verdad-karnaugh-y-expresiones.md).
- Consejo del día: «Espejar sin perder los textos» (la tecla M espeja las piezas elegidas con sus cables y los textos se siguen leyendo), con dos dibujos, antes y después.
- Consejo del día, máquinas de estado: cuatro consejos nuevos («Une dos estados con una flecha», «Prueba una máquina sin tocar el circuito», «Mira los estados en las formas de onda» y «Pasa tu máquina a flip-flops y compuertas», este con la máquina antes y el circuito después), y el dibujo del consejo de las máquinas ya no repite el ejemplo «Semáforo»: es una máquina propia de dos estados. Ver [Consejo del día](docs/funciones/interfaz-preferencias-y-sesion.md#consejo-del-día).
- Máquinas de estado, ejemplos: «Detector 11» en Archivo ▸ Ejemplos ▸ «Máquinas de estado»: una máquina de Moore que enciende `Z` con dos 1 seguidos y, debajo, el circuito de flip-flops D y compuertas que sale de «Convertir a circuito…» (código Gray), con el mismo interruptor, reinicio y reloj para los dos y una prueba guardada que usa «Comparar con» para correr el circuito al lado de la máquina. Ver [Ejemplos](docs/funciones/ejemplos.md).
- Máquinas de estado: «Convertir a circuito…» pasa una máquina a flip-flops y compuertas en cinco pasos explicados, como el asistente de Karnaugh: el diagrama, el código de los estados (binario, Gray o un flip-flop por estado, cada uno con lo que cuesta y la más barata marcada; el que no cabe en una tabla de verdad queda apagado con el motivo), la tabla de transición (con J y K, o T, si se eligen esos flip-flops; con las filas de cada estado en un mismo fondo, grupos de columnas separados por una línea, la fila bajo el puntero y la elegida marcadas, y los nombres de estado enteros), las ecuaciones (paso «4 Ecuaciones»: una tarjeta por ecuación con su mapa de Karnaugh si cabe (hasta 5 variables; con 5, dos mapas lado a lado, «Q2 = 0» y «Q2 = 1»), la ecuación con cada término del color de su grupo y una línea por término explicada con los nombres de los estados, no con bits; pasar el puntero por un grupo, un término o una línea marca los otros dos, y «¿Por qué?» muestra el álgebra) y crear: un componente nuevo con los mismos pines que la máquina, que queda puesto en el cursor para que hagas clic donde lo quieras (como una pieza de la paleta: no se conecta solo a nada y Esc no agrega nada), con flip-flops D, JK o T con CLR = RST y compuertas AND / OR / NOT, solo NAND o solo NOR. VSim revisa que el circuito haga lo mismo que la máquina en cada estado con cada entrada (también con las que ninguna condición lee en 1), en el flanco de la máquina (un circuito que cambia en el otro flanco no pasa), con RST y al encender (con un flip-flop por estado, el del estado inicial guarda el negado para partir ahí). Está en Lógica, en la barra de arriba y en la paleta de la máquina, en el clic derecho de la pieza y del fondo del diagrama, y en Ctrl+K; apagado con su motivo si la máquina tiene errores o se está probando. Los pasos del diagrama y del código de estados lo muestran como la pestaña de la máquina, con su zoom (Ctrl+rueda, arrastrar, doble clic para verlo todo; abre en 65 % como mínimo, para que los nombres se lean). El componente y su pieza son un solo paso de deshacer. Ver [Convertir a circuito](docs/funciones/componentes.md#convertir-a-circuito).
- Máquinas de estado, «¿Qué máquina es?»: Lógica ▸ «¿Qué máquina es?» lee flip-flops y compuertas seleccionados (o el circuito entero) como una máquina de estados: prueba cada estado con cada entrada sin frenar la ventana, y si no se puede (sin flip-flops, más de 6, una pieza con estado propio, reloj faltante o por compuertas (por un solo NOT se lee como flanco de subida, así un circuito convertido vuelve a dar su máquina), CLR o PRE que no llevan al primer estado, una entrada de reinicio que también entra a las compuertas…) lo dice en una frase; si se puede, muestra el diagrama (los estados que no se alcanzan ni al reiniciar ni al encender quedan fuera, también de la máquina que se crea, salvo que se marque «Mostrar estados inalcanzables», que los agrega punteados), trae los estados ya con nombre (S0, S1… en el orden en que se llega a ellos desde el reinicio), deja cambiar los nombres de entradas, salidas y estados y «Crear la máquina» la deja como pieza nueva en su pestaña en un solo paso de deshacer, con la casilla «Reemplazar la selección por la pieza» (apagada) para sacar lo leído; la vista previa del diagrama tiene el mismo zoom que la pestaña de la máquina
- Flip-flops D, JK, T y SR: el casillero «CLR y PRE» (Propiedades, apagado en uno nuevo) agrega dos entradas asíncronas, CLR abajo y PRE arriba, que valen 1 en alto y actúan al instante sin esperar el reloj: CLR = 1 lleva Q a 0, PRE = 1 lleva Q a 1, CLR gana si las dos valen 1, y mientras una esté en 1 los flancos se ignoran. Sin conectar valen 0; los circuitos de antes se abren y se guardan igual (no se agrega nada al archivo mientras el casillero esté apagado). Al importar de Logisim, sus entradas «reset» y «preset» conectadas pasan a CLR y PRE (antes se avisaba que VSim no las tenía), y al exportar vuelven a ser «reset» y «preset».
- Máquinas de estado, modo prueba: con las entradas o las salidas como bus, un doble clic en la celda de la fila del bus abre un campo para escribir el valor entero (`0x1F`, `1F h`, `0b101`, `0o17` o decimal, con `_` para separar, como en una Constante) y llena todos los bits en un solo paso de Deshacer; la fila muestra cada valor en hexadecimal. Ver [Modo prueba](docs/funciones/componentes.md#modo-prueba).
- Máquinas de estado, modo prueba: fila RST opcional (clic derecho en los nombres de las filas ▸ «Agregar la fila RST»); con RST en 1 en una columna la máquina queda en el estado inicial y el flanco no la mueve, como en la simulación. Es un campo opcional de la prueba en el archivo (formato 7, sin cambios para los archivos que no lo usan). Ver [Modo prueba](docs/funciones/componentes.md#modo-prueba).
- Máquinas de estado, modo prueba: «Comparar con» (en la barra violeta) corre al lado de la máquina un componente de este circuito con los mismos pines, con las mismas entradas por columna, el flanco de la máquina (solo ese: un circuito que cambia en el otro flanco se ve una columna adelantado, en rojo) y el RST de la fila RST; la tabla agrega una fila «Z del circuito» por salida y la columna donde el circuito difiere de la máquina se pone roja y cuenta como ✗ en la fila de ✓ / ✗, en el resumen y en la pestaña de la prueba. Sirve también para el circuito de un estudiante. La elección se guarda con la prueba (campo opcional `compareWith`, el formato 7 no cambia) y, si el componente ya no existe, el combo dice «(ya no existe)». Si el componente nunca se queda quieto (un reloj adentro), sus columnas sin valor dicen que no terminó a tiempo
- Máquinas de estado, Moore ⇄ Mealy: en Propiedades de la máquina, junto a «Tipo», el botón «⇄ Pasar a Mealy» (o «⇄ Pasar a Moore»; los dos si la máquina mezcla) mueve las salidas de los estados a las flechas, o al revés. Antes de aceptar, una vista previa muestra la máquina antes y después (cada miniatura con el zoom de la pestaña de la máquina: Ctrl+rueda, arrastrar, doble clic para verla entera), qué estados se juntan o se separan, las flechas «de lo contrario» que se agregan para que un estado que se queda siga igual, las salidas que cambian un flanco antes o después y las salidas del estado inicial que Mealy no puede mostrar antes del primer flanco. Aceptar es un solo paso de deshacer; durante el modo prueba el botón está apagado. Las pruebas se conservan y se vuelven a correr: si una salida esperada ahora falla, se ve.
- Dentro de una máquina de estados, Buscar, la lupa de accesibilidad, la herramienta de zoom y «Zoom a la selección»
  funcionan sobre el diagrama (antes estaban apagados con «Llega en una próxima versión»): Buscar encuentra estados,
  flechas, condiciones, salidas, notas y textos, y resalta y lleva a la vista cada coincidencia. Detalle en
  [Buscar, lupa y zoom en el diagrama](docs/funciones/componentes.md#buscar-lupa-y-zoom-en-el-diagrama).
- Dentro de una máquina de estados, Archivo ▸ Exportar ▸ «Imagen…» y «PDF…», «Imprimir…» y «Copiar captura» (con «El
  circuito visible») toman el diagrama solo, sin la onda ni la tabla de pruebas (antes estaban apagados). Detalle en
  [Exportar, imprimir y copiar el diagrama](docs/funciones/componentes.md#exportar-imprimir-y-copiar-el-diagrama).
- La IA (MCP) lee y arma máquinas de estados: `vsim_read_machine` lee una máquina entera (estados, flechas,
  condiciones, salidas, pines, pruebas guardadas con su resultado y problemas) y `vsim_edit_machine` crea una máquina
  con su pieza, agrega, renombra, mueve y borra estados y flechas, cambia condiciones, salidas y el estado inicial, y
  guarda pruebas. Cada llamada es un Ctrl+Z, se puede solo revisar, y en «Presentar» la máquina se arma estado por
  estado. Mientras pruebas una máquina («Probar…») la IA no la toca y dice por qué. Antes la IA solo podía colocar y
  conectar una máquina como pieza. Ver [Qué puede hacer la IA](docs/funciones/ia-mcp.md#qué-puede-hacer-la-ia).
- La IA (MCP) corre las pruebas de una máquina de estados (`vsim_run_machine_test`: una guardada, todas o una que da
  sin guardarla; dice el estado de cada columna, las salidas y qué esperado no salió) sin cambiar nada ni entrar al
  modo prueba, y convierte una máquina a circuito con las mismas opciones del asistente «Convertir a circuito…»
  (código de estados, flip-flops D, JK o T, compuertas): un componente con los pines de la máquina y una pieza suya,
  en un Ctrl+Z, y dice que VSim revisó que el circuito hace lo mismo que la máquina.
- Preferencias ▸ «Verilog»: el comando que corre Yosys (con «Probar») y el «Dibujar como» por defecto de la importación de Verilog, que antes solo se cambiaban desde la ventana de importar; el buscador de Preferencias la encuentra por «verilog» y por «yosys», y la ventana de importar ve el comando nuevo sin reiniciar.
- Archivo ▸ Importar ▸ «Verilog (beta)…»: dibuja un módulo de Verilog o SystemVerilog como un circuito nuevo de VSim. La ventana deja elegir «Dibujar como» («Bloques» o «Compuertas básicas», lo recuerda) y tiene dos caminos: «Importar archivos .v / .sv…», donde VSim corre Yosys por ti (lo busca como `yosys` o `yowasp-yosys`; con «Cambiar…» le escribes su comando y lo pruebas; sin él el botón queda apagado y la línea roja dice cómo instalarlo; el botón que sirve es el principal de la ventana), o «Importar JSON de Yosys…» para un JSON que ya hiciste, con «¿Cómo genero el JSON a mano?» plegado en la misma ventana y «Copiar» en el comando. Si los archivos tienen varios módulos principales posibles, pregunta cuál (con el que Yosys propone ya elegido); si el Verilog tiene errores, los lista como «archivo:línea — texto» con «Ver salida de Yosys» y no importa nada. La primera vez Yosys tarda en prepararse y el progreso lo dice; «Cancelar» detiene el proceso. Lo que no se pudo traducir, o no queda igual (valores iniciales, bits indefinidos, archivos que no se leyeron), queda en el informe de la importación y, si es una pieza, como un texto en el circuito. Los registros con reset a un valor distinto de 0, los desplazamientos a la derecha de un operando más ancho, `a[i]` con índice variable y las latches se importan fieles. El dibujo es rápido (una ALU de 8 bits en compuertas, en pocos segundos) y usa cables antes que túneles (la misma ALU, ninguno; un túnel nunca queda encima de un cable o una pieza), y «Cancelar» lo detiene de verdad; las entradas siguen el orden de los pines que alimentan, la realimentación pasa por debajo de los cables y una máquina sola se llama como el módulo.
- Primeros pasos: cinco páginas cortas, con una imagen de VSim cada una (poner las piezas, conectarlas, simular, mirar la tabla de verdad, seguir aprendiendo), con los atajos que tienes ahora en el texto, en el panel derecho: una sección más con su propio ícono (una banderita) en la tira, que nunca tapa el circuito. Al empezar, el panel se abre en ella (aunque estuviera oculto) y se ensancha para que quepa; al terminar («Saltar», «Empezar» en la última página o la × del encabezado), el ícono se va y el panel vuelve a como estaba (su sección, su ancho, oculto si lo estaba). Salen solos a quien usa VSim por primera vez (antes que las burbujas y el consejo del día; si abres VSim con un archivo, en el inicio siguiente), después de una pequeña ventana de bienvenida, un mensaje breve sin imagen, con «Empezar ›» (abre el paso 1 en el panel), «Más tarde» (vuelve en el inicio siguiente, sin límite; cerrar la ventana con su X o Esc es lo mismo) y «No volver a mostrar», y siempre con Ayuda ▸ «Primeros pasos» o Ctrl+K, que los abren directo en el paso 1, sin bienvenida (si ya están, vuelven a mostrar su sección; empezarlos así también cuenta como vistos, y la bienvenida ya no vuelve). Al empezar te dejan un circuito vacío llamado «Mi primer circuito» delante para trabajar: reutilizan la pestaña de delante si es un circuito vacío sin título y, si no, abren una nueva sin tocar tu trabajo. Hay unos por ventana de VSim: siguen en su página al cambiar de pestaña y aunque cierres la pestaña desde donde los abriste. Una barra de cinco pasos numerados, con su nombre corto, dice en qué página vas y deja saltar a otra con un clic (el encabezado del panel dice «Primeros pasos · n de 5»); un clic en la imagen la muestra en grande; con el foco en la página, ← → cambian de página y Enter aprieta el botón con foco; Tab llega también a los pasos y a la imagen, que se usan con Enter o la barra espaciadora. «◎ Muéstrame dónde» hace parpadear tres veces un anillo naranja sobre lo que nombra la página (apagado, con su motivo, si no se ve) y «▸ Pruébalo con este circuito» carga su circuito, sin guardar, en una pestaña propia que reutiliza en cada clic mientras no la cambies (si la cambias o la cierras, abre otra; tu trabajo no se pierde), hace parpadear las piezas cargadas, queda apagado en la primera página si ya tienes un circuito vacío abierto y en la cuarta abre además Lógica ▸ Tabla de verdad. Ver [Primeros pasos](docs/funciones/interfaz-preferencias-y-sesion.md#primeros-pasos).
- Minimapa y flechas de borde: cuando el circuito no cabe en el panel aparece un mapa en una esquina, con un recuadro que muestra dónde estás y puntos rojos en los problemas. Un clic salta ahí, el recuadro se arrastra y la rueda acerca; al pasar el puntero, un globo nombra lo que hay debajo. Las notas y los textos sueltos se dibujan como cajas tenues del tamaño que tienen. La barra «Mapa» se arrastra y se pega a las esquinas, ⤢ cambia entre tres tamaños, «–» lo contrae a un botón y el clic derecho ofrece «Mover a», «Tamaño» y «Contraer». Flechas en los bordes dicen cuántas piezas quedan fuera en esa dirección (en rojo si hay un problema) y llevan a la más cercana con un clic; al pasar el puntero solo se aviva la que tocas. Ver ▸ Mostrar ▸ «Minimapa» apaga las dos cosas; no salen en las capturas, y funcionan en cada panel de una vista dividida y en las pestañas de las máquinas de estado. Con un consejo del día y una burbuja de «Qué hay de nuevo». Ver [Minimapa y flechas de borde](docs/funciones/interfaz-preferencias-y-sesion.md#minimapa-y-flechas-de-borde).

### Cambiado

- Editar y el clic derecho de una pieza o de una selección: «Rotar ↻» y «Rotar ↺» pasan a un submenú «Rotar y espejar ▸» (con «Espejar ↔» y «Espejar ↕»); las teclas R y Mayús+R siguen igual. Al colocar o pegar, la barra de gestos dice también las teclas de espejar.
- Máquinas de estado, «Convertir a circuito…», paso «Ecuaciones» con un flip-flop por estado: las tarjetas son de la familia de las de Karnaugh, sin mapa. Cada término de la ecuación tiene su color y su línea debajo con una pastilla del mismo color; al pasar el mouse por un término o por su línea se marcan los dos, y un clic lo deja fijo (también en las salidas). Las entradas de un bus se llaman en las ecuaciones, tablas y mapas como en las condiciones (`s0`…`s9`), no `in0`…`in9`.
- Máquinas de estado, modo prueba: «Comparar la máquina con:» se explica mejor (su ayuda dice que pone al lado de la máquina un componente de este circuito, con las mismas entradas, y que la columna se pone roja donde da otra cosa); con una comparación activa las filas se llaman «Z de la máquina», «Z de «Detector 11 · circuito»» (el nombre del componente comparado; los nombres largos se cortan con «…» y se ven enteros al pasar el puntero) y «Z esperada», las filas violetas dicen al pasar el puntero qué muestran, y el resumen separa las dos causas cuando pasan juntas («· flanco 2: la máquina dio Z = 0 y esperabas 1 · flancos 3–8: el circuito da distinto que la máquina»). «Convertir a circuito…» deja las pruebas guardadas de la máquina que no comparaban con nada comparando con el circuito nuevo, en el mismo paso de deshacer que lo crea (con Esc no cambia nada), y el paso 5 lo dice.
- Karnaugh, tabla de verdad y expresiones: las compuertas (AND / OR / NOT, Solo NAND, Solo NOR) se eligen en un desplegable «Compuertas:» en vez de tres botones, el mismo que ofrece «Convertir a circuito» de las máquinas de estado.
- Máquinas de estado, «⇄ Pasar a Mealy» / «⇄ Pasar a Moore»: la vista previa cabe en la pantalla (a lo más un 85 % de ella, también en una de 1366 × 768, donde antes las miniaturas se cortaban a la derecha y la ventana no cabía de alto). «Antes» y «Después» van siempre una al lado de la otra, la mitad del ancho cada una (las máquinas anchas, como «Portón» y «Cerradura», ya no se apilan), con la forma de las máquinas y sin la franja vacía bajo el diagrama; abren con las dos máquinas enteras, crecen y se encogen con la ventana, y en una pantalla baja ceden ellas el espacio, así el texto y Aceptar / Cancelar siempre se ven. Las dos se mueven juntas: acercar, alejar o arrastrar una hace lo mismo en la otra. Ver [Pasar de Moore a Mealy y al revés](docs/funciones/componentes.md#pasar-de-moore-a-mealy-y-al-revés).
- Máquinas de estado: los diagramas de solo lectura (las miniaturas de «⇄ Pasar a Mealy» / «⇄ Pasar a Moore», el paso «Diagrama» de «Convertir a circuito…» y «¿Qué máquina es?») tienen en su esquina una barra de zoom (alejar, el porcentaje, acercar y «Ver todo el diagrama»): se ve el zoom y se cambia sin saberse los gestos. Ver [Convertir a circuito](docs/funciones/componentes.md#convertir-a-circuito).
- Máquinas de estado, «⇄ Pasar a Mealy» / «⇄ Pasar a Moore»: la vista previa se abre centrada en la ventana de VSim (antes arriba a la derecha, sobre el botón); las miniaturas «Antes» y «Después» abren con la máquina entera (antes «Amarillo» del «Semáforo» quedaba cortado); y «Ctrl+rueda: acercar · arrastrar: mover · doble clic: ver todo» es una línea tenue bajo las dos, en vez de una ayuda flotante que tapaba el texto. Ver [Pasar de Moore a Mealy y al revés](docs/funciones/componentes.md#pasar-de-moore-a-mealy-y-al-revés).
- Máquinas de estado, «⇄ Pasar a Mealy» / «⇄ Pasar a Moore»: la máquina convertida escribe solo las salidas en 1, como las escribes tú (`/ V=1` en vez de `/ R=0, A=0, V=1`); una salida que no se escribe vale 0, así que la máquina hace lo mismo. Ver [Pasar de Moore a Mealy y al revés](docs/funciones/componentes.md#pasar-de-moore-a-mealy-y-al-revés).
- Máquinas de estado: «Duplicar como otra máquina», «Convertir a circuito…» y «¿Qué máquina es?» ▸ «Crear la máquina» ya no ponen la pieza nueva solos (podía caer sobre cables y quedar conectada a las salidas de la máquina): dejan el editor poniéndola, como al elegirla en la paleta, y la barra de estado dice «Haz clic donde quieras poner…» y «Esc cancela». Con Esc, un clic derecho o elegir otra herramienta no se agrega nada y la barra de estado lo dice. Ver [Convertir a circuito](docs/funciones/componentes.md#convertir-a-circuito).
- Máquinas de estado: «Probar…» de la barra de arriba dice en su ayuda por qué está apagado («Ya estás probando»), como los demás botones.
- Máquinas de estado: dos o más flechas de un estado a sí mismo puestas del mismo lado (arriba, a la derecha, abajo o a la izquierda) ya no quedan una sobre otra: se abren en abanico alrededor de ese lado, con sus condiciones separadas. Ver [Dibujar el diagrama](docs/funciones/componentes.md#dibujar-el-diagrama).
- Máquinas de estado: la condición de cada flecha se dibuja sobre una placa del color del fondo y por encima de todas las flechas, así una flecha que pasa por detrás de una condición larga no cruza sus letras. Ver [Dibujar el diagrama](docs/funciones/componentes.md#dibujar-el-diagrama).
- Máquinas de estado: los avisos y textos que nombran un estado, un pin o una máquina (los problemas, «Convertir a circuito…», «¿Qué máquina es?», el cambio Moore ⇄ Mealy, el modo prueba) ponen el nombre entre comillas, para que se note que es un nombre: «El estado «Falla» no se alcanza desde el inicio.».
- Máquinas de estado: el diagrama de solo lectura (los pasos de «Convertir a circuito…», «¿Qué máquina es?» y las miniaturas de «⇄ Pasar a Mealy» / «⇄ Pasar a Moore») se dibuja igual que en la pestaña de la máquina, con los mismos colores y letras y los problemas en rojo o amarillo con su «!» (antes se dibujaba como la imagen exportada, sin ellos). Ver [Convertir a circuito](docs/funciones/componentes.md#convertir-a-circuito).
- Máquinas de estado: el diagrama ya no se pierde al mover la vista. En los diagramas de solo lectura (pasos de «Convertir a circuito…», «¿Qué máquina es?», miniaturas Moore ⇄ Mealy) uno que cabe queda al centro y no se arrastra, y uno más grande se mueve solo hasta su borde; en la pestaña de la máquina la vista se detiene cuando lo que se ve del diagrama mide un cuarto de la vista (o se ve entero, si es chico), dejando espacio para dibujar al lado. Ver [Dibujar el diagrama](docs/funciones/componentes.md#dibujar-el-diagrama).
- Máquinas de estado: en los diagramas de solo lectura el puntero es la cruz de «Mover vista» cuando hay algo que mover (el diagrama no cabe entero, por ejemplo después de acercar) y la flecha de siempre cuando cabe. Ver [Convertir a circuito](docs/funciones/componentes.md#convertir-a-circuito).
- Máquinas de estado, «Convertir a circuito…», paso «4 Ecuaciones»: cada tarjeta usa el ancho: el mapa de Karnaugh va a la izquierda y la ecuación con sus líneas a su derecha, arriba (antes el mapa quedaba a la derecha, con la mitad izquierda vacía, y cada tarjeta era muy alta). Si al lado no cabe (los dos mapas de 5 variables o una ventana angosta) los mapas van arriba, a la izquierda, y la ecuación debajo. Ver [Convertir a circuito](docs/funciones/componentes.md#convertir-a-circuito).
- Máquinas de estado, «Convertir a circuito…», paso «5 Crear»: más ordenado. Las etiquetas del formulario (Nombre, Flip-flops, Compuertas, Código) van en una columna alineadas a la derecha y el nombre tiene un ancho razonable; «Lo que se va a crear» es un recuadro con los flip-flops, las compuertas y los pines como fichas (`CLK` `RST` `x` `Z`); la revisión es un aviso verde con ✓ cuando pasa y rojo con dónde difiere cuando no; y todo queda arriba sin estirarse en una ventana maximizada. Ver [Convertir a circuito](docs/funciones/componentes.md#convertir-a-circuito).
- Pestañas: la activa se nota más. Es un poco más alta que las otras, su nombre va en negrita y su fondo se une con el editor de abajo, sin línea entre los dos; las demás quedan más hundidas. Conserva la franja y el tinte del color de su circuito, y activar una pestaña no mueve las otras. Ver [Pestañas](docs/funciones/interfaz-preferencias-y-sesion.md#ventanas-y-pestañas).
- Importar de Logisim: al colocar cada pieza VSim prueba también sus versiones espejadas (por ejemplo, un separador cuyos extremos salen al revés) y elige la que deja los extremos de sus patas más cerca de los cables de Logisim (mide la distancia, no cuenta los cables que se agregarán; girar cuesta más que espejar). Las piezas que VSim nunca espeja (Terminal, Teclado, UART, displays de 7 segmentos, Matriz LED, Diagrama de tiempo, interruptores y LEDs) solo prueban los giros. Exportar a Logisim: un multiplexor, demultiplexor o decodificador espejado sale con `selloc=tr`; cualquier otra pieza espejada sale sin espejar (girada media vuelta donde Logisim puede girarla) y el informe de la exportación lo avisa.

### Arreglado

- Formas de onda: con nada elegido, Esc, Supr y Retroceso con el foco en los nombres o en las ondas siguen de largo al editor (Esc cancela una pieza que se está colocando y sale del modo presentación).
- Máquinas de estado, Propiedades de una pieza dentro de un subcircuito: «Pruebas» compara con los componentes del circuito entero, igual que la pestaña de la máquina.
- Máquinas de estado, «Convertir a circuito…»: con Mayús se pueden colocar varias copias; la segunda ya no se rechaza como «la máquina cambió».
- Novedades de 0.10: el globo de Verilog nombra el ítem del menú tal como es, «Verilog (beta)…».
- Máquinas de estado, «Comparar con»: cuando no se puede comparar, la barra y Propiedades dicen una frase traducida en vez del mensaje interno del error (queda en el registro).
- Las ventanas de configurar piezas se ajustan a la pantalla antes de fijar su tamaño mínimo.
- Máquinas de estado, «Comparar con»: si la corrida del componente falla (por ejemplo, tiene adentro una pieza que VSim no conoce), la barra del modo prueba dice «No se pudo comparar con este componente:» y el motivo, y «Pruebas» en Propiedades lo agrega («1 prueba: pasa ✓ · no se pudo comparar (…)»); antes la fila violeta se quedaba esperando y Propiedades seguía diciendo «pasa ✓». Mientras la comparación corre, Propiedades dice «comparando…» en vez de adelantar un ✓. Editar un componente que el comparado usa adentro vuelve a correr la comparación (antes quedaba el resultado viejo), y las herramientas de la IA que corren pruebas (`vsim_read_machine`, `vsim_run_machine_test`) ya no frenan la ventana mientras comparan. Detalle en [Comparar con](docs/funciones/componentes.md#modo-prueba).
- Máquinas de estado, modo prueba, «Comparar con»: una columna roja (el circuito dio otra cosa que la máquina) ahora cuenta como ✗ en todos lados, no solo en la pestaña de la prueba y su resumen. Propiedades de la máquina y de la pieza («Pruebas: 1 prueba: falla ✗»), las pestañas de las pruebas que no están elegidas y lo que contestan las herramientas de la IA (`vsim_run_machine_test` y `vsim_read_machine`: el veredicto FAIL y, en `comparedDifferences`, dónde difiere el circuito) coinciden con la tabla; antes decían que la prueba pasaba. Detalle en [Comparar con](docs/funciones/componentes.md#modo-prueba).
- Mapas de Karnaugh (el asistente de Karnaugh y las tarjetas de «4 Ecuaciones» de «Convertir a circuito»): las variables de la esquina («Q1», «Q0,x» y la diagonal) ya no se montan sobre los códigos «00» de las columnas ni de las filas con la interfaz al 200 %, y quedan con aire al 100 %; el espacio de la esquina se calcula con el tamaño de la letra y alcanza para nombres largos («Q2,Q1») y para los mapas de a mitades de 5 variables.
- Máquinas de estado, ejemplos «Semáforo», «Detector de secuencia», «Detector 11», «Portón» y «Cerradura»: la nota amarilla «Qué probar» se cortaba al final («…al lado de la…»); ahora es más alta y se lee entera, también con una letra más grande que la de tu sistema. Una prueba revisa que todas las notas de todos los ejemplos se lean enteras.
- Máquinas de estado, «¿Qué máquina es?» con «Mostrar estados inalcanzables»: un estado sin alcanzar se ve con línea punteada, sin el anillo amarillo ni el «!» de problema (ya lo dicen las líneas y la palabra «sin alcanzar»), y la lista de estados deja ver «sin alcanzar» completo, también con la interfaz al 200 %.
- Flip-flops D, JK, T y SR con «CLR y PRE»: los nombres CLR y PRE se escriben fuera del cuerpo, junto a su pin (PRE arriba a la derecha, CLR abajo a la izquierda), y ya no se montan sobre el triángulo del reloj ni sobre J, K, S, R, Q o Q̅.
- Máquinas de estado, «⇄ Pasar a Moore»: el estado nuevo de una separación (`S1'`) ya no queda encima ni pegado al original: va al lado, en un lugar libre que no tapa ningún estado, sus salidas ni las notas, del lado de donde le llegan sus flechas. Ver [Pasar de Moore a Mealy y al revés](docs/funciones/componentes.md#pasar-de-moore-a-mealy-y-al-revés).
- Máquinas de estado, «⇄ Pasar a Moore»: una máquina de Moore pasada a Mealy y de vuelta a Moore vuelve a ser la misma. Antes el estado inicial se separaba en dos (en el «Semáforo», «Rojo» con todas las luces apagadas y «Rojo'» con la roja) y la prueba guardada fallaba; ahora, si todas las flechas que llegan al estado inicial dan las mismas salidas, al reiniciar las muestra también y no se separa. Ver [Pasar de Moore a Mealy y al revés](docs/funciones/componentes.md#pasar-de-moore-a-mealy-y-al-revés).
- Máquinas de estado, «Convertir a circuito…», paso «5 Crear»: la ayuda ya no dice que la copia se pone al lado de la máquina, sin conectar y seleccionada: dice lo que pasa de verdad, que el componente queda en el puntero, un clic lo pone donde quieras, Esc cancela y un solo Deshacer lo quita.
- Máquinas de estado: la imagen, el PDF y la impresión de un diagrama ya no muestran la ✕ y el «–» de las notas, que solo sirven en la pestaña.
- Máquinas de estado, modo prueba: el resumen de una prueba con un ✗ vuelve a tener su espacio antes de « · en el flanco…» (decía «1 ✗· en el flanco 2…»).
- Máquinas de estado, ejemplos: la nota del diagrama de «Semáforo» y de «Detector de secuencia» ahora se lee en inglés cuando la interfaz está en inglés (antes siempre estaba en español). Ver [Ejemplos](docs/funciones/ejemplos.md).
- Máquinas de estado: una flecha entre dos estados ya no guarda el lado de una vuelta que tuvo antes: ese lado solo existe en las flechas de un estado a sí mismo.
- Máquinas de estado: deshacer la creación de una máquina cuya pieza estaba elegida, con Propiedades abierto, ya no da un error al tratar de renombrar una máquina que ya no está.
- Máquinas de estado, «Convertir a circuito…», paso «3 Tabla de transición»: con una tabla demasiado larga para mostrarla ya no queda una caja vacía con una línea chica debajo, sino un aviso ámbar «⚠ La tabla tiene N filas…» con el botón «Ver las ecuaciones» (la conversión igual funciona). Además la ventana ya no se desplaza entera: la barra de pasos y los botones quedan siempre a la vista, y ningún paso muestra una barra de desplazamiento propia (los textos se acomodan al ancho; solo las listas, como la tabla, las tarjetas de ecuaciones y los avisos del diagrama, se desplazan en su propio recuadro). Ver [Convertir a circuito](docs/funciones/componentes.md#convertir-a-circuito).
- Importar Verilog: la ventana dice, bajo «Importar archivos .v / .sv…», que se elijan todos los archivos del circuito (se pueden marcar varios) y no el testbench. Si falta el archivo de un módulo, el diálogo de errores dice «contador.sv:12 — usa el módulo sumador, que no está en los archivos elegidos. Elige también el archivo que lo define.» en vez del texto de Yosys; si Yosys se cae leyendo un testbench, una sola fila lo explica y pide quitarlo (antes mostraba el texto de la traza de WebAssembly); la línea «Design elaboration failed» ya no se cuenta como un error más y la salida de Yosys plegada ya no es altísima para cuatro líneas.
- Importar Verilog: menos espacio vacío entre las columnas de piezas: cada hueco es tan ancho como los cables que suben o bajan en él (dos que no se topan comparten carril), no un carril por señal. Un diseño de 32 bits en «Bloques» queda de la mitad de ancho y con un tercio del largo de cables; los ejemplos chicos, un poco más angostos.
- Importar Verilog: los diseños con registros que vuelven a varias piezas (un diseño de 32 bits en «Bloques») se leen mejor: la realimentación de un registro es una sola vuelta por debajo del circuito con un cable corto que sube a cada pieza, en vez de una vuelta por pieza.
- Importar Verilog en «Bloques»: preguntar si un bus entero es 0 (`listo = RY == 0`), no es 0 o es todo unos ya es un solo «Comparador» contra una «Constante», no un separador de bus con sus 32 cables abiertos hacia un árbol de compuertas OR.
- Importar Verilog: un diseño con submódulos ya no avisa «No se pudo traducir: $scopeinfo» ni deja ese texto en el lienzo: `$scopeinfo` es la nota con que Yosys recuerda dónde estaba cada submódulo después de juntarlos en uno, no una pieza del circuito, y se deja fuera sin avisar.
- Importar Verilog: un diseño grande en «Compuertas básicas» (un diseño de 32 bits con un multiplicador en serie, unas mil compuertas) ya no se queda dibujando para siempre: tardaba más de veinte minutos y ahora unos segundos. Un cable que tendría que buscar su camino desde muy lejos, o cuya búsqueda se alarga, se une con un túnel, y la importación siempre termina. Los ejemplos se dibujan como antes, salvo unos pocos cables de la ALU de 8 bits y del contador con comparadores en compuertas, que toman otro camino igual de corto (y la ALU se dibuja más rápido).
- Importar Verilog: la ayuda «¿Cómo genero el JSON a mano?» se ve ordenada: una lista chica «Archivos:» (`.v` o `.sv`), el comando en una caja de código con el alto de sus líneas y el botón «Copiar» de tamaño normal en su esquina de abajo a la derecha (antes el botón ocupaba todo el ancho y el comando una zona enorme).
- Importar Verilog: los túneles ya no se cuentan como avisos «Aproximado»: son una sola línea informativa («Conexiones por túnel (10): …», en la barra de estado si no hay nada más que contar, sin abrir ventana) y llevan el nombre de la señal de Verilog más cercana (`y[3]·1`) en vez de `and_1`. El informe de la importación (también el de Logisim) se ajusta a su contenido en vez de abrirse enorme, y ya no recuerda un tamaño propio.
- Importar Verilog: un `.sv` que slang rechaza pero Yosys lee bien con su lector clásico (por ejemplo, una señal `wire` leída en un bloque `initial`: «reading net state during design initialization unsupported») ya se importa: VSim repite la corrida con `read_verilog -sv`. Si los dos lectores lo rechazan, el diálogo de errores muestra los de slang.
- Importar Verilog: los módulos con bloques `always` (como un semáforo) ya se leen; antes Yosys los rechazaba al listar los módulos. El diálogo de errores de Yosys es una lista compacta de filas «archivo:línea — texto» con «▸ Ver salida de Yosys» plegado, en vez de dos áreas enormes.
- Importar Verilog: VSim pide Yosys 0.67 o más nueva (la primera con `read_slang` incluido). Sin comando escrito, si el `yosys` del sistema es más viejo y está `yowasp-yosys`, VSim usa ese. Con una más vieja, la línea de la ventana y «Probar» dicen «Tu Yosys es la 0.50; VSim necesita la 0.67 o más nueva.», el botón de archivos queda apagado y aparece «Cómo instalarlo», en vez de fallar después con un error de Yosys en inglés. Un Yosys que no tiene `read_slang` («No such command: read_slang») ya no deja sin importar los `.sv`: VSim repite la corrida con el lector clásico, como cuando slang rechaza el archivo.
- Importar Verilog: la fila «Dibujar como» sigue el tamaño de la interfaz (su hueco no se achicaba al agrandarla), y Preferencias ya no deja un hilo de «Probar» por cada vez que se abre; si Yosys no termina al cancelar, VSim espera un instante a que muera antes de borrar su carpeta temporal.
- Importar Verilog: cuando Yosys falla escribiendo algo que no es una línea `ERROR` ni una caída (por ejemplo un `docker run` que no arranca), el diálogo ya no dice «Yosys se cayó… quita el testbench»: dice que terminó con un error (con su código) y manda a «Ver salida de Yosys». Lo de «se cayó» queda para las trazas de WebAssembly y de Python.
- Tabla de verdad en tema claro: las filas que no son la de las entradas actuales ya no se pintan blanco sobre blanco (se veía solo la fila actual).
- «Probarlo» de un consejo del día que abre un circuito vacío ya no cierra VSim: en una ventana que solo tenía el circuito nuevo sin tocar del primer inicio, se cerraban los dos (el nuevo también contaba como «sin tocar») y con ellos la ventana. Ahora solo se cierra el que no tocaste.

## Versión 0.9 — 2026-11-23

Máquinas de estado: se dibujan con sus estados, flechas y salidas, son una pieza del circuito que simula sola y se
prueban con su tabla en el modo prueba. Menús y Preferencias reordenados, la interfaz de 75 % a 200 % con la paleta a
la medida, lupa, resaltar la red al pasar el puntero, Ctrl+T y Ctrl+Mayús+T para abrir y reabrir pestañas, y una
larga cacería de bugs.

### Agregado

- Interfaz al 75 %: «Tamaño de la interfaz» (Preferencias ▸ Aspecto ▸ Ventana) suma 75 %, para pantallas chicas o para que quepa más circuito; ahora va de 75 % a 200 %. Con menos de 100 % solo se achican las letras; las letras derivadas más chicas (hoja de atajos, créditos, consejos) no bajan entonces de 9 px. «En modo presentación» sigue ofreciendo solo tamaños mayores que 100 %.
- Máquinas de estado, ejemplos: Archivo ▸ Ejemplos ▸ «Máquinas de estado» tiene «Semáforo» (una máquina de Moore con rojo, verde y amarillo que cambia con cada bajada del reloj) y «Detector de secuencia» (una máquina de Mealy que enciende `Z` cuando `x` llega con 1, 0, 1, con las secuencias traslapadas); cada uno trae una nota adhesiva que dice qué probar, una nota en el diagrama y su prueba en la máquina, con todo ✓. Hay también un consejo del día sobre las máquinas de estado y una burbuja en «Qué hay de nuevo». Ver [Ejemplos](docs/funciones/ejemplos.md).
- Máquinas de estado: «Reabrir pestaña cerrada» (Ctrl+Mayús+T) de una máquina que estaba en modo prueba la trae sin el modo prueba y un aviso lo dice: «Se reabrió sin el modo prueba: tus pruebas quedaron como elegiste al cerrar».
- Máquinas de estado: en el árbol del circuito, la pieza de una máquina se despliega en sus estados (un punto del color de cada uno, el inicial marcado, los problemas en rojo o dorado con «!») y un grupo «Notas (n)»; un clic en un estado o nota entra a la máquina y lo elige, y «Buscar en el circuito» encuentra estados por su nombre.
- Máquinas de estado: texto libre en el diagrama, como el «Texto» del circuito: «Texto» en la paleta del diagrama (o el de la barra de herramientas) y un clic abren el editor de varias líneas; el texto se mueve, se elige con el ratón y el rectángulo, se borra, se copia, corta, pega y duplica (también entre un circuito y una máquina, con sus colores), tiene en Propiedades sus líneas y los colores «Fondo», «Letra» y «Borde», y se guarda con la máquina (un campo opcional: un archivo sin él no tiene textos). No cambia lo que hace la máquina. Ver [Colores y notas](docs/funciones/componentes.md#colores-y-notas).
- Máquinas de estado: en la paleta, Memoria ▸ «Máquina de estados» crea, con un clic en el lienzo y un solo paso de deshacer, un componente cuyo interior es un diagrama de estados y flechas, con nombre («Máquina 1», «Máquina 2»…, que se cambia en Propiedades: «Nombre» en su pestaña o «Nombre de la máquina» en su pieza, en un paso de deshacer y con las reglas del nombre de un componente, también frente a «Mis componentes»; una máquina que está en «Mis componentes» se renombra desde la paleta) y su entrada en «Componentes de este circuito». También se puede arrastrar desde la paleta al lienzo (un paso de deshacer, queda elegida); soltarla sobre el diagrama de una máquina no crea nada y la barra de estado dice por qué. Se entra con doble clic a su pestaña, donde se dibuja: doble clic en el vacío crea un estado (`S0`, `S1`, …; un nombre largo se parte en hasta tres líneas dentro del círculo, que crece hasta una vez y media), arrastrar desde su centro lo mueve, y desde su borde (que se ilumina al acercarse) hasta otro estado, o de vuelta al mismo, crea una flecha cuya condición se abre para escribirla. Doble clic en una condición o en un estado la edita en línea (Enter confirma, Esc cancela); clic, Mayús+clic y el rectángulo eligen, y Supr, Retroceso o la tecla que le des a «Borrar» en Atajos de teclado borran (un estado se lleva sus flechas). Copiar, Cortar, Pegar, Duplicar y Seleccionar todo (Ctrl+C, X, V, D y A) actúan en el diagrama: los estados elegidos viajan con las flechas que los unen, se pegan con nombres libres («S3», «AMARILLO (2)») corridos hacia abajo y a la derecha hasta quedar sin tocar ningún estado, también en otra máquina, cada uno en un paso de deshacer; un circuito no recibe estados ni el diagrama piezas, y la barra de estado dice por qué. Una máquina tiene como mucho 64 estados, 16 entradas y 16 salidas: lo que no cabe (al pegar, un estado nuevo, un nombre nuevo en una condición o una salida) no se agrega y se dice por qué. Una flecha que pasaría por detrás de un tercer estado se dibuja curva y se elige con un clic en su línea (si dos se cruzan, la más cercana al puntero). La paleta tiene «Estado» y «Transición», y Editar tiene «Nuevo estado», «Nueva transición» y «Escribir el nombre, la condición o la nota». Propiedades muestra el nombre, las salidas `Z=1, Y=0` y «Estado inicial» de un estado, y la condición de una flecha con lo que tenga mal (una condición que no se entiende se guarda igual, en rojo). Un nombre nuevo en una condición o en una salida agrega su pin a la pieza; cada cambio es un paso de deshacer. La pieza se simula directo (`RST`, y `CLK` en el flanco de bajada, como los flip-flops) y su cara muestra, con hasta 4 estados, su diagrama en miniatura con el estado en que está y la flecha que tomará en el próximo flanco en naranja, y con más, el nombre del estado actual en grande y «próximo → S8»; abajo, «S0 → S1». La pieza mide al menos 12 × 8 cuadros y solo crece con los pines; cada copia tiene su propio estado. Una flecha también lleva salidas de Mealy: en línea se escribe `x / Z=1` (todo en un solo paso de deshacer; si las salidas están mal, no se acepta y dice por qué; bajo el editor y en Propiedades se lee «condición / salidas — por ejemplo x / Z=1», y un `Z=1` sin la barra da un problema que propone «/ Z=1») y Propiedades tiene «Salidas (Mealy)»; la salida cambia apenas cambia la entrada, sin esperar el flanco, y sin flecha elegida Propiedades dice si la máquina es Moore, Mealy o Moore y Mealy. Propiedades ya no pierde lo que escribes cuando la máquina cambia por otro lado ni al hacer clic en otra cosa, y el foco se queda en el campo después de Enter. Bajo el diagrama, la pestaña muestra la onda de la copia por la que se entró: sus entradas, «estado» con los nombres de los estados y sus salidas, grabadas desde «Reiniciar» aunque la pestaña esté cerrada; es el panel de Formas de onda de esa pestaña (Ver ▸ Paneles ▸ Formas de onda, «Ocultar», el 📌 y el borde de abajo del modo presentación), y el panel del circuito no muestra esas filas; cada fila guarda sus últimos 8.192 cambios y un circuito graba hasta 512 filas de máquinas (una copia que pasa de ahí lo dice en su onda) ([La onda de la máquina](docs/funciones/componentes.md#la-onda-de-la-máquina)). Clic derecho en la pieza ▸ «Ver estados y salidas en formas de onda» (también arriba de la onda de la máquina) agrega al panel de Formas de onda del circuito una fila con el estado, escrita con los nombres de los estados, y una por salida, en un paso de deshacer y guardadas con el circuito; «Mostrar en el circuito» en la fila del estado elige la pieza, y el clic derecho en una fila de la onda de la máquina muestra sus acciones apagadas, diciendo por qué. Lo que una máquina tiene mal aparece en Problemas con su nombre: errores (sin estados, sin estado inicial, una condición que no se lee, dos flechas sin condición, dos flechas que se cumplen a la vez con las entradas que lo muestran, una condición que lee una salida, `CLK` o `RST`, nombres más allá de 16 entradas o salidas, y en un archivo hecho a mano más estados, entradas, salidas o pruebas que el máximo, que se abre igual sin perder nada) y avisos (un estado al que no se llega, un estado que para algunas entradas se queda, una salida sin valor, una entrada sin usar, una flecha que contradice la salida de su estado, y por copia una entrada o el reloj sin 0 ni 1); la IA lee las mismas filas ([Problemas de una máquina](docs/funciones/componentes.md#problemas-de-una-máquina)). En el diagrama, las flechas y los estados con un problema brillan en rojo (error) o amarillo (aviso, bien distinto del naranja del estado activo), con una insignia «!», y al pasar el puntero dicen qué tienen; Propiedades lista los problemas de lo elegido o, sin nada elegido, los de la máquina con un «Ver» cada uno; F8 y Mayús+F8 recorren en su pestaña los problemas de la máquina; un clic en Problemas abre la pestaña de la máquina en la copia correcta y elige lo que está mal, y la pieza de una máquina con un error lleva el triángulo rojo en el circuito ([Los problemas en el diagrama](docs/funciones/componentes.md#los-problemas-en-el-diagrama)). «Desarmar» y «Actualizar componente…» no se usan con una máquina y dicen por qué, «Mirar adentro» no se ofrece sobre ella, y al exportar a Logisim una máquina pasa como una caja vacía con sus pines, con un aviso en el informe. Ver [Máquinas de estado](docs/funciones/componentes.md#máquinas-de-estado).
- Máquinas de estado e IA: al leer un circuito, la IA ve una máquina como tal (su nombre, si es Moore, Mealy o mixta, sus estados, flechas, entradas y salidas, y en qué estado está mientras se simula); puede ponerla, moverla, conectarla y borrarla entera como cualquier componente, y cuando intenta cambiarla por dentro (su forma como componente, o su interior desde un lugar de la lista de lugares, que ahora marca cuáles son máquinas) se le dice con claridad que todavía no puede editar máquinas de estado, también cuando solo pide revisar el cambio sin hacerlo.
- Máquinas de estado (pines y bus): Propiedades de la máquina tiene su lista de pines (cada uno con dónde se usa): renombrar en todas partes sin perder los cables, agregar, quitar los que no se usan, cambiar el orden arrastrando o con Alt+↑ / Alt+↓, «Como un bus» (`in[1:0]`, con su onda por nombre en la pestaña de la máquina) y el «Flanco» de reloj, con los límites a la vista. Propiedades de la pieza muestra primero su nombre y un resumen de sus entradas, salidas, estados, tipo y flanco, con «Entrar ↘ para cambiarlas»; «Duplicar como otra máquina» crea una variante independiente (clic derecho en la pieza o en la paleta, o Editar); renombrar una máquina que está en «Mis componentes» la renombra también ahí. Cada estado puede tener su propio color (ocho a elegir), que se ve en el diagrama, en la pieza y en las formas de onda, y la flecha del estado inicial parte de un punto lleno. Notas adhesivas en el diagrama: se pegan con la herramienta «Nota», se mueven, cambian de tamaño y color, y se copian con los estados. Las etiquetas Moore y Mealy, siempre visibles en el diagrama, muestran qué tipo de salidas usa. Ver [Pines y bus](docs/funciones/componentes.md#pines-y-bus), [Propiedades de la pieza](docs/funciones/componentes.md#propiedades-de-la-pieza), [Colores y notas](docs/funciones/componentes.md#colores-y-notas) y [Moore o Mealy](docs/funciones/componentes.md#moore-o-mealy).
- Reabrir pestaña cerrada: Ventana ▸ «Reabrir pestaña cerrada» (Ctrl+Mayús+T) trae de vuelta lo último que cerraste, y otra pulsación lo anterior (hasta 20): una pestaña vuelve a su lugar del grupo con su zoom y los valores de su pieza, un grupo entero a su lugar entre los grupos, y una ventana entera como una ventana nueva donde estaba; si su ventana ya no está, a la ventana donde pulsaste. Un circuito ya cerrado vuelve desde su archivo; si lo cerraste con «No guardar» un aviso dice que volvió como estaba guardado y a qué hora, y lo que no puede volver (un circuito que nunca se guardó, un archivo que ya no está, un componente que ya no está en su circuito) se avisa sobre el circuito y deja paso al anterior. Apagado con su razón cuando no hay nada cerrado. La hoja de atajos («?») tiene un grupo Ventana con Ctrl+T y Ctrl+Mayús+T, ahora oscurece toda la pestaña (paneles de los lados incluidos) para que la tarjeta quepa sin cortar nombres, y sus filas van con letra un poco más chica. Un aviso sobre el circuito que no cabe a lo ancho (una interfaz al 200 %) se parte en líneas en vez de cortarse. Con un consejo del día y una burbuja de «Qué hay de nuevo» en Ventana. Ver [Ventanas y pestañas](docs/funciones/interfaz-preferencias-y-sesion.md#ventanas-y-pestañas).
- Nueva pestaña vacía: Ventana ▸ «Nueva pestaña vacía» (Ctrl+T) abre un circuito nuevo y vacío en la ventana, justo después del grupo de la pestaña activa (Archivo ▸ Nuevo, Ctrl+N, lo sigue poniendo al final). El botón «+» de las pestañas y el doble clic en la parte vacía de la fila hacen lo mismo, y su tooltip muestra la tecla de Ctrl+T. Ver [Ventanas y pestañas](docs/funciones/interfaz-preferencias-y-sesion.md#ventanas-y-pestañas).
- Piezas de componentes propios: el clic derecho ofrece «Agregar a Mis componentes» (apagado, con su razón, si ya está en «Mis componentes») y Propiedades tiene el botón «Entrar ↘», igual que el doble clic.
- Resaltar la red y tarjeta de señal: al pasar el puntero por un cable (Selección, sin arrastrar ni dibujar) se ilumina toda su red, también al otro lado de un túnel, y aparece una tarjeta con su valor en todos los formatos, quién la maneja, adónde llega y sus problemas (cortocircuito, red sin quien la maneje); con la herramienta Selección quieta reemplaza al globo del cable, con los mismos formatos (carácter, flotante y punto fijo incluidos) y nombrando también a quien pelea en un cortocircuito desde dentro de un componente propio; con otra herramienta o mientras dibujas vuelve el globo. Espera un segundo al salir para que llegues a ella, sus piezas llevan la vista hasta ellas y el 📌 la fija, y arrastrarla desde cualquier parte que no sea una pieza la mueve y también la fija (✕, Esc o un clic fuera la sueltan; Esc no toca la selección) y al cambiar de pestaña se cierra; si borras parte de su red sigue con lo que queda, y los cambios de la red se ven en ella al instante. Parte apagada: se enciende en Ver ▸ Mostrar ▸ «Resaltar la red al pasar» (sin atajo por omisión). Con un consejo del día y una burbuja de «Qué hay de nuevo».
- Lupa: al pulsar la tecla que está bajo Esc, a la izquierda del 1, sin ninguna otra (º en un teclado español, ` en uno inglés; solo con el foco en el lienzo y se cambia en Atajos de teclado) un círculo alrededor del puntero muestra cuatro veces más grande solo ese trocito del circuito, como la lupa de accesibilidad del sistema; otra pulsación la quita, y mantener la tecla apretada no la hace parpadear. Ver ▸ «Lupa» y su botón en la barra, junto al ojo de «Mirar adentro», hacen lo mismo que la tecla (no se guarda: VSim abre siempre con ella apagada); el ▾ del botón elige el aumento, 2×, 4× u 8×, que sí se guarda. Pintarla es rápido: al mover el puntero solo se repinta el trocito de la lupa, y la cuadrícula se dibuja solo donde hace falta. Un consejo del día la explica. Es el circuito de verdad, en vivo con la simulación y en cada panel de una vista dividida o en el modo presentación; el punto bajo el puntero es el mismo dentro y fuera, así los clics caen donde los ves, y no cambia nada del circuito ni deja pasos de deshacer. No actúa mientras un Teclado o una Terminal tiene el teclado; reconoce también la ² y la § como la tecla bajo Esc y la tecla que reporta su código real o el extendido; si se pone con el puntero ya sobre el lienzo aparece de inmediato; el botón de la barra tiene nombre accesible («Lupa»); aparece en «Copiar captura» y «Exportar imagen de la ventana» (no en la exportación del circuito). Ver [Lupa](docs/funciones/interfaz-preferencias-y-sesion.md#lupa).
- Lupa: Preferencias ▸ Accesibilidad ▸ «Lupa» elige su forma (Redonda, que es la de siempre, o Rectangular: apaisada, de esquinas redondeadas) y su tamaño (Chica, Mediana o Grande: radio de 70, 100 o 140 píxeles). Se aplica al instante en todas las pestañas abiertas y se guarda; el aumento sigue solo en el ▾ del botón. Ver [Lupa](docs/funciones/interfaz-preferencias-y-sesion.md#lupa).
- Tamaño y letra de la interfaz: Preferencias ▸ Aspecto ▸ Ventana ▸ «Tamaño de la interfaz» agranda toda la interfaz (menús, barras, paneles, diálogos y sus márgenes) a 125 %, 150 %, 175 % o 200 %, al instante en todas las ventanas y sin reiniciar; «Letra de la interfaz» elige su letra (Predeterminada o cualquiera instalada). El circuito no cambia: tiene su propio zoom y su propia letra. Ver [Tamaño y letra de la interfaz](docs/funciones/interfaz-preferencias-y-sesion.md#tamaño-y-letra-de-la-interfaz).
- Modo presentación con la interfaz más grande: mientras una ventana está en el modo presentación, la interfaz crece a 150 % (Preferencias ▸ Aspecto ▸ «En modo presentación»: Sin cambio, 125 % a 200 %; nunca la achica) y al salir vuelve a su tamaño, para que el menú y los paneles se lean desde el fondo de la sala. Ver [Tamaño y letra de la interfaz](docs/funciones/interfaz-preferencias-y-sesion.md#tamaño-y-letra-de-la-interfaz).
- Máquinas de estado: la herramienta «Mover vista» (la mano) de la barra funciona en la pestaña de una máquina y mueve el diagrama al arrastrar, como en un circuito; antes estaba apagada. Y el panel táctil con dos dedos mueve el diagrama también hacia los lados, no solo hacia arriba y abajo. Ver [Dibujar el diagrama](docs/funciones/componentes.md#dibujar-el-diagrama).
- Máquinas de estado: las notas del diagrama se ven y se usan como las del circuito: la ✕ pregunta y la borra, el «–» la pliega en un papelito que muestra su texto al pasar el mouse y un clic la despliega; cada cosa es un paso de deshacer y el plegado se guarda en el archivo (un archivo sin él abre las notas desplegadas). Ver [Colores y notas](docs/funciones/componentes.md#colores-y-notas).
- Modo prueba de las máquinas de estado: «Probar…» (en la paleta de la máquina y en su Propiedades), Lógica ▸ «Probar la máquina…» o clic derecho en la pieza ▸ «Probar la máquina…» prueban la máquina en un borrador, sin tocar el circuito, con una tabla de pruebas bajo el diagrama (una columna por flanco, las entradas, el estado, las salidas, lo esperado con «·» para «no me importa» y ✓ / ✗ por columna; hasta 64 columnas y 16 pruebas), editable con el ratón y el teclado; un nombre nuevo que escribes en el borrador agrega su fila a la tabla. Al salir, «Aplicar» pone el borrador en el circuito en un solo paso o «Dejar como estaba» lo descarta; las pruebas se guardan con el circuito, no en «Mis componentes». Propiedades de la máquina y de su pieza muestran cuántas pruebas hay y si pasan. Ver [Modo prueba](docs/funciones/componentes.md#modo-prueba).
- Máquinas de estado, ayuda del modo prueba: la primera vez que pruebas una máquina, una burbuja sobre la tabla explica para qué sirve (escribe lo que esperas que salga; la fila ✓ / ✗ dice si la máquina lo hace; si algo sale ✗, arregla el diagrama, no lo que esperabas; es un borrador hasta «Aplicar»), se muestra una sola vez y Ayuda ▸ «Ayuda del modo prueba» la vuelve a mostrar; la «Prueba 1» sin tocar trae una línea gris que dice qué escribir. Ver [Modo prueba](docs/funciones/componentes.md#modo-prueba).

### Cambiado

- Barra de lugar (la de arriba de una pestaña de componente o de máquina): lo que no cabe va al botón «»», en orden, como en la barra de herramientas, así que en una ventana angosta o con la interfaz al 150 % o 200 % «Probar…» y «Agregar a Mis componentes» siguen a mano y los paneles de los lados se pueden ensanchar; la ruta se corta al final, con «…» y el nombre entero al pasar el mouse. El lugar donde estás se lee en el color del texto (antes, gris de apagado) y «Se usa en 1 lugar» se lee bien sobre el color del grupo en el tema oscuro.
- Máquinas de estado: la flecha de un estado a sí mismo ya no sale siempre por arriba: se dibuja del lado del estado donde sueltas el puntero (arriba, derecha, abajo o izquierda), también mientras la arrastras, y el archivo guarda ese lado; los archivos anteriores no cambian.
- Máquinas de estado: en el árbol del circuito, el grupo «Notas (n)» lleva el icono de nota de la paleta y cada nota un cuadradito del color de su papel.
- Máquinas de estado: Propiedades de la máquina va en orden, con los títulos de las de un circuito: «Máquina» (Nombre, Estados, Flanco, Tipo), «Entradas», «Salidas», «Pruebas» (el resumen con palabras y «Probar…») y «Problemas» con su cuenta; la ayuda de renombrar pines pasó a un «?» junto a «Entradas» y «Salidas», la explicación larga de cómo dibujar salió del panel, y cada problema es una línea corta («⚠ A: falta qué pasa con x = 0») con la frase entera al pasar el puntero. La paleta del diagrama solo dibuja (Estado, Transición, Nota, Texto: «Y después» desapareció) y «Probar…» y «Agregar a Mis componentes» están en la barra de arriba de la pestaña de la máquina; esa acción dice «Mis componentes», ya no «mi librería».
- Ventana: «Nueva pestaña del mismo circuito» y «Nueva ventana con este circuito» ahora dicen «Nueva vista de «X»» y «Nueva vista de «X» en otra ventana», con X lo que muestra la vista (el nombre de la máquina dentro de una máquina, el del circuito en el circuito; los nombres largos se cortan con «…»). Los atajos son los mismos, y el menú y «Acciones» las encuentran también con «pestaña» o «ventana».
- Máquinas de estado: la paleta del diagrama se ve como la del circuito, con una fila nueva «Texto», con filas de un dibujo (círculo, flecha, notita amarilla) y el nombre, el color de selección de la lista y un tono suave bajo el puntero, en vez de botones sueltos; «Y después» (Probar…) usa el mismo estilo. Ver [Dibujar el diagrama](docs/funciones/componentes.md#dibujar-el-diagrama).
- Máquinas de estado: un pin que ninguna flecha ni estado usa dice ahora «en ninguna flecha» (antes «sin usar», que se leía como «sin conectar») y el aviso de Problemas dice «La entrada y no aparece en ninguna flecha». El «Ver» de cada problema en Propiedades es ahora un enlace azul, el mismo que «en N flechas». Un clic en una fila de Problemas del circuito resalta en la máquina solo el problema de esa fila. Ver [Pines y bus](docs/funciones/componentes.md#pines-y-bus) y [Los problemas en el diagrama](docs/funciones/componentes.md#los-problemas-en-el-diagrama).
- Máquinas de estado: las notas se copian entre un circuito y el diagrama de una máquina (el resto de lo copiado queda fuera y la barra de estado lo dice; los textos libres también pasan), cada pegado en un paso de deshacer. Ver [Colores y notas](docs/funciones/componentes.md#colores-y-notas).
- Nombres de las copias: las piezas sin etiqueta de un mismo componente propio o de una misma máquina de estados se llaman ahora «Semáforo · copia 1», «Semáforo · copia 2» (en inglés «copy») en el árbol del circuito, la barra de lugar («Valores de»), la onda de la máquina y Problemas, en vez de «Semáforo 1», «Semáforo 2», que se leían como máquinas distintas (y «Duplicar como otra máquina» crea de verdad una «Semáforo 2»). Las piezas de VSim siguen numeradas como antes («Multiplexor 2»), y una pieza con etiqueta se llama por su etiqueta. Ver [Árbol del circuito](docs/funciones/pestanas-y-componentes.md#árbol-del-circuito).
- Máquinas de estado: los avisos del diagrama se pintan en un dorado más fácil de distinguir del naranja del estado activo.
- Máquinas de estado: al dibujar una flecha y volver con el puntero sobre el estado de donde sale, se ve la flecha a sí mismo que se creará al soltar, donde quedará, en vez de una línea recta. Ver [Dibujar el diagrama](docs/funciones/componentes.md#dibujar-el-diagrama).
- Máquinas de estado: en el diagrama se elige igual que en un circuito, con las mismas teclas y los mismos punteros: Ctrl+clic también agrega o quita un estado, una flecha o una nota, Mayús+arrastrar mueve lo elegido junto con lo que se aprieta, un rectángulo con Mayús o Ctrl agrega y con Ctrl+Mayús quita (en rojo), y con Mayús o Ctrl apretado el puntero lleva un «+» o un «−». Mayús o Ctrl en el borde de un estado lo agrega o lo quita en vez de empezar una flecha. Ver [Dibujar el diagrama](docs/funciones/componentes.md#dibujar-el-diagrama).
- Formato de archivo 7: los circuitos y los componentes se guardan ahora en el formato 7, que trae las máquinas de estado; una versión anterior de VSim no lo abre (lo dice al intentarlo). Los archivos anteriores se abren igual.
- Interfaz grande o pantalla chica: la hoja de atajos («?») ensancha su tarjeta para mostrar enteros los nombres de las dos columnas (y con poco espacio quita primero su margen y la separación entre columnas) en vez de cortar «Guardar como» o «Copiar captura»; en Propiedades el nombre de un circuito sin nombre dice «Del archivo» (cabe en el ancho de siempre); y los diálogos que se ajustan a la pantalla («Circuito desde expresiones», el asistente de Karnaugh, la tabla de verdad, Preferencias) siguen el ancho de la ventana y solo muestran una barra de desplazamiento cuando su contenido ya no puede achicarse, en vez de cortar opciones y tablas o mostrar una barra horizontal con los combos cortados.
- Diálogos: el botón de la acción va a la izquierda y «Cancelar» a la derecha en todos, con Esc para cancelar; los diálogos grandes (Preferencias, «Circuito desde expresiones», «Ordenar circuito…») ya no pasan del área útil de la pantalla con la interfaz grande. Las tarjetas flotantes (consejo del día, tarjeta de señal, avisos del lienzo, hoja de atajos) comparten las mismas esquinas, y el consejo del día cierra con la misma cruz que la tarjeta de señal.
- Barra de herramientas: sigue siendo una sola fila: si no cabe en el ancho de la ventana (por ejemplo con la interfaz al 150 % o 200 % en una pantalla de 1366 px), lo que no cabe sale de la barra desde el final, en el mismo orden, y un botón «»» al extremo derecho (Más botones) lo abre en un menú con cada botón (con su ícono, su estado y su marca si es un interruptor), los botones con modos como submenú y la velocidad como submenú de sus opciones. El botón queda justo después de lo que se ve, sin huecos, aparece solo cuando algo no cabe y sigue el tamaño de la ventana y el de la interfaz; Iniciar, Pausar y lo que sigue ya no se pierden. «Presentar lo que hace la IA» y «Modo presentación» ya no están pegados al borde derecho: siguen a la velocidad y a Formas de onda, después de un separador. El estado de Paso a paso no reserva espacio cuando el modo está apagado (antes dejaba un hueco entre los botones de paso y la velocidad) y va después de la velocidad, así que al activar el modo nada se corre. Los botones de Paso a paso (próximo evento, próximo flanco y un ciclo de reloj) y su estado están siempre en la barra: fuera del modo se deshabilitan y el tooltip dice cómo activarlo, así el selector de velocidad ya no se corre. En la barra de estado, el botón «100 %» del zoom es ahora el ícono de «Zoom 100 %» (con su tecla en el tooltip) y se deshabilita cuando el zoom ya es 100 %. La flecha ▾ de los botones con modos crece con el tamaño de la interfaz.
- Propiedades de una pieza propia: «Editar descripción…» queda siempre al final, después de lo que agregan la memoria, el terminal o los grupos.
- Menús reordenados: Ver baja de 45 filas a 11, con submenús Paneles (Alt+1 … Alt+6 y Formas de onda), Zoom, Cuadrícula y guías, Mostrar (Valores de los buses, Resaltar la red al pasar, Hojas de impresión) y Presentar (Presentar lo que hace la IA, su ritmo y Mostrar los atajos al usarlos); quedan sueltos Lupa, Mirar adentro y Modo presentación. Herramientas tiene ahora las herramientas del editor (Selección, Marco, Nota adhesiva, Texto, Mover vista y Zoom), que salen de Ver. Un menú nuevo, Lógica, después de Simulación, junta Tabla de verdad…, Circuito desde tabla de verdad…, Circuito desde expresiones… y Practicar Karnaugh…. «IA (MCP)…» pasa al final de Ventana y «Siguiente problema» / «Problema anterior» (F8, Mayús+F8) a Editar, después de «Buscar anterior». «Mostrar hojas de impresión» se llama ahora «Hojas de impresión». Los atajos no cambian, tampoco los que hayas asignado tú. Con burbujas de «Qué hay de nuevo». Ver [Menús](docs/funciones/interfaz-preferencias-y-sesion.md#menús).
- Teclas del lienzo en los menús: Borrar (Supr), Rotar ↻ y ↺ (R, Mayús+R), Etiqueta… (F2), Siguiente y Anterior problema (F8, Mayús+F8), Ver todo el circuito (Mayús+1), Zoom a la selección (Mayús+2) y Herramientas ▸ Zoom (Z) muestran su tecla como los demás ítems, y la ayuda de esos ítems ya no la lleva escrita: si la cambias en Atajos de teclado, menú y ayuda muestran la nueva. Siguen actuando solo con el foco en el lienzo y una sola vez por pulsación. Ver [Menús](docs/funciones/interfaz-preferencias-y-sesion.md#menús).
- Ítems apagados con su razón: Borrar, Rotar, Configurar…, Etiqueta…, Cortar, Copiar, Duplicar, Siguiente y Anterior problema, Zoom a la selección, Crear componente desde selección…, Actualizar componente…, Quitar división y Siguiente panel dicen por qué están apagados en su ayuda («— Selecciona algo primero», «— La ventana no está dividida») y en «Buscar una acción…», en vez de «No disponible ahora». Ver [Menús](docs/funciones/interfaz-preferencias-y-sesion.md#menús).
- Ver ▸ Paneles: los siete ítems (también Propiedades, Problemas, Notas y Mapa de memoria) son casillas que marcan el panel o la sección a la vista, aunque la abras o cierres con su tecla, la tira o su ✕. Herramientas marca con un punto la herramienta activa, elegida desde donde sea. Ver [Menús](docs/funciones/interfaz-preferencias-y-sesion.md#menús).
- Orden de Editar: «Etiqueta…» va justo después de «Configurar…», seguidos de Rotar ↻, Rotar ↺ y Borrar, y «Copiar captura» después de Cortar, Copiar, Pegar y Duplicar en vez de partir ese grupo; el clic derecho sobre un componente sigue el mismo orden (Borrar junto a Rotar). Ver [Menús](docs/funciones/interfaz-preferencias-y-sesion.md#menús).
- Acciones que no harían nada, apagadas con su razón: Pegar mientras no hay nada copiado de un circuito (se vuelve a mirar al copiar, al abrir Editar o el clic derecho y al volver al lienzo), «Mover el grupo a una ventana nueva» con un solo circuito en la ventana y Lógica ▸ «Tabla de verdad…» en un circuito con flip-flops o relojes («Solo para circuitos combinacionales…»; el aviso sigue para el atajo). Ver [Menús](docs/funciones/interfaz-preferencias-y-sesion.md#menús).
- Los avisos de Tabla de verdad, Formas de onda y Exportar a PDF llevan el título de la función en vez de «Mensaje».
- Carpeta inicial: los diálogos de abrir, guardar, importar y exportar parten, cuando no hay una carpeta mejor (la del circuito o la última usada), en tu carpeta Documentos, la de cada sistema: en Linux la de tu escritorio (por ejemplo `~/Documentos`), en Windows la carpeta Documentos aunque esté en OneDrive y en macOS `~/Documents`; si no existe, tu carpeta personal, como antes. Lo que la IA exporta sin carpeta recordada va a `VSim` dentro de Documentos.
- Preferencias en grupos: el diálogo deja de ser una sola pestaña «General» llena de opciones y pasa a una lista a la izquierda (General, Aspecto, Accesibilidad, Archivos, y tras una línea Atajos de teclado e IA) con títulos de sección en cada página (Idioma, Al iniciar, Edición; Ventana, Circuito; Movimiento; Librería, Memorias). Las mismas opciones, las mismas claves guardadas: el tema y la letra del circuito están en Aspecto, las animaciones en Accesibilidad, la librería y el editor externo en Archivos. Un buscador arriba de la lista («Buscar en Preferencias», Ctrl+F lo enfoca, Esc lo borra) encuentra una opción por su nombre, sus valores o palabras parecidas, sin tildes ni mayúsculas, y deja solo los grupos y filas que coinciden, con lo encontrado marcado y la cantidad de cada grupo. Al abrir el diálogo el cursor ya está en el buscador. Enter en el buscador pasa al primer control de la página (no cierra el diálogo). El número de «Atajos de teclado» sigue lo que escribes en su propio buscador. El diálogo se abre en el último grupo que viste, y la paleta de comandos ofrece uno «Preferencias ▸ …» por grupo (seis). Ver [Preferencias](docs/funciones/interfaz-preferencias-y-sesion.md#preferencias).
- Máquinas de estado: lo elegido en el diagrama se dibuja como en el circuito, con un contorno punteado cuyas rayas avanzan (se quedan quietas con Animaciones en «No») y un rectángulo de elegir igual al del circuito. Ver [Dibujar el diagrama](docs/funciones/componentes.md#dibujar-el-diagrama).
- Máquinas de estado: el modo prueba es de la máquina, no de la pestaña. Una vista nueva de una máquina que se está probando abre ya en modo prueba, y «Probar…» en otra vista de ella se une a la misma prueba (antes te llevaba a la pestaña que probaba); todas muestran y editan el mismo borrador, pasar de una a otra no pregunta nada, y VSim pregunta una sola vez, solo al ir a otro lugar, cerrar la última vista que prueba, guardar o salir. Ver [Modo prueba](docs/funciones/componentes.md#modo-prueba).
- Máquinas de estado: la copia de recuperación lleva también el borrador del modo prueba. Si VSim se cae mientras pruebas una máquina, al recuperar el circuito la máquina vuelve a abrirse en modo prueba con el borrador como estaba, y sus pruebas ya están escritas en ella; cada cambio del borrador cuenta para el autoguardado, aunque el circuito esté guardado. El archivo guardado no cambia: el borrador nunca va a él. Ver [Modo prueba](docs/funciones/componentes.md#modo-prueba).
- Máquinas de estado: la fila «Pruebas» de Propiedades (en la máquina y en su pieza) lo dice con palabras: «1 prueba: pasa ✓», «1 prueba: falla ✗», «3 pruebas: 2 pasan ✓, 1 falla ✗» o «ninguna». Ver [Modo prueba](docs/funciones/componentes.md#modo-prueba).
- Máquinas de estado, tabla de pruebas: una pestaña «+» sigue a la última prueba (como en un navegador) y cada prueba tiene su «×» para borrarla, en un solo paso de Deshacer; el «+ Columna» salió de la esquina y es ahora un «+» gris después de la última columna, dentro de la tabla, con su explicación al pasar el puntero (también con la tecla Insert). Ver [Modo prueba](docs/funciones/componentes.md#modo-prueba).
- Máquinas de estado, tabla de pruebas: la columna del final de la fila «estado» ya no corta «→ INICIO» como «→ IN…» (toma el ancho que pide el nombre, hasta cuatro columnas); la tabla crece con el tamaño de la interfaz y de la letra (filas, columnas, nombres y encabezado); el «·» de «no importa» y los textos secundarios usan el gris legible del tema, y los ✓ y ✗ se ven con al menos 4,5:1 de contraste sobre su tinte (se ajusta el color del texto, no el tinte). Ver [Modo prueba](docs/funciones/componentes.md#modo-prueba).
- Máquinas de estado, tabla de pruebas en el modo presentación: tiene el 📌 del panel de Formas de onda (el mismo, recordado para todas las ventanas) y sube desde el borde de abajo al llevar el puntero, como ese panel. Ver [Modo prueba](docs/funciones/componentes.md#modo-prueba).
- Máquinas de estado: Pegar sigue la regla del resto de VSim y se apaga, con su razón, cuando lo copiado no entra: en el diagrama, mientras no hay nada copiado o solo piezas y cables de un circuito; en un circuito, cuando lo copiado son solo estados y flechas de una máquina (las notas y los textos sí pasan). Ver [Máquinas de estado](docs/funciones/componentes.md#máquinas-de-estado).
- Máquinas de estado: «Probar la máquina…», «Duplicar como otra máquina», «Desarmar» de una máquina, «Ver estados y salidas en formas de onda» y Ayuda ▸ «Ayuda del modo prueba», apagados, dicen su razón también en «Acciones» (Ctrl+K), como los demás ítems; y en la pestaña de una máquina, «Acciones» dice por qué cada acción del circuito no se usa ahí (antes decía la razón del circuito, como «Selecciona algo primero»).
- Máquinas de estado: Editar ▸ «Escribir el nombre, la condición o la nota» muestra su tecla F2, como las teclas del lienzo de un circuito, y «Acciones» (Ctrl+K) la dice.
- Textos más parejos: en español, «cuadrícula» (no «grilla»), «carpeta» (no «directorio»), «esquema de colores», «Restaurar posición de la etiqueta», «Pulsa la combinación…» y «Mis componentes» para tus componentes en todas partes (menús, Propiedades, Problemas, Preferencias y diálogos; antes también «librería»). En inglés, mayúscula solo en la primera palabra de menús, botones y títulos, ortografía americana y comillas “ ”; un test lo fija. Ver [Terminología](conventions.md).
- «Ordenar circuito…» se llama «Ordenar circuito con opciones…» para distinguirse de «Ordenar circuito». En la hoja de atajos, el grupo se llama «Simulación», «Buscar» está en Editar y el atajo de F6 se llama «Avanzar N t», como su menú.
- Las burbujas de «Qué hay de nuevo» ya no dicen «ahora» ni «antes», para que se lean bien la primera vez que se abre VSim. La leyenda de NOT del asistente «Circuito desde expresiones» dice «A' (cualquier apóstrofo)» en vez de mostrar cuatro marcas que se ven iguales, y «Costo:» muestra «—» mientras no hay expresión. El nombre del circuito en Propiedades tiene un texto de ejemplo más corto.
- Preferencias ▸ Aspecto: al elegir «VSim clásico», «Pastel» o «Twilight» una línea gris avisa que son los colores de VSim 1 y tienen poco contraste.
- Documentación: rutas de menú que quedaron de antes de 0.9 corregidas, y «Qué hay de nuevo» descrito sin una lista fija de burbujas.
- Textos en inglés: los títulos, los botones de los diálogos («Don’t save»), los grupos de Preferencias («Keyboard shortcuts») y las categorías de la paleta («My components», «Input/output») van con mayúscula solo en la primera palabra, como el resto.
- Formas de onda: borrar, cortar, desarmar o convertir en componente la pieza o el cable de un canal ya no deja el canal «(sin conexión)»: el canal pasa a lo que queda conectado de su red (otro pin, primero el que la maneja, o un cable), con el nombre que mostraba (también el automático) y su formato, y si de la red no queda nada conectado (por ejemplo, solo la entrada de un LED, suelta) se quita, en el mismo paso de Deshacer. Deshacer (también el de «Quitar» un canal) lo devuelve con la traza que tenía, con el tramo ausente rayado; VSim guarda las trazas de los últimos canales quitados, hasta 64 canales y 262 144 cambios entre todas. Ver [Formas de onda](docs/funciones/formas-de-onda.md#formas-de-onda).

### Arreglado

- Columna izquierda y tamaño de la interfaz: el árbol del circuito y la paleta crecen con «Tamaño de la interfaz» (230 px a 100 %, 345 px a 150 %; nunca más de 30 % de la ventana al abrirla o cambiar el tamaño) y VSim recuerda el ancho que arrastras como el de 100 %, de modo que sigue la escala; antes se quedaba en 230 px y cortaba los nombres. Lo mismo vale para el alto del árbol. Solo se recuerda lo que arrastras tú: achicar la ventana no cambia lo recordado, y al salir del modo presentación la columna vuelve al ancho que tenía.
- Problemas: una fila cuya frase no cabe en el ancho del panel (o que quedó corrida de lado) la dice entera al pasar el mouse.
- Máquinas de estado: los problemas de una máquina salen en el mismo orden en su Propiedades que en la lista Problemas (primero los errores, después los avisos); antes cada lista los ordenaba a su manera.
- Máquinas de estado: en el modo prueba, la línea del resultado sobre la tabla («2 ✓, 1 ✗ en el flanco 6 salió Z = 0») ya no se corta en una ventana angosta o al 150 %: la ayuda en gris de al lado se acorta primero, y las dos se leen enteras al pasar el mouse.
- Máquinas de estado: Propiedades de la máquina ya no se sale por la derecha con la interfaz al 150 % o 200 % («en 7 flec…», «sie…»): toma el ancho del panel, «Como un bus» ya no ensancha la lista de pines, el resumen de «Pruebas» pasa a otra línea si no cabe y «Flanco» dice «Bajada» cerrado (al abrirlo, «Bajada (como los flip-flops)»).
- Máquinas de estado: «Ver» (de un problema) y el «en 7 flechas» de la lista de pines ahora se notan: eligen lo que nombran, lo ponen a la vista y lo hacen parpadear desde el primer instante (antes el parpadeo empezaba apagado y el de los pines no elegía nada). Un problema que no es de un estado ni de una flecha tiene su «Ver» apagado, con la razón en su ayuda, en vez de no hacer nada.
- Máquinas de estado: los textos pequeños se leen bien con los temas claro y oscuro (contraste de al menos 4,5:1): los enlaces «en 7 flechas» y «Ver», las condiciones de las flechas y «inicio» del diagrama con el tema claro, la píldora apagada de «Moore» o «Mealy» (se sigue viendo apagada, pero se lee), «RST» y «CLK» de la lista de pines y el «· estado inicial» gris del árbol del circuito. Los enlaces, las condiciones y «inicio», la píldora apagada y los textos de la barra de lugar («Se usa en 1 lugar», el lugar donde estás) llegan a 5:1, con margen para el suavizado de la letra, que en pantalla los dejaba justo bajo 4,5:1.
- Máquinas de estado: los textos de segundo plano de la pestaña de la máquina (el contador y los encabezados de la lista de pines, las ayudas de Propiedades) usan el gris legible de la interfaz, y las separaciones de Propiedades y de la lista de pines siguen el tamaño de la interfaz (100–200 %); la ayuda de «Escribir el nombre, la condición o la nota» ya no escribe la tecla F2 (cambia si la reasignas).
- Máquinas de estado: el «en ninguna flecha» de los pines que ninguna flecha usa se lee bien también con el tema oscuro: usa el dorado legible de los avisos de la interfaz, el mismo en todas partes.
- Máquinas de estado: abrir un archivo con máquinas, incluso uno que VSim mismo guardó, ya no deja en el registro el aviso «el cuerpo escrito de la máquina no coincide»: lo escrito solo le faltaba los valores por omisión de los parámetros, y eso se tomaba por una diferencia.
- Formas de onda: un nombre de canal que no cabe junto a su valor («semaforo · estado») se cortaba sin aviso («semaforo · stat»); ahora termina en «…» y al pasar el ratón se ve entero. Ver [Formas de onda](docs/funciones/formas-de-onda.md).
- Formas de onda: en la fila del estado de una máquina, un nombre que no cabía en su tramo («AMARILLO») no se escribía; ahora se acorta («AMA…») o queda en su primera letra, y la ayuda al pasar el puntero dice el nombre entero. Ver [La onda de la máquina](docs/funciones/componentes.md#la-onda-de-la-máquina).
- Formas de onda: las filas de una pieza de máquina de estados sin etiqueta se llaman por la máquina («Semáforo · estado», «Semáforo.V», o «Semáforo · copia 2 · estado» si hay varias) y no por su identificador interno («c14 · estado»). Ver [La onda de la máquina](docs/funciones/componentes.md#la-onda-de-la-máquina).
- Máquinas de estado: el rectángulo de elegir no tomaba las flechas rectas acostadas o paradas (las de dos estados a la misma altura), así que al elegir estados y flechas esas no se veían elegidas; ahora las toma, se ven en azul punteado (también la naranja que se tomará) y Propiedades las cuenta. Ver [Dibujar el diagrama](docs/funciones/componentes.md#dibujar-el-diagrama).
- Ctrl+V mientras editas un texto en línea (el nombre o el valor de una pieza, una nota) ya no pega ahí el texto interno de las piezas copiadas: lo rechaza, como ya hacían los campos de Propiedades; el texto copiado de otro programa se pega igual. Lo mismo en los nombres, condiciones y salidas de una máquina de estado, en línea y en Propiedades, con estados copiados.
- Notas adhesivas, del circuito y de las máquinas (también las listas con casillas): si al editar su texto solo quedan espacios, la nota queda como estaba, como ya pasaba con el texto libre, en vez de quedar vacía.
- Máquinas de estado: «Nueva vista de «X» en otra ventana» desde dentro de una máquina (o de un componente) abre la ventana con esa pestaña, no solo el circuito, y si la máquina se está probando la ventana nueva prueba el mismo borrador.
- Máquinas de estado: la nota elegida en el diagrama tiene hormigas que marchan como las de los estados y los textos (antes el borde quedaba quieto), y se detienen con «Animaciones: No».
- Pregunta de recuperación al abrir: con copias de recuperación pendientes, VSim abre primero su ventana y la pregunta («Recuperar circuitos») aparece sobre ella, como en Word, en vez de quedar en una ventana invisible, sin entrada en la barra de tareas ni alcanzable con Alt+Tab en GNOME, que hacía parecer que VSim no abría. El primer circuito recuperado toma el lugar del documento vacío de esa misma ventana (no se cierra para abrir otra en otro lado) y, si no se abre nada más, queda como el documento vacío de siempre. Las burbujas de «Qué hay de nuevo» y el consejo del día esperan a que contestes la pregunta y se abran tus circuitos, y salen una sola vez sobre la ventana que queda.
- Guardar como y copias de recuperación: «Guardar como» sobre un archivo abierto en otra pestaña se rechaza antes de preguntar si lo reemplazas, y reconoce el mismo archivo aunque lo nombres con un enlace simbólico u otras mayúsculas; si VSim no puede escribir las copias de recuperación (disco lleno, carpeta sin permiso) lo dice una vez en la barra de estado, y el aviso se va cuando una escritura vuelve a funcionar, sin tapar el aviso de que el circuito no se puede guardar (cada uno se ve y se quita por separado).
- «Circuito desde expresiones» con la interfaz grande: el panel de la izquierda ya no se aprieta ni se corta («Solo NOR», «Producto de sumas», «Insertar en el circuito actual»); la referencia de notación cede primero y, si aun así no cabe, todo el diálogo se desplaza hacia el costado.
- Formas de onda con la interfaz grande: el alto de las filas, el de la regla, el ancho de la columna de nombres y el texto de los buses crecen con el «Tamaño de la interfaz» en vez de quedar fijos. Sin canales, el panel dice «Clic derecho en un cable o pin ▸ Ver en formas de onda», y al tener el foco el trazado dibuja el anillo de foco.
- Errores al leer un archivo en el idioma de la interfaz: un archivo vacío en la carpeta de «Mis componentes» (o al abrir) dice «el archivo está vacío», un JSON que no es de VSim dice «no es un archivo de VSim», y un dibujo dañado ya no muestra la clave interna. El texto técnico de Java va aparte, en su propia línea «Detalle técnico: …».
- Contraste y tamaños: el texto secundario (la parte gris del árbol, la ruta de la paleta de comandos, las pestañas inactivas, los títulos de sección, la tarjeta de señal y otros) llega a 4,5:1 en el tema claro y en el oscuro; la pista del lienzo vacío se pinta con los colores del esquema del lienzo y se lee en todos; los dos interruptores comparten una pista apagada en la que la perilla blanca se distingue; la versión del splash, el contorno de la bombilla del consejo y el rojo de error de «Crear componente» se leen mejor; la hoja de atajos no corta «Avanzar al próximo evento»; el editor de forma muestra el foco; y el texto de la lupa y de la tecla Entrar, la imagen de la lupa de «Mirar adentro», las asas del editor de forma y el buscador de la memoria crecen con el tamaño de la interfaz.
- Problemas: el «Detalle técnico» de un archivo que no se puede leer (un componente de «Mis componentes» roto, una memoria enlazada ilegible) sale en su propia línea de la fila, y el nombre del archivo ya no se repite.
- Botones de paso: el tooltip de Avanzar y de los pasos de reloj conserva su tecla (F7…) también fuera de Paso a paso, donde además dice cómo activarlo.
- Errores de lectura: un elemento inválido en un circuito dice «El circuito tiene un elemento inválido.» y deja el detalle técnico (en inglés) en su propia línea.
- Barra de herramientas: la etiqueta de Paso a paso reserva el ancho de su texto habitual, así que el selector de velocidad ya no se corre al activar o dejar el modo.
- El tooltip de la advertencia «⚠ N cortocircuitos» de la barra de estado dice la tecla que «Siguiente problema» tiene ahora (antes decía F8 aunque la hubieras cambiado).
- Preferencias con la interfaz al 200 % en una pantalla chica: el contenido tiene barra de desplazamiento, así que «Cerrar» siempre se alcanza, y la ventana se mueve para quedar entera en pantalla.
- Formas de onda: el texto de ayuda del panel vacío se lee en todos los esquemas de colores (se tomaba el gris del tema sobre el fondo oscuro del cronograma).
- Ordenar circuito: piezas apiladas exactamente una sobre otra (misma posición, mismos pines) ya no se tratan como un solo bloque: se separan y, si no se logra, quedan en la lista de las que no se pudieron separar.
- Girar una selección: cuatro giros de un cuarto de vuelta, en cualquier sentido, la dejan exactamente donde estaba (antes, con un ancho o alto impar, cada giro corría el centro media casilla y un cable de 3 de largo no volvía a su lugar).
- IA: al reiniciar (o apagar y encender) el servidor de la IA, una petición que llegaba al servidor viejo justo en ese instante todavía podía ejecutarse; ahora se rechaza hasta que el viejo se detiene.
- Editor de memoria: con el contenido enlazado a un archivo (solo lectura), Ctrl+Z y Ctrl+Y ya no cambian la cuadrícula.
- «Guardar como» sobre un archivo que está abierto en otra pestaña ya no lo pisa ni deja dos documentos con el mismo archivo: VSim lo rechaza con un aviso que nombra el archivo («… está abierto en otra pestaña; ciérrala primero o elige otro nombre»).
- Un circuito que no se puede escribir (por ejemplo, con una pieza cuyo componente falta) ya no se queda sin copia de recuperación en silencio: la barra de estado de cada pestaña del circuito dice que VSim no puede hacer su copia ni guardarlo, y lo sigue diciendo hasta que pulsas «Entendido» o el circuito se puede escribir de nuevo.
- Memorias: un archivo de memoria con una dirección fuera de rango (por ejemplo `@7FFFFFFFFFFFFFFF`, o palabras más allá de las 16777216 que cabe en una memoria) o una repetición de Logisim que pasa de ahí ya no revienta ni se come la memoria: se avisa con el archivo y la línea (en un archivo enlazado, en Problemas, y se vuelve a leer).
- Un circuito con identificadores de elementos de 20 o más cifras (ya no cabían en un número) vuelve a compilar su red.
- La UART integrada, al bajar su «Capacidad», ya no deja a medias un carácter UTF-8 (como el Teclado): el carácter cortado se descarta entero.
- Un parámetro entero que llega de un archivo o de la IA con decimales (8.9) o fuera de rango ya no se recorta ni se da vuelta: se rechaza, como el texto «8.9».
- El biestable D con la entrada D en conflicto (dos fuentes en cortocircuito) ya no guarda un bit limpio: Q y Q̅ quedan en Z, como en el Registro y el Contador.
- Un clic derecho a mitad de un arrastre ya no cambia la selección ni abre el menú: cancela el gesto, como Esc, y soltar el botón izquierdo después no mueve nada.
- Si se pierde el soltar del mouse en mitad de un movimiento, una banda de selección o un arrastre de etiqueta (Alt+Tab, un diálogo que toma el foco), el lienzo ya no queda ocupado: el gesto se cancela como con Esc, sin sombras, sin paso de deshacer y con las flechas y Enter otra vez funcionando.
- Esc con el botón apretado sobre un cable (cables de corrido) cancela el gesto: arrastrar después ya no dibuja un cable.
- Recuperación: la copia recuperada de un circuito se borraba solo si el documento ya estaba en la lista de autoguardado, y no lo estaba al reabrirla; quedaba en disco y se ofrecía otra vez en cada inicio (y podía pisar el archivo guardado). Ahora se borra cuando la copia nueva está en disco.
- Inicio: un argumento de la línea de comandos que no es una ruta válida (por ejemplo con caracteres que Windows prohíbe) ya no detiene el arranque: se avisa como cualquier archivo que no se abrió.
- Recuperación: si otro VSim tenía tomado un instante el candado de la carpeta de copias recién creada, esta instancia seguía sin candado toda su vida y otra podía ofrecer sus copias como huérfanas. Ahora reintenta unas veces antes de seguir.
- Guardar a través de un enlace simbólico escribe el archivo al que apunta y el enlace sigue siendo un enlace (antes lo reemplazaba por un archivo común).
- Guardar un archivo cuya carpeta no deja crear archivos nuevos, pero cuyo archivo sí se puede escribir, lo guarda igual (sin escritura atómica); si falla, el error nombra la carpeta y no un archivo temporal.
- Importar un componente cuyo nombre ya usa otro de Mis componentes (aunque tenga otro id, y sin distinguir mayúsculas) solo ofrece Conservar ambos (con otro nombre) o cancelar, para no eliminar ese otro componente; con el mismo id sigue ofreciendo Reemplazar / Conservar ambos.
- La IA ya no puede dejar un circuito con piezas a miles de millones de unidades: las posiciones, tamaños y desplazamientos de sus ediciones quedan dentro de ±1 000 000 de unidades de cuadrícula (si no, la edición se rechaza sin cambiar nada), y leer el resumen de un circuito con partes muy lejanas ya no falla. Un archivo puede traer piezas o guías más lejos que eso: la IA puede acercarlas o quitar la guía, pero no alejarlas más.
- Una edición de la IA con un parámetro sin valor (null) ya no termina en «VSim falló» sino en un rechazo claro que nombra el parámetro.
- Al cerrar un circuito se libera lo que la IA recordaba de él (registro de operaciones y paso transparente).
- Buscar: una Σ final en mayúsculas («ΟΔΟΣ») se encuentra al buscar «σ» (o «ς»), y el resaltado la marca; una búsqueda que queda vacía al ignorar los acentos (solo una marca combinada) ya no coincide con todo.
- Circuito desde expresiones: veinte mil «!» o «(» seguidos ya no tiran un error interno; la línea muestra el problema «La expresión está demasiado anidada» (más de 500 niveles).
- Importar de Logisim: una pieza con una propiedad rara (un separador sin extremos, un pin con `output="yes"`, un LED de color `red`, una orientación desconocida) ya no hace fallar toda la importación, y un valor fuera de rango (un multiplexor con -5 bits de selección, miles de millones de entradas) ya no agota la memoria ni se queda pensando: esa pieza queda fuera con una nota y el resto se importa.
- Importar de Logisim un proyecto con un circuito sin nombre ya no falla: el circuito se importa como «circuit» (o «circuit 2», …) con una nota.
- Importar de Logisim un proyecto con dos circuitos del mismo nombre avisa que el segundo quedó fuera (antes se omitía sin decir nada).
- Un componente propio cuyo dibujo usa un trazo que VSim no puede leer (en un circuito o en un archivo de «Mis componentes») ya no impide abrirlo: se muestra la caja por omisión y la sección Problemas (o la lista de problemas de Mis componentes) lo avisa con el nombre del componente. Si guardas el circuito, el componente se escribe sin ese dibujo; el pinout nunca se toca, y una pieza con una apariencia propia ilegible sigue fallando al abrir. Si ninguna pieza usa ese componente (por ejemplo, borraste la última), el aviso se lista igual, sin pieza a la que ir, para que no quede escondido.
- Cortocircuitos escondidos: una pieza cuya entrada cambia más rápido que su retardo (por ejemplo un Buffer de retardo 2 o 3 con un reloj de 1/1, unido a una Constante 1) ya no esconde el cortocircuito que hace: se ve en el tiempo que la pieza da el valor que pelea. Mientras un cambio de una pieza viene en camino por su retardo, la pieza no cuenta como cortocircuito solo si va a Z, o si va al mismo valor que la red y no cambió de rumbo en el camino, como en el traspaso de un bus.
- Velocidad «Máxima»: con un circuito quieto el tiempo ya no corre solo (llegaba a su límite en media hora y la simulación fallaba con «cannot go back in time»); ahora salta de un evento al siguiente y se queda quieto cuando no hay nada pendiente. Cerca del mayor tiempo posible se detiene en vez de volverse negativo.
- «Avanzar al próximo flanco de reloj» y «Avanzar un ciclo de reloj» con un reloj cuya red está en cortocircuito (por ejemplo, unida a una Constante) o tiene otro ancho ya no corren un millón de tiempos de eventos para terminar en un error en inglés: no avanzan y la barra de estado dice «El reloj «…» no puede dar un flanco: su red está en cortocircuito» (o «tiene otro ancho»). Ver [Paso a paso](docs/funciones/simulacion-y-paso-a-paso.md#paso-a-paso).
- «Avanzar N t» con un tramo largo (hasta 1 000 000 000) ya no congela la simulación: con un reloj rápido tardaba cerca de un cuarto de hora y mientras tanto «Pausar», «Reiniciar» y las ediciones esperaban, y cerrar la ventana dejaba el procesador ocupado. Ahora avanza por partes, se ve el tiempo subir, «Pausar» lo detiene donde llegó y cerrar lo corta al instante; mientras dura, los avances que pide la IA se rechazan como con la simulación en marcha, en vez de cortar el tuyo. Ver [Paso a paso](docs/funciones/simulacion-y-paso-a-paso.md#paso-a-paso).
- Límites del motor dichos en palabras: un lazo sin retardo que no deja avanzar el tiempo al avanzar al próximo evento o flanco, una pieza que programa un evento más allá del mayor tiempo posible y un paso de flanco de reloj que no encuentra el flanco en un millón de instantes ya no muestran un error en inglés («IllegalStateException: …»): la simulación se pausa y la barra de estado dice «Simulación detenida en t = …» con qué pasó y qué probar. El paso de flanco que se queda sin presupuesto se detiene donde llegó (volver atrás no es posible) y lo dice; la IA recibe el mismo motivo, y si pidió varios pasos de flanco se detiene en el primero que no encuentra el flanco. Un «Avanzar N t» largo en el que una pieza programa un evento más allá del mayor tiempo posible se detiene donde llegó y muestra el salto hasta ahí, como con «Pausar».
- Velocidad «Máxima»: la barra de estado dice «Máxima» en vez de un × medido, que contaba los saltos de tiempo entre eventos (un reloj lento se leía como ×1.000.000).
- Una copia del circuito conserva su velocidad de simulación. Cortar, Copiar, Pegar y Duplicar quedan apagados, con su razón («Termina el cable que estás dibujando»), mientras se dibuja un cable continuo, y vuelven al terminar o cancelar. Una nota con lista de tareas editada con saltos de línea de Windows (o de cualquier tipo) ya no junta líneas.
- Terminal: una secuencia de control con más de 16 parámetros ya no pega los sobrantes al último (los ignora), y un «Detener al recibir» más largo que el texto que el Terminal recuerda (4000 caracteres) ahora también se detecta. Al cerrar un circuito, las tareas de la IA sobre él terminan en vez de quedar «en curso».

## Versión 0.8 — 2026-11-11

Los cables se dibujan de corrido desde Selección; modo presentación a pantalla completa con los atajos a la vista,
captura de la ventana y botón de formas de onda; Ctrl+K para buscar cualquier acción, hoja de atajos con «?», consejo
del día y burbujas de «Qué hay de nuevo»; la velocidad de simulación se guarda en el archivo y los marcos dentro de
un componente ya no se pierden.

### Agregado

- Velocidad guardada en el archivo: el `.vsim` guarda la velocidad de simulación elegida (×0,1 a ×1000 o «Máxima») y al abrirlo se aplica de inmediato, sin preguntar. Elegir una velocidad es una edición más (marca el circuito como modificado y Ctrl+Z la deshace), y a ×1 el archivo no cambia. Detalle en [Simulación](docs/funciones/simulacion-y-paso-a-paso.md#velocidad-guardada-en-el-archivo).
- La IA puede dejar adentro partes de prueba al crear un componente: `CreateComponent` acepta `keepInside`, una lista de interruptores, constantes, relojes, LED, displays o diagramas de tiempo que no se vuelven pines, con la regla de las casillas sin marcar del diálogo (un interruptor queda como constante de su valor, una constante o un reloj como son). Sin la lista, todo se vuelve pines como antes; nombrar algo que no es una parte de prueba de las elegidas se rechaza con una frase. Sigue siendo un solo paso de deshacer. Ver [IA (MCP)](docs/funciones/ia-mcp.md#qué-puede-hacer-la-ia).
- Lo pegado o duplicado que flota bajo el mouse se puede girar: tus teclas de Girar y Girar al revés (R y Mayús+R por defecto, o las que tengas en Preferencias ▸ Atajos de teclado) giran todo el grupo un cuarto de vuelta, con cables, textos y marcos como cuando giras una selección; dejarlo sigue siendo un solo paso de deshacer, y la frase de la barra de estado nombra tus teclas. Ver [Portapapeles](docs/funciones/edicion.md#portapapeles).
- Consejo del día: al abrir VSim, como mucho una vez al día y nunca la primera vez ni el día que salen las burbujas de «Qué hay de nuevo», una tarjeta abajo a la derecha del circuito enseña algo que ya existe, con un dibujo (un circuito pequeño con tus colores, un «antes y después», el circuito en dos paneles como una vista dividida o una imagen) y tus teclas de verdad, en el texto y en la tecla grande del dibujo (si cambiaste el atajo, sale el tuyo; sin atajo, dice dónde está en los menús). No bloquea ni se queda con el teclado; se queda hasta que la cierras con × (o con Esc si la tarjeta tiene el foco): editar el circuito o hacer clic en él no la cierra. ‹ › recorren los consejos sin decir cuántos hay, los que no has visto salen primero, «Probarlo» abre su circuito en una pestaña nueva y «Mostrar al iniciar» (también en Preferencias ▸ General) la apaga. Ayuda ▸ «Consejo del día» la abre cuando quieras. Por ahora trae treinta y siete consejos. Ver [Consejo del día](docs/funciones/interfaz-preferencias-y-sesion.md#consejo-del-día).
- Qué hay de nuevo: la primera vez que abres una versión nueva de VSim (y la primera vez que lo instalas), unas burbujas en el color de acento apuntan una por una a lo nuevo sobre la ventana oscurecida, con lo apuntado enmarcado: los cables de corrido, la captura al portapapeles, el botón «Formas de onda», el modo presentación, «Mostrar los atajos al usarlos», «Animaciones», «Buscar una acción» (Ctrl+K) y la hoja de atajos («?»), las dos en el título del menú Ayuda. Cada una muestra su atajo («Atajo» y tu tecla) o, si no tiene, dónde está («En el menú: Archivo ▸ Preferencias ▸ General»); ‹ › (← → o Enter) las recorren, «n de m» cuenta solo las que se ven y «Listo» o Esc las cierran hasta la próxima versión, igual que empezar a editar. Salen solo en la primera ventana, nunca en el modo presentación ni mientras trabaja la IA, y Ayuda ▸ «Qué hay de nuevo» las vuelve a mostrar. Con «Animaciones: No» saltan en vez de deslizarse. Ver [Qué hay de nuevo](docs/funciones/interfaz-preferencias-y-sesion.md#qué-hay-de-nuevo).
- Hoja de atajos: «?» (o Ayuda ▸ «Atajos de teclado», justo después de «Buscar una acción…») oscurece el circuito y muestra encima una tarjeta centrada con unos 30 atajos principales en Archivo, Editar, Ver, Simular y Ayuda, cada tecla en su casilla y con las teclas que tienes ahora (si cambias uno se ve al instante; uno sin tecla no sale). Abajo en la tarjeta, mientras haces un gesto, repite lo que hace el próximo clic y qué teclas sirven; al pie, el interruptor «Mostrar los atajos al usarlos» (la misma opción de Ver) y el enlace «Ver y cambiar todos los atajos…», que abre Preferencias en «Atajos de teclado». Otra vez «?», Esc o un clic en el circuito oscurecido la cierran (en el modo presentación Esc cierra solo la hoja), y cualquier otra tecla la cierra y hace lo suyo (Supr borra, una flecha mueve); si la tarjeta no cabe, los grupos se desplazan dentro de ella; mantener «?» apretada no la hace parpadear; en un campo de texto «?» se escribe. Funciona igual con teclado español y de EE. UU. Ver [Hoja de atajos](docs/funciones/interfaz-preferencias-y-sesion.md#hoja-de-atajos).
- Paleta de comandos: la ventanita de «Insertar componente» ahora es flotante y tiene dos pestañas, «Componentes» (lo de siempre: doble clic en un espacio vacío o Insert) y «Acciones», que se abre con Ctrl+K (⌘K en macOS) o con Ayuda ▸ «Buscar una acción…» y busca todo lo que hay en los menús, con su camino y su atajo al lado; Tab cambia de pestaña sin borrar lo escrito. Las acciones que no se pueden usar ahora salen en gris con el motivo, sin texto aparecen las últimas usadas, y un aviso arriba del circuito confirma lo hecho («Hecho: …», salvo en las acciones que abren un diálogo, o «Listo: …, donde hiciste doble clic» para el componente del doble clic). Ver [Paleta de comandos](docs/funciones/edicion.md#paleta-de-comandos).
- Frase del gesto: mientras dibujas un cable, mueves piezas, pegas o colocas un componente, la barra de estado dice qué hace el próximo clic y qué teclas sirven en ese momento («Moviendo: suelta para dejarlas · Mayús: los cables no siguen · Ctrl al soltar: copia · Esc: cancela»), con la tecla de invertir que elegiste en Preferencias; se va al terminar el gesto. Ver [Frase del gesto](docs/funciones/interfaz-preferencias-y-sesion.md#frase-del-gesto).
- Archivo ▸ Exportar ▸ «Imagen de la ventana…»: guarda en un PNG la ventana de VSim tal como la ves (menús, paneles, el circuito con sus valores y los diálogos abiertos donde están), pintada por VSim a la escala de tu pantalla, nítida en pantallas HiDPI y sin otros programas ni la barra de título del sistema. Ver [Exportar imagen de la ventana](docs/funciones/importar-y-exportar.md#exportar-imagen-de-la-ventana).
- Botón de captura en la barra de herramientas (junto a las acciones de archivo, después de «Guardar»), con una ▾ para elegir qué copia al portapapeles como imagen PNG («Ventana de VSim» o «Circuito visible», se recuerda), y Editar ▸ «Copiar captura» (Ctrl+Mayús+C) que copia con ese modo, también con un diálogo de VSim abierto (como Preferencias). Un destello blanco de unos 350 ms y un aviso abajo del circuito confirman lo copiado. Ver [Copiar captura](docs/funciones/importar-y-exportar.md#copiar-captura).
- La IA puede guardar esa misma imagen de la ventana con `vsim_export` y el alcance «ventana» (solo PNG; un PDF o SVG de la ventana lo rechaza con una frase), en la carpeta de exportación y con un nombre nuevo, como sus otras exportaciones. Ver [IA (MCP)](docs/funciones/ia-mcp.md#qué-puede-hacer-la-ia).
- «Modo presentación (pantalla completa)» en Ver (F11) y en un botón en el extremo derecho de la barra de herramientas: la ventana
  ocupa toda la pantalla de su monitor y las barras se esconden detrás de los bordes para que se vea solo el circuito,
  por ejemplo al proyectarlo en clases. Al dejar el puntero 1 segundo en un borde, su barra entra deslizándose sobre
  el circuito sin moverlo (arriba el menú, las pestañas y la barra de herramientas; a la izquierda el árbol y la
  paleta; a la derecha el panel derecho con su tira) y se esconde 0,4 segundos después de salir de ella, nunca con
  uno de sus menús abierto o escribiendo en ella; la barra de estado no se muestra. Si el circuito tiene sondas, las
  formas de onda se esconden detrás del borde de abajo y suben desde ahí (aunque su panel estuviera cerrado); un pin
  (rojo cuando está apretado), que aparece solo en este modo y se recuerda, las deja fijas abajo con el circuito más corto. Las reglas de las guías, los «⋮» para dividir la vista y el borde
  del panel activo no se muestran (las guías puestas y las divisiones se quedan). Un aviso de 2 segundos dice cómo
  salir: F11, Esc (cuando nada más lo usa), el ítem de Ver o el botón. Al salir, todo vuelve como estaba. Ver
  [Modo presentación](docs/funciones/interfaz-preferencias-y-sesion.md#modo-presentación).
- Botón «Formas de onda» en la barra de herramientas, justo después del selector de velocidad: abre y cierra el
  panel de formas de onda como Ver ▸ Formas de onda y queda apretado mientras se ve; en el modo presentación también
  esconde el panel aunque esté fijado con el pin, y apretarlo de nuevo lo vuelve a fijar abajo. Ver
  [Formas de onda](docs/funciones/formas-de-onda.md#formas-de-onda).
- Ver ▸ «Mostrar los atajos al usarlos» (apagado de entrada, se recuerda; sirve dentro y fuera del modo presentación): cada acción que haces con su atajo, con un ítem de menú o con un botón de la barra de herramientas muestra abajo del circuito una etiqueta como «Ctrl+Z · Deshacer» (solo el nombre si no tiene atajo) durante 1,5 segundos, hasta tres apiladas; grande, con cada tecla en su casilla, para verse en un proyector o un video. Nunca muestra lo que escribes en un campo de texto ni lo que va a un Terminal o un Teclado. Ver [Mostrar los atajos al usarlos](docs/funciones/interfaz-preferencias-y-sesion.md#mostrar-los-atajos-al-usarlos).
- Archivo ▸ Preferencias… ▸ General ▸ «Animaciones» (Sí por defecto), un interruptor Sí/No como el de las propiedades de sí o no: una sola opción, solo de VSim, para todas sus animaciones; cambia al instante. Con «No» la vista salta en vez de viajar, las barras del modo presentación aparecen sin deslizarse, el cursor del Terminal queda encendido fijo y Automan quieto, el brillo de la Matriz LED se apaga de una vez, los avisos, el globo y el subtítulo de Presentar aparecen sin fundido, las pestañas se pliegan al instante y el robot de la IA no se mece, las hormigas de la práctica de Karnaugh no marchan, el modo «Reciente» del mapa de memoria deja cada acceso encendido entero un segundo y las listas y los paneles se desplazan con la rueda sin suavizado; «Animar los movimientos de la vista» y el botón «Viaje suave» de la barra Buscar quedan desactivados. La simulación nunca cambia. Ver [Animaciones](docs/funciones/interfaz-preferencias-y-sesion.md#animaciones).
- Con «Animaciones: No» lo que informa queda quieto en vez de moverse: el cortocircuito (y el resplandor rojo bajo un cable con problema) en rojo fijo, el resaltado al ir a un problema fijo 1,5 s, el contorno de lo que cambió un paso fijo hasta el próximo paso, la próxima edición o hasta que la simulación vuelve a correr, lo que cambió la IA fijo 1,5 s y se apaga de una vez (y si eliges «No» mientras se desvanece, se apaga ahí, sin volver a encenderse), la lupa sin crecer ni achicarse, la selección sin hormigas que marchan y el destello de la captura entero, sin desvanecerse. Con «Sí» todo sigue igual.

### Cambiado

- En Preferencias ▸ Atajos de teclado, el atajo de F6 (avanzar un paso del tamaño elegido) se llama «Avanzar un paso fijo» en vez de «Avanzar N t».
- Los atajos se escriben con los nombres de las teclas en tu idioma en la paleta de comandos (sus filas y sus pestañas), las ayudas de los botones, la tabla de Preferencias ▸ Atajos de teclado y las etiquetas de «Mostrar los atajos al usarlos»: «Ctrl+Mayús+S», «Supr», «Retroceso», «Espacio» en vez de «Ctrl+Shift+S», «Delete», «Back Space», «Space» (en inglés siguen en inglés). Los menús muestran el atajo con los nombres del sistema. Ver [Atajos de teclado](docs/funciones/interfaz-preferencias-y-sesion.md#atajos-de-teclado).
- El texto del lienzo vacío suma una tercera línea, «Doble clic: insertar un componente · Ctrl+K: ejecutar cualquier acción», con el atajo que tenga «Buscar una acción…» (el tuyo, si lo cambiaste). Ver [Lienzo vacío](docs/funciones/interfaz-preferencias-y-sesion.md#lienzo-vacío).
- VSim ya no mira el interruptor de animaciones de GNOME: lo que antes se quedaba quieto por él ahora sigue a Preferencias ▸ «Animaciones», y «Animar los movimientos de la vista» viene activado por defecto en todos los sistemas.
- Desactivar «Animar los movimientos de la vista» ya solo hace que la vista salte en vez de viajar: los fundidos del globo y el subtítulo de Presentar, el plegado de las pestañas y el robot de la IA que se mece siguen animados, y solo Preferencias ▸ «Animaciones: No» los detiene.
- Los cables se dibujan de corrido desde Selección: un clic en cualquier pin empieza el cable (un arrastre desde un pin o desde un cable sin seleccionar hace el primer tramo y sigue), cada clic fija una esquina, un clic o un arrastre que suelta sobre un pin o un cable termina ahí, y un doble clic (en la última esquina fijada) o el botón derecho (donde está el puntero) terminan en un lugar vacío; todo el recorrido es un solo paso de deshacer. Un clic en un cable o en el cuerpo de una pieza la sigue seleccionando, arrastrar en vacío sigue haciendo el recuadro y el botón derecho sin cable en curso abre el menú contextual. Espacio cambia el lado de la esquina, Retroceso quita la última esquina y Esc cancela; la vista previa marca con un punto dónde quedará unido, el tramo que sigue al puntero va punteado y un anillo muestra dónde sigue el cable. Mientras dibujas, Deshacer (Ctrl+Z o el botón) quita la última esquina y nunca un paso anterior, Rehacer, Supr, R y las flechas no actúan, y la rueda, el zoom, el botón del medio y acercar el puntero a un borde (que desplaza la vista) mantienen el recorrido, igual que perder el foco de la ventana. Elegir otra herramienta o una pieza de la paleta, cambiar de pestaña, empezar una tarea la IA o cerrar el panel que lo tiene lo cancelan con «Cable cancelado»; con vistas divididas el recorrido sigue en el otro panel. Editar ▸ «Dibujar cables» elige «Continuo» (por omisión) o «Por trozos» (un arrastre desde un pin o un cable hace una «L», y un clic en un pin selecciona la pieza, como antes), sin atajo; se recuerda y vale para todas las ventanas. Ver [Dibujar cables](docs/funciones/cables-buses-y-tuneles.md#dibujar-cables).
- Se quitó la herramienta Cable (su botón en la barra y Ver ▸ «Cable»): Selección dibuja los cables con las mismas reglas, así ya no hay dos maneras distintas de hacer un cable.

### Arreglado

- Los marcos y las notas adhesivas dentro de un componente propio se perdían al guardar el circuito (también al copiar una pieza o al guardar el componente en la librería): ahora se guardan con el componente y vuelven al abrirlo. Un archivo guardado así se abre en VSim 0.7 sin error, pero sin esos marcos y notas dentro del componente. «Desarmar» una pieza cuyos túneles cambian de nombre ya no deja afuera las notas adhesivas del componente. Ver [Editar por dentro](docs/funciones/pestanas-y-componentes.md#editar-por-dentro).

## Versión 0.7 — 2026-11-07

Pestañas agrupadas por circuito y editar un componente por dentro, con barra de lugar, árbol del circuito y «Mirar
adentro»; Matriz LED, Punto de parada y formatos de valor nuevos (octal, caracteres, flotante y punto fijo); «Ordenar
circuito» separa lo que se tapa y endereza cables; un panel derecho nuevo con insignia de problemas, y velocidad ×1000.

### Agregado

- «Punto de parada» (Depuración): una pieza con una entrada que detiene la simulación cuando cumple «Igual a» o «Distinto de» un valor, cada vez que la entrada cambia a un valor que la cumple («Distinto de 0» se detiene en cada cuenta nueva que no es 0); la barra de estado dice cuál fue y con qué valor, y la IA lo ve en sus respuestas al simular y al leer señales (qué pieza, en qué tiempo y por qué; también el «Detener al recibir» de un Terminal). Se puede apagar con «Activo». Ejemplo nuevo «Punto de parada» en Archivo ▸ Ejemplos.
- Formas de onda, editor de memoria y buses con los formatos nuevos: clic derecho ▸ «Mostrar como» en un canal de bus ofrece los ocho formatos (el flotante en 16, 32 y 64 bits, el punto fijo con 2 a 16 bits de fracción), el editor de contenido de una RAM o ROM suma la base «Oct» (su columna de caracteres ya existía para palabras de hasta 8 bits) y el tooltip de un bus muestra el valor en hexadecimal, binario, decimal, con signo, octal, carácter y flotante a la vez. Ver [Formatos de valor](docs/funciones/formas-de-onda.md).
- «Mostrar como» gana Octal, Caracteres (ASCII), Flotante (IEEE 754 en 16, 32 y 64 bits; en otros anchos se ve el hexadecimal) y Punto fijo con un nuevo parámetro «Bits de fracción», en la Constante, los pines de entrada y de salida, el Registro y el Contador. El valor de una Constante o de un pin se escribe también como `0o17`, `'A'`, `1.5` (según el formato). La Constante lee su «Valor» en su formato, pero cambiar su «Mostrar como» no cambia lo que entrega: el «Valor» se reescribe en el formato nuevo (`10` pasa a `0.625` en Punto fijo con 4 bits de fracción; en hexadecimal si el formato nuevo no puede escribir esos bits), y los archivos de antes se abren con los mismos bits. Ejemplo nuevo «Formatos de valor». Ver [Formatos de valor](docs/funciones/componentes.md#formatos-de-valor).
- Un canal nuevo de formas de onda parte con el «Mostrar como» (y los «Bits de fracción») de la parte que maneja ese cable, si tiene ese parámetro (Constante, pines, Registro, Contador): una Constante en Punto fijo con 5 bits de fracción se ve `584.0` y no `18688`. Sin parte con formato, o con partes que no coinciden, queda en hexadecimal como antes; los canales ya guardados y los cambios posteriores del formato de la parte no los tocan. El tooltip de un bus agrega «punto fijo 584.0 (5 bits de fracción)» cuando la parte que lo maneja está en Punto fijo.
- Matriz LED (Entrada/Salida, después del LED): una grilla de LED de 1 a 32 filas por 1 a 64 columnas (8 × 8 por omisión) con entrada «Por filas» (un pin por fila de tantos bits como columnas) o «Barrido» (`Fila`, `Datos` y `Hab.`: cada fila conserva los datos que tuvo más tiempo mientras el barrido estaba en ella hasta que vuelva a pasar, sin tiempos en milisegundos), cuatro aspectos (Redondo, Píxel, Módulo 8×8, Cartel), el color de las muestras del LED, «Ver los apagados» y «Brillo que se apaga» (solo en pantalla; un LED que se apaga se desvanece hasta apagarse del todo, también en pausa). Un bit en Z se ve apagado con un anillo de «desconocido». Los ejemplos «Matriz LED» (un corazón con ocho interruptores) y «Marquesina» (un texto que pasa por una matriz de 8 × 32) están en Archivo ▸ Ejemplos. Ver [Matriz LED](docs/funciones/componentes.md#matriz-led).
- Insignia de problemas en la tira del panel derecho: el ícono «Problemas» muestra cuántos hay, también con el panel cerrado (roja con los errores; ámbar si solo hay avisos; nada si no hay), y la tarjeta del circuito en «Propiedades» suma «n problemas» con el mismo número. Ver [Insignia de problemas](docs/funciones/simulacion-y-paso-a-paso.md#insignia-de-problemas).
- «Ordenar cables» pasa a llamarse «Ordenar circuito» (Editar ▸ «Ordenar circuito», Ctrl+Alt+L, y «Ordenar circuito…», Ctrl+Alt+Mayús+L; las mismas teclas) y gana la casilla «Separar lo que se tapa» (activada por omisión, bajo el título «Partes» del diálogo): mueve lo mínimo las piezas que se tapan entre sí o que quedan encima de un cable ajeno (cada una con su etiqueta) y saca los textos y notas adhesivas que tapan una pieza, a lo largo de su fila primero y nunca encima de otro texto; sin cambiar lo conectado, y después ordena los cables como antes. Es un solo paso de deshacer; la barra de estado cuenta lo que movió y cuántas cosas no pudo separar. En la barra de herramientas, una flechita ▾ junto al botón «Ordenar circuito» abre el diálogo. Ver [Ordenar circuito](docs/funciones/cables-buses-y-tuneles.md#ordenar-circuito).
- «Ordenar circuito…» gana las casillas «Alinear en columnas» (junta en una columna las piezas apiladas cuyo borde izquierdo difiere en 2 unidades o menos del de otra de la columna, encadenadas) y «Enderezar cables moviendo partes» (mueve piezas arriba o abajo para que los cables de salida a entrada queden rectos, solo si así queda al menos un cable recto más: acercarlos sin enderezar ninguno no mueve nada, y un cable que llega por arriba o por abajo de una pieza, como la entrada de un LED, nunca cuenta), activadas por omisión, bajo «Partes». El resumen y el aviso cuentan las partes movidas (con las que se movieron para alinear entre paréntesis), los cables enderezados y, tras un punto y coma, los codos antes y después («…y se aplanará 1 vuelta; codos: 252 → 235»), y la ventana de progreso dice la etapa. Enderezar nunca rompe una fila de piezas una al lado de la otra (como una fila de LEDs): la fila se mueve entera o no se mueve. Ninguna pieza que se mueve (al separar, alinear o enderezar) deja su etiqueta encima de un texto o de otra etiqueta que antes no tapaba, ni tapa más de una que ya tocaba. Ver [Ordenar circuito](docs/funciones/cables-buses-y-tuneles.md#ordenar-circuito).
- «Separar lo que se tapa» también separa etiquetas: una pieza cuya etiqueta tapa otra etiqueta, un texto libre o una nota adhesiva (que se pinta encima de todo) se corre hasta 4 unidades (primero a lo largo de su fila) para que se lean las dos, sin romper una fila ni una columna alineada y sin agregar codos a sus cables. Ver [Ordenar circuito](docs/funciones/cables-buses-y-tuneles.md#ordenar-circuito).
- «Ordenar circuito…» muestra en el lienzo, mientras el diálogo está abierto, un fantasma de lo que va a mover (lo nuevo semitransparente, su lugar de antes atenuado); se actualiza con cada opción y con cada cambio del circuito, desaparece al cerrar, y «Ordenar» aplica justo ese plan sin calcularlo otra vez. Ver [Ordenar circuito](docs/funciones/cables-buses-y-tuneles.md#ordenar-circuito).
- La IA puede pedir a `TidyWires` «separar lo que se tapa» (`separateOverlaps`): además de ordenar cables, mueve lo menos posible las piezas que se tapan entre sí, sin cambiar lo que está conectado, y avisa de las que no pudo separar. Ver [IA y MCP](docs/funciones/ia-mcp.md).
- La IA puede pedir a `TidyWires` «alinear en columnas» (`alignColumns`) y «enderezar cables» (`straighten`), apagados si no los pide: alinea piezas en columnas y las sube o baja para que los cables entre ellas queden rectos, y el aviso cuenta lo que alineó y enderezó. Ver [IA y MCP](docs/funciones/ia-mcp.md).
- «Ver la pieza» (la barra de lugar, el árbol del circuito, F8 y la lista de Problemas) hace brillar la pieza 1,5 s después de viajar hasta ella, para encontrarla a simple vista.
- Pestañas: una ventana tiene varios circuitos en pestañas, agrupadas por circuito con su color. Abrir, Recientes, Ejemplos, Nuevo o soltar un archivo lo abren como pestaña en la ventana; Ctrl+Tab y Ctrl+Mayús+Tab las recorren, Ctrl+W cierra la pestaña y Ctrl+Mayús+W la ventana. Arrastrar una pestaña lleva su grupo entero a otro lugar de la fila, a otra ventana o a una ventana nueva; un doble clic en la pestaña del circuito pliega su grupo. Ventana ▸ «Nueva ventana con este circuito» (Ctrl+Mayús+N) hace lo que antes hacía «Nueva vista». Ver [Ventanas y pestañas](docs/funciones/interfaz-preferencias-y-sesion.md#ventanas-y-pestañas).
- Botón «+» en la fila de pestañas, como en un navegador: va justo después de la última pestaña (con muchas pestañas queda fijo junto a «▾») y abre un circuito nuevo en una pestaña de la ventana, igual que Archivo ▸ Nuevo; un doble clic en la parte vacía de la fila hace lo mismo. Su tooltip dice «Nuevo circuito» con la tecla que tenga Nuevo en ese momento. Ver [Ventanas y pestañas](docs/funciones/interfaz-preferencias-y-sesion.md#ventanas-y-pestañas).
- Entrar a un componente propio: un doble clic en su pieza, el botón «Entrar ↘» que aparece al pasar el mouse, «Entrar» en el clic derecho o Enter con la pieza seleccionada abren el componente en una pestaña del grupo de su circuito. La pestaña muestra los valores de esa pieza mientras simula, y lo que cambias adentro cambia el componente en todo el circuito, en un solo paso de deshacer. Entrar de nuevo trae la misma pestaña con la pieza nueva. Si el componente sale del circuito, sus pestañas se cierran con un aviso. Ver [Entrar a un componente](docs/funciones/pestanas-y-componentes.md#entrar-a-un-componente).
- Barra de lugar en las pestañas de componente: la ruta («circuito › Ram › Selector 2») con cada paso clicable, «Valores de» para elegir qué pieza se simula (o «Sin valores»), cuántos lugares usan el componente, «Ver la pieza ↗» y «Guardar en mi librería» / «Agregar a mi librería». Un cambio que no se pudo hacer adentro se explica ahí y en la barra de estado. Ver [La barra de lugar](docs/funciones/pestanas-y-componentes.md#la-barra-de-lugar).
- Árbol del circuito arriba de la paleta: todas las piezas del circuito, con el ícono de la paleta, y las de adentro de cada componente propio a cualquier profundidad. Un clic lleva a la pieza (primero a su pestaña, abriendo la del componente con los valores de esa pieza si hace falta), un doble clic entra a un componente (Enter hace lo mismo que un clic), y el clic derecho ofrece «Entrar», «Ver la pieza», «Cambiar forma…» y «Propiedades». Un buscador encuentra piezas en todo el circuito, con su ruta. El árbol sigue a la pestaña activa: marca su lugar con el color del grupo y, al pasar a la pestaña o cambiar «Valores de», elige y muestra la fila de ese lugar (con «Sin valores», el primer uso del componente). El árbol y la paleta se pliegan como acordeón con un clic en su cabecera, y lo plegado se recuerda por ventana. Alt+1 y Alt+2 (o Ver ▸ «Árbol del circuito» y «Paleta») funcionan como las ventanas de herramientas de un IDE: abren el panel si estaba plegado y le dan el foco, y si ya lo tenía lo pliegan y el foco vuelve al lienzo; en el árbol las flechas recorren las filas, la flecha arriba en la primera fila pasa al buscador y la flecha abajo vuelve, y Esc devuelve el foco al lienzo. Ver [Árbol del circuito](docs/funciones/pestanas-y-componentes.md#árbol-del-circuito).
- Reglas adentro de un componente: la paleta pone en gris el mismo componente y los que lo contienen, diciendo por qué; los pines del componente toman su valor de afuera; una pestaña sin pieza que mostrar dice «Sin valores»; un cambio que no se puede hacer adentro no cambia nada y la barra de lugar y la barra de estado dicen por qué. Todas las pestañas de un circuito muestran los mismos Problemas, con el camino de cada uno, y F8 entra al componente donde está el problema; una pieza cuyo pin nuevo no cabía en su lugar aparece en Problemas. Los pines de un componente que está dentro de otro (el «Medio sumador» del «Sumador completo», la ALU del LRV32IM) se cambian desde adentro como los de cualquiera: las piezas de adentro de los otros componentes toman el pin nuevo y sus cables lo siguen, en el mismo paso de deshacer, y lo que no puede seguir aparece en Problemas con su camino («Sumador completo › Medio sumador 2: pin b sin conectar»). Deshacer y Rehacer dicen dónde fue el paso («Deshacer agregar (en Ram)») y, si se hizo en otra pestaña del circuito, primero pasan a esa pestaña (abriéndola con los valores de la pieza de entonces si estaba cerrada), deshacen o rehacen ahí y hacen brillar lo que cambió: nunca se deshace algo que no estás viendo. Las memorias, el Mapa de memoria y las ventanas de Terminal siguen a la pieza que muestra la pestaña. Ver [Adentro de un componente](docs/funciones/pestanas-y-componentes.md#adentro-de-un-componente-qué-cambia).
- Mirar adentro: el botón del ojo de la barra (o Ver ▸ «Mirar adentro») hace que, al pasar el mouse sobre una pieza de un componente propio, se destaque con un contorno y un panel flotante crezca desde ella mostrando su interior, con los valores de esa pieza. También con Alt apretada, o con «Mirar adentro» en el clic derecho, sin activar el modo. El panel se encoge de vuelta al sacar el mouse o con Esc. Ver [Mirar adentro](docs/funciones/pestanas-y-componentes.md#mirar-adentro-ver-el-interior-sin-entrar).
- IA por dentro de un componente: `vsim_list_places` lista el circuito y cada componente propio con sus usos, `vsim_open_place` abre el lugar en la ventana de la IA, y `vsim_read_circuit`, `vsim_edit`, `vsim_read_signals`, `vsim_set_inputs`, `vsim_read_memory` y `vsim_picture` aceptan un `place` (el componente y el camino de una pieza): leen el cuerpo con los valores y la memoria de esa pieza, y un cambio adentro es un paso de deshacer y cambia el componente en todo el circuito. Sin `place` siguen actuando sobre el circuito, sea cual sea la pestaña a la vista. Ver [IA (MCP)](docs/funciones/ia-mcp.md#qué-puede-hacer-la-ia).
- La IA en la pestaña: la pestaña del lugar donde la IA lee, cambia o corre (el circuito, o un componente por dentro con los valores de una pieza) lleva un robot chico verde, el verde de «IA: conectada». Mientras dura su tarea el robot se mece suavemente (quieto con «Animación» apagada) y al pasar el mouse dice «La IA está trabajando aquí: «<tarea>»»; un pedido sin tarea lo muestra unos segundos. Al terminar queda gris unos segundos, o hasta que pasas a esa pestaña, y se va. En un grupo plegado sube a la pestaña del circuito; la lista de Ventana y «▾ Todas las pestañas» muestran el mismo robot, y una pestaña que abre la IA (`vsim_open_place`, `vsim_new_circuit`) nace con él. La ventanita de «Presentar» está en la pestaña del robot (la del componente donde trabaja la IA, o la del circuito si ese lugar no tiene pestaña abierta) y se cambia de pestaña con él, sin cambiarte la pestaña que estás mirando. La foto de la ventana entera (`vsim_window_picture`), el catálogo de componentes, las listas, los ajustes y «Presentar» no son trabajo en un lugar: dejan el robot donde estaba. Ver [La IA en la pestaña](docs/funciones/ia-mcp.md#la-ia-en-la-pestaña).

- Velocidad ×1000 en el selector de la barra, entre ×100 y «Máxima»: un circuito grande, como el LRV32IM importado de Logisim, corre lo bastante rápido para que su Terminal escriba de a poco. Ver [Interfaz, preferencias y sesión](docs/funciones/interfaz-preferencias-y-sesion.md).

- Anchos que siguen lo conectado: al dibujar un cable, poner una pieza o moverla, una pieza con «Ancho (bits)» (pines de entrada y salida, Constante, Interruptor, LED, Punto de parada, compuertas, Buffer, multiplexor, registro, contador, sumador y los demás bloques) toma el ancho de lo que tocan sus pines de datos, en el mismo paso de deshacer que la conexión, y la barra de estado lo dice («Constante tomó el ancho de lo conectado: 8 bits»). Si tocan anchos distintos (contando lo que hay más allá de las otras piezas que une el mismo cable), si algo ya conectado tiene el ancho de ahora o si la pieza no puede tomarlo, no cambia nada y queda el aviso de anchos incompatibles: nunca elige entre anchos que no coinciden ni depende del orden de las piezas en el archivo. Entre piezas sueltas, cede la que solo muestra el valor (pin de salida, LED, Punto de parada) ante la que lo entrega, y esta ante un bloque. No se propaga más allá de la pieza. La IA sigue la misma regla y su respuesta dice qué pieza cambió. Ver [Anchos que siguen lo conectado](docs/funciones/cables-buses-y-tuneles.md#anchos-que-siguen-lo-conectado).

- «Crear componente desde selección…» (y «Convertir en componente…») pregunta «Mantener los enlaces de las memorias» cuando una RAM o ROM de la selección está enlazada a un archivo: marcada (lo normal), el componente se queda con el enlace; desmarcada, copia las palabras y quita el enlace con el aviso de siempre. «Actualizar componente…» hace la misma pregunta (antes siempre quitaba el enlace). Ver [Memoria: archivos enlazados](docs/funciones/componentes.md#memoria-archivos-enlazados).

### Cambiado

- La paleta con el teclado: las flechas la recorren sin empezar a colocar cada pieza por la que pasan (antes la primera flecha ya empezaba a colocar y el foco se iba al lienzo); Enter elige como un clic, la flecha arriba en la primera fila pasa al buscador y la flecha abajo en el buscador vuelve a la primera pieza, y Esc devuelve el foco al lienzo. Ver [Colocar componentes](docs/funciones/edicion.md#colocar-componentes).
- Las pestañas de varios circuitos con el mismo nombre se distinguen: dos «4-bit adder» de carpetas distintas muestran «4-bit adder — clase1» y «4-bit adder — clase2», y dos copias sin guardar del mismo ejemplo, «4-bit adder» y «4-bit adder 2». La franja de color del grupo es más gruesa (4 px) y el cuerpo de cada pestaña toma un tinte del color de su grupo (más fuerte en la activa), en los temas claro y oscuro.
- Cada pieza de un componente tiene su propio contenido de memoria: en la pestaña de un componente, el editor de una RAM o una ROM (y su «Importar…») cambia solo la pieza de «Valores de» («Contenido de RAM1 de Memoria chica — solo Memoria 1»); antes cambiaba el componente y con él todas sus piezas. «Usar para todas las piezas» lo pasa al componente y «Volver al del componente» lo quita (los dos junto a Aceptar y Cancelar, y como ellos cierran el editor); con «Sin valores» se edita el del componente. Cada pieza parte de su contenido al simular y con «Reiniciar». Los circuitos se guardan en el formato 6, que VSim 0.6 no abre (lo dice al intentarlo); los archivos anteriores se abren igual. Ver [Adentro de un componente](docs/funciones/pestanas-y-componentes.md#adentro-de-un-componente-qué-cambia).
- Continuar donde quedaste recuerda cada ventana con sus pestañas: el orden de los grupos, el zoom de cada pestaña, la activa, los grupos plegados y, en una pestaña de componente, la pieza cuyos valores mostraba; una pestaña de componente recuerda su propia división de la vista. Un componente que ya no está en su circuito se avisa junto con los archivos que faltan. Abrir VSim con un archivo (línea de comandos o doble clic) ya no pierde la sesión: vuelve igual y el archivo se suma como un grupo nuevo de la ventana activa (si ya estaba, solo se enfoca). Ver [Sesión y recuperación](docs/funciones/interfaz-preferencias-y-sesion.md#sesión-y-recuperación).
- «Crear componente desde selección…» y «Convertir en componente…» de un marco llevan adentro del componente los marcos de la selección, en el mismo lugar (antes se perdían); las notas adhesivas se siguen quedando en el lienzo. Ver [Componentes propios](docs/funciones/componentes.md#componentes-propios).
- El doble clic en una pieza de un componente propio entra al componente en vez de abrir sus Propiedades, que siguen en el inspector y en el clic derecho. Ver [Entrar a un componente](docs/funciones/pestanas-y-componentes.md#entrar-a-un-componente).
- Un circuito nuevo de la IA (`vsim_new_circuit`) se abre como una pestaña nueva de la ventana activa, como Archivo ▸ Nuevo, en vez de en una ventana propia. Ver [Qué puede hacer la IA](docs/funciones/ia-mcp.md#qué-puede-hacer-la-ia).
- Ventana ▸ «Nueva vista» ahora se llama «Nueva pestaña del mismo circuito» y abre una pestaña en la misma ventana; Archivo ▸ «Cerrar ventana» pasó a Ctrl+Mayús+W y Ctrl+W es ahora «Cerrar pestaña». Ver [Ventanas y pestañas](docs/funciones/interfaz-preferencias-y-sesion.md#ventanas-y-pestañas).
- La pestaña «Componentes» del inspector y el panel «Proyecto» se van: su lugar lo toma el [árbol del circuito](docs/funciones/pestanas-y-componentes.md#árbol-del-circuito) de la columna izquierda, que no agrupa por tipo, no muestra los marcos ni los valores, y en vez de filtrar busca en todo el circuito. Las piezas sin etiqueta del mismo tipo en un mismo lugar se numeran («Interruptor 1», «Interruptor 2») en el árbol, la barra de lugar y Problemas, y la ruta de la barra ya no muestra los identificadores («circuito › Ram › Selector 2» en vez de «Ram (c5) › Selector (c2)»).
- El panel derecho deja las dos filas de pestañas: sus secciones (Propiedades, Problemas, Notas, Mapa de memoria) son íconos en una tira fija al borde de la ventana, que queda con el panel cerrado y lleva insignias (problemas en rojo o ámbar, la cuenta de notas en gris). Un clic en el ícono abierto, la ✕ o un doble clic en el divisor lo cierran; vuelve con su sección y su ancho, también al continuar donde quedaste. Alt+3 … Alt+6 (y Ver ▸) abren, cambian o cierran cada sección. Ver [Panel derecho](docs/funciones/interfaz-preferencias-y-sesion.md#panel-derecho).
- Propiedades se ordena: una tarjeta arriba (ícono, nombre y tipo de lo seleccionado; sin selección, el circuito con sus piezas, cables y problemas), secciones («General», «Configuración», los grupos de la pieza y «Descripción»), un ícono gris junto a cada ajuste común e interruptores «Sí»/«No» en vez de casillas. Ver [Etiquetas, textos y Propiedades](docs/funciones/edicion.md#etiquetas-textos-y-propiedades).

### Arreglado

- El chip «Entrar ↘» ya no se va cuando vas hacia él en línea recta desde un componente con una forma que no llena su recuadro (un triángulo, por ejemplo): se queda mientras el puntero está entre el componente y el chip, y se va al salir de ahí.
- La pieza que flota antes de colocarla (de la paleta o de «Mis componentes») gira con tus teclas de Girar y Girar al revés, no siempre con R: si cambias el atajo en Preferencias ▸ Atajos de teclado (por ejemplo a Ctrl+R), la pieza gira con esa tecla al instante y R deja de girarla; la frase de la barra de estado nombra tus teclas. Ver [Colocar componentes](docs/funciones/edicion.md#colocar-componentes).
- Cuando un cambio en Propiedades se rechaza porque un pin nuevo caería sobre un cable (mostrar Q̅ en un flip-flop, pasar una Matriz LED a «Barrido» con cables puestos), el aviso nombra ese pin; antes siempre hablaba de Q̅, también en piezas que no lo tienen.
- Cuando Propiedades rechaza un cambio por un cable (por ejemplo «Entrada: Barrido» en una Matriz LED, o «Mostrar Q̅» en un flip-flop), el control vuelve al valor que la pieza tiene, en vez de seguir mostrando el valor rechazado; el aviso en rojo se queda.
- Cuando la IA pide una Constante o un Interruptor con un valor que no sirve (por ejemplo `'A'` con ancho 1), el error le explica en una frase qué pasó y cómo arreglarlo, en vez de devolverle un nombre interno de mensaje.
- Cambiar de tema (claro ⇄ oscuro) ya no deja la ventana a medias, con la barra de herramientas, los paneles y las pestañas en el tema anterior: el campo de porcentaje del zoom de la barra de estado cortaba el cambio.
- El editor de contenido de una RAM o una ROM tiene un botón principal: Aceptar se ve destacado, como en los otros diálogos de VSim (antes todos sus botones eran grises). Enter en la grilla sigue bajando de fila y, escribiendo en una celda, la da por lista; no cierra el editor. Ver [Memoria: editor de contenido](docs/funciones/componentes.md#memoria-editor-de-contenido).
- El botón «Entrar ↘» que aparece al pasar el mouse por una pieza de un componente propio pone el puntero en una mano mientras el mouse está sobre él, para que se note que es un botón; al salir vuelve el puntero de siempre. Ver [Entrar a un componente](docs/funciones/pestanas-y-componentes.md#entrar-a-un-componente).
- «Entrar» es la primera opción del clic derecho de una pieza de un componente propio, separada del resto; antes quedaba más abajo, después de «Borrar». «Mirar adentro» va justo debajo, con el ojo del botón de la barra (antes era la última opción, sin ícono). Ver [Entrar a un componente](docs/funciones/pestanas-y-componentes.md#entrar-a-un-componente).
- «Mirar adentro» ya no se encoge y desaparece apenas aparece (con el ojo activado y desde el clic derecho): el panel crecía bajo el mouse, el lienzo creía que el mouse se había ido y lo cerraba. Ahora crece desde al lado del mouse y nunca queda bajo él (cerca del borde de la pantalla va al otro lado); si el mouse entra al panel, se queda hasta que sale, y el de «Mirar adentro» del clic derecho espera a que el mouse vuelva del menú. Ver [Mirar adentro](docs/funciones/pestanas-y-componentes.md#mirar-adentro-ver-el-interior-sin-entrar).
- Ctrl+Tab y Ctrl+Mayús+Tab cambian de pestaña esté donde esté el foco: antes, desde el lienzo el primero llevaba el foco al inspector y desde ahí recorría las pestañas del inspector. Ctrl+Av Pág y Ctrl+Re Pág también cambian de pestaña con el foco en el inspector. Ver [Ventanas y pestañas](docs/funciones/interfaz-preferencias-y-sesion.md#ventanas-y-pestañas).
- La búsqueda del árbol del circuito pone en negrita lo que coincide también cuando solo coincide sin tildes (buscar «accion» marca «Acción»); antes la fila aparecía pero sin negrita.
- Un atajo personalizado que guardaste para «Cerrar ventana» cuando era Ctrl+W (el id antiguo `file.close`) ya no se pierde sin aviso: pasa a «Cerrar ventana» de ahora (Ctrl+Mayús+W por defecto); si ya habías puesto otro o la tecla es de otra acción, se descarta y queda anotado en el registro.
- Las pestañas que no estás viendo ya no refrescan su lienzo sesenta veces por segundo (con varios componentes abiertos en un circuito grande restaban velocidad); al volver a una se pone al día de inmediato.
- Continuar donde quedaste: si una pestaña guardada no se podía leer, la pestaña activa ya no cambia por la que quedó en su lugar.
- La IA por dentro de un componente: un `place` con un camino que no es de ningún uso del componente (se borró la pieza, o un error de tipeo) ya no cae en otra pieza sin avisar: vuelve como error con la explicación y `vsim_list_places` para ver los usos. Y una `@` (o un `%`) en el id del componente o en el camino ya no rompe la codificación del lugar.
- La IA ya no se queda esperando para siempre: un pedido en el que VSim fallaba por dentro (una parte de VSim que no se pudo cargar porque sus archivos cambiaron mientras corría, un error de VSim) quedaba sin respuesta, y después de cuatro VSim contestaba «Too many requests at once» a todo hasta volver a abrirlo. Ahora la IA recibe el error con lo que pasó, y un pedido que no termina en 3 minutos vuelve como error y libera su lugar. Ver [Mientras trabaja](docs/funciones/ia-mcp.md#mientras-trabaja-detener-y-deshacer).
- La IA ve en los Problemas (`vsim_read_problems`) el contenido propio de una pieza que no hace lo que parece, como la lista Problemas: el que usa en vez del archivo enlazado y el de una memoria que ya no está en el componente; antes solo los veías tú. Ver [Qué puede hacer la IA](docs/funciones/ia-mcp.md#qué-puede-hacer-la-ia).
- La IA escribe las palabras de la memoria de una pieza: `SetMemoryContents` en el lugar de una pieza concreta escribe el contenido propio de esa pieza (un Ctrl+Z, como «Solo esta pieza» del editor) en vez de rechazarse; esa llamada lleva solo escrituras de memoria.
- En la pestaña de un componente, «Editar descripción…», «Cambiar forma…» para todas las piezas y «Actualizar desde la librería» sobre una pieza de adentro ya no quedan solo en la pestaña: cambian ese componente en el circuito (y en el archivo al guardar), en un solo paso de deshacer. Ver [Adentro de un componente](docs/funciones/pestanas-y-componentes.md#adentro-de-un-componente-qué-cambia).
- Un archivo enlazado a una memoria dentro de un componente (con «Enlazar archivo…» en su pestaña, o soltándolo ahí) ya no se pierde al guardar ni con el siguiente cambio: es del componente, en todas sus piezas, y sigue enlazado al volver a abrir el circuito. Ver [Adentro de un componente](docs/funciones/pestanas-y-componentes.md#adentro-de-un-componente-qué-cambia).
- El contenido propio que una pieza guarda para una memoria que ya no está en su componente ya no queda escondido: Problemas lo lista y el clic derecho en la fila ofrece «Olvidar ese contenido». Ver [Adentro de un componente](docs/funciones/pestanas-y-componentes.md#adentro-de-un-componente-qué-cambia).
- Una pieza que tiene su propio contenido de una memoria enlazada a un archivo aparece en Problemas («… usa su propio contenido, no el archivo enlazado»), con «Volver al del componente» en el clic derecho de la fila. Ver [Adentro de un componente](docs/funciones/pestanas-y-componentes.md#adentro-de-un-componente-qué-cambia).
- Quitar un pin desde adentro de un componente ya no deja sus cables sueltos sin aviso: Problemas lista cada cable que llegaba al pin, en el circuito y dentro de otros componentes («Inversor: el pin a ya no existe; su cable quedó suelto»). Ver [Adentro de un componente](docs/funciones/pestanas-y-componentes.md#adentro-de-un-componente-qué-cambia).
- En la pestaña de un componente, el dibujo de una memoria y sus avisos en Propiedades («Agrandar a…», «Ensanchar a…») siguen el contenido propio de la pieza de «Valores de», no el del componente.
- Deshacer ya no se traba en un cambio hecho en la pestaña de un componente que se cerró después de que el componente cambiara desde otra parte (por ejemplo, con «Actualizar desde la librería»).
- La columna izquierda: el divisor entre «Circuito» y «Paleta» ahora se arrastra (y se recuerda), y plegar y volver a abrir la Paleta (o el Circuito) ya no hace desaparecer el otro panel: vuelven los dos con su altura anterior.
- Propiedades: el encabezado «Configuración» y los de grupo ocupan todo el ancho como «General», los nombres de los ajustes van a la izquierda, la tarjeta no repite el tipo cuando la etiqueta es igual, el campo «Texto» ya no se sale del panel, los campos largos muestran su comienzo y los interruptores y encabezados crecen con la escala de la interfaz. Ver [Etiquetas, textos y Propiedades](docs/funciones/edicion.md#etiquetas-textos-y-propiedades).
- El «Desplazador» ya no deja toda la salida en Z cuando algún bit de A está en Z: con S definida, cada bit se mueve a su lugar (también los que están en Z) y los que entran valen 0, como en Logisim. El LRV32IM importado de Logisim leía 0 del Teclado (el byte llega con el resto del bus suelto) y ahora lee la tecla. Ver [Bloques de N bits](docs/funciones/componentes.md#bloques-de-n-bits).
- Un archivo de memoria de Logisim (`v2.0 raw`) con una repetición de 0 palabras (`0*0`, como la que escribe el BinaryConverter2 del LRV32IM en `fast-rfact.ram`) ya no se rechaza como «no es una repetición válida»: no agrega nada, como en Logisim. Ver [Memoria: archivos enlazados](docs/funciones/componentes.md#memoria-archivos-enlazados).
- El cable que quedó suelto al quitar un pin desde adentro de un componente ya no desaparece de Problemas al guardar y volver a abrir el circuito: un cable que llega al borde de una pieza de un componente propio donde no hay pin, sin tocar nada más ahí, se lista siempre («Inversor: un cable llega a su borde donde no hay pin; quedó suelto»), con la punta marcada en rojo, en el circuito y dentro de los componentes, y la IA lo ve igual. Mientras dura la sesión en que se quitó el pin, la fila sigue nombrando el pin, una sola vez. Ver [Conexiones pendientes](docs/funciones/componentes.md#conexiones-pendientes).
- La IA ve todas las filas de Problemas (`vsim_read_problems`), las mismas que la lista: antes no veía el cable suelto de un pin que se quitó por dentro, el pin que quedó en otro lugar de la pieza, el pin desconectado al cambiar la forma, las piezas con una versión anterior a la de la librería que se romperían al actualizarlas (solo veía un terminal sin nada por dentro), el archivo enlazado que no se puede leer ni los archivos de la librería que no se pudieron cargar. Ver [Qué puede hacer la IA](docs/funciones/ia-mcp.md#qué-puede-hacer-la-ia).

## Versión 0.6 — 2026-11-04

Terminal, Teclado y UART 16550 para que un circuito escriba y lea texto; imprimir y exportar a PDF en varias hojas;
importar y exportar circuitos de Logisim (beta); y buses con grupos de bits. Desde esta versión hay instaladores con
Java incluido para Windows y Linux (msi, zip portátil, deb, rpm, AppImage, Flatpak y Snap), y Ayuda ▸ «Reportar un
problema» lleva directo a GitHub.

### Agregado

- Esquemas de colores «Logisim» y «Chipmunk» (Preferencias ▸ General ▸ Esquema de color), con los colores de Logisim-evolution (lienzo blanco, piezas negras, cables verdes) y de diglog de Chipmunk (pantalla gris oscuro, compuertas cian, pines rojos, cables verdes en 0 y rojos en 1); el dibujo de las piezas no cambia. Ver [Preferencias](docs/funciones/interfaz-preferencias-y-sesion.md#preferencias).
- «Exportar a PDF…» e «Imprimir…» tienen el botón «Ver hojas en el circuito» (recuerda las opciones y el margen, enciende «Mostrar hojas de impresión» y cierra el diálogo; solo con «Todo el circuito»), y mientras las hojas se ven en el circuito, «Todo el circuito» sale en esas mismas hojas, con la nota «Se usan las hojas que ves en el circuito.» bajo la línea de estado (solo mientras el papel, la orientación, la escala, el encabezado y pie, las guías, las notas adhesivas y el margen del diálogo son los que ves en el circuito). La IA también empieza las hojas de sus PDF de todo el circuito donde están ancladas las del lienzo (su papel, escala y opciones salen de su pedido), y puede mostrarlas en una ventana con el ajuste «Mostrar hojas de impresión». Ver [Exportar a PDF](docs/funciones/importar-y-exportar.md#exportar-a-pdf).
- Archivo ▸ «Imprimir…» (Ctrl+P) imprime en papel las mismas hojas que muestra la vista previa, con el mismo diálogo que «Exportar a PDF…». Si en el diálogo de la impresora eliges otro papel u orientación, o la impresora necesita un margen mayor, VSim rehace la vista previa y espera a que vuelvas a pulsar «Imprimir…», así nunca sale algo que no viste. En horizontal el papel sale igual que el PDF, con los textos de la Terminal, de las etiquetas y de las piezas giradas derechos, y el texto va en la fuente de VSim, no en la de la impresora. Sin impresoras instaladas queda deshabilitado. Ver [Imprimir](docs/funciones/importar-y-exportar.md#imprimir).
- «Imprimir…» usa el papel por defecto de la impresora (por ejemplo Carta) en vez de A4 y lo avisa en el diálogo; si eliges otra impresora con otro papel por defecto y no habías elegido papel, rehace la vista previa antes de imprimir, para que el borde no salga cortado. Ver [Imprimir](docs/funciones/importar-y-exportar.md#imprimir).
- Ver ▸ «Mostrar hojas de impresión» (y un botón en la barra de herramientas) dibuja sobre el circuito las hojas que saldrían al imprimir o exportar a PDF todo el circuito: el borde de cada hoja a trazos grises, la franja que comparten dos vecinas, «Hoja n» en cada una y un contorno ámbar alrededor de las piezas y marcos que un borde corta aunque cabrían en una hoja. Con varias hojas, su cuadrícula sigue, tenue, por todo el lienzo, y al arrastrar piezas o marcos el contorno ámbar aparece ya en la vista previa si un borde los cortaría donde los sueltes. Mientras se ven, las hojas quedan quietas al editar (si el circuito crece hacia la izquierda o arriba se agrega una columna o fila de ese lado); ocultarlas y mostrarlas de nuevo las vuelve a repartir, y con «Ajustar a una hoja» o una sola hoja se sueltan y se reparten desde la esquina del circuito en cuanto vuelvan a ser varias. Un clic en el rótulo de arriba («A4 vertical · 100 % · 2 × 3 = 6 hojas») cambia el papel, la orientación o la escala, o abre «Más opciones…». Nunca salen en las imágenes, el PDF ni la impresión. Ver [Hojas de impresión en el lienzo](docs/funciones/importar-y-exportar.md#hojas-de-impresión-en-el-lienzo).
- «Saltar hojas vacías» (en Apariencia de «Exportar a PDF…» e «Imprimir…», junto a «Guías para unir hojas», activada por defecto y recordada): las hojas donde no cae nada del circuito no salen en el PDF ni en la impresora; las demás conservan su número («Hoja 5 de 6»), la línea de estado dice «· se imprimen 4», la vista previa y la barra de avance cuentan solo las que salen, y junto a una hoja saltada no van pestaña, marcas ni su número. En el circuito esas hojas se ven tenues con «Hoja 2 · vacía», el rótulo agrega «· se imprimen 4» («· se imprime 1» si es una) y las opciones rápidas tienen la misma casilla, solo con varias hojas; la IA la respeta al exportar (todo el circuito, una selección o un marco). Un marco cuenta por lo que dibuja (borde, barra de título y, solo con color y en color, su interior), así que un marco grande sin color no mantiene hojas vacías; el límite de 1.000 hojas cuenta las que salen, no las de la grilla. Las líneas de la cuadrícula fuera de las hojas se desplazan con el circuito. Ver [Exportar a PDF](docs/funciones/importar-y-exportar.md#exportar-a-pdf).
- El diálogo de «Exportar a PDF…» e «Imprimir…» crece con su contenido (un aviso nuevo, un texto más largo) en vez de cortar controles; nunca se encoge ni se sale de la pantalla.
- En «Imprimir…», los avisos de la impresora destacan: en verde con un icono de información «Papel cambiado a Carta, el de la impresora.» y en ámbar con un icono de advertencia los desajustes de papel. Si eliges un papel distinto del que la impresora tiene por defecto, avisa de inmediato («La impresora tiene Carta por defecto: si en la bandeja hay Carta, una hoja A4 saldrá cortada.») en vez de esperar a que imprimas.
- Cada versión con etiqueta (`vX.Y`) construye sola sus instaladores con Java incluido (msi y zip portátil, deb, rpm, AppImage, Flatpak y Snap; dmg desde la 1.0), los revisa instalados y deja una release en borrador con `SHA256SUMS` y notas sacadas del «Resumen» de la versión en este archivo. Ver [Publicar una versión](packaging/README.md#publicar-una-versión).
- Una guía, [Cómo instalar y probar](docs/instalar.md), explica por sistema y formato cómo instalar VSim 2 (Windows, macOS, Linux y el jar), qué hacer con los avisos de SmartScreen y Gatekeeper, dónde quedan las preferencias y cómo reportar un problema. El README apunta a ella.
- En macOS, un doble clic en un `.vsim` en Finder (o soltarlo sobre el icono del Dock) lo abre en VSim, también si el aviso llega mientras VSim arranca. Ver [Abrir y guardar](docs/funciones/importar-y-exportar.md#abrir-y-guardar).
- Ayuda ▸ «Reportar un problema…» abre en GitHub el formulario de problemas (en el idioma de VSim) con la versión, el sistema y el formato de instalación ya completados; hay también un formulario para proponer ideas. «Copiar información» de Acerca de incluye ahora el formato de instalación. Ver [Reportar un problema](docs/funciones/interfaz-preferencias-y-sesion.md#reportar-un-problema).
- Pantalla de inicio: al abrir, VSim muestra un semisumador en el lienzo, el logo, la versión y «Cargando…», al menos 3 segundos y centrada en la pantalla del mouse. Ver [Pantalla de inicio](docs/funciones/interfaz-preferencias-y-sesion.md#pantalla-de-inicio).
- Cada circuito tiene un **nombre propio**, aparte del nombre de su archivo: Propiedades sin nada seleccionado muestra «Nombre del circuito» y lo cambia en un paso de deshacer. La ventana sigue mostrando el nombre del archivo; un circuito nuevo toma el del archivo al guardarlo por primera vez y «Guardar como…» no lo cambia. Un circuito importado de Logisim conserva el nombre de su circuito principal (por ejemplo «Simple Uprog Lrv32im») y al exportarlo a Logisim vuelve como el nombre del circuito principal; la IA lo ve al leer el circuito. Los archivos sin nombre guardado toman el de su archivo, como antes. Ver [Abrir y guardar](docs/funciones/importar-y-exportar.md#abrir-y-guardar).
- Archivo ▸ Importar ▸ «Circuito de Logisim (.circ) (beta)…»: abre (es beta: no lo hemos probado lo suficiente) un proyecto de Logisim 2.7 como un documento nuevo sin guardar, con el nombre del archivo; los otros circuitos del proyecto quedan como componentes propios incrustados. El trabajo corre fuera del hilo de la ventana, con una ventana de progreso (y «Cancelar») solo si tarda más de 2 segundos. Si algo no queda igual, un informe lo lista por circuito y, dentro de cada uno, en Diferencias reales (una RAM o un contador que no hacen lo mismo con las patas como están, una pata que no se pudo unir), Sin soporte, Aproximado e Inválido; un aviso que se repite se explica una sola vez seguido de las piezas a las que se aplica, y un clic en una pieza la selecciona y la centra en el lienzo (en un componente propio el enlace va una vez en el título del circuito, con el camino «Componente › Interior»; la ventana del informe no bloquea el editor, se puede agrandar y recuerda su tamaño; el de la exportación es igual); un archivo que no es un proyecto de Logisim da un aviso con su propio motivo. Ver [Importar un circuito de Logisim](docs/funciones/importar-y-exportar.md#importar-un-circuito-de-logisim-beta).
- Los túneles que se importan de Logisim llegan «Sin dirección», como en Logisim: el importador ya no adivina cuál es la entrada de cada nombre, así que un nombre que reciben dos lugares (como `D31-D0` del LRV32IM) o ninguno ya no da errores ni avisos, y el informe ya no explica qué túnel quedó como entrada. Los túneles solos con su nombre siguen avisándose. Cada nombre toma su propio color, el mismo en todos sus túneles (no todos rojos). Ver [Importar un circuito de Logisim](docs/funciones/importar-y-exportar.md#importar-un-circuito-de-logisim-beta).
- El importador respeta el dibujo de Logisim: los cables quedan como los dibujó (puedes pasar Herramientas ▸ «Limpiar cables» después) y las posiciones se separan una vez y media para que las piezas de VSim, más grandes, tengan lugar. Los textos conservan su anclaje de Logisim (izquierda, centro o derecha; arriba, base o abajo) y el informe avisa cuando uno queda encima de una pieza; las constantes, el reloj y el botón quedan derechos, con su texto legible, aunque en Logisim miren hacia arriba o hacia abajo.
- Los túneles tienen el parámetro «Dirección»: «Con dirección» (por omisión, como siempre) o «Sin dirección». Un túnel sin dirección es el mismo cable que todos los de su nombre y cualquiera puede recibir la señal o entregarla, como en Logisim; se dibuja sin la flecha y no da los avisos de entrada y salida. Se cambia en cualquier túnel, en los dos sentidos, y un nombre puede mezclar ambos; uno sin dirección solo con su nombre da un aviso, y dos piezas que pelean por él, el cortocircuito de siempre. Los circuitos anteriores se abren y se guardan igual. Ver [Túneles de cables](docs/funciones/cables-buses-y-tuneles.md#túneles-de-cables).
- Archivo ▸ Exportar ▸ «Circuito de Logisim (.circ) (beta)…»: guarda el circuito como un proyecto de Logisim 2.7 que Logisim abre con las mismas conexiones; los componentes propios pasan como circuitos con su forma y sus pines. Lo que Logisim no tiene (la ALU, la UART, piezas de más de 32 bits…) queda fuera, y lo que se aproxima (un reloj, una RAM de flanco de bajada, un Terminal de 8 bits…) se lista en un informe al terminar. Si la escritura falla, el archivo que había queda intacto. Ver [Exportar a Logisim](docs/funciones/importar-y-exportar.md#exportar-a-logisim-beta).
- El registro tiene el parámetro «Disparo»: «Flanco de bajada» (por omisión), «Flanco de subida», «Nivel alto» y «Nivel bajo». Los dos niveles lo hacen funcionar como un latch: mientras el reloj está en ese nivel y EN ≠ 0, Q sigue a D; al salir del nivel guarda el último valor. CLR gana en todos los modos y los circuitos anteriores quedan en «Flanco de bajada»; el dibujo no cambia. La descripción de la pieza explica cada opción. Detalle en [Bloques de N bits](docs/funciones/componentes.md#bloques-de-n-bits).
- La RAM tiene el parámetro «Flanco» («Bajada» por omisión, «Subida»), visible solo con «Escritura: Con reloj»: escribe cuando `CLK` pasa de 1 a 0 o de 0 a 1. Los circuitos anteriores quedan en «Bajada»; el dibujo de la RAM es el mismo con los dos flancos. Detalle en [Memoria: RAM y ROM](docs/funciones/componentes.md#memoria-ram-y-rom).
- «Separador de bus» y «Unión de bus» con **grupos de bits**: cada pin puede llevar varios bits como un bus. «Bits por pin» en Propiedades parte el bus en pines iguales (4 en un bus de 8 da dos nibbles) y «Configuración avanzada…» abre una ventana con la tabla de pines y sus tramos, una tira de bits para pasar bits de un pin a otro con un clic, el texto editable (`7-11,25-31|15-19`), los problemas y una vista previa; Aceptar aplica todo en un paso de deshacer. Un pin puede llevar bits salteados (el inmediato de `sw` de RISC-V) y un bit puede quedar sin usar (en la Unión sale en Z). Los pines de varios bits se dibujan gruesos con sus bits como etiqueta; con ellos los pines van cada dos cuadros y la pieza se ensancha para que la etiqueta más larga se lea entera, sin cortes. Con un bit por pin la pieza es la de siempre y los circuitos de antes se abren igual. En la ventana, Enter en el campo «Como texto» aplica el texto y, si no queda ningún problema, acepta (con un problema lo muestra y la ventana sigue abierta); Aceptar es el botón principal, lee el texto escrito antes de aplicar y los botones quedan fijos abajo; un tramo escrito al revés (`11-7`) vale lo mismo que `7-11` (en la tabla sale de menor a mayor) también en la IA y en los archivos; la ventana se ajusta a su contenido, con una vista previa compacta y ocho colores de pin todos distintos (los bits «sin usar» se reconocen por no tener relleno). «Bits por pin» y el resumen dicen cuándo el último pin lleva menos bits («2 pines de 7 bits (el último de 1)») y se ponen al día al cambiar el «Ancho». Cambiar los grupos o el «Ancho» nunca une en silencio un pin al cable de otro bit del mismo ancho: se rechaza nombrando el pin, igual desde «Bits por pin», la ventana, Propiedades, «Configurar…» y la IA, que además reagrupa al cambiar solo el «Ancho» como Propiedades y recibe los problemas en palabras («el bit 40 no existe en un bus de 8 bits»). Ver [Grupos de bits](docs/funciones/cables-buses-y-tuneles.md#grupos-de-bits).
- Un archivo que no se puede abrir ahora lo dice con un aviso (antes, desde la línea de comandos, solo quedaba en el registro): nombra el archivo y explica por qué, distinguiendo uno guardado con un VSim más nuevo (con ambas versiones), uno que no es de VSim (si parece de Logisim, dice que se importa desde Archivo ▸ Importar) y uno dañado (indica el componente o elemento que falló). El texto técnico está en «Detalles». Al arrancar, varios archivos con problemas dan un solo aviso.
- El monitor de bytes de la ventana del Terminal marca con una fila «… N bytes perdidos …» los bytes que el registro descartó antes de que la ventana los leyera, en vez de saltárselos sin avisar. Ver [Terminal](docs/funciones/componentes.md#terminal).
- Un lienzo completamente vacío muestra al centro un texto suave que dice cómo empezar («Arrastra una pieza desde la paleta para empezar» y «o abre un ejemplo en Archivo ▸ Ejemplos»). Desaparece al poner cualquier cosa, vuelve si borras todo y no sale en las imágenes, el PDF ni la impresión. Ver [Lienzo vacío](docs/funciones/interfaz-preferencias-y-sesion.md#lienzo-vacío).
- «Los cables siguen al mover» tiene el atajo Ctrl+E (se puede cambiar en Atajos de teclado). La ayuda del botón muestra la tecla vigente y la barra de estado dice si quedó activado o desactivado.
- Herramienta **Texto** en la barra de herramientas y en el menú Ver (después de «Nota adhesiva»): un clic en el lienzo abre el campo de texto en ese punto y el editor vuelve a Selección.
- Clic derecho sobre un pin de bus de un componente ofrece «Agregar separador de bus» (en una salida) o «Agregar unión
  de bus» (en una entrada): pone la pieza del ancho del pin, hacia afuera y unida por un cable, en un solo paso de
  deshacer, y la deja seleccionada.
- Simulación ▸ «Avanzar un ciclo de reloj» (Ctrl+F7, y un botón en la barra de «Paso a paso» junto al del flanco)
  avanza hasta justo después del próximo flanco de bajada, donde guardan los flip-flops: lo que antes hacía Mayús+F7.
  Después de un avance por flanco el estado dice qué flanco fue («flanco de subida», «flanco de bajada», o «flanco de
  subida y de bajada» con dos relojes que cambian en sentidos opuestos a la vez).
- La IA también puede avanzar un ciclo de reloj completo, y cuando avanza por flancos la respuesta dice qué flanco fue.
- **Pulsador** en Entrada/Salida, después del Interruptor: vale 1 solo mientras lo mantienes apretado con el mouse y vuelve a 0 al soltarlo (donde sea), con Esc, al perder la ventana el foco y al pausar o reiniciar la simulación. Apretarlo no deja paso de deshacer, no marca el archivo ni lo selecciona; para moverlo, arrástralo desde la manilla de la izquierda. Al reiniciar la simulación empieza suelto. Cuenta como entrada en la tabla de verdad y en «Crear componente», y la IA lo fija con `vsim_set_inputs`. Ver [Pulsador](docs/funciones/componentes.md#pulsador).
- Ver ▸ «Valores de los buses» (y un botón en la barra de herramientas) oculta el valor escrito sobre cada bus; las
  imágenes y el PDF siguen al lienzo. El globo, el árbol y las formas de onda conservan el valor. Se recuerda, no tiene
  tecla por omisión y la IA puede cambiarlo durante una tarea.
- **Terminal** en Entrada/Salida: una pantalla de texto de filas por columnas que el circuito escribe de a un byte en un flanco de reloj (`D`, `CLK`, `WE`, `CLR`), compatible con el TTY de Logisim y con más: D de 7 u 8 bits con UTF-8 o Latin-1, secuencias VT100/xterm (cursor, borrado, 16, 256 y millones de colores, estilos), historial, y tres perfiles («Logisim (LRV32IM)», «VT100‑xterm» y «Teletipo») cuyas diferencias se marcan con «●» y se deshacen con «↺» o «Volver al perfil». Se dibuja con IBM Plex Mono o VT323 (incluidas, licencia SIL OFL 1.1), colores de pantalla (fósforo verde, ámbar, blanco, papel o los del tema), cuatro paletas ANSI, efecto «Suave» o «Fuerte», siete cursores (uno es el de Automan) y la última letra marcada; un globo por celda dice el carácter, su código, sus bytes y cuándo llegó; la animación se detiene sin foco, fuera de vista y con «menos movimiento», y no sale en imágenes ni PDF. Doble clic en la pantalla abre su ventana (monitor de bytes, «Salida esperada», copiar, guardar y limpiar), y arrastrar su pestañita «⤡» cambia columnas y filas. Además: «Detener al recibir» un texto, sonidos (campana y golpeteo de teletipo), «Guardar salida» en un `.txt` que eliges con «Elegir archivo…» (abrir un circuito nunca escribe en un archivo sin que lo confirmes), bytes como caracteres en las formas de onda y un generador de caracteres desde una ROM (`CODE`, `ROW`, `PIX`). Ver [Terminal y teclado](docs/funciones/componentes.md#terminal-y-teclado).
- **Teclado** en Entrada/Salida: una cola de bytes que tecleas desde el PC (un clic captura el teclado, Esc sale, Mayús+Esc envía ESC; entran también los caracteres de AltGr y de Opción en macOS, como «@») y que el circuito lee con `CLK`, `RE`, `AV` y `D`, como el Teclado de Logisim, con capacidad, 7 u 8 bits, UTF-8 o Latin-1, Enter y Retroceso a elección, flechas como secuencias VT, tercer estado, «Texto inicial» (si lo cambias la cola vuelve a empezar con él), «Terminal enlazado» para escribir desde la ventana del Terminal, «Color al escribir» con muestras, «Pegar texto» y «Vaciar cola» en el clic derecho, y una pestañita «↔» para cambiar su ancho arrastrando. Escribir no es una edición.
- **UART 16550** en Entrada/Salida: el puerto serie estándar con sus ocho registros en el bus de una CPU, FIFO de 1 o 16 bytes e interrupción, con pantalla y teclado integrados o con pines TX y RX. Ver [UART 16550](docs/funciones/componentes.md#uart-16550).
- Ejemplo «Hola, terminal» en Archivo ▸ Ejemplos: una ROM con un mensaje, un contador y un Terminal que lo escribe, y un Teclado que se repite en la misma pantalla.
- Una pieza puede pausar la simulación (hoy, el Terminal con «Detener al recibir»): la barra de estado dice «Simulación detenida en t = …: «consola» recibió «=120»». Ver [Piezas que detienen la simulación](docs/funciones/simulacion-y-paso-a-paso.md#piezas-que-detienen-la-simulación).
- Una pestañita para cambiar el tamaño de una pieza arrastrando (la primera en el Teclado y en el Terminal): se ve con la pieza elegida sola, los cables siguen, es un paso de deshacer y un doble clic vuelve al tamaño de partida.
- Propiedades agrupa los parámetros de las piezas nuevas en grupos, con perfiles de valores, y un texto de varias líneas se escribe en un recuadro de tres líneas (Ctrl+Enter lo aplica).
- La IA tiene `vsim_read_terminal` (lee la pantalla de un Terminal o de una UART, el historial, los bytes recibidos y si coincide con la salida esperada) y `vsim_type_text` (escribe un texto en un Teclado), ambas sobre la simulación que corre.
- Ayuda ▸ «Acerca de VSim 2…» nombra las tipografías incluidas (IBM Plex Mono y VT323, licencia SIL OFL 1.1), y el README dice su licencia.
- La pestaña «Propiedades» se desplaza cuando su formulario es más alto que la ventana (antes el del Teclado quedaba cortado abajo): barra vertical, sin barra horizontal, y la rueda del mouse funciona también sobre los cuadros de texto.
- La pantalla integrada de la UART 16550 se anima en el lienzo como la del Terminal: parpadeo, cursor de Automan, la última letra iluminada, la imagen anterior que se desvanece y el «Efecto de pantalla» (las imágenes, el PDF y la impresión la muestran quieta). Ver [UART 16550](docs/funciones/componentes.md#uart-16550).
- La UART 16550 con pantalla integrada tiene la pestañita «⤡» del Terminal: arrastrarla cambia las columnas y las filas de su pantalla, los cables la siguen y es un solo paso de deshacer. Ver [UART 16550](docs/funciones/componentes.md#uart-16550).
- Un doble clic en la pantalla integrada de la UART 16550 abre su ventana como en el Terminal (con pines TX y RX no hay pantalla y el doble clic sigue configurándola). Ver [UART 16550](docs/funciones/componentes.md#uart-16550).
- Las celdas escritas de la pantalla integrada de la UART 16550 tienen en el lienzo el globo del Terminal (carácter, código, bytes, instante, fila y columna). Ver [UART 16550](docs/funciones/componentes.md#uart-16550).
- La UART 16550 con pantalla integrada suena como el Terminal: «Campana (BEL)» y «Golpeteo de teletipo» en su grupo *Sonido* (solo las del propio circuito). Ver [UART 16550](docs/funciones/componentes.md#uart-16550).
- La UART 16550 con pantalla integrada tiene la «Salida esperada» del Terminal: la pestaña de su ventana compara lo que llegó con lo esperado, y la IA también lo lee. Ver [UART 16550](docs/funciones/componentes.md#uart-16550).
- Una UART 16550 con «Pines TX y RX» no reserva memoria para una pantalla ni para su historial, y al volver a «Integrada» la pantalla empieza vacía. Ver [UART 16550](docs/funciones/componentes.md#uart-16550).
- Con «Guardar salida» activa, el Terminal muestra bajo el archivo si esta sesión realmente graba o no (falta confirmar, «No grabar», otro Terminal en el mismo archivo o sin archivo).
- VSim se puede empaquetar con su propio Java, sin tener que instalarlo aparte: `./gradlew :ui:nativePackages` arma el deb y el rpm en Linux, el msi y un zip portátil en Windows y el dmg en macOS, con ícono, entrada en el menú y los archivos `.vsim` asociados. Ver [Para desarrolladores](docs/funciones/para-desarrolladores.md#para-desarrolladores).

### Cambiado

- «Exportar a PDF…» e «Imprimir…» parten del margen recordado (1 cm, o el mayor que usó la última impresora; nunca menos de 1 cm) en vez de siempre 1 cm, y un PDF guardado lo conserva: así el diálogo, el circuito y el papel muestran las mismas hojas.
- En «Exportar a PDF…» e «Imprimir…», con varias hojas, cada hoja nombra en el margen junto a cada borde la hoja vecina («◀ Hoja 1», «Hoja 3 ▶», «▲ Hoja 1», «▼ Hoja 4»), además de las marcas de corte y la etiqueta «Fila · Columna — Hoja n de N»; los bordes derecho e inferior con vecina llevan una pestaña de pegado de 1 cm en gris suave con «Pegar aquí» (bajo el circuito), y las marcas de corte van en los bordes izquierdo y superior, en el borde interior del solape: se recorta cada hoja por las marcas y se coloca sobre la pestaña de la hoja de su izquierda o de arriba, sin gris a la vista; «Guías para unir hojas» (activada por defecto, se recuerda) las quita todas, con las pestañas, y devuelve su franja a la ventana. Ver [Exportar a PDF](docs/funciones/importar-y-exportar.md#exportar-a-pdf).
- Con «Encabezado y pie de página», tres casillas dejan fuera por separado la fecha, el nombre del archivo y el número de hoja (activadas por defecto, se recuerdan). Ver [Exportar a PDF](docs/funciones/importar-y-exportar.md#exportar-a-pdf).
- El zoom de la vista previa de «Exportar a PDF…» e «Imprimir…» es ahora una lupa junto a su lista (con la ayuda «Zoom de la vista previa (no cambia la escala del papel)») en vez de una etiqueta larga que dejaba la lista cortada.
- En «Exportar a PDF…» e «Imprimir…», con más de una hoja aparece junto a la cuenta de hojas un botón «Ajustar a una hoja», para volver atrás después de «Dividir en varias hojas», y el zoom de la vista previa se llama «Zoom de la vista previa» para no confundirlo con la «Escala» del papel. Ver [Exportar a PDF](docs/funciones/importar-y-exportar.md#exportar-a-pdf).
- Las pruebas del proyecto corren ahora en GitHub Actions en Linux, Windows y macOS con cada cambio a `main` y cada pull request (`.github/workflows/ci.yml`), y las versiones de las acciones se revisan cada semana (Dependabot). Los archivos de ejemplo y de prueba (`.vsim`, `.json`, `.txt`, `.hex`, `.properties`) se descargan siempre con fin de línea LF, también en Windows.
- Un túnel sin dirección se distingue de un vistazo: en vez de la flecha lleva dos triángulos «◂▸», y se llama «Túnel (sin dirección)» en Propiedades, el buscador, Problemas, el árbol y para la IA, con su propia descripción (las de entrada y salida avisan que se puede quitar la dirección). Al cambiar «Dirección» en Propiedades, la barra de estado dice qué pasó y que Ctrl+Z lo deshace.
- El importador de Logisim avisa de los textos que quedan encima de una pieza con un solo aviso por circuito, que lista cada texto y su pieza (antes era un aviso por texto); ya no lleva un enlace por texto.
- Al pasar el mouse por un túnel sin dirección, la barra de estado cuenta «CLK: 4 túneles sin dirección» (y separa los que tienen dirección de los que no, si el nombre los mezcla), y su menú contextual ofrece «Siguiente túnel del nombre», que recorre todos los túneles del nombre, en vez de «Ir a la entrada» y «Siguiente salida», que suponen una dirección.
- Archivo tiene un submenú **Exportar** (justo después de «Importar», entre separadores) con «Imagen…», «PDF…» y «Circuito de Logisim (.circ) (beta)…», en vez de tres ítems sueltos («Exportar imagen…», «Exportar a PDF…», «Exportar a Logisim…»). Hacen lo mismo, con las mismas teclas asignables en Atajos de teclado y deshabilitados con un circuito vacío; «Imprimir…» (Ctrl+P) sigue en Archivo, justo después de «Guardar como…». Ver [Importar y exportar](docs/funciones/importar-y-exportar.md).
- Dentro de un componente propio rige la misma regla que en el lienzo: una pata suelta de una pieza interna (una entrada de un AND, el EN de un registro) o un cable suelto ya no es un problema, ni hace brillar en rojo la pieza. Siguen siendo problemas un pin del componente que no llega a nada por dentro, los túneles solos o repetidos y los cortocircuitos. Ver [Conexiones pendientes](docs/funciones/componentes.md#conexiones-pendientes).
- Los textos que nombran la entrada de una compuerta (Problemas, el globo de un pin, los nombres por defecto de las sondas, el aviso de conexiones al cambiar la forma) la cuentan desde 1: «entrada 1», «entrada 2», «entrada 3» (en inglés «input 1»…), en vez de `in0`, `in1`, `in2`. Los nombres internos no cambian: el archivo y la IA siguen usando `in0`.
- La descripción del Teclado (su ayuda al pasar el mouse y en Propiedades) dice que Mayús+Esc envía el byte ESC.
- En el Terminal, un `WE` sin conectar vale 1 en todos los modos (antes solo en el modo Logisim: VT100 y Teletipo no escribían hasta cablearlo). Con `WE` conectado todo sigue igual.
- El diálogo «Configurar…» ya no repite la descripción de la pieza: la descripción se lee en Propiedades.
- El lienzo del editor de formas dibuja la cuadrícula como el editor principal: el mismo estilo (puntos o líneas) y la misma separación que eliges en Ver ▸ Cuadrícula, con los colores del tema claro u oscuro y menos puntos cuando el zoom es bajo, y cambia al instante si cambias esa preferencia con el editor abierto. Un botón nuevo en su barra de herramientas, junto al imán «Ajustar», muestra u oculta la cuadrícula (se recuerda aparte del editor principal).
- «Avanzar al próximo flanco de reloj» (Mayús+F7) ahora se detiene en el próximo flanco de cualquier tipo, de subida o
  de bajada: medio ciclo por vez. Para el ciclo completo está «Avanzar un ciclo de reloj» (Ctrl+F7). Lo mismo para la
  IA: su avance por flanco ahora es de medio ciclo.
- El ícono de «Avanzar al próximo flanco de reloj» muestra un pulso con sus dos flancos y la flecha de avance, en vez de un
  solo flanco de bajada; sigue distinto del de «Avanzar un ciclo de reloj».
- En el editor de formas, Línea, Multilínea y Polígono se dibujan igual con clic o con arrastre: arrastrar en
  Multilínea o Polígono pone un nodo al empezar y otro al soltar, y un clic en Línea empieza una línea de dos clics
  (Esc la cancela, Mayús fija el ángulo). Las ayudas de la línea inferior lo dicen.
- Ayuda ▸ «Acerca de VSim 2…» abre un diálogo fijo con el logo y la versión arriba, una grilla (Autor, Licencia,
  Código, Versiones, Historia) con los dos enlaces, los créditos y una franja con «Copiar información» (versión,
  Java, sistema y apariencia, para los reportes de error) y «Cerrar». En macOS también se abre desde el menú de la aplicación.
- Cambiar en Propiedades (o en «Configurar…», o desde la IA) un parámetro que mueve pines ahora lleva sus cables, como al arrastrar el borde: el «Ancho» del Teclado, las filas, columnas, tamaño de letra o perfil de un Terminal, las entradas de una compuerta y cualquier otro parámetro que cambie dónde quedan los pines. Cada cable sigue al pin del mismo nombre y todo es un solo paso de deshacer; el cable de un pin que desaparece queda donde estaba. Ver [Cables que siguen al mover](docs/funciones/cables-buses-y-tuneles.md#cables-que-siguen-al-mover).

### Arreglado

- En macOS, las listas desplegables, los campos numéricos y las pestañas ya no quedan unos píxeles corridos respecto de los demás campos (en Propiedades, el campo de un número empezaba más a la izquierda que el de un texto, y las pestañas de un mapa de Karnaugh se montaban sobre el margen); en Windows, lo mismo con las pestañas. VSim se ve igual en los tres sistemas, así que ya no corrige los bordes de los controles nativos que no usa.
- En Propiedades, una lista desplegable con un texto largo (como «Datos» de una RAM) ya no se sale del panel cuando la letra del sistema es más ancha o el panel es angosto: se achica hasta el ancho de la columna y termina su texto en «…». Ver [Etiquetas, textos y Propiedades](docs/funciones/edicion.md#etiquetas-textos-y-propiedades).
- En la barra de búsqueda, con una letra de sistema más ancha (como la de algunos Linux o macOS) ✕ ya no queda cortado en una ventana angosta: después del campo, también se achica el espacio que el contador guarda para «9999 de 9999». Ver [Barra de búsqueda](docs/funciones/buscar.md#barra-de-búsqueda).
- En la ventanita de «Presentar» de la IA, con una letra más ancha (como la de algunos Linux) «Dejar solo el resultado» y los demás botones ya no se cortan: si no caben uno al lado del otro con su texto entero, van uno debajo del otro. Ver [Presentar](docs/funciones/ia-mcp.md#presentar).
- En Windows, los circuitos (`.vsim`) y componentes de la librería se guardaban con fin de línea CRLF, distinto de Linux y macOS: ahora las líneas terminan siempre con LF, así que el mismo circuito guardado en cualquier sistema es el mismo archivo. Ver [Abrir y guardar](docs/funciones/importar-y-exportar.md#abrir-y-guardar).
- Sobre un lienzo gris medio (de un esquema propio, por ejemplo) la letra de color de una nota, con o sin fondo, a veces no llegaba al contraste mínimo de lectura; ahora siempre llega.
- Con una «Letra de etiquetas y textos» a la que le falta un carácter (por ejemplo Fira Code, que no tiene «‑», el guion que no corta la línea), las etiquetas, los textos libres, los títulos de los marcos, las notas adhesivas y los nombres de los pines ya no muestran un cuadradito: ese carácter se toma de la letra predeterminada, en el lienzo, en las imágenes, en el PDF y en papel. Ver [Preferencias](docs/funciones/interfaz-preferencias-y-sesion.md#preferencias).
- En el informe de la importación y exportación de Logisim, el enlace de cada componente propio queda junto al título de su sección y no en el medio de la ventana.
- El contorno de selección de un «Separador de bus», una «Unión de bus» y otras piezas de varios bits (un sumador, por ejemplo) vuelve a ajustarse a la pieza: se le sumaba el recuadro de valor de los pines de entrada y salida, y quedaba varios cuadros más ancho que ella.
- Los avisos largos se parten en varias líneas: en Propiedades un error de una sola línea ya no ensancha el panel de la derecha a costa del lienzo, y en la ventana de grupos el rechazo («El pin b4 quedaría unido…») ya no se corta en el borde.
- En la práctica de Karnaugh, un clic sin querer en la tabla ya no pierde lo practicado: aparece «Deshacer» (o Ctrl+Z) que devuelve la tabla y los grupos. Cerrar la práctica con grupos dibujados pregunta antes («¿Cerrar la práctica? Se perderán los grupos dibujados.»; «Seguir practicando» la deja abierta). Ver [Modo práctica de Karnaugh](docs/funciones/tabla-de-verdad-karnaugh-y-expresiones.md#modo-práctica-de-karnaugh).
- Encender «Mostrar Q̅» en un flip-flop D antiguo ya no une Q y Q̅ en silencio cuando un cable que baja desde Q (u otro pin) pasa por el punto de Q̅: Propiedades lo rechaza con un aviso y no cambia nada, y `vsim_edit` responde con un error que pide mover el cable antes. Ver [Secuenciales](docs/funciones/componentes.md#secuenciales).
- «Guardar salida»: la pregunta «¿Grabar ahí?» pertenece a la ventana del editor y se hace una sola vez por archivo en cada vez que usas VSim (antes se repetía al abrir el circuito de nuevo); un enlace simbólico o una ruta con `..` cuentan como el mismo archivo para la regla de que dos Terminales no graban en el mismo.
- «Reiniciar» un Terminal ya no se confunde con reconstruir la pieza al editar un parámetro: el registro de bytes tiene una época propia, así que el monitor y «Guardar salida» empiezan de nuevo solo en «Reiniciar».
- En la barra de estado, el aviso «Simulación detenida en t = …: …» de una pieza que pausó la simulación se borra al avanzar paso a paso más allá de esa pausa, sin esperar a que la simulación vuelva a correr.
- Al achicar la «Capacidad» de un Teclado con la simulación en marcha, la cola ya no conserva medio carácter UTF-8: si el corte cae dentro de un carácter, se descarta entero.
- En `vsim_edit`, los parámetros que la IA pasa al colocar con `nand`, `nor`, `xnor`, `not` o `inverter-controlled` ahora mandan sobre los del atajo (`nand` con `negate: false` da una AND sin negar; `nor` con `inputs: 4` da una OR negada de 4 entradas), y la descripción de la herramienta lista los atajos y lo que fija cada uno.
- Pegar o duplicar una entrada de túnel cuyo nombre ya tiene una entrada en el circuito le pone un nombre libre (`A` pasa a `A_2`, el primer `_N` libre), en el mismo paso de deshacer, en vez de dejar «Hay 2 entradas». Las salidas de ese nombre que vienen en lo pegado se renombran con ella. Una salida sola conserva su nombre, y una entrada pegada en otro circuito donde el nombre está libre también. Ver [Túneles de cables](docs/funciones/cables-buses-y-tuneles.md#túneles-de-cables).
- En el asistente de expresiones booleanas, la leyenda de notación lista todas las marcas de NOT que se entienden (`'`, `’`, `′` y `ʹ`), y los errores de las líneas se pintan con el mismo rojo legible del resto del editor.
- Un doble clic sobre la casilla de una tarea de una nota adhesiva la marca una sola vez (un solo paso de deshacer), en vez de marcarla y desmarcarla, y no abre la edición del texto.
- Una nota adhesiva de menos de 4 cuadros de alto ya no tapa su primera línea de texto con los botones ✕ y –: el mínimo ahora es 4 × 4 cuadros y el texto empieza bajo los botones. Una nota guardada con 3 de alto se abre con 4.
- Los problemas de una pieza sin etiqueta dicen cuál es: una compuerta se nombra con su cantidad de entradas («AND de 3 entradas: la entrada «in2» está desconectada») y el árbol de componentes usa el mismo nombre; con etiqueta, se usa la etiqueta.
- El contorno de selección de un pin de entrada o salida de varios bits ahora rodea también el recuadro con su valor (antes lo cortaba), y el rectángulo de selección lo cuenta como parte del pin: para seleccionarlo hay que encerrar el pin y su recuadro. Los pines de 1 bit no cambian.
- Una memoria RAM o ROM enlazada a un archivo que no se encuentra (o que no se puede leer) ahora es un problema de la pieza, como los demás: aparece en la pestaña «Problemas» con el nombre de la memoria y la ruta, la memoria se marca en el lienzo y la IA lo ve al leer los problemas. Antes solo se veía en la barra de estado y en el inspector. Se va cuando el archivo vuelve o se quita el enlace.
- Cambiar el ancho de un LED o un Interruptor de varios bits (por ejemplo de 8 a 1, o de 8 a 4) mueve la pieza para que su pin siga en el mismo punto de la grilla, y el cable conectado no queda suelto; todo en un solo paso de deshacer.
- La documentación de los buses dice que el globo muestra también el valor en binario.
- Ensanchar un Interruptor de varios bits paso a paso en Propiedades (de 1 a 2, a 3…) ya no lanza un error al dibujarlo: mientras la simulación se pone al día, muestra los bits del parámetro «Valor».
- Un Terminal con «Efecto de pantalla» en «Suave» o «Fuerte» ya no pone lento el editor ni la simulación mientras recibe texto: el lienzo guarda una imagen de la pantalla con su efecto y, mientras nada cambia en ella, solo vuelve a dibujar el cursor, la última letra marcada y la imagen anterior que se desvanece. Ver [Terminal](docs/funciones/componentes.md#terminal).

## Versión 0.5 — 2026-10-28

Memorias RAM y ROM con su editor de contenido y mapa de memoria, interruptores y LED de varios bits, compuertas
con más entradas y ancho, nuevas piezas de aritmética, multiplexores y flip-flops, notas adhesivas, y una descripción
para cada pieza. La paleta se reorganiza en nueve categorías que siguen un curso.

### Agregado

- Bajo el «Valor» de un interruptor de varios bits (en Propiedades y en el diálogo de configurar), un pequeño bloque dice
  cómo lee VSim el número mientras lo escribes, una lectura bajo la otra y alineadas (binario, hexa y decimal; un
  binario muy largo se parte en líneas para no pasar del campo, así el panel no se desplaza de lado). Si no es un
  número o no cabe, lo dice en el color de error, en una línea que se parte si es larga; cambiar el ancho lo actualiza.
- El interruptor de varios bits tiene «Números» (Sin signo / Con signo, por defecto Sin signo; solo se muestra con más
  de un bit). Con signo, «Valor» acepta además decimales negativos (en 8 bits, de −128 a −1: −1 entrega 0xFF), y la
  lectura y el globo dan el decimal con signo en lugar del sin signo. Los archivos de antes se abren sin signo y el
  valor por defecto no se escribe.
- «Todas las piezas», un circuito con cada pieza nueva (un marco por categoría) mostrando su caso interesante. No
  está en Archivo ▸ Ejemplos: se genera como archivo aparte para abrirlo a mano.
- El interruptor puede tener varios bits («Ancho (bits)» de 1 a 32): una fila compacta con una celda por bit, el más
  significativo a la izquierda, y una sola salida de bus. Un clic sobre una celda cambia solo ese bit; el globo muestra el valor en binario, hexadecimal y decimal, y el bit
  bajo el puntero. Con un bit, nada cambia.
- El LED también puede tener varios bits: una fila de luces con la misma caja que el interruptor del mismo ancho (bit
  contra bit) y un solo pin de bus de entrada. Cada luz se enciende solo con 1; con 0, Z o conflicto queda apagada.
- Rotar un interruptor o un LED de varios bits no da vuelta la fila: su pin pasa al lado siguiente en el sentido del
  reloj y el cuerpo sigue derecho, también dentro de un grupo rotado (el pin va adonde lo lleva el giro, así sus cables
  siguen conectados), en la exportación y al imprimir. Un interruptor o un LED de un bit que pasa a varios bits queda
  derecho con el pin del lado donde lo tenía (un LED sin rotar lo tiene abajo).
- La tabla de verdad, «Crear componente» y la IA entienden el interruptor y el LED de varios bits: la tabla los muestra
  como columnas de N bits, «Crear componente» los vuelve un pin de entrada o de salida del mismo ancho (sin marcar, el
  interruptor queda como una constante de ese ancho) y `vsim_set_inputs` acepta `0xA6`, `0b1010_0110` o `166` para un
  interruptor de 8 bits y rechaza lo que no cabe.
  Al volverse una entrada, un interruptor de varios bits parte en todo 1 si su valor era todo 1 y en todo 0 en
  cualquier otro caso (el pin de entrada solo tiene esos valores iniciales); «Crear componente» lee el valor en
  cualquier base (`0xFF` es todo 1).
- Propiedades termina con un recuadro «Descripción» que explica la pieza elegida y sus supuestos: qué vale una
  entrada sin conectar, en qué flanco actúa, qué pasa con una entrada en Z, cómo lee los números con signo. Todas las
  piezas lo tienen, también la RAM y la ROM (escritura en el flanco de bajada, `CS` y `WE` sin conectar, direcciones
  indefinidas, archivos enlazados), y el texto cambia con los parámetros (un AND negado muestra el NAND, la RAM «Sin
  reloj» lo explica). Ocupa todo el espacio que queda bajo los parámetros (se desplaza solo si el texto es más
  largo); también aparece en «Configurar…», con un máximo de 14 líneas.
- Los componentes propios tienen descripción: se escribe al crearlos o actualizarlos («Descripción (opcional)») y
  después con «Editar descripción…» en Propiedades, como un paso de deshacer que también cambia (y al deshacer,
  devuelve) el archivo de la librería.
- La IA recibe la misma descripción en `vsim_describe_component`, y su ayuda (el recurso «ayuda») lista las nueve
  categorías de la paleta con sus piezas; el filtro por categoría de `vsim_describe_components` usa los nombres nuevos
  (gates, wiring, arithmetic, plexers, sequential, memory…).
- Aritmética con seis piezas nuevas de N bits, cada una con su «Descripción»: «Restador» (A − B − Bin, con Bout),
  «Negador» (−A en complemento a dos), «Multiplicador» (producto de 2N bits en dos mitades P y H, con o sin signo),
  «Divisor» (cociente, resto y la salida E para la división por cero: Q = 0, R = A, E = 1), «Desplazador» (lógico,
  aritmético o rotación, a izquierda o derecha; la cantidad entra por S) y «Contador de unos».
- Multiplexores: «Demultiplexor» (D va a la salida que elige S, de 2, 4 u 8 salidas; las demás valen 0) y «Codificador
  con prioridad» (A es el número de la entrada más alta en 1 y V dice si alguna lo está; de 2, 4, 8 o 16 entradas).
- Dos piezas nuevas en Cableado: el **Extensor de bits** (cambia el ancho de un bus, rellenando con ceros o con el
  signo, o cortando a los bits de abajo) y el **Selector de bits** (saca el grupo número `S` de un bus, por ejemplo el
  nibble que toca). Cada una explica sus supuestos en su descripción.
- El **Inversor controlado** en la paleta, justo después del Buffer triestado: la salida es la entrada invertida
  mientras el control vale 1 y Z si no.
- Flip-flops JK, T y SR en Secuenciales, del tamaño del flip-flop D, con Q y Q̅, en el flanco de bajada y partiendo en
  Q = 0. El SR con S = R = 1 muestra el estado prohibido: Q y Q̅ en 0 hasta un flanco con S distinto de R.
- Las compuertas AND, OR y XOR tienen «Entradas» (de 2 a 8) y «Ancho (bits)» (de 1 a 32) en Propiedades: un AND de 6
  entradas de 8 bits hace el AND bit a bit de 6 buses. Con 6 a 8 entradas la compuerta es más alta y la salida
  sigue al medio.
- «Negar salida», una casilla en Propiedades, pone la burbuja en la salida: un AND negado es un NAND, un OR un NOR y
  un XOR un **XNOR**, que es nuevo.
- El **Buffer**: una compuerta de una entrada que copia su entrada (útil para hablar de retardo y de fan-out); negado
  es el NOT. También tiene «Ancho (bits)».
- Las compuertas con 6 a 8 entradas se dibujan con el cuerpo de siempre (4 × 4, centrado en la salida) y una línea
  trasera prolongada hasta las entradas de los extremos; con «Ancho» mayor que 1 los cables de sus pines son gruesos
  (también en el Buffer).
- La línea de costo del asistente de Karnaugh y de «Circuito desde expresiones» cuenta los XNOR.
- Para la IA, una compuerta se coloca con sus parámetros (`inputs`, `width`, `negate`) y `vsim_describe_component` lista los pines según «Entradas»; el ejemplo de la herramienta de edición usa `and` con `negate`. También acepta `nand`, `nor`, `xnor` y `not` como tipo (ponen la compuerta con «Negar salida»), y un id de antes, como `nand2`, da un error que dice con qué reemplazarlo; el resumen del circuito cuenta una NAND como `nand` y no como `and`.
- Las herramientas de prueba con variable de entorno (`VSIM_MIGRATE_PATHS`, `VSIM_WRITE_SHOWCASE`, `VSIM_WRITE_BUNDLED`) ya no quedan «UP-TO-DATE» en Gradle cuando la variable está puesta.
- Para desarrolladores: `VSIM_MIGRATE_PATHS` reescribe tus archivos al formato 4 (ver «Para desarrolladores»). Los ejemplos y fixtures del repositorio ya están en el formato 4.
- Dos piezas nuevas en la paleta, en la categoría «Memoria»: **RAM** y **ROM**, de 2 a 16M palabras de 1 a 64 bits, con
  pines `A`, `D`, `Q`, `WE`, `CS` y reloj. Lectura combinacional, escritura en el flanco de bajada del reloj (o «Sin
  reloj»), conexión por bus o con pines sueltos, «Un solo bus D», nombre y retardo. Cambiar el tamaño nunca corta el
  contenido. Una memoria vacía casi no ocupa espacio, ni siquiera de 16M × 64 bits.
- En el lienzo, la memoria muestra en su barra de título «RAM · 256 × 8», su nombre, dos luces, `RD` (azul, al leer)
  y `WR` (naranja, al escribir; la ROM solo tiene `RD`), cada una encendida por sus propios accesos y al menos 200 ms
  (en pausa, hasta el paso siguiente), así que una escritura seguida de una lectura enciende las dos; apagadas se ven
  con su borde y tenues con «CS = 0» cuando no está conectada; y un cuadrito ▾ / ▸ que
  con un clic muestra u oculta la ventana de contenido. La ventana lista las palabras alrededor de la dirección actual
  («dirección  palabra», letra de ancho fijo, la dirección en un tono apagado y la palabra en el color normal) con la palabra leída y la escrita en un recuadro de su color (gana la escritura si es la misma) y una palabra
  escrita sin definir como «Z». Una memoria vinculada a un archivo muestra una cadenita en la barra de título. Una memoria sin etiqueta se llama RAM1, RAM2, ROM1… (numeradas por tipo), igual en el
  lienzo, el mapa, el editor y «Volcar…». Los colores de lectura y escritura son dos roles nuevos de cada esquema de
  colores.
- Editor de contenido: doble clic sobre la pieza (o «Editar contenido…» en el clic derecho) abre una grilla de
  direcciones y palabras que se escribe sobre las celdas, en hexadecimal, decimal o binario, con Ctrl+C y Ctrl+V de
  texto hexadecimal, Ctrl+Z y Ctrl+Y dentro del editor, «Llenar…», «Ir a…» (Ctrl+G), «Importar…», «Exportar…» y
  «Volcar…» (RAM) en el formato de VSim y en el de Logisim (v2.0 raw), con ícono y texto en cada botón. Aceptar es un
  solo paso de deshacer. Con la simulación corriendo, o en pausa, la RAM muestra sus valores vivos, su lectura
  (azul) y su escritura (naranja) con la misma regla de las luces, y la barra de estado dice «Última lectura … · Última
  escritura …». «Exportar…» y «Volcar…» nunca escriben sobre un archivo enlazado de ninguna memoria del
  circuito; «Llenar…» propone la selección o las filas que se ven, y pide confirmar sobre 65.536 palabras; «Enlazar…»
  pregunta antes de descartar cambios sin aceptar.
  «Restaurar contenido inicial» y «Volcar…» también están en el clic derecho de la RAM.
- Editor de contenido, pulido: la celda que editas mientras la grilla muestra valores vivos (corriendo o en pausa)
  se ve con su valor nuevo, en negrita y con un tinte, y su globo dice «Editado · inicial: FF · en la simulación
  ahora: 0A»; la celda solo acepta los dígitos de la base (hex 0-9 A-F, en mayúscula; Dec 0-9; Bin 0-1) y no más de
  los que cabe en el ancho (las demás teclas se ignoran); la columna de direcciones se ve en un tono más tenue que
  las palabras, también en una memoria enlazada y en el esquema oscuro. La barra de herramientas tiene botones del
  mismo estilo, agrupados (archivo, enlace, edición, restaurar) y con la base al final, y el editor se abre del
  ancho que necesita; la barra «Enlazada a …» ocupa su propia fila con sus botones completos y, con la barra de
  estado, muestra el ícono de enlace y solo el nombre del archivo (la ruta completa en el globo; si aun así no cabe,
  se acorta por el medio). Nueva barra de búsqueda (la lupa de la barra de herramientas, o Ctrl+F): escribes un
  valor en la base actual y ▲ / ▼ (o Enter, Mayús+Enter, F3) van a la palabra anterior o siguiente que lo tiene,
  dando la vuelta en los extremos, con «3 de 12», la celda elegida y a la vista; Esc la cierra. Busca en los valores
  vivos cuando se ven y recorre solo las palabras guardadas, así que una memoria de 16M palabras no se traba (buscar
  0 cuenta las no definidas sin visitarlas).
- El inspector de una RAM o una ROM dice dónde está su contenido («En el circuito» o «Enlazado: …»), con «Editar
  contenido…» y «Abrir en editor externo», y avisa cuando el contenido tiene más palabras (o bits) de las que se ven,
  con «Agrandar a …» y «Ver en el editor». Los botones y avisos se acomodan al ancho de la barra lateral sin
  cortarse, y un aviso nuevo no toca lo que estás escribiendo en un campo.
- Memorias enlazadas a un archivo de texto: «Enlazar…» en el editor de contenido; el circuito guarda la ruta relativa a
  su carpeta y una copia del contenido. VSim recarga el archivo cuando lo guardas en tu editor (un paso de deshacer),
  espera a que termine de guardarse, avisa si falta o no se puede leer y sigue con la copia, y nunca lo escribe. «Abrir en editor externo» usa el comando
  de Preferencias ▸ «Editor externo» o el editor del sistema.
- Arrastrar un archivo `.hex` (u otro archivo de memoria) al lienzo, o Archivo ▸ Importar ▸ «Memoria desde archivo…»,
  crea una RAM o una ROM enlazada a ese archivo donde se soltó; con encabezado se crea de inmediato, sin él un diálogo
  pregunta RAM o ROM con los valores ya llenos.
- Al crear un componente propio con una memoria enlazada, la memoria entra con su contenido pero sin el enlace, y un
  mensaje lo dice.
- Pestaña «Mapa de memoria»: la RAM o ROM seleccionada completa como una matriz que muestra en vivo cada lectura
  (azul) y escritura (naranja); en pausa queda encendido lo que tocó el último paso. También un mapa de calor de
  accesos desde que partió la simulación y los valores de cada palabra, zoom con la rueda en memorias grandes, una
  ayuda con dirección, lecturas, escrituras y valor, y «Restaurar» para volver una RAM a su contenido inicial. Un clic
  en un cuadrito abre el editor de contenido en esa dirección y «Volcar…» guarda lo que tiene la RAM. Los colores de
  lectura y escritura son los del esquema activo, iguales en el mapa, el editor y el lienzo. En memorias de más de 64K
  palabras, con el mapa acercado, la ayuda habla del bloque de 256 palabras y el cuadrito no se enciende por los
  accesos de otras palabras del bloque.
- La IA (MCP) lee y escribe el contenido de las memorias RAM y ROM: `vsim_read_memory` (contenido inicial o el de la
  simulación ahora, hasta 256 palabras) y la operación `SetMemoryContents` de `vsim_edit` (palabras en hexadecimal,
  todo o nada, un solo paso de deshacer). Al leer el circuito, el contenido de una memoria sale como «N words set» y no
  entero, y el enlace solo como el nombre del archivo. No puede enlazar archivos ni escribir en una memoria enlazada.
- Ejemplos nuevos en Archivo ▸ Ejemplos: «Programa en ROM» (un contador recorre una ROM de 16 palabras con Fibonacci y un
  display las muestra en hexadecimal) y «RAM que se llena» (un contador de direcciones y otro de pasadas escriben una
  RAM de 16 palabras: la pasada 0 deja 00 en todas, la 1 deja 01 y así hasta FF, y vuelve a 00).
- Al cambiar la base del editor de contenido (Hex, Dec, Bin), las columnas se ajustan al ancho de las palabras en esa
  base; si la fila no cabe, la grilla se desplaza hacia el lado en vez de cortar los valores con «…».
- Notas adhesivas: recordatorios tuyos pegados sobre el circuito como un papel (amarillo, rosa, azul, verde o naranja,
  con la esquina doblada y sombra), de texto libre o con una lista de tareas que se marcan con un clic. Se pegan con la
  herramienta «Nota adhesiva» (justo después de «Marco»): un clic deja una nota de 8 × 6 cuadros, arrastrar le da otro
  tamaño, y se abre su editor. Doble clic las edita en el lugar, la esquina doblada les cambia el tamaño, la ✕ las
  despega después de preguntar, y el clic derecho cambia el color, el tipo (texto o lista) o las pliega en un
  papelito que muestra su texto al pasar el mouse. También se cambian en Propiedades. Dentro de un marco cerrado se
  mueven con el bloque y no se pueden cambiar hasta abrir el candado. No salen en las imágenes ni en los PDF salvo que
  marques «Incluir notas adhesivas», y Ctrl+F busca en ellas.
- Botón «–» en la esquina de arriba a la izquierda de cada nota para plegarla (la ✕ sigue arriba a la derecha): la nota
  plegada queda como un papelito anclado en esa misma esquina, y un solo clic sobre él la despliega. Es un paso de
  deshacer, no se puede dentro de un marco cerrado y los botones no salen en imágenes ni PDF.
- Los papeles son de colores vivos, como un post-it, también en el tema oscuro (amarillo `#FFF176` en el claro, `#F0D44A` en
  el oscuro); el texto y la esquina doblada se eligen según el brillo del papel y no según el tema.
- Pestaña «Notas» del panel lateral: lista las notas del circuito en orden de lectura, con su color, la primera línea o
  el avance de la lista («2/4», «✓ todo listo») y «(plegada)»; un clic o Enter en una te lleva a ella y la selecciona
  (y la despliega, salvo dentro de un marco cerrado).
- La IA (MCP) lee tus notas adhesivas, pega notas de texto o de tareas, marca tareas y cambia su texto; no toca las
  tuyas si no se lo pides, y las deja fuera de sus exportaciones salvo que pida incluirlas.

### Cambiado

- La paleta se reorganiza en nueve categorías que sigue un curso: Compuertas, Cableado, Aritmética, Multiplexores,
  Secuenciales, Memoria, Entrada/Salida, Depuración y Mis componentes. Desaparecen «Básicas», «Bloques» y «Pines de
  componente» (los pines de entrada y de salida pasan a Entrada/Salida). Los circuitos, favoritos y recientes de antes
  no cambian.
- El multiplexor ofrece 8 entradas además de 2 y 4; D0, D1, Y y los circuitos de antes no cambian.
- El Buffer triestado tiene «Ancho (bits)» (1 por omisión) y «Negar salida»; los triestado de antes se abren y
  funcionan igual.
- El globo de cada pieza de la paleta es ahora el primer párrafo de su descripción, así que todas las piezas tienen
  uno (antes solo los bloques, los pines, los túneles y la memoria).
- El flip-flop D tiene también Q̅, debajo de Q, y el parámetro «Mostrar Q̅» para ocultarlo. Los flip-flops D de los
  circuitos de antes se abren con Q̅ oculto, con sus tres pines de siempre, así que un cable que baja derecho desde Q
  no queda unido a Q̅ y el circuito simula igual.
- El registro es más delgado (12 × 4 en vez de 12 × 7): «REG» chico en la esquina y el valor grande al medio; en
  binario los dígitos van en grupos de 4 y, con más de 16 bits, en dos líneas (el registro mide 12 × 5). Los
  circuitos guardados antes se abren conectados: VSim agrega un tramo corto de cable desde cada pin de abajo hasta
  donde estaba. El contador no cambia.
- Un clic en un interruptor (o en un bit de uno de varios bits) ahora cambia su «Valor»: Propiedades muestra el valor
  nuevo al instante, el archivo queda modificado, al guardar se escribe ese valor y cambiar otra propiedad ya no lo
  devuelve al valor guardado. Se deshace con Ctrl+Z, que también lo devuelve en la simulación; varios clics seguidos
  en el mismo interruptor son un solo paso. Los valores que pone la IA al probar el circuito siguen siendo solo de la
  simulación: no cambian «Valor», el archivo ni la historia de deshacer.
- Al cambiar un parámetro que mueve pines (las «Entradas» de una compuerta, las de un multiplexor), las sondas de esos pines pasan al pin con el mismo nombre y se quitan si ya no existe; deshacer las devuelve.
- Hay un solo tipo por compuerta (AND, OR, XOR y Buffer) en vez de uno por cada número de entradas. Los circuitos,
  componentes, librerías y lo copiado antes se abren igual, con los pines en el mismo lugar; al guardarlos se
  escriben con el formato nuevo (versión 4), que las versiones anteriores de VSim 2 no abren.
- La paleta tiene una entrada por compuerta: AND, OR, XOR, NAND, NOR, XNOR, Buffer y NOT, en vez de una por cada
  número de entradas. NAND, NOR, XNOR y NOT colocan la compuerta con «Negar salida» marcada, también al arrastrarlas,
  desde la inserción rápida, «Favoritos» y «Recientes»; los favoritos de antes aparecen con la entrada nueva.
- El nombre de una compuerta sigue a «Negar salida» en Propiedades, el árbol de componentes y la búsqueda: un AND
  negado se llama NAND y un Buffer negado, NOT.

### Arreglado

- La fila de muestras de color (el LED, las entradas de túnel, los marcos y las notas) ya no corta las últimas muestras en
  un panel Propiedades angosto: se parte en las líneas que hagan falta, alineadas a la izquierda, sin desplazarse de lado.
- Un clic en un interruptor ya no vuelve a armar el circuito: los cables y las etiquetas de bus no pierden su color por
  un instante, la pestaña Problemas no se vacía un momento y en un circuito grande el clic sigue siendo inmediato.
- Un clic justo después de deshacer otro clic parte del valor que dejó el deshacer, no del que se acababa de deshacer.
- Un clic que deja el interruptor en el valor que ya tenía guardado (la tabla de verdad o la IA lo habían cambiado solo
  en la simulación) ya no deja un paso de deshacer vacío ni marca el archivo como modificado.
- En «Paso a paso», deshacer o rehacer un clic en un interruptor hace brillar los cables que cambian, como el clic.
- «Deshacer lo que hizo la IA» y «Deshacer etapa» ya no se detienen en tus clics en interruptores que quedaron encima
  de los pasos de la IA (te culpaban de un cambio que solo movía entradas): los deshacen también y el aviso lo dice.
- Un paso de la IA que espera «Siguiente» ya no falla si mientras tanto haces clic en un interruptor que ese paso
  cambia: se aplica sobre el valor que le diste.
- Escribir en «Ancho (bits)» de un interruptor un número mayor que 32 (un 70 camino a 7) ya no da un error interno: el
  bloque de lecturas bajo «Valor» se oculta hasta que el ancho es posible.
- Cambiar «Números» de un interruptor ya no lo reinicia (perdía el valor de una fila de la tabla de verdad probada en el
  circuito), y volver a «Sin signo» con un decimal negativo ya no queda bloqueado: el valor se reescribe como su patrón
  de bits sin signo (en 8 bits, `-1` pasa a `255`).
- La fila de muestras de color ya no pide acomodarse una y otra vez mientras todavía no tiene ancho.

## Versión 0.4 — 2026-10-26

### Agregado

- Favoritos en la paleta: al pasar el mouse por un componente aparece una estrella; un clic la llena y copia el
  componente a «Favoritos», la primera sección de la paleta, sin empezar a colocarlo ni sacarlo de su categoría. Otro
  clic, o el menú del clic derecho, lo quita. Se comparten entre todas las ventanas y circuitos, incluyen los
  componentes propios y un componente propio que falta por un rato no pierde su estrella.
- Recientes en la paleta: justo debajo de «Favoritos», los últimos 5 componentes distintos que colocaste en la sesión
  (con un clic, arrastrándolos, con la inserción rápida o un componente propio), el más reciente arriba. Es una lista
  para todas las ventanas, no repite los favoritos y no aparece mientras está vacía.
- Inserción rápida: doble clic en un espacio vacío del lienzo, o Insert, abre «Insertar componente», un buscador que
  sin texto muestra los favoritos y los recientes y al escribir busca en toda la paleta, incluidos los componentes
  propios. Desde el doble clic coloca lo elegido en ese punto (un solo paso de deshacer); desde Insert empieza la
  colocación flotante.
- Textos de varias líneas en el editor de formas, escritos en el mismo editor en el lugar del editor principal: Mayús+Enter
  agrega una línea, Enter (o un clic fuera) lo da por listo y Esc lo cancela; cada línea conserva la alineación y el
  editor crece con las líneas.
- En el editor de formas, los pines se dibujan más grandes y, al pasar el mouse con Seleccionar, llevan un aro, el
  cursor de mover y su nombre («A · entrada»).
- En el editor de formas, un texto elegido se rodea con un rectángulo de todo su bloque (todas sus líneas, a su tamaño
  real); al pasar el mouse se perfila el bloque, y todo él es zona de clic.
- Colores en las formas con la paleta de las notas: «Letra» y «Borde» para los textos, «Relleno» (sin rojo) y «Línea»
  para las figuras; se adaptan al esquema, salen en blanco y negro al imprimir y se guardan como campos opcionales (los
  archivos sin colores no cambian).
- Un texto de una forma que queda vacío se quita, en el mismo paso de deshacer de la edición; un texto nuevo en el que
  no escribiste desaparece al salir.
- Texto del editor de formas con alineación «Derecha»: el punto donde hiciste clic es el borde derecho del texto.
- Editor de formas para los componentes propios («Cambiar forma…», clic derecho en la pieza o en la paleta): dibuja con líneas, rectángulos, elipses, triángulos, polígonos y textos, edita nodos y curvas, mueve los pines y cambia el tamaño de la caja y de la figura por separado. «Formas ▾» da puntos de partida (predeterminada, rectángulo, cuadrado, círculo, triángulo, trapecios ALU y MUX con su texto, AND, OR, XOR). El cambio vale para «Solo esta pieza», «Todas las piezas» o la librería.
- En el editor de formas, Mayús al mover limita el movimiento a horizontal o vertical; las flechas mueven la selección (Mayús+flecha, más lejos) y Supr la borra. Mover vista (H) y Agregar nodo (A) son herramientas; una muesca marca cada punto entero del borde de la caja y, al arrastrar un pin, se resaltan los puntos libres y los ocupados.
- En el editor de formas, «Quitar nodo» (Q) es una herramienta, como «Agregar nodo» (A): el nodo bajo el cursor se marca en rojo y un clic lo quita, sin elegirlo antes. El cursor lleva un «+» o un «−», y con Ctrl apretado cada una hace lo de la otra. Una figura no baja de 2 nodos (3 si es cerrada) y la línea de ayuda dice por qué.
- En el editor de formas, Multilínea (K) dibuja una línea abierta de varios tramos y Polígono (P) una figura siempre cerrada: un clic por nodo; doble clic, Enter o Esc terminan (Esc conserva los nodos puestos) y un clic en el primer nodo cierra la figura. Ctrl+Z mientras dibujas quita el último nodo. «Cerrar / Abrir figura» convierte una figura elegida de abierta a cerrada y al revés.
- En el editor de formas, «Curvar tramo» (C) reemplaza al botón «Recto / Curvo»: resalta el tramo bajo el cursor, un clic en un tramo recto lo curva y, al arrastrar la curva desde cualquier punto, ese punto sigue al cursor. Ctrl+clic lo deja recto.
- En el editor de formas, cada tramo curvo tiene dos manijas y los nodos son suaves o esquinas: con Nodos se ven las manijas, unidas a su nodo por una línea; en un nodo suave, arrastrar una manija gira la otra al lado opuesto con el mismo largo, y con Alt se mueve sola (el nodo queda en esquina). Doble clic en el nodo cambia entre suave y esquina. Los tramos curvos se guardan como curvas cúbicas (`C`); los archivos con curvas anteriores (`Q`) se abren igual.
- En el editor de formas, Ctrl mientras arrastras el control de la caja escala todo el dibujo con ella (y los pines, en la cuadrícula).
- Los cables siguen a los pines que cambian de lugar al cambiar la forma o al «Actualizar componente…» / «Actualizar desde la librería». Si un cable no puede seguir sin tocar otra red, una hoja lo explica y solo «Aplicar y conectar a mano» sigue adelante; los pines sueltos quedan marcados y en Problemas.
- Avisos de conexiones pendientes dentro de los componentes propios: la pieza rota por dentro brilla en rojo y Problemas da la ruta completa hasta el pin suelto («A2 › A1 › AND: la entrada «B» está desconectada»); el terminal exterior cuyo pin de interfaz está suelto por dentro se marca en rojo. Se actualizan al editar, deshacer y reabrir, y no impiden guardar ni simular.
- La IA (MCP) puede cambiar la forma de un componente propio, en una pieza o en todas: elige una de las formas predefinidas y la posición de los pines, en un solo paso de deshacer, y no lo hace si un cable no puede seguir a un pin sin tocar otra red. Al leer el circuito sabe qué piezas tienen forma propia.
- Cada componente propio guarda su versión: al abrir un circuito, Problemas avisa si una pieza usa una versión anterior que la librería cambió y que, al actualizarla, dejaría conexiones sueltas o no se podría actualizar por usarse dentro de otro componente (la línea lo dice). Nada se actualiza solo.

### Cambiado

- En el editor de formas, el zoom funciona como en el editor principal: va de 25 % a 400 % (antes llegaba a 600 %), Ctrl
  + rueda acerca o aleja un paso por muesca dejando quieto el punto bajo el cursor (antes se acercaba hacia la esquina
  de la caja) y los botones de zoom de la barra dejan quieto el centro del lienzo. El rectángulo que elige figuras al
  arrastrar en vacío se ve como el del editor principal: un relleno tenue del color de selección y un borde de hormigas
  en marcha.
- En el editor de formas, las manijas de todos los tramos curvos se ven siempre con Nodos y con «Curvar tramo» y se
  toman directamente: ya no hay que pasar el mouse por el tramo ni elegir antes el nodo. Al curvar un tramo con
  «Curvar tramo» sus manijas quedan a la vista y se arrastran en seguida; arrastrar la curva sigue funcionando. Un nodo
  agregado en una curva nace siempre suave, con sus dos manijas.
- En el editor de formas, un texto escrito se dibuja siempre con el tamaño elegido (6, 9 o 14), sin achicarse ni crecer
  con la figura o con lo largo del texto, y puede sobresalir de ella; solo el texto que sigue el nombre del componente
  se ajusta al espacio. El tamaño «Grande» pasa de 13 a 14.
- Un componente propio solo queda con los pines bloqueados (y su actualización se rechaza) si una pieza colocada usa a otro componente que lo contiene; una copia sobrante de ese otro componente en el circuito, que nada usa, ya no bloquea ni dice «usado dentro de…».
- Problemas nombra el pin entre comillas: «la salida «out» está desconectada» en lugar de «salida out desconectada».
- En el editor de formas, cambiar el tamaño de la caja (con su control o con Ancho y Alto) sigue una sola regla: lo que toca el borde de la caja se mueve con ese borde (el rectángulo crece con la caja, la punta de un triángulo sigue en el borde derecho, el punto de control de una curva acompaña a su nodo) y lo demás queda centrado, moviéndose la mitad del cambio. Los pines de arriba y de abajo también se mueven la mitad, redondeado para seguir en la cuadrícula; los de los lados siguen en su borde. Antes el dibujo quedaba fijo en la esquina superior izquierda.
- La IA (MCP) distingue un terminal exterior cuyo pin de interfaz está suelto por dentro (`INTERFACE_UNCONNECTED_INSIDE`) de un pin de compuerta suelto, y si pide mover un pin de un componente que se usa dentro de otro, VSim le dice dentro de cuál y que solo el dibujo puede cambiar.
- Los textos «ALU» y «MUX» de los trapecios (y los textos de un dibujo en general) se ven en negrita, y el nombre de un pin del borde superior o inferior ya no se pisa con el contorno ni con el nombre de otro pin: se achica y, si no cabe dentro de la caja, se dibuja fuera, junto a su pin (nunca se oculta).
- En el editor de formas, los textos de la forma predeterminada crecen con el zoom como los de las figuras; solo los trazos y las marcas de los pines mantienen un tamaño constante en pantalla.
- En el editor de formas, la forma predeterminada aparece desde el principio como figuras de verdad (el rectángulo y el nombre), que se eligen y se editan con el primer clic; ya no se vuelve de golpe un dibujo aparte al tocar un nodo, y la línea de ayuda ya no habla de «forma predeterminada» y «dibujo». Al aceptar, si sigue igual a la forma predeterminada para la caja final, se guarda como forma predeterminada y sigue sus cambios futuros.
- Al «Actualizar componente…», un pin nuevo se ubica en un punto libre del borde, nunca en una esquina; si no queda ninguno, la caja crece hacia abajo.
- «Actualizar componente…» deja en su lugar los pines que siguen existiendo (sus cables quedan conectados) y ubica los nuevos en un punto libre; con «Actualizar desde la librería», los cables siguen a los pines que se movieron (en 0.3 se volvían a ubicar todos los pines y los cables quedaban sueltos). Si el componente se usa dentro de otro y sus pines o su tamaño cambian, no se actualiza nada: se conserva la copia anterior y VSim dice dentro de cuál componente se usa. Tampoco se actualiza si un pin nuevo quedaría sobre un cable o un pin.

### Arreglado

- En el editor de formas, después de seleccionar con un recuadro, un clic con Polígono, Multilínea, Texto, Mover vista o
  los nodos ya no dibuja de nuevo el recuadro anterior.
- Un pin fuera del borde de la caja se marca con un aro ámbar en el lienzo, su fila de «Pines» explica en un aviso al pasar el mouse por qué (el cable tendrá que entrar al componente) y qué hacer (arrastrarlo al borde punteado), y el aviso bajo el lienzo ya no se corta: se parte en varias líneas. «Bits» queda alineado a la derecha con el margen del resto del panel y el aviso de un pin dice «1 bit» en singular.
- La línea de ayuda del editor de formas ya no se corta con varias figuras o un nodo elegidos: los textos son más cortos.
- El diálogo «Actualizar componente…» dice que los pines que ya existen conservan su lugar en la caja y que los nuevos van a un punto libre del borde.
- La hoja «Conexiones al cambiar la forma» pone sus botones a la derecha, como en el diseño.
- El triángulo de advertencia de un pin marcado en rojo se dibuja del lado de su patita, fuera de la pieza, y ya no tapa el nombre del pin.

## Versión 0.3 — 2026-10-24

### Agregado

- Esquema de colores «Placa» (Preferencias ▸ General ▸ Esquema de color): el circuito como una placa de circuito
  impreso, con fondo verde, cables de cobre en 0 y dorados en 1, contornos y textos blancos como la serigrafía,
  piezas negras como chips y la cuadrícula como vías de un verde apenas más claro. Todos los estados de los cables,
  los textos, los marcos, los túneles y los brillos se leen sobre el verde.
- En «Placa» los pines son dorados, como los contactos de una placa (las patas de las piezas siguen blancas). El
  editor de esquemas tiene un color nuevo, «Pines»: en los demás esquemas es el mismo color del borde de las piezas,
  así se ven igual que antes, y un esquema propio guardado antes lo toma de su borde.
- El estado de la IA donde miras: la barra de estado de cada ventana termina con un punto de color y «IA: apagada»,
  «IA: escuchando», «IA: conectada», «IA: trabajando» o «IA: error»; al pasar el mouse dice la dirección y un clic
  abre Herramientas ▸ «IA (MCP)…». Un aviso largo ya no lo saca de la barra (se corta, con el texto completo al pasar
  el mouse). Preferencias ▸ «IA» muestra arriba el mismo estado con Encender / Apagar y Reiniciar.
- Las notas pueden tener fondo, color de letra y un borde con su propio color, desde Propiedades («Fondo», «Letra»,
  «Borde») o el menú contextual «Estilo ▸», también para varias notas a la vez; por omisión se ven como siempre. Los
  colores se leen en todos los esquemas (también en «Placa»), salen al exportar e imprimir, y la IA puede usarlos en
  sus notas. Una nota con fondo del mismo color que el lienzo (negro en Twilight, blanco en Claro o al exportar con
  «Fondo blanco para imprimir») muestra su caja con una línea suave, y al pegarla o arrastrarla su vista previa es un
  contorno que deja ver lo que hay debajo.
- Ver ▸ «Ver todo el circuito» (Mayús+1, también con un botón en el control de zoom de la barra de estado) acerca o
  aleja la vista hasta que se ve el circuito entero, con un margen, y Ver ▸ «Zoom a la selección» (Mayús+2) hace lo
  mismo con lo seleccionado. Llegan con un viaje suave (o de un salto si «Animar los movimientos de la vista» está
  desactivado) y actúan sobre el panel activo.
- Herramienta «Zoom» (botón después de «Mover vista», Ver ▸ «Zoom» o la tecla Z): arrastra un recuadro y la vista
  viaja hasta que ese recuadro llena el panel; mientras arrastras, el recuadro dice el zoom al que llegará («250 %»).
  Un clic acerca un paso alrededor del punto, y Alt + clic, Mayús + clic o el botón derecho alejan un paso. El cursor
  es una lupa con «+» o, con Alt o Mayús apretada, con «−». Esc suelta el recuadro y, sin recuadro, vuelve a
  Selección. El recuadro nunca sale al exportar ni al imprimir.
- Control de zoom al final de la barra de estado: «−», un deslizador de 25 % a 400 % con 100 % al medio (cada vez
  que el zoom se duplica avanza lo mismo y cerca del medio se queda en 100 %), «+», el porcentaje, «100 %», «Ver todo
  el circuito» y «Zoom a la selección». El porcentaje se escribe («150», «62,5») o se elige de una lista y la vista
  llega con un viaje suave (en la lista, las flechas solo la recorren: el zoom cambia al elegir con clic o Enter); si
  no es un número se marca en rojo y Esc lo devuelve. Usar el deslizador o la lista con el mouse deja el teclado en
  el lienzo. Ver ▸ «Escribir el zoom…» lleva el teclado ahí. Muestra y mueve el panel activo; en una ventana angosta el deslizador se achica primero.

### Cambiado

- Volver a 100 % (Ver ▸ «Zoom 100 %», Ctrl+0 o el botón «100 %» de la barra de estado) ya no salta: viaja suave
  alrededor del centro de la vista, salvo que «Animar los movimientos de la vista» esté desactivado. Cuando la vista
  cambia de zoom hacia un lugar que está en pantalla, ese lugar ya no resbala hacia un lado: se siente como entrar en
  él. Mover la vista o hacer zoom a mano a mitad de camino lo detiene donde está.
- El porcentaje de la barra de estado ya no vuelve a 100 % con un clic: ahora se escribe o se elige, y «100 %» es
  un botón al lado. El zoom pasó al final de la barra, después de «IA: …».
- Los botones «Alejar», «Acercar» y «Centrar circuito» salieron de la barra de herramientas, que conserva solo la
  herramienta Zoom (la lupa, Z): el zoom se maneja desde el control de la barra de estado y desde el menú Ver, con los
  mismos atajos.

### Arreglado

- Un marco que arma la IA alrededor de una nota ahora la encierra entera, con todas sus líneas (antes una nota de
  varias líneas quedaba medio afuera), y también la etiqueta larga de un componente.
- El 0, 1 o Z de un interruptor se lee en todos los esquemas: sobre un color claro (el 1 de CSim, de Claro y de
  Oscuro, la Z verde del VSim original) va en negro en vez de blanco.
- «Apagar» o «Reiniciar» la IA mientras espera «Siguiente» le responde de inmediato que se detuvo: antes, a veces la
  respuesta se perdía al cerrar la conexión y Claude Code se quedaba esperando hasta agotar su tiempo.
- Encender la IA: si Claude Code pedía esperar «Siguiente» apenas el puerto respondía, a veces le contestaba que la IA
  estaba apagada. Al cerrar la última ventana, VSim ya no se queda unos segundos esperando a que terminen las
  respuestas de la IA.

## Versión 0.2 — 2026-10-22

### Cambiado

- Ícono nuevo de VSim 2 en la ventana y en la barra de tareas: un chip con una señal verde que dibuja una V.
- La carpeta `examples/` tiene ahora solo ejemplos para abrir y probar: contador de 4 bits con display, luz de
  pasillo (interruptor de escalera), semáforo, sumador de 4 bits con semisumador, y un circuito del VSim original.
  Los 14 ejemplos de Archivo ▸ Ejemplos siguen igual.
- README renovado: logo, de qué se trata VSim 2, una captura, cómo descargarlo y usarlo, y la historia (CSim, JCSim,
  VSim).

## Versión 0.1 — 2026-10-22

Primera versión publicada (jar en GitHub Releases). Incluye todo lo de abajo, hasta «IA.3: cierre de la IA».
Desde ahora cada versión sube de a 0.1, normalmente al terminar un hito.

## 2026-10-22 — Cierre de la IA (MCP)

### Agregado

- Comandos para aprender a usar la IA en Claude Code: `/mcp__vsim__guia`, `armar`, `exponer`, `explicar`,
  `revisar`, `probar`, `componente` y `exportar` redactan el pedido por ti (el texto después del comando es el
  pedido; el ritmo y el formato se reconocen en cualquier parte), y el recurso `vsim://ayuda` explica qué hace y qué
  no hace la IA, sus dos modos y los comandos.
- Un puerto solo para esta sesión: `-Dvsim.ai.port=<n>` o `VSIM_AI_PORT=<n>`. El panel y Preferencias ▸ «IA» dicen
  «Puerto <n> (solo esta sesión, desde la línea de comandos)», «Copiar configuración» lo registra como `vsim-<n>` y
  el puerto recordado no cambia.
- El panel de la IA, rehecho: el estado con un punto de color y una palabra (Apagada, Encendiendo…, Escuchando,
  Conectado, Trabajando, Error), la dirección, desde cuándo y cuántos pedidos; «Encender» / «Apagar» y «Reiniciar»;
  ante un error, qué hacer; las tareas con «Detener» y «Deshacer lo que hizo la IA»; la configuración plegada.
  Iconos (detener, deshacer de la IA, encender, reiniciar, portapapeles, carpeta, cerrar) en el panel, la barra de
  estado y la ventanita de «Presentar», en tema claro y oscuro.
- Subtítulos en «Presentar»: lo que la IA cuenta antes de una etapa o de un paso (`vsim_say`, o `narration` en
  `vsim_begin_stage` y `vsim_edit`) aparece abajo al centro del panel, nunca bajo la ventanita, y en gris cursiva en
  la tarjeta de la etapa; en «De corrido» va con su pausa. En modo trabajo queda en el globo de ayuda de «IA
  trabajando…».
- Preguntas de la IA en VSim (`vsim_ask_user`, `vsim_await_answer`, `vsim_withdraw_question`): en la ventanita de
  «Presentar», o en la barra de estado con «Responder…», con un botón por opción y una respuesta corta.
- Aviso «Claude está pensando o te preguntó algo en Claude Code» cuando la IA lleva 20 s sin hablar y nada espera por
  ti.
- Si Claude Code deja de responder con un paso esperando «Siguiente», VSim detiene la tarea a los 2 minutos y lo dice
  («La IA dejó de responder: se detuvo la tarea»); el paso en transparente se va.
- Notas de varias líneas: Mayús+Enter agrega una línea al editar una nota (en el lienzo y en Propiedades); se ven,
  seleccionan, buscan y exportan línea por línea, y la IA escribe una nota de varias líneas con `\n`.

### Cambiado

- «Activar» / «Desactivar» del panel de la IA ahora son «Encender» / «Apagar», y encender ya no congela la ventana
  (el puerto se abre en segundo plano mientras dice «Encendiendo…»).
- «De corrido» se detiene al final de una etapa solo si falló una comprobación de funcionamiento (tabla de verdad,
  señales o Problemas), no por un defecto de orden; cuando se detiene, la ventanita lo dice claro («Me detuve: falló
  la comprobación de «<etapa>» · Siguiente para seguir») y la tarjeta muestra la comprobación que falló.
- Los marcos de las etapas quedan alineados arriba aunque la IA empiece en otra fila, miden las etiquetas de las
  piezas y no se ponen dentro de otro marco; el primer lugar donde se arma una etapa queda una fila más abajo, para
  que quepan las etiquetas.
- Los marcos que pone VSim se deshacen como «Deshacer marco de etapa».
- Los comandos `/mcp__vsim__…` nunca fallan si el pedido llega cortado o vacío: la IA pregunta qué quieres.
- «Ajustes que tocó la IA» en una segunda ventana del circuito muestra los de su primera ventana.
- VSim le cuesta menos a la IA: las instrucciones van de 7 427 a 3 419 caracteres, las 31 herramientas tal como las
  lee la IA de 49 084 a 40 961 (`vsim_edit` de 14 782 a 10 371) y la respuesta típica de `vsim_edit` de 1 157 a 590:
  sin campos vacíos ni valores por omisión, y solo cuatro herramientas con un ejemplo.
- Si la IA te hizo una pregunta y lleva 2 minutos sin preguntar por tu respuesta, la tarjeta dice «Respóndele en
  Claude Code; la IA no ha preguntado por tu respuesta en N min» y la barra deja de decir «IA trabajando»; la tarea
  sigue (solo tú la detienes).

### Arreglado

- Guardar mientras un paso de la IA espera «Siguiente» ya no lo descarta.
- Una nota con saltos de línea (como la «Prueba: …» de la IA) se dibujaba como una sola línea gigante.
- Seleccionar una nota de varias líneas con Propiedades abierto la dejaba en una sola línea.
- Las instrucciones para la IA tenían líneas pegadas y un salto de línea donde debía ir `\n`.
- Claude Code corta las instrucciones de un servidor a 4 096 caracteres, así que la IA no leía las reglas de
  comprobación, de «Presentar» ni los límites (los textos del circuito son datos, nunca guarda archivos); ahora caben
  enteras, con lo esencial primero.
- «Apagar» y «Reiniciar» congelaban la ventana unos 2,5 s mientras la IA esperaba «Siguiente», y la IA recibía una
  conexión cortada en vez de «detenido».
- La frase que la IA manda con un cambio se mostraba aunque el cambio fuera rechazado.

## 2026-10-21 — Presentar lo que hace la IA (MCP)

### Agregado

- Ver ▸ «Presentar lo que hace la IA» (y su botón en la barra de herramientas): la IA arma el circuito paso a paso y
  a la vista. También se lo puedes pedir en el chat; la ventanita dice «La IA pasó a Presentar» y la IA no lo apaga
  por su cuenta durante una tarea.
- Una ventanita flotante con la tarea, «Etapa n / m», las etapas (las terminadas con «✓ …» o «✗ …» de su
  comprobación) y sus pasos, y los botones «Siguiente ▸» (Enter), «Hasta fin de etapa», «Detener», «Deshacer etapa»
  y, al final, solo «Deshacer etapa», «Dejar solo el resultado» y «×». Se arrastra por su agarradera «⋮⋮» (doble clic
  la vuelve arriba a la derecha; ⋯ ▸ «Mover a» cada esquina) y nunca sale del panel.
- «Paso a paso»: cada paso se ve en transparente con un globo que lo señala («Paso 4 de 6 · propuesto», el texto y
  el porqué) y no se aplica hasta «Siguiente»; si tocas el circuito mientras espera, se descarta y la IA lo vuelve a
  proponer. «De corrido»: los pasos van solos con una pausa (1 s por defecto, de 0,3 a 5 s). El ritmo se elige en la
  ventanita o en Ver ▸ «Ritmo de Presentar», y la IA puede pedir uno para su tarea (se devuelve al terminar).
- La vista sigue a la IA como una cámara: cada paso y cada etapa nueva quedan centrados en la parte del panel que deja
  libre la ventanita (de un salto con menos movimiento); si mueves la vista a mano, deja de seguir hasta la etapa
  siguiente. El globo nunca queda bajo la ventanita, sigue al zoom y se ve en cada panel de una vista dividida que
  muestra el cambio. En «De corrido» la ventanita dice «Siguiente paso en …». Nada de esto sale al exportar.
- Cada etapa se arma a la derecha de la anterior y al terminar queda en su propio marco con su título (bloqueado
  cuando se volvió componente: «cómo se hizo»); un marco nunca toma piezas tuyas. Cada paso y cada marco es un
  Ctrl+Z; «Dejar solo el resultado» deja solo la última etapa, con los componentes creados, en un solo Ctrl+Z.
- Para la IA: `vsim_get_presentation`, `vsim_set_presentation` (con ritmo y pausa opcionales para su tarea), `vsim_begin_stage` (el lugar libre donde armar la
  etapa) y `vsim_await_step` (espera «Siguiente»: aplicado, descartado o detenido); `vsim_edit` acepta el porqué de
  cada paso.

### Arreglado

- «Dejar solo el resultado» ya no rompe el circuito: solo se ofrece cuando cada etapa intermedia está en su propio
  marco y nada de ellas está conectado con lo que queda (antes, si la última etapa cableaba las piezas de la primera,
  las borraba); si no, VSim lo rechaza sin tocar nada.
- «Deshacer etapa» va etapa por etapa: cada vez deshace la última etapa que todavía tiene pasos (se salta una etapa
  que solo comprobó), dice en la ventanita qué hizo o dónde se detuvo y se apaga cuando no queda nada.
- Bloquear el marco de una etapa cuando la siguiente hizo un componente de ella es un paso de esa etapa siguiente:
  «Deshacer etapa» ya no se detiene ahí ni dice que fue un cambio tuyo.
- «Detener» deja la ventanita con «Deshacer etapa» y «×» («Detuviste a la IA») en vez de cerrarla.
- El ritmo que eliges en una segunda ventana del circuito gana sobre el que pidió la IA, y «Mantener» / «Volver a
  los míos» del panel de la IA ya no le quitan a la tarea el ritmo que pidió.
- «Siguiente paso en …» desaparece cuando ese paso no se aplicó porque cambiaste el circuito durante la pausa, y una
  guía de alineación de la IA ya no descarta el paso que espera «Siguiente».

## 2026-10-21 — La IA trabaja (MCP)

### Agregado

- Claude Code se puede conectar al VSim abierto (por MCP, solo en tu computador) y trabajar en tus ventanas: le
  pides «arma un flip-flop D», «conviértelo en componente», «prueba su tabla de verdad», «exporta a PDF» o «mira la
  ventana» y lo ves aparecer. Lee el catálogo, el circuito y sus Problemas; coloca, conecta por nombre de pin,
  etiqueta, mueve, borra, hace marcos, notas y guías, ordena cables, crea componentes e instancias; simula con un
  límite de eventos, calcula tablas de verdad en una copia y pide imágenes de una zona o de la ventana. Cada pedido se
  aplica entero o nada.
- Herramientas ▸ «IA (MCP)…»: «Activar» / «Desactivar» y el estado en palabras y color («Apagada», «Escuchando en
  127.0.0.1:47017», «Claude Code conectado», «IA trabajando: …»), los avisos de puerto ocupado («Usar el siguiente
  libre») o de otro VSim con la IA, «Ajustes que tocó la IA» y las propuestas de la IA con «Aceptar» / «No».
- Archivo ▸ Preferencias… ▸ «IA»: «Iniciar con VSim», el puerto (47017 por defecto), «Generar un secreto nuevo» y
  «Copiar configuración para Claude Code», que copia la línea `claude mcp add …` para ejecutar una vez. «Lo que la
  IA lee del circuito se envía a su proveedor».
- Cada cambio de la IA es un Ctrl+Z («Deshacer cambio de la IA») que no se junta con los tuyos; la barra de estado
  dice «IA trabajando: …» con «Detener» y «Deshacer lo que hizo la IA», que se detiene en tu primer cambio. Un cambio
  preparado antes de que tú editaras se rechaza sin aplicar nada.
- Al terminar una tarea, si lo que cambió no estaba a la vista, la vista viaja hasta ahí (de un salto con menos
  movimiento) y el aviso «La IA terminó: …» ofrece «Ver lo que hizo»; las guías que la IA puso solo para alinear se
  quitan solas, salvo que pidas conservarlas.
- La IA cambia los ajustes del editor (ajustar, cuadrícula, guías, cables que siguen) solo dentro de una tarea, en esa
  ventana y de forma temporal; tus preferencias solo las propone; exporta solo a las carpetas de exportar que VSim
  recuerda (o a `VSim` en tu carpeta personal), sin sobrescribir, y el aviso «La IA guardó …» tiene «Abrir carpeta»;
  nunca guarda, abre ni borra archivos.
- En las tablas de verdad de la IA el límite de eventos se reparte entre las filas: la fila de un latch que mantiene
  su estado ya no se come el límite de las demás.

### Agregado

- El lienzo de una ventana se divide en 2 paneles (arriba y abajo, o a los lados) o en 4, como en Excel: arrastrando
  la pestañita de arriba del borde derecho hacia abajo o la de la punta del borde de abajo hacia la izquierda, o
  desde Ventana ▸ «Dividir ▸» («Arriba y abajo», «A los lados», «Quitar división»). Cada panel muestra el mismo
  circuito con su propio zoom y centro; los divisores se arrastran (el cruce mueve los dos) y se quitan llevándolos
  al borde o con doble clic.
- El panel activo (el último donde hiciste clic) tiene un borde fino de color y Ventana ▸ «Siguiente panel» pasa al
  otro. La selección y la herramienta son las mismas en todos los paneles; el zoom, «Centrar circuito», la búsqueda,
  F8 y Nueva vista actúan en el panel activo, y los brillos, problemas, guías y marcas se ven en todos.
- La división se recuerda por archivo en las preferencias, nunca en el .vsim: al volver a abrir un circuito la
  ventana vuelve dividida como estaba, y dividir no lo deja «modificado» ni agrega un paso de deshacer.
- Lo que empiezas a arrastrar en un panel sigue en otro panel de la misma ventana: un cable (con Cable o desde un
  pin), un recuadro de selección, mover o copiar con Ctrl piezas, deslizar un tramo con Alt, mover una etiqueta,
  dibujar, mover (con su bloque si está bloqueado) o agrandar un marco. La punta sigue al puntero en el otro panel,
  con su zoom para «Ajustar»; la vista previa se ve en todos los paneles; al soltar es un solo paso de deshacer, y Esc
  lo cancela en todos.

## 2026-10-21 — Ajustar, guías y cuadrícula

### Agregado

- Ver ▸ «Cuadrícula ▸» dibuja detrás del circuito puntos (como siempre), líneas como papel cuadriculado (una fina
  cada 2 unidades y una más marcada cada 10) o nada. Vale para todas las ventanas y se recuerda; «Cambiar el estilo
  de la cuadrícula» pasa de uno a otro y acepta un atajo propio. Las líneas no salen en las imágenes ni en el PDF.
- Cada esquema de colores tiene un color nuevo, «Líneas de la cuadrícula», que se puede cambiar en el editor de
  esquemas; los esquemas propios ya guardados lo toman de sus puntos.
- Ver ▸ «Cuadrícula ▸ Separación ▸» elige cada cuántas unidades va una línea de la cuadrícula: 2 (como antes), 4, 5
  o 10, con una más marcada cada cinco. «Ajustar a ▸ Líneas de la cuadrícula» usa la misma separación, así el ajuste
  se nota más. Es una preferencia del editor: el circuito y la cuadrícula de pines y cables no cambian.
- Reglas arriba y a la izquierda del lienzo: arrastrando desde ellas salen guías horizontales y verticales (líneas
  cian discontinuas) que se mueven arrastrándolas y se quitan devolviéndolas a su regla. También desde el menú
  contextual («Agregar guía … aquí», «Quitar guía»), desde Ver («Mostrar guías», «Agregar guía horizontal/vertical»,
  «Borrar guías») y desde la esquina de las reglas. Las guías se guardan con el circuito, se ven en todas sus vistas,
  se deshacen en un paso y no salen en las imágenes ni en el PDF.
- «Ajustar» (el imán de la barra, Ver ▸ «Ajustar», Ctrl+Mayús+M): al mover, pegar, colocar o soltar piezas, sus
  bordes y centros saltan a alinearse con los de las piezas vecinas y con las guías, y una línea magenta muestra cada
  alineación mientras arrastras. Ver ▸ «Ajustar a ▸» elige piezas, guías y líneas de la cuadrícula (con la
  separación elegida, siempre a la línea más cercana). Apagado, todo se mueve como antes.
- Con «Ajustar», el inicio y la punta de un cable que dibujas y las esquinas de un marco nuevo caen en las guías (o en
  las líneas de la cuadrícula) cercanas, salvo cuando ya están sobre un pin o un cable: la conexión manda. La guía a la
  que se ajustó lo que arrastras se ve más marcada mientras arrastras.
- Mientras mueves, copias con Ctrl, pegas o colocas piezas, un punto rojo marca cada lugar donde un pin o la punta
  de un cable quedaría tocando un cable o un pin de otra red, con imán o sin él y sigan o no los cables. Al lado
  de los 4 puntos más cercanos al puntero se lee el nombre del pin que llega y el del pin que toca («Cin → S»),
  sin tener que acercar el puntero. Al soltar no pasa nada nuevo: es solo un aviso en la vista previa, y no sale
  en las imágenes ni en el PDF.

### Cambiado

- Un marco nuevo dibujado hacia arriba o hacia la izquierda y más chico que el mínimo (6 × 4) crece desde la esquina
  donde empezaste, hacia donde arrastraste, en vez de pasarse al otro lado de ella.

## 2026-10-21 — Tareas cortas

### Agregado

- Los archivos de VSim 2 (circuitos, componentes de la librería y el portapapeles) dicen qué son y con qué versión se
  guardaron (`"format" : "vsim2"`, `"savedWith"`). Los archivos anteriores se siguen abriendo.

### Cambiado

- El color de un LED y el de un marco se eligen con la misma fila de muestras que la entrada de un túnel, cada una
  con su nombre al pasar el mouse; «Sin color» es la muestra tachada. Las muestras usan los colores del esquema
  elegido en Preferencias, como el lienzo.
- El anillo de la muestra elegida es azul (oscuro en el tema claro, claro en el oscuro) y se distingue del fondo en
  todos los temas. Con el teclado la fila es una sola parada de Tab, las flechas pasan de una muestra a otra,
  Espacio elige y Enter elige y acepta «Configurar…»; los lectores de pantalla anuncian la fila como un grupo.
- Abrir un archivo de una versión más nueva de VSim 2 dice «Este archivo es de una versión más nueva de VSim 2
  (formato N). Actualiza VSim para abrirlo.», y abrir un JSON que no es de VSim dice «Este archivo no es de VSim.»,
  en vez de un error técnico.

### Arreglado

- Deslizar dos dedos hacia los lados en un touchpad (en Linux) mueve el circuito hacia los lados. Antes no lo movía y
  además llegaba al lienzo como un clic izquierdo, que podía quitar la selección.
- Los mensajes de error del asistente de Karnaugh, de la importación de tablas y de las expresiones contrastaban
  poco con el fondo (3,7:1 en el tema claro, 4,2:1 en el oscuro): ahora van en un rojo con contraste de al menos
  4,5:1 en los dos temas.
- Los demás textos de error (el valor no válido de «Configurar…» y de Propiedades, los cortocircuitos y la falla de
  la simulación en la barra de estado) usan ese mismo rojo legible: en el tema oscuro se leían apenas (1,4:1), y al
  cambiar de tema con la ventana abierta conservaban el rojo del tema anterior.
- La vista previa de un túnel de salida que estás poniendo o pegando muestra el color de la entrada de su nombre,
  como se verá al soltarlo, y no siempre el primer color.

## 2026-10-19 — 2026-10-20 — Exportar a PDF

### Agregado

- Archivo ▸ «Exportar a PDF…» guarda un PDF vectorial de todo el circuito, de la selección o de un marco, en A4,
  Carta, Oficio o A3, vertical u horizontal.
- «Ajustar a una hoja» lo achica a una sola hoja (avisa si el texto queda muy chico y ofrece «Dividir en varias
  hojas»); con un porcentaje se reparte en varias hojas que se solapan 1 cm, con marcas de corte y «Fila · Columna —
  Hoja n de N» para pegarlas.
- «Blanco y negro» para imprimir en láser (marcos sin relleno, estados de los cables por gris y trazo, con leyenda;
  un LED encendido va relleno y uno apagado solo con su contorno), «Con valores» y «Encabezado y pie de página» con
  título, archivo, fecha y número de hoja.
- Vista previa igual al PDF, con un mapa de hojas y la hoja elegida en grande; el diálogo cuenta las hojas, pide
  confirmación sobre 50 y no deja pasar de 1.000.
- Se escribe sin congelar la ventana, con barra de avance y «Cancelar»; un PDF anterior con el mismo nombre no se
  pierde si cancelas o falla. Las opciones y la carpeta se recuerdan solo al guardar.

## 2026-10-20 — Túneles de cables

### Agregado

- «Túnel (entrada)» y «Túnel (salida)» en Entrada/Salida: unen cables o buses por nombre, sin dibujar el cable y sin
  retardo. Cada nombre tiene una entrada y las salidas que quieras.
- El color lo pone la entrada, con una fila de 8 muestras en Propiedades; las salidas lo toman solas y una salida sin
  entrada se ve gris. Nombres y colores nuevos se proponen solos (T1, T2…; el primer color libre).
- El nombre se edita en el lugar; renombrar una entrada renombra sus salidas en un solo paso de deshacer, y una salida
  ofrece los nombres que tienen entrada.
- Al pasar el mouse se marcan todos los túneles del mismo nombre y la barra de estado cuenta entradas y salidas; el
  menú contextual tiene «Ir a la entrada» y «Siguiente salida».
- La pestaña Problemas avisa de entradas repetidas, salidas sin entrada, entradas sin salidas y salidas que reciben
  señal por su propio cable. «Crear componente» y «Desarmar» cuidan que los nombres no se mezclen con los de afuera.
- La búsqueda encuentra los túneles por su nombre.

### Cambiado

- La salida tiene el pin a la derecha (la entrada lo tiene a la izquierda), así se distinguen de un vistazo.
- El rojo es el primer color de los túneles, y los colores se nombran en el orden de la fila de muestras.
- La muestra de color elegida se marca con un anillo bien visible.

## 2026-10-19 — 2026-10-20 — Modo práctica de Karnaugh

### Agregado

- Herramientas ▸ «Practicar Karnaugh…»: el asistente en modo práctica, donde el alumno dibuja sus propios grupos en
  el paso 3 (con el mouse o el teclado) y VSim los revisa en vivo: grupos que no son grupos, que pueden crecer o que
  sobran, y unos que faltan por agrupar.
- «Pista», «Revisar» (mínima, correcta pero no mínima, o no equivalente, con la solución de VSim al lado) y «Me rindo ·
  Ver la solución».
- «Usar mis grupos» en el paso 4: la expresión, el costo y el circuito que se crea salen de los grupos del alumno.
- Las pestañas de cada salida dicen si está lista, pendiente o rendida, y antes de pasar al paso 4 VSim pregunta si
  quedan mapas sin terminar.
- El grupo elegido se marca con el borde animado de la selección.
- En el asistente, un clic en un grupo deja fija su explicación mientras se lee «¿Por qué?».

## 2026-10-19 — Circuito desde expresiones

### Agregado

- Herramientas ▸ «Circuito desde expresiones…»: una salida por línea (`F = A·B + C'`), revisada mientras se escribe,
  con la lista de entradas encontradas y los problemas del conjunto.
- Notación amplia (`'`, `¬`, `!`, `~`, `·`, `*`, `&`, espacio, `+`, `|`, `^`, `⊕`, paréntesis, 0 y 1) y nombres de
  varias letras (`Cin`, `carry_in`), con un aviso cuando `AB` parece querer decir `A·B`.
- Panel lateral con la notación y botones que escriben cada operador.
- «Simplificar» como en el asistente de Karnaugh, o armar el circuito tal como está escrito.
- «Ver en Karnaugh…» abre el asistente con la tabla de las expresiones, sin cerrar la ventana.

### Cambiado

- Las ventanas que crean circuitos se cierran solas después de crear con éxito, y el resultado aparece en la barra
  de estado de la ventana que recibió el circuito.
- Las compuertas generadas reciben sus entradas de arriba hacia abajo.

## 2026-10-19 — Buscar en el circuito

### Agregado

- Editar ▸ «Buscar…» (Ctrl+F): una barra bajo la barra de herramientas que busca etiquetas, tipos, textos, títulos
  de marcos y pines mientras escribes, también dentro de los componentes propios, con «3 de 7», F3 / Mayús+F3 y
  opciones de mayúsculas y expresión regular.
- Un campo «Filtrar componentes» en la pestaña Componentes, con las mismas reglas.
- La vista viaja suave hacia lo que VSim muestra (árbol, problemas, formas de onda, búsqueda); se puede desactivar
  en Preferencias.

### Arreglado

- Una expresión regular que tardaría demasiado se abandona en vez de congelar la ventana.

## 2026-10-18 — 2026-10-19 — Circuito desde tabla de verdad

### Agregado

- Herramientas ▸ «Circuito desde tabla de verdad…»: un asistente en cinco pasos (tabla, mapa de Karnaugh, grupos,
  expresión y crear) que explica cada grupo y arma el circuito, en un marco cerrado, en un circuito nuevo o en el
  actual, y si se quiere también como componente.
- Las celdas X de un grupo se explican como 1 o 0; cada mapa usa colores distintos y tiene ayuda de teclado.
- Archivo ▸ Importar ▸ «Tabla de verdad desde Excel/CSV…»: lee `.xlsx`, `.csv` o celdas pegadas, de hasta 10
  entradas y 16 salidas, adivina qué columnas son entradas, acepta coma decimal y muestra la tabla tal como la leyó,
  con los problemas en rojo.
- La importación sugiere el asistente de Karnaugh cuando la tabla cabe en él, y la ventana «Tabla de verdad…» puede
  abrir la tabla calculada en el asistente.

### Cambiado

- «Importar componente…» pasó al submenú Archivo ▸ Importar (como «Componente…»).
- El selector de archivos de la importación parte en la misma carpeta que Archivo ▸ Abrir.

### Arreglado

- Cerrar el asistente o la importación mientras se arma el circuito cancela la creación sin dejar nada a medias.

## 2026-10-18 — Piezas de prueba al crear componentes

### Agregado

- «Crear componente desde selección…» convierte en pines los interruptores, constantes, relojes, LED, displays y
  diagramas de tiempo marcados, dice qué pin da cada uno y los deja conectados afuera para seguir probando.
- Los pines se pueden renombrar en el mismo diálogo.

### Arreglado

- Esc cancela la colocación de un componente aunque el foco esté en la paleta o en otra parte de la ventana.

## 2026-10-17 — 2026-10-18 — Bloques

### Agregado

- Sección «Bloques» en la paleta: sumador, ALU, comparador, multiplexor, decodificador, registro y contador de N bits.
- «Decimal con signo» en «Mostrar como», también para la Constante (acepta valores negativos).
- Los pines de entrada y salida de varios bits muestran su valor en una caja, y el de un pin de entrada se escribe
  con doble clic.
- Los displays de 7 segmentos tienen una entrada de bus.
- Dos ejemplos nuevos hechos con bloques: «Mini ALU» y «Acumulador».

### Cambiado

- Los bloques y sus ejemplos parten en 8 bits.

## 2026-10-16 — 2026-10-17 — Pulido del editor

### Agregado

- Doble clic en un cable selecciona su tramo; triple clic, todos los cables conectados.
- La etiqueta de un componente se puede arrastrar y volver a su lugar automático.
- Preferencias ▸ «Letra de etiquetas y textos» elige la letra y el tamaño.
- Esquemas de colores propios, con un editor y vista previa en vivo.
- La pestaña Componentes muestra el ícono de cada componente y los marcos como carpetas.
- Con Mayús o Ctrl, el cursor dice si el clic agrega o quita, y Ctrl+Mayús dibuja un rectángulo que quita de la
  selección.

### Cambiado

- Propiedades muestra todo en las mismas dos columnas.
- Una racha de flechas que vuelve al punto de partida no deja paso de deshacer.
- La vista previa de un arrastre cambia al instante al apretar o soltar Mayús, Ctrl o Alt.
- El campo de una etiqueta girada crece hacia la izquierda; cerrar la ventana confirma un texto a medio editar.

### Arreglado

- Un cable movido sigue seleccionado cuando se funde con otro.
- La repetición de una tecla mantenida ya no confunde un arrastre.

## 2026-10-16 — Cables que siguen al mover

### Agregado

- Al mover una selección, los cables conectados se estiran y no se pierde ninguna conexión; la vista previa marca en
  rojo los contactos nuevos y la barra de estado los cuenta.
- El botón «Los cables siguen al mover» y una tecla (Mayús por defecto) para invertirlo durante un arrastre.
- Alt + arrastrar un cable seleccionado lo desplaza de costado.

### Cambiado

- El borde de un marco cerrado no deja sacar lo que tiene dentro.

## 2026-10-16 — Edición de texto en el lugar

### Agregado

- Etiquetas, textos libres, títulos de marcos y el valor de una Constante se editan justo donde están dibujados, con ✓
  y ✗, en un solo paso de deshacer.
- Las flechas mueven la selección un cuadro (Mayús+flecha, cinco), en un solo paso de deshacer por racha.

### Cambiado

- Esc deja la herramienta «Mover vista».
- Los errores de un campo se ven en blanco sobre rojo, legibles en cualquier tema.

## 2026-10-15 — Constante

### Agregado

- Componente «Constante»: un valor fijo de 1 a 32 bits, escrito en binario, hexadecimal o decimal, que se valida
  antes de aplicarse y nunca se trunca en silencio.

## 2026-10-14 — 2026-10-15 — Marcos

### Agregado

- Marcos con título y color alrededor de una parte del circuito: Ctrl+G sobre la selección o la herramienta «Marco».
- Un marco cerrado (candado) mueve, copia, rota y borra su bloque completo; uno abierto se puede redimensionar.
- Menú del marco con «Cambiar título…», «Color», candado, «Convertir en componente…» y «Quitar marco»; campos X, Y,
  Ancho y Alto en Propiedades.
- El ejemplo «ALU de 4 bits» trae marcos.

### Arreglado

- Centrar el circuito y exportar imágenes cuentan las etiquetas de los componentes, que antes podían quedar cortadas.

## 2026-10-14 — Exportar imagen y ordenar cables

### Agregado

- Archivo ▸ «Exportar imagen…» guarda lo seleccionado o todo el circuito en PNG (1×, 2× o 4×) o SVG, con fondo blanco
  para imprimir.
- Editar ▸ «Ordenar cables» (Ctrl+Alt+L) y «Ordenar cables…» con opciones: borrar puntas sueltas, unir tramos
  alineados y aplanar vueltas en U, sin cambiar nunca las conexiones y en segundo plano, con «Cancelar».

### Cambiado

- «Guardar» se desactiva cuando no hay nada que guardar.

## 2026-10-10 — 2026-10-13 — Ejemplos, tabla de verdad y paso a paso

### Agregado

- Archivo ▸ Ejemplos con doce circuitos clásicos que se explican solos, abiertos como copias sin nombre.
- Simulación ▸ «Tabla de verdad…» de lo seleccionado, de todo el circuito o de un componente propio, con copia, CSV,
  la fila actual marcada y doble clic para probar una fila.
- Simulación ▸ «Paso a paso»: avanzar al próximo evento (F7) o al próximo flanco de reloj (Mayús+F7), con brillo en los
  cables que cambiaron y un contorno en lo que cambia a continuación.
- Simulación ▸ «Reiniciar» (Ctrl+F5) vuelve a t = 0, y el tamaño de «Avanzar 10 t» se puede elegir.
- F5 inicia o pausa la simulación.
- Un corte en el cable vertical donde dos cables se cruzan sin unirse.
- Un anillo hueco en cada entrada sin conectar, y un globo con el nombre, el bit, el ancho y el valor de cada pin.
- La barra de formas de onda muestra íconos y la escala; los nombres de los canales siguen a las etiquetas, y el
  lienzo marca lo que está en formas de onda.
- El tooltip de cada botón termina con su atajo; un clic en el zoom de la barra de estado vuelve a 100 %.

### Cambiado

- Los flip-flops D parten en Q = 0.
- «Paso» pasó a llamarse «Avanzar 10 t», y retardos y tiempos dicen que se miden en unidades de tiempo «(t)».

## 2026-10-09 — 2026-10-10 — Formas de onda, sesión y atajos

### Agregado

- Ver ▸ Formas de onda: un panel tipo analizador lógico con un canal por red, cursor, zoom, «Seguir» y «Ver
  retardos»; los canales se guardan con el circuito.
- Copias de recuperación cada minuto y un diálogo para recuperarlas si VSim no se cerró bien.
- Archivo ▸ Recientes, y cada circuito vuelve a abrir con el tamaño, la posición, el zoom y el centro de su ventana.
- Continuar donde quedaste: al iniciar se vuelven a abrir los circuitos de la última sesión.
- Preferencias ▸ «Atajos de teclado» para cambiar cualquier atajo.
- «Nueva vista» numera las vistas y abre al lado con el mismo zoom y centro.
- El cursor dice qué hará un clic.

### Arreglado

- VSim sigue iniciando aunque un circuito no se pueda abrir.
- Se recupera solo la copia más nueva de un archivo.
- Una ventana guardada fuera de la pantalla vuelve a quedar a la vista.

## 2026-10-09 — Buses

### Agregado

- Buses de varios bits: cable grueso con su valor en hexadecimal (y en binario en el globo), «Separador de bus» y
  «Unión de bus».
- «Pin de entrada» y «Pin de salida» de 1 a 64 bits, para componentes propios con buses.
- Unir pines de anchos distintos se marca como problema.
- Esquemas de colores Pastel, CSim y Twilight del VSim original.
- LED naranjo, blanco, morado y cian, con un aspecto tenue cuando están apagados.
- Ayuda sobre los pines de componente en la paleta y en el diálogo de crear componente.

### Cambiado

- Los cortocircuitos y anchos incompatibles pulsan con un brillo rojo suave.
- Los pines de bus se marcan con un cuadrado y los sin conectar con un anillo hueco.

## 2026-10-09 — Componentes propios, temas y preferencias

### Agregado

- Componentes propios: «Crear componente desde selección…», una librería en una carpeta que VSim vigila, «Mis
  componentes» en la paleta, renombrar, exportar, importar, «Desarmar» y «Actualizar componente…».
- Cada circuito guarda una copia de los componentes que usa.
- Pestaña Componentes con el árbol del circuito y los valores en vivo.
- Archivo ▸ Preferencias…: tema claro, oscuro o del sistema, esquema de color del circuito, idioma y carpeta de la
  librería.
- Íconos en menús, barra y menú contextual, y un ícono propio para la ventana.
- Arrastrar la selección a otra vista (mueve) o a otro circuito (copia), con Ctrl para copiar; la vista se desplaza
  sola cerca del borde.
- Jar ejecutable con todas las dependencias.

### Cambiado

- Los textos de los componentes se leen derechos en cualquier rotación.
- El display de 7 segmentos tiene segmentos biselados y un guion para un dígito indefinido; el diagrama de tiempo se
  dibuja como un osciloscopio.
- Los puntos de unión aparecen solo donde un cable se ramifica.

## 2026-10-08 — 2026-10-09 — Selección, portapapeles y ventanas

### Agregado

- Selección múltiple con Mayús/Ctrl y con rectángulo; rotar y borrar un grupo en un paso.
- Cortar, copiar, pegar (flotando bajo el mouse) y duplicar, también entre circuitos.
- Etiquetas de componentes, textos libres y la pestaña Propiedades.
- «Borrar tramo» de un cable.
- Varias vistas de un circuito, el menú Ventana y abrir archivos soltándolos sobre la ventana.
- Pestaña Problemas, navegación de cortocircuitos con F8 y «Pausar al detectar cortocircuito».
- Los contornos de selección se animan como hormigas.

### Arreglado

- El diálogo «Configurar…» queda abierto ante un valor no válido.

## 2026-10-08 — Editor

### Agregado

- El editor: paleta con búsqueda, compuertas con formas IEEE, colocar, mover y configurar componentes, dibujar
  cables, zoom, menús, barra de herramientas, barra de estado y archivos, en español e inglés.
- Dibujar cables arrastrando desde un pin o un cable, colocar un componente por clic y arrastrar desde la paleta.

### Arreglado

- Deshacer y rehacer en el buscador de la paleta ya no deshacen el circuito.
- Un cable ya no tiembla al empezar a arrastrarlo y el anillo de un pin no queda marcado al salir del lienzo.

## 2026-10-08 — Núcleo de simulación

### Agregado

- Simulación por eventos con valores de varios bits (0, 1, Z y conflicto), compuertas, flip-flops, relojes,
  interruptores, LED y displays.
- Formato de archivo propio y apertura de circuitos del VSim original.
- Demo de consola: `./gradlew :core:run`.
