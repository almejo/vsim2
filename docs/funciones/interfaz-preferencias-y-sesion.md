# Interfaz, preferencias y sesión

Parte de las [funciones de VSim 2](../funciones.md).

## Pantalla de inicio

- Al abrir VSim aparece una pantalla de inicio oscura: a la izquierda, un trozo del lienzo con un semisumador (una XOR y una AND, con A = 1 y B = 0, la suma encendida y el acarreo apagado); a la derecha, el logo y el nombre. Abajo dice «Cargando…» (en el idioma de VSim) y la versión.
- Sale centrada en la pantalla donde está el mouse, también con dos monitores.
- Se queda al menos 3 segundos: si VSim abre más rápido, espera lo que falta; si tarda más (por ejemplo, al abrir un circuito pesado), no suma demora. Se cierra sola cuando aparece la primera ventana. En pantallas con escala 2× usa una imagen del doble de resolución.

## Ventanas y pestañas

- Una ventana tiene varios circuitos en **pestañas**, debajo de la barra de herramientas. Las pestañas de un mismo circuito forman un **grupo**: arriba llevan una franja gruesa (4 px) del color del circuito y su cuerpo lleva un tinte de ese color (cada circuito abierto recibe uno de seis colores, en el orden en que se abrió, más claros en el tema oscuro); dos circuitos con el mismo nombre se distinguen: el archivo suma su carpeta («4-bit adder — clase1») y un circuito sin guardar se numera desde el segundo («4-bit adder 2»). La **pestaña activa** se nota sola: es 3 px más alta que las otras, su nombre va en negrita y su fondo baja hasta unirse con el editor, sin línea entre los dos; las demás quedan más hundidas (más oscuras en el tema oscuro, más grises en el claro). Activar una pestaña no cambia su ancho: ninguna otra se mueve. La pestaña del circuito muestra un ícono de documento, su nombre, «●» si tiene cambios sin guardar y una × para cerrarla. Al pasar el mouse dice «contador · doble clic: plegar sus componentes».
- **Abrir en la misma ventana**: Archivo ▸ Abrir, Recientes, Ejemplos, Nuevo, importar un circuito de Logisim, crear un circuito desde una tabla de verdad o soltar un archivo `.vsim` sobre la ventana lo abren como un grupo nuevo en esa ventana, y su pestaña queda activa (un `.vsimcomponent.json` soltado se agrega a Mis componentes). Abrir un archivo ya abierto lleva a su pestaña, en la ventana donde esté. Al abrir VSim, la sesión anterior vuelve con sus ventanas y pestañas (ver [Sesión y recuperación](#sesión-y-recuperación)); los archivos de la línea de comandos (o de un doble clic en un `.vsim`) se suman a ella como grupos nuevos de la ventana activa, y uno que ya estaba en la sesión solo se enfoca. Las copias recuperadas que no estaban en la sesión abren cada una en su ventana. Si la ventana tenía solo un circuito nuevo sin tocar, ese circuito se cierra al abrir otro (aunque lo que se abre sea también un circuito vacío, como el de «Probarlo» de un consejo o «Pruébalo» de los Primeros pasos: ese se queda).
- **Cambiar de pestaña**: un clic en la pestaña, Ctrl+Tab y Ctrl+Mayús+Tab (también Ctrl+Av Pág y Ctrl+Re Pág) recorren las pestañas de la ventana desde cualquier parte de ella (el lienzo, el panel derecho, el árbol, la paleta); Tab y Mayús+Tab siguen moviendo el foco de un panel a otro, y Ventana ▸ «Pestaña siguiente» / «Pestaña anterior» hacen lo mismo. El menú y la barra de herramientas de la ventana son los de la pestaña activa; el título de la ventana dice el circuito de la pestaña activa.
- **Cerrar**: la × de la pestaña, el clic con el botón del medio o Archivo ▸ «Cerrar pestaña» (Ctrl+W, también en el menú Ventana) cierran la pestaña. Cerrar la última pestaña de un circuito cierra su grupo, y si ninguna otra ventana lo muestra, pregunta una vez si guardar los cambios. Archivo ▸ «Cerrar ventana» (Ctrl+Mayús+W) cierra todas las pestañas de la ventana y pregunta una vez por cada circuito que solo estaba en ella. Una ventana sin pestañas se cierra, y al cerrar la última ventana VSim termina, como antes.
- **Reabrir pestaña cerrada** (Ctrl+Mayús+T): Ventana ▸ «Reabrir pestaña cerrada», justo después de «Cerrar los componentes de este circuito», trae de vuelta lo último que cerraste; pulsarlo otra vez trae lo anterior. VSim recuerda las últimas 20 cosas cerradas, una por cada cierre: una pestaña (de un componente, o una de varias pestañas del mismo circuito), un grupo entero (al cerrar la última pestaña de un circuito, con todas sus pestañas) o una ventana entera (Ctrl+Mayús+W, su botón de cerrar, o al cerrar su último grupo); «Cerrar los componentes de este circuito» cuenta una por pestaña, así vuelven de a una y en su orden. Mover un grupo a otra ventana, un componente que deja de existir en su circuito o salir de VSim no cuentan, y al abrir VSim la lista empieza vacía. Si la pestaña de una máquina de estados estaba en modo prueba al cerrarla, vuelve sin el modo prueba (tus pruebas quedaron como elegiste al cerrar) y un aviso lo dice, una sola vez.
  - **Qué vuelve**: cada pestaña vuelve a su lugar en el grupo, con su zoom, su centro y, en una pestaña de componente, los valores de la misma pieza («Valores de»); un grupo vuelve a su lugar entre los grupos, con la pestaña que estaba activa y plegado si lo estaba; una ventana vuelve como una ventana nueva, donde estaba y del mismo tamaño. Todo vuelve a su ventana si sigue abierta; si no, a la ventana donde pulsaste Ctrl+Mayús+T. A diferencia de abrir un archivo, no se cierra ningún circuito nuevo sin tocar de esa ventana. Un circuito que vuelve conserva el color que tenía su grupo. Si el circuito sigue abierto en otra ventana, sus pestañas vuelven sobre ese mismo circuito, con sus cambios.
  - **Si el circuito ya se cerró**, vuelve desde su archivo, como estaba guardado. Si lo cerraste con «No guardar», un aviso sobre el circuito dice *«contador» volvió como estaba guardado (hoy, 14:32). Los cambios sin guardar se perdieron al cerrarlo.* (con la hora en que se guardó el archivo, o el día si no fue hoy). Una pestaña de un componente cuyo circuito se cerró abre el circuito desde su archivo, con esa pestaña activa.
  - **Lo que no puede volver** se avisa y sale de la lista, así la siguiente pulsación trae lo anterior: un circuito que nunca se guardó (*«Sin título» nunca se guardó, así que no puede volver. Ctrl+Mayús+T otra vez reabre la anterior.*, con la tecla que tenga ahora), un archivo que ya no está (*No encuentro «contador.vsim» en …carpeta…. No se puede reabrir.*) y un componente que ya no está en su circuito (*«Inversor» ya no está en contador.*, y el circuito se abre igual). Un circuito nuevo y vacío que no tocaste nunca entra en la lista; una copia sin guardar de un ejemplo o un circuito importado sí entra, y al reabrirlo avisa que nunca se guardó. Cuando se cierra un circuito sin archivo, sus pestañas sueltas salen de la lista y queda solo el aviso de su grupo.
  - Sin nada cerrado el ítem está apagado con su razón («— No hay pestañas cerradas»), también en «Buscar una acción…» (Ctrl+K), donde se encuentra además por «deshacer cerrar» o «recuperar pestaña», y la tecla no hace nada.
- **Más vistas del mismo circuito**: Ventana ▸ «Nueva vista de «X»» abre otra pestaña del circuito en su grupo, con el mismo zoom y el mismo centro (la «X» es lo que muestra la vista: dentro de una máquina o de un componente, su nombre; si no, el del circuito; un nombre largo se corta con «…»); Ventana ▸ «Nueva vista de «X» en otra ventana» (Ctrl+Mayús+N) abre otra ventana con el circuito, 30 px más abajo y a la derecha. Con más de una vista, las pestañas, los títulos y el menú Ventana dicen «contador (1)», «contador (2)»… y se renumeran al cerrar una. Deshacer, la simulación y el archivo son compartidos; la selección y lo que muestra cada vista, no. Arrastrar entre vistas mueve; con Ctrl, copia.
- **Los grupos se mueven enteros**: arrastrar cualquier pestaña arrastra todo su grupo (una imagen del grupo sigue al mouse, translúcida donde el sistema lo permite, y una raya muestra dónde quedará). Soltarlo en la misma fila de pestañas cambia el orden de los grupos; soltarlo en las pestañas de otra ventana lo pasa a esa ventana (si ya tenía ese circuito, se juntan en un solo grupo); soltarlo fuera de toda fila de pestañas abre una ventana nueva con el grupo, del mismo tamaño, donde lo soltaste. Ventana ▸ «Mover el grupo a una ventana nueva» hace lo mismo desde el menú (con un solo grupo en la ventana está apagado: «Esta ventana tiene un solo circuito»).
- **Plegar**: un doble clic en la pestaña de un circuito pliega su grupo (también Ventana ▸ «Plegar / desplegar el grupo»): las pestañas de sus componentes se esconden con una animación corta (sin animación con «[Animaciones](#animaciones): No») y la pestaña del circuito muestra «⬚ 2», cuántas hay escondidas; otro doble clic o un clic en «⬚ 2» las vuelve a mostrar. Si la pestaña activa era una de las que se esconden, pasa a ser la del circuito. Ventana ▸ «Cerrar los componentes de este circuito» cierra las pestañas de componentes del grupo sin preguntar nada.
- **Pestaña nueva vacía (Ctrl+T, «+»)**: Ventana ▸ «Nueva pestaña vacía» (Ctrl+T, el primer ítem de Ventana) abre un circuito nuevo, vacío y sin título, en una pestaña de la ventana, y su grupo queda justo después del grupo de la pestaña activa (no al final). Es lo mismo que Archivo ▸ Nuevo (Ctrl+N), que sigue poniendo el circuito nuevo al final. El botón «+» justo después de la última pestaña y un doble clic en la parte vacía de la fila hacen lo mismo que Ctrl+T; su tooltip dice «Nueva pestaña vacía» con la tecla que tenga ahora (si la cambiaste en Preferencias ▸ «Atajos de teclado», se ve la nueva). Cuando las pestañas no caben, el «+» queda fijo junto a «▾».
- **Muchas pestañas**: cuando no caben, aparecen ‹ › para desplazarlas, el «+» y «▾» («Todas las pestañas»), que lista las pestañas de todas las ventanas agrupadas por ventana; la pestaña activa siempre queda a la vista.
- **La IA en la pestaña**: la pestaña donde la IA lee, cambia o corre lleva un robot chico verde que se mece mientras trabaja y queda gris un rato al terminar; en un grupo plegado sube a la pestaña del circuito, y la lista de Ventana y «▾» lo muestran igual. Ver [La IA en la pestaña](ia-mcp.md#la-ia-en-la-pestaña).
- El menú Ventana termina con la lista de las pestañas de todas las ventanas («Ventana 1», «Ventana 2»… cuando hay más de una), con la activa marcada; elegir una la trae al frente. Los atajos nuevos (Ctrl+T, Ctrl+Mayús+T, Ctrl+Tab, Ctrl+Mayús+Tab, Ctrl+W, Ctrl+Mayús+W y Ctrl+Mayús+N) se pueden cambiar en Preferencias ▸ «Atajos de teclado»; «Mover el grupo…», «Plegar / desplegar el grupo» y «Cerrar los componentes…» no traen atajo, pero se les puede dar uno.

## Dividir la vista

- Como en Excel, el lienzo de una ventana se puede dividir en 2 paneles (arriba y abajo, o a los lados) o en 4 (las dos cosas). Cada panel muestra el mismo circuito con su propio zoom y su propio centro, así se puede mirar las entradas en uno y el resultado en otro sin abrir otra ventana.
- **Dividir arrastrando**: arriba del borde derecho del lienzo y en la punta derecha del borde de abajo hay dos pestañitas (suaves; al pasar el mouse dicen «Arrastra para dividir la vista»; cada una desaparece cuando la vista ya está dividida en esa dirección). La de arriba, arrastrada hacia abajo, deja un divisor horizontal (un panel arriba y otro abajo); la de abajo, arrastrada hacia la izquierda, un divisor vertical (paneles a los lados). Mientras se arrastra se ve dónde quedará el divisor; a menos de 24 px del borde la vista previa se esconde, porque soltar ahí no divide nada, y apretar Esc mientras se arrastra tampoco.
- **Dividir desde el menú**: Ventana ▸ «Dividir ▸» tiene «Arriba y abajo», «A los lados» y «Quitar división». Desde el menú el divisor queda al medio. Ninguno trae atajo, pero se les puede dar uno en Preferencias ▸ «Atajos de teclado».
- Los paneles nuevos empiezan con el mismo zoom y el mismo centro que el panel que se dividió (como «Nueva vista de «X»»): se ve el mismo lugar dos veces y se mueve uno de ellos. Cada panel se desplaza por su cuenta; no se mueven juntos.
- **Cambiar el tamaño**: se arrastra el divisor (una barra gris como los otros divisores de la ventana; al pasar el mouse dice «Arrastra para cambiar el tamaño; doble clic para quitar la división»). Con los dos divisores, se cruzan, y arrastrar el punto donde se cruzan mueve los dos a la vez; un doble clic ahí quita los dos.
- **Quitar la división**: arrastrar el divisor hasta un borde (a menos de 24 px) cierra los paneles de ese lado; un doble clic en el divisor cierra los de abajo o los de la derecha. Si el panel activo se cierra, pasa a serlo su vecino. Ventana ▸ Dividir ▸ «Quitar división» quita los dos divisores y deja solo el panel activo.
- **Panel activo**: es el último en el que se hizo clic o que tomó el foco. Con dos paneles o más tiene un borde fino del color de foco del tema. Ventana ▸ «Siguiente panel» pasa al siguiente (no trae atajo: F6 ya es «Avanzar un paso fijo»).
- **Qué se comparte**: la selección es una sola para toda la ventana: lo elegido en un panel se ve elegido en todos, Propiedades lo muestra y Supr, copiar o girar funcionan desde cualquiera. También la herramienta: elegir «Mover vista» en la barra hace que todos los paneles muevan la vista. Los brillos, los problemas, las marcas de la búsqueda, las sondas, las guías y lo que va a cambiar se dibujan en todos los paneles, y cada panel tiene sus propias reglas.
- **Arrastrar de un panel a otro**: lo que empiezas a arrastrar en un panel sigue en otro panel de la misma ventana, así se unen dos lugares lejanos sin arrastrar hasta allá: un cable (desde un pin o un cable; uno de corrido sigue en el otro panel también entre clics), una selección por recuadro, mover piezas (con Ctrl, copiarlas), deslizar un tramo de cable con Alt, mover una etiqueta, dibujar un marco y mover un marco por su título (si está bloqueado, con su bloque) o cambiarle el tamaño por sus manijas. Mientras el puntero está sobre el otro panel, la punta sigue al puntero ahí, con el zoom de ese panel para el imán de «Ajustar», y el primer panel deja de desplazarse solo. Lo que se arrastra (la vista previa del cable, el recuadro, las piezas fantasma, los puntos de contacto y las líneas de alineación) se ve en todos los paneles que muestran ese lugar. Al soltar se hace una sola cosa, un solo paso de deshacer, como en un panel. Volver sobre el primer panel sigue igual, y Esc lo cancela en todos. Mover la vista (Mover vista, el botón del medio o Espacio) y el recuadro de la herramienta Zoom se quedan en su panel. Arrastrar a otra ventana sigue siendo copiar o mover entre ventanas, como antes.
- **Qué actúa en el panel activo**: el control de zoom de la barra de estado (muestra el zoom del panel activo y, al pasar a otro panel, salta al zoom de ese panel sin mover ninguno), el zoom del menú Ver, la herramienta Zoom (el recuadro y el clic acercan o alejan el panel donde los haces, que pasa a ser el activo), «Ver todo el circuito», «Zoom a la selección», «Centrar circuito», los saltos de la barra de búsqueda, los saltos a cada problema (F8 y Mayús+F8), los saltos desde las formas de onda y «Nueva vista de «X»» (que abre donde estaba el panel activo). Archivo ▸ Exportar ▸ «Imagen…» y «PDF…» salen sin bordes de panel, divisores ni pestañas.
- **Se recuerda por archivo**: al volver a abrir un circuito guardado, la ventana vuelve dividida como estaba, con el zoom y el centro de cada panel. Se guarda en las preferencias de VSim (para los últimos 20 archivos), **nunca en el .vsim**: dividir, mover un divisor o quitar la división no marca el circuito como modificado, no cuenta como paso de deshacer y el archivo no cambia. Un circuito sin guardar abre con un solo panel, y si lo recordado ya no cabe en la ventana, también.
- Como mucho hay un divisor de cada dirección, así que hay a lo más 4 paneles, como en Excel.

## Zoom y desplazamiento

- Ctrl+rueda o Ctrl + / Ctrl − (también en el teclado numérico): zoom; rueda / Mayús+rueda: desplazar (en un touchpad, dos dedos hacia arriba, abajo o los lados); botón del medio o Espacio+arrastrar: mover la vista.
- **Control de zoom** al final de la barra de estado (después de «IA: …»): «−» (Alejar), un deslizador, «+» (Acercar), el porcentaje, «100 %», «Ver todo el circuito» y «Zoom a la selección» (deshabilitado sin nada seleccionado). El deslizador va de 25 % a 400 % con 100 % justo al medio, y cada vez que el zoom se duplica avanza lo mismo (50 % y 200 % quedan a un cuarto de cada punta); cerca del medio se queda en 100 % (una marca chica lo indica). Moverlo acerca o aleja al instante alrededor del centro del panel; usarlo con el mouse no le quita el teclado al lienzo (Tab sí llega a él). Con el foco en el deslizador, ← / ↓ alejan un paso, → / ↑ acercan un paso, Re Pág duplica, Av Pág divide por dos, Inicio va a 25 % y Fin a 400 %; la rueda del mouse sobre él da un paso por muesca. En el porcentaje se escribe un número y Enter («150», «150 %», «62,5»; uno fuera de rango queda en 25 % o 400 %) o se elige uno de la lista (25, 50, 75, 100, 150, 200, 300 y 400 %; las flechas la recorren y el zoom cambia al elegir con clic o Enter): la vista llega con un [viaje suave](buscar.md#viaje-suave-de-la-vista) alrededor del centro y el foco vuelve al lienzo. Si lo escrito no es un número, el campo se marca en rojo y dice «Escribe un porcentaje entre 25 y 400»; Esc devuelve el zoom actual. «100 %» vuelve a 100 % sin mover el centro, como Ctrl+0. Ver ▸ «Escribir el zoom…» lleva el teclado al porcentaje, ya seleccionado para escribir encima (no trae atajo, pero se le puede dar uno). En una ventana angosta el deslizador se achica primero; el porcentaje y «IA: …» no se salen de la barra. El zoom no marca el circuito como modificado ni cuenta como paso de deshacer.
- Ver ▸ Zoom ▸ «Ver todo el circuito» (Mayús+1, o el botón «Ver todo» del control de zoom de la barra de estado) acerca o aleja la vista hasta que el circuito entero, con sus etiquetas y textos, ocupa nueve décimos del panel, centrado; con un circuito chico acerca hasta 400 %, y con un circuito vacío no hace nada. Ver ▸ Zoom ▸ «Zoom a la selección» (Mayús+2) hace lo mismo con lo seleccionado, así una sola compuerta se ve grande; sin nada seleccionado está deshabilitado. Las dos llegan con un [viaje suave](buscar.md#viaje-suave-de-la-vista) (o de un salto si «Animar los movimientos de la vista» está desactivado), actúan sobre el panel activo, no marcan el circuito como modificado y no cuentan como paso de deshacer. «Centrar circuito» sigue igual: centra sin cambiar tu zoom.
- **Herramienta Zoom** (su botón, una lupa, es la última de las herramientas, después de «Mover vista»; también Herramientas ▸ «Zoom» y la tecla Z, que se puede cambiar en Atajos de teclado): arrastra un recuadro y, al soltar, la vista viaja hasta que el recuadro llena el panel justo, tocando dos bordes opuestos (un recuadro angosto se ajusta por su lado largo); hasta 400 %, así un recuadro muy chico llega a 400 % con su centro en el medio. Mientras arrastras, el recuadro se pinta como el de la selección y al lado de su esquina inferior derecha dice el zoom al que llegará («250 %», o «400 %» si llega al tope). Si el puntero sale del panel, el recuadro queda en el borde y soltar afuera igual acerca; el panel no se desplaza solo. Un clic (moviendo menos de 5 píxeles) acerca un paso (×1,25) alrededor del punto, y Alt + clic, Mayús + clic o el botón derecho alejan un paso, al instante, como un paso de Ctrl+rueda; en 400 % o en 25 % no se mueve nada. Alt o Mayús durante un arrastre no cambian nada: un recuadro siempre acerca. El cursor es una lupa con «+», con «−» mientras tienes Alt o Mayús apretada, y una cruz mientras arrastras. Esc mientras arrastras suelta el recuadro sin hacer zoom y la herramienta sigue; Esc sin recuadro vuelve a Selección. El botón del medio, Espacio y la rueda funcionan como siempre, el clic derecho no abre el menú contextual, y nada de esto marca el circuito como modificado ni cuenta como paso de deshacer. El recuadro y su porcentaje nunca salen al exportar una imagen o un PDF ni al imprimir.

## Minimapa y flechas de borde

Para no perderse en un circuito grande (una CPU a 400 %, un circuito mucho más ancho que la pantalla) sin barras de desplazamiento.

- **Cuándo aparecen**: solo mientras el circuito no cabe en el panel. Aparecen porque no cabe, nunca porque te moviste: si cabe entero, o el circuito está vacío, no hay mapa, ni botón, ni flechas.
- **El mapa** está en una esquina del panel (abajo a la derecha al principio): un dibujo simplificado de todo el circuito, con un recuadro que es lo que ves ahora y un punto rojo en cada problema. Un clic en el mapa lleva la vista hasta ahí, con un viaje suave; arrastrar el recuadro (o el mapa) mueve la vista en vivo; la rueda sobre el mapa acerca o aleja alrededor del punto que tocas, con los mismos pasos que la rueda del lienzo; y al pasar el puntero, un globo nombra el marco, la pieza o el problema que hay debajo.
- **Notas y textos sueltos**: en el mapa son cajas tenues del tamaño que tienen en el circuito (una nota, y un texto suelto con todo su ancho, no un punto), y cuentan para saber hasta dónde llega el circuito: un texto largo lejos de todo también se alcanza con el mapa y con las flechas. Una máquina de estados que solo tiene notas o textos tiene mapa igual.
- **La barra «Mapa»**: arrástrala adonde quieras. Si la sueltas a menos de 80 píxeles de una esquina, se pega a ella con una animación; si no, se queda donde la soltaste, anclada a su esquina más cercana (al cambiar el tamaño de la ventana mantiene esa distancia). El botón ⤢ cambia entre tres tamaños (chico, mediano y grande) y «–» contrae el mapa a un botón, que también se arrastra y se pega a las esquinas; un clic en el botón (si se movió menos de 4 píxeles) abre el mapa de nuevo en su lugar.
- **Clic derecho en el mapa**: «Mover a ▸» (las cuatro esquinas), «Tamaño ▸» (chico, mediano, grande) y «Contraer». El lugar, el tamaño y si está contraído se recuerdan entre sesiones y valen para todos los paneles.
- **Flechas de borde**: mientras el circuito no cabe, una flecha en cada lado o esquina (8 direcciones) marca que hay piezas más allá, a la altura (o al ancho) de esas piezas. Su globo dice cuántas: «12 piezas a la derecha», y «· 1 problema» si lo hay; la flecha se pone roja cuando en esa dirección hay un problema. Un problema hacia donde no hay piezas (un cortocircuito en un cable lejano) también tiene su flecha roja, que dice «1 problema a la derecha» y lleva hasta él. Un clic viaja a la pieza más cercana en esa dirección, así que las flechas recorren el circuito de grupo en grupo. Solo reciben clics: un arrastre que llega al borde sigue desplazando la vista como siempre. Mientras colocas una pieza, pegas o dibujas un cable de clic en clic, las flechas no toman el puntero: la pieza o el cable lo siguen hasta el borde y acercarse ahí desplaza la vista. Al pasar el puntero, solo se aviva la flecha que tocas. Si una flecha cae bajo el mapa, se corre por el borde para no taparse.
- **Ver ▸ Mostrar ▸ «Minimapa»** (activo al principio, sin tecla pero se le puede dar una en Atajos de teclado; se encuentra también en «Acciones», Ctrl+K, con «mapa» o «flechas») apaga y enciende el mapa y las flechas juntos. El «–» solo contrae el mapa.
- **En cada panel**: en una vista dividida, cada panel tiene su propio mapa y sus propias flechas; con la 0.10 también las tienen las pestañas de las máquinas de estado, para que el ítem de Ver nunca quede sin efecto en una pestaña. En una máquina de estado el salto de un clic en el mapa o en una flecha es inmediato, sin el viaje suave, y el mapa no se cambia de esquina por el panel «Presentar».
- **Modo presentación** los mantiene; si el panel «Presentar» de la IA está en la esquina del mapa, el mapa se pone en la otra esquina del mismo lado (de abajo a la derecha pasa a abajo a la izquierda; de arriba, a la otra de arriba) mientras dure.
- **No salen en las capturas**: ni el mapa, ni su botón, ni las flechas aparecen en las imágenes que da la captura de la ventana, ni en las que mira la IA. La lupa se pinta por encima del mapa sin agrandarlo.

## Lupa

Para ver de cerca un trocito del circuito sin cambiar el zoom, como la lupa de accesibilidad del sistema.

- **Ponerla y quitarla con una tecla**: al pulsar la tecla que está bajo Esc, a la izquierda del 1, sin ninguna otra
  (es la ` en un teclado inglés y la º en uno español; en otros teclados VSim también reconoce la ² y la §; si la tuya
  no responde, cámbiala en «Atajos de teclado») aparece un
  círculo alrededor del puntero que muestra cuatro veces más grande (o 2× u 8×, según el ▾ de su botón) solo lo que hay
  ahí; el resto del lienzo queda igual. Al pulsarla otra vez se va. Es una tecla para usar con una sola mano y que no
  choca con ningún atajo. Cada pulsación cuenta una vez: si la mantienes apretada, su repetición no la pone y la quita
  ni repite el aviso de «Mostrar los atajos que se usan». Solo actúa con el foco en el lienzo: en un campo de texto,
  el inspector o la barra de búsqueda la tecla escribe como siempre, y mientras un Teclado o una Terminal tiene el
  teclado (se escribe en él) tampoco actúa: la tecla va a la pieza. La tecla se cambia en Preferencias ▸ «Atajos de
  teclado» («Lupa»), por otra tecla suelta o con Ctrl, Alt o Mayús.
- **En el menú**: Ver ▸ «Lupa», justo antes de «Mirar adentro», es la misma: la pone y la quita, y su marca dice si
  está puesta (también cuando la pusiste con la tecla). En «Acciones» (Ctrl+K) se encuentra como «Lupa», con su
  tecla. Es de cada pestaña (cada una la pone y la quita por separado) y no se guarda: VSim abre siempre con la lupa apagada.
- **Botón de la barra**: justo después del ojo de «Mirar adentro» hay un botón con la lupa (un trocito que se abre en
  uno grande): su parte principal es «Lupa», la misma de la tecla y del menú, y su ▾ («Aumento de la lupa») elige 2×,
  4× u 8×. Su ayuda dice «Lupa: agranda el trocito bajo el puntero (Tecla bajo Esc)», con la tecla que tengas puesta; esa tecla se nombra por su lugar, porque lo que tiene impreso cambia con el teclado. El aumento
  elegido se guarda y vale en todas las ventanas y pestañas (4× al principio); elegirlo no pone ni quita la lupa.
- **Es el circuito de verdad**, no una foto: sigue al puntero y a la simulación en vivo, con la cuadrícula, lo
  seleccionado y lo que estés haciendo (un cable a medias, una pieza por colocar). El punto bajo el puntero es el mismo
  dentro y fuera de la lupa, así un clic cae donde lo ves. Agranda también más allá del zoom máximo: a 400 % y con 4× se ve como a 1600 %
  (hasta 3200 % con 8×). Si la pones con el puntero ya sobre el lienzo, aparece de inmediato, sin moverlo antes.
- **Cómo se ve**: por defecto un círculo de 100 píxeles de radio con un borde en el color de acento del tema, una cruz
  tenue en el centro y el aumento («4×») bajo su borde, a la derecha; con el tema claro y el oscuro. Preferencias ▸
  Accesibilidad ▸ «Lupa» cambia su **Forma** (Redonda o Rectangular: un rectángulo apaisado de esquinas redondeadas, una
  vez y media el radio de ancho a cada lado del centro y un radio de alto) y su **Tamaño** (Chica, Mediana o Grande:
  radio de 70, 100 o 140 píxeles). Cambian al instante en todas las pestañas abiertas, también con la lupa puesta, y se
  guardan; el aumento no está ahí: sigue solo en el ▾ del botón. Sale solo en el panel bajo el
  puntero (con la [vista dividida](#dividir-la-vista), en uno a la vez) y se esconde cuando el puntero sale del lienzo;
  funciona igual en el [modo presentación](#modo-presentación).
- **Solo para mirar**: no cambia la herramienta, el cursor, la selección ni el circuito, no lo marca como modificado ni
  deja pasos de deshacer, y nunca sale al exportar el circuito como imagen o PDF ni al imprimir. Sí sale en lo que ves
  de la ventana: «Copiar captura» y «Exportar imagen de la ventana» la incluyen si está puesta y el puntero está sobre
  el lienzo, igual que cualquier otra cosa que se vea ahí.
- No es [Mirar adentro](pestanas-y-componentes.md#mirar-adentro-ver-el-interior-sin-entrar), que muestra el interior de
  un componente propio, ni la herramienta Zoom, que cambia el zoom del panel.

## Frase del gesto

- Mientras haces algo con el mouse, la barra de estado dice qué hace el próximo clic y qué teclas sirven en ese momento, solo las que de verdad actúan ahí. Está a la izquierda, después de los avisos y antes de los problemas (⚠), que siguen siempre visibles; si la barra es corta, la frase se corta primero y el tooltip la muestra entera.
- **Dibujando un cable** (continuo): «clic: esquina · clic en un pin o un cable: termina · doble clic: termina aquí · Espacio: cambia el codo · Retroceso: quita la última esquina · Esc: cancela». En «Por trozos», mientras arrastras la «L»: «suelta para terminar · Espacio: cambia el codo · Esc: cancela» (ahí Retroceso no hace nada, y no se dice).
- **Moviendo**: aparece con el primer arrastre, no al apretar: «suelta para dejarlas», lo que hace la tecla de invertir («Mayús: los cables no siguen», o «los cables siguen» si el modo está desactivado; con «Ninguna» esa parte no se dice), «Ctrl al soltar: copia», «Esc: cancela» y, si lo que arrastras es un solo cable, la tecla que lo desliza hacia el lado («Alt: desliza el cable», o Mayús si la tecla de invertir es Alt). La tecla de invertir es la de Preferencias ▸ «Tecla para invertir al arrastrar»: si la cambias, la frase dice la nueva.
- **Pegando** («clic o Enter: lo deja · Esc: cancela»; un componente propio arrastrado desde la paleta dice «Colocando …») y **Colocando** un componente de la paleta («clic: coloca · Mayús+clic: sigue colocando · tus teclas de Girar (por defecto R / Mayús+R): gira · Esc: cancela», con el nombre de la pieza).
- Termina el gesto (al soltar, con Esc, al elegir otra herramienta, al cambiar de pestaña o cuando la IA empieza una tarea) y la frase se va; también se va si el lienzo pierde el foco (otra ventana, un diálogo) y vuelve cuando lo recupera. Sin gesto no dice nada, tampoco al pasar sobre un pin o una pieza. Con vistas divididas habla la vista activa. El modo presentación no tiene barra de estado.

## Cuadrícula

- Ver ▸ Cuadrícula y guías ▸ «Cuadrícula ▸» elige qué se dibuja detrás del circuito: «Puntos» (los de siempre, la opción por defecto), «Líneas» (papel cuadriculado: una línea fina cada 2 unidades y una un poco más marcada cada 10) o «Nada». La elección vale para todas las ventanas y vistas, cambia al instante y se recuerda al reiniciar. «Cambiar el estilo de la cuadrícula», en el mismo submenú, pasa de Puntos a Líneas, a Nada y de vuelta a Puntos; no trae atajo, pero se le puede dar uno en Preferencias ▸ «Atajos de teclado».
- Ver ▸ Cuadrícula y guías ▸ «Cuadrícula ▸ Separación ▸» elige cada cuántas unidades va una línea: 2 (la opción por defecto), 4, 5 o 10. Cada quinta línea es la más marcada (cada 10 unidades con 2, cada 20 con 4, cada 25 con 5 y cada 50 con 10). La misma separación es la que usa «Ajustar a ▸ Líneas de la cuadrícula», aunque la cuadrícula se vea como puntos o no se vea. Vale para todas las ventanas y vistas y se recuerda al reiniciar; no se guarda en el circuito. Los pines y los cables siguen en la cuadrícula de una unidad, como siempre, y los puntos no cambian.
- Al alejar, las líneas se ralean como los puntos: cuando las finas quedarían a menos de unos 6 px solo se dibujan las más marcadas, y si también esas quedan muy juntas no se dibuja ninguna.
- Las líneas tienen su propio color en cada esquema («Líneas de la cuadrícula» en el editor de esquemas, muy suave sobre el fondo); la de cada 10 usa ese color con el doble de opacidad. Un esquema propio guardado antes de esta opción toma el color de sus puntos, más suave.
- La cuadrícula es solo del editor: las imágenes exportadas (PNG, SVG) y el PDF salen iguales con puntos, líneas o nada.

## Ajustar

- «Ajustar» (el botón del imán en la barra, justo después de las herramientas; también Ver ▸ Cuadrícula y guías ▸ «Ajustar» y Ctrl+Mayús+M, ⌘+Mayús+M en macOS) hace que lo que mueves salte a alinearse cuando queda cerca: viene prendido. Apagado, todo se mueve como antes, solo por la cuadrícula. Vale para todas las ventanas y se recuerda al reiniciar.
- Ver ▸ Cuadrícula y guías ▸ «Ajustar a ▸» elige a qué se ajusta: «Piezas» (prendido), «Guías» (prendido) y «Líneas de la cuadrícula» (apagado). Se puede cambiar aunque «Ajustar» esté apagado, y lo elegido se recuerda. Si no hay nada elegido, el botón lo dice: «Ajustar: nada elegido». Ninguno de los tres trae atajo, pero se les puede dar uno en Preferencias ▸ «Atajos de teclado».
- **Piezas**: el borde izquierdo, el centro o el borde derecho de lo que mueves (y arriba, centro, abajo) se alinea con cualquiera de esas líneas de los componentes y marcos que se ven en pantalla. Cada eje se ajusta por su cuenta. Solo cuentan los componentes y marcos: los cables, textos y etiquetas que van en la selección se mueven con ella sin decidir nada; una selección de solo textos no se ajusta.
- **Guías**: las guías del circuito atraen igual que las piezas y, a la misma distancia, ganan. Si solo mueves cables, se ajustan los extremos de los cables a las guías (y a las líneas de la cuadrícula, si están elegidas). Con Ver ▸ Cuadrícula y guías ▸ «Mostrar guías» apagado, las guías no atraen.
- **Líneas de la cuadrícula**: el borde izquierdo y el de arriba de lo que mueves (o los extremos de los cables) caen siempre en la línea más cercana, con la separación elegida en «Cuadrícula ▸ Separación ▸» y a cualquier zoom, se vea la cuadrícula como puntos, líneas o nada. Solo actúan en un eje donde no hay una pieza o guía cerca, para no tapar la alineación.
- El imán alcanza unos 12 px en la pantalla y nunca menos de una unidad: al 25 % se ajusta desde 6 unidades, al 50 % desde 3 y desde el 100 % desde una. Las mitades de unidad no cuentan: lo que mueves sigue siempre en la cuadrícula.
- Mientras arrastras aparece una línea magenta fina, con una marquita en cada punta, por cada alineación que se cumple (como mucho tres por eje): va de lo que mueves a la pieza más lejana alineada, una unidad más allá de cada lado. Una columna de muchas entradas alineadas muestra una sola línea larga.
- Se ajusta al arrastrar con Selección (mover, copiar con Ctrl —la copia se alinea también con el original—, mover un marco por su título o un bloque bloqueado), al deslizar un tramo de cable de lado (solo guías y líneas de la cuadrícula, siempre de lado), al pegar (mientras sigue al puntero; un pegado de solo cables no se ajusta), al colocar un componente (también al girarlo con R) y al soltar algo de la paleta o de otra ventana. Las paredes de un marco bloqueado siguen mandando. Las flechas del teclado, X/Y en Propiedades y cambiar el tamaño de un marco no se ajustan.
- **Cables y marcos nuevos**: al dibujar un cable (desde un pin o un cable), cada esquina y su punta caen en la guía más cercana a la distancia del imán, o en una línea de la cuadrícula si están elegidas; al dibujar un marco, lo mismo con sus dos esquinas. Las piezas no atraen estos puntos. Un punto que ya está sobre un pin, la punta de un cable o el medio de un cable nunca se mueve: la conexión manda, así que un cable que empieza en un pin sigue empezando ahí aunque haya una guía al lado.
- La guía a la que se ajustó lo que arrastras (una pieza, un pegado, un componente por colocar, la punta de un cable o el borde de un marco nuevo) se dibuja más marcada, continua en vez de discontinua, mientras dura el arrastre. En un marco nuevo solo se marca si el marco, con su tamaño mínimo, de verdad llega a ella.
- Cambiar «Ajustar», lo elegido en «Ajustar a», el zoom o las guías en medio de un arrastre lo recalcula al instante, y soltar justo después deja lo que se ve. Si el imán devuelve lo arrastrado a donde estaba, no se mueve nada y tampoco cuenta como clic: la selección queda igual y un interruptor no cambia.
- **Contactos nuevos**: mientras arrastras con Selección (mover, copiar con Ctrl, un marco por su título, deslizar un tramo), pegas, colocas un componente o traes de vuelta algo que sacaste del lienzo, un punto rojo con borde del color del fondo marca cada lugar donde un pin o la punta de un cable quedaría tocando un cable, un pin o la punta de un cable de otra red, es decir, donde el movimiento uniría dos redes que hoy están separadas. Sale con el imán prendido o apagado y sigan o no los cables (si siguen, se suman los contactos de los tramos que se estiran o se agregan). Una copia con Ctrl también avisa si toca a su original. Al lado de cada punto se lee, sin acercar el puntero, el nombre del pin que llega ahí y, si toca un pin con nombre de otra pieza, «→» y el nombre de ese pin (por ejemplo «Cin → S»); si solo llega un cable a un pin, «→ S». Para no llenar el lienzo, solo los 4 puntos más cercanos al puntero llevan nombre, y un pin sin nombre deja solo el punto. El punto mide lo mismo con cualquier zoom, cambia de color al cambiar de esquema y se dibuja bajo las líneas de alineación, así ninguna lo tapa. Al soltar no pasa nada nuevo: se hace el mismo movimiento de siempre, en un paso.
- Las líneas de alineación y los puntos de contacto son solo del editor: no salen en las imágenes exportadas (PNG, SVG) ni en el PDF.

## Lienzo vacío

Cuando el circuito no tiene nada (ni piezas, ni cables, ni textos, ni notas, ni marcos), el lienzo muestra al centro, en gris suave, «Arrastra una pieza desde la paleta para empezar», «o abre un ejemplo en Archivo ▸ Ejemplos» y «Doble clic: insertar un componente · Ctrl+K: ejecutar cualquier acción», que nombra la [paleta de comandos](edicion.md#paleta-de-comandos) con el atajo que tenga «Buscar una acción…» en ese momento (si le quitas el atajo, la línea termina en «Ayuda ▸ Buscar una acción…»). Si el panel es muy chico para el texto entero, no muestra nada. Desaparece apenas pones cualquier cosa y vuelve si borras todo. Es solo una ayuda de la pantalla: no es parte del circuito, así que no sale en PNG, SVG, PDF ni al imprimir, no se selecciona y no estorba los clics ni al soltar piezas. Tiene tamaño fijo en pantalla (no cambia con el zoom), usa el color de texto atenuado del tema (se lee en claro y en oscuro) y se centra en lo que se ve de cada panel cuando divides la vista.

## Reglas y guías

- Arriba y a la izquierda del lienzo hay dos reglas finas (sin números: solo marcas que siguen el zoom y el desplazamiento). Al pasar el mouse por una regla el cursor cambia a una línea con dos flechas y aparece «Arrastra para crear una guía».
- Arrastrando desde la regla de arriba sale una **guía horizontal**; desde la de la izquierda, una **vertical**: una línea cian discontinua que cruza todo el lienzo y cae en la cuadrícula. Al soltar sobre el lienzo queda la guía y la barra de estado dice «Guía agregada»; soltar de vuelta sobre la regla, sobre la otra regla o fuera del lienzo, o apretar Esc, no crea nada.
- Cada guía tiene un triángulo en la regla que cruza. Para moverla se arrastra su línea con la herramienta de selección (a menos de 3 px y sin Shift ni Ctrl, que siguen siendo de la selección; si hay algo del circuito debajo —una pieza, un cable, un pin que empezaría un cable o el borde de un marco—, eso gana) o su triángulo; el cursor cambia a una flecha doble encima de ella. Arrastrarla de vuelta a su regla la quita («Guía quitada»); soltarla sobre otra guía las junta en una.
- Sin arrastrar: clic derecho en el lienzo vacío da «Agregar guía horizontal aquí» y «Agregar guía vertical aquí»; clic derecho sobre una guía, «Quitar guía» (con las guías escondidas, el menú no las ofrece). En Ver ▸ Cuadrícula y guías están «Mostrar guías», «Agregar guía horizontal» y «Agregar guía vertical» (donde está el puntero si está sobre el lienzo, si no en el centro) y «Borrar guías» (desactivado si no hay guías, y en un solo paso de deshacer); agregar una guía con las guías escondidas vuelve a mostrarlas. Ninguno trae atajo; se les puede dar uno en Preferencias ▸ «Atajos de teclado». Un clic en el cuadrado donde se juntan las reglas abre un menú con esas mismas opciones (las guías nuevas van al centro del lienzo).
- Las guías son del circuito: se guardan en el archivo, se ven en todas las vistas del circuito (Ventana ▸ «Nueva vista de «X»») y cada cambio se deshace con Ctrl+Z en un paso. Si una guía cambia en otra vista (o con deshacer) mientras se arrastra, el arrastre se cancela.
- Ver ▸ Cuadrícula y guías ▸ «Mostrar guías» (encendido por defecto, vale para todas las ventanas y se recuerda) esconde las reglas y las guías; el lienzo vuelve a llegar hasta el borde y las guías siguen guardadas en el circuito.
- Las reglas y las guías son solo del editor: las imágenes exportadas (PNG, SVG) y el PDF salen iguales con o sin guías.

## Menús

- La barra tiene ocho menús: Archivo, Editar, Ver, Herramientas, Simulación, Lógica, Ventana y Ayuda (desde la 0.9).
- **Ver** es corto, con submenús: Paneles ▸ (Árbol del circuito Alt+1, Paleta Alt+2, Propiedades Alt+3, Problemas
  Alt+4, Notas Alt+5, Mapa de memoria Alt+6 y, tras una línea, Formas de onda), Zoom ▸ (Acercar, Alejar, Zoom 100 %,
  Ver todo el circuito, Zoom a la selección y, tras una línea, Escribir el zoom… y Centrar circuito), Cuadrícula y
  guías ▸ (Cuadrícula ▸, Ajustar, Ajustar a ▸ y, tras una línea, Mostrar guías, Agregar guía horizontal, Agregar guía
  vertical y Borrar guías), Mostrar ▸ (Valores de los buses, Resaltar la red al pasar, Hojas de impresión); luego
  Lupa y Mirar adentro; al final Modo presentación (pantalla completa) (F11) y Presentar ▸ (Presentar lo que hace la
  IA, Ritmo de Presentar y, tras una línea, Mostrar los atajos al usarlos).
- En Ver ▸ Paneles los siete ítems son casillas: la marca dice qué panel o sección está a la vista y la sigue sin
  importar cómo se abrió o cerró (la tecla, la tira del panel derecho, su ✕ o el ítem).
- **Herramientas** tiene las herramientas del editor: Selección, Marco, Nota adhesiva, Texto, Mover vista y Zoom (Z).
  Son botones de radio: el punto marca la herramienta activa, la elijas desde el menú, la barra, una tecla o Esc (útil
  en el modo presentación, sin la barra).
- **Editar** junta cada grupo: Deshacer y Rehacer; Configurar…, Etiqueta…, «Rotar y espejar ▸» y Borrar; Cortar, Copiar,
  Pegar, Duplicar y Copiar captura; Seleccionar todo; los de buscar; los de problemas; Enmarcar selección; los de
  componentes propios y los de cables. El clic derecho sobre un componente sigue el mismo orden (Configurar…,
  Etiqueta…; «Rotar y espejar ▸», Borrar; Cortar, Copiar, Duplicar; el submenú tiene Rotar ↻, Rotar ↺, Espejar ↔ y
  Espejar ↕).
- **Lógica**, después de Simulación: Tabla de verdad…, Circuito desde tabla de verdad…, Circuito desde expresiones… y
  Practicar Karnaugh….
- «Siguiente problema» (F8) y «Problema anterior» (Mayús+F8) están en Editar, después de «Buscar anterior»; «IA
  (MCP)…» está al final de Ventana.
- Los atajos son los mismos de antes, también los que hayas asignado tú en Atajos de teclado, que muestra cada acción
  bajo su menú nuevo (igual que «Buscar una acción…», Ctrl+K).
- Las teclas del lienzo también se ven en los menús, a la derecha del ítem como las demás: Borrar (Supr), Rotar ↻ (R),
  Rotar ↺ (Mayús+R), Espejar ↔ (M), Espejar ↕ (Mayús+M), Etiqueta… (F2), Siguiente problema (F8), Problema anterior (Mayús+F8), Ver todo el circuito
  (Mayús+1), Zoom a la selección (Mayús+2) y Herramientas ▸ Zoom (Z). Si cambias una en Atajos de teclado, el menú y la
  ayuda del ítem muestran la nueva. Siguen siendo teclas del lienzo: actúan con el foco en el circuito y no al escribir
  en un campo de texto, y una pulsación hace la acción una sola vez.
- Un ítem apagado dice por qué en su ayuda (al pasar el mouse) y en «Buscar una acción…»: por ejemplo «Borrar la
  selección (Supr) — Selecciona algo primero». Lo dicen Borrar, Rotar, Configurar…, Etiqueta…, Cortar, Copiar,
  Duplicar, Siguiente y Anterior problema, Zoom a la selección, Crear componente desde selección…, Actualizar
  componente…, Quitar división y Siguiente panel.
- Lo que no haría nada está apagado: Pegar mientras el portapapeles no tiene nada copiado de un circuito («No hay nada
  copiado del circuito»; se vuelve a mirar al copiar o cortar, al abrir Editar o el clic derecho y al volver al
  lienzo), Ventana ▸ «Mover el grupo a una ventana nueva» con un solo circuito en la ventana y Lógica ▸ «Tabla de
  verdad…» en un circuito secuencial (se mira al abrir Lógica).
- Los avisos de Tabla de verdad, Formas de onda y Exportar a PDF llevan ese título, no «Mensaje».

## Íconos, barra de herramientas y cursores

- Íconos nuevos en menús, barra de herramientas y menú contextual (se adaptan al tema oscuro); la barra muestra solo íconos y el nombre aparece al pasar el mouse. La ventana tiene ícono propio. El tooltip de cada botón termina con su atajo actual, por ejemplo «Deshacer agregar (Ctrl+Z)», y cambia si se cambia el atajo. «Avanzar 10 t» (antes «Paso») avanza la simulación 10 unidades de tiempo; el selector de velocidad tiene un ícono y dice «Velocidad ×10» (×1 = 1 unidad de tiempo por milisegundo); va de ×0,1 a ×1000 y «Máxima» (×1000 desde 2026-11-05). En la barra de estado, «t = …» es el tiempo de simulación y un clic en «▶ corriendo» o «⏸ en pausa» pausa o inicia. «Retardo», «Tiempo en alto», «Tiempo en bajo» e «Intervalo de muestreo» dicen «(t)»: se miden en unidades de tiempo de simulación.
- El ícono de una pieza (en la paleta, la inserción rápida, el árbol del circuito y Propiedades) es su mismo dibujo del lienzo, en chico. Las piezas de la Game Boy, la CPU 6502, la CPU RISC-V y el Control de juego, que así no se reconocerían, tienen un dibujo propio: un chip con «DMG» (DMG-CPU), con «SM83» (Núcleo) o con «6502», con «RV 32», con una figura en una pantalla (Video), con un engranaje (Sistema) o con un parlante (Sonido), un cartucho y un control. Todos usan los colores del esquema.
- El cursor dice qué hará un clic: flecha sobre el lienzo vacío o algo sin seleccionar, cruz sobre un pin o un cable (empieza un cable), mientras dibujas un cable y al colocar un componente, mover sobre lo seleccionado y al arrastrarlo, mano sobre el cuerpo de un interruptor o de un pin de entrada, mover mientras se desplaza la vista (Espacio, botón del medio o «Mover vista»), una lupa con «+» o «−» con la herramienta Zoom.
- Con la herramienta «Mover vista» activa, Esc vuelve a la flecha de Selección (como con Zoom).

## Panel derecho

- El panel derecho tiene cuatro secciones: Propiedades, Problemas, Notas y Mapa de memoria. Sus íconos están en una
  tira fija al borde derecho de la ventana, que queda aunque el panel se cierre (con sus insignias: los problemas en
  rojo o ámbar, ver [Insignia de problemas](simulacion-y-paso-a-paso.md#insignia-de-problemas), y la cuenta de notas
  en gris). Un clic en otro ícono cambia de sección; un clic en el ícono de la sección abierta, la ✕ del encabezado o
  un doble clic en el divisor cierran el panel, y el botón de abajo de la tira lo abre o lo cierra. Al reabrirlo
  vuelve con la misma sección y el mismo ancho (el último al que arrastraste el divisor; si la ventana es angosta, el
  lienzo conserva su lugar y el panel se angosta solo mientras no cabe). Es uno por ventana: todas sus pestañas lo
  muestran igual. Abierto o cerrado, su sección y su ancho se recuerdan al continuar donde quedaste (ver
  [Sesión y recuperación](#sesión-y-recuperación)).
- Sus cuatro secciones tienen tecla: Alt+3 «Propiedades», Alt+4 «Problemas», Alt+5 «Notas» y Alt+6 «Mapa de memoria»
  (también Ver ▸ Paneles, justo después de «Árbol del circuito» y «Paleta»; se pueden cambiar en Atajos de teclado, y el
  globo de cada ícono de la tira dice la tecla: «Propiedades · Alt+3»). Con el panel cerrado, la tecla lo abre en esa
  sección y le da el foco; si esa sección ya está abierta, cierra el panel y el foco vuelve al lienzo; si hay otra
  abierta, cambia a esta.

## Modo presentación

- Ver ▸ «Modo presentación (pantalla completa)» (F11) o el botón de cuatro esquinas al final de la barra de
  herramientas (a la derecha de «Presentar lo que hace la IA») ponen la ventana en toda la pantalla del monitor donde está, sin la barra de título del sistema, y
  esconden las barras detrás de los bordes de la pantalla para que se vea solo el circuito, por ejemplo al proyectarlo
  en una clase. El circuito se dibuja igual que en la ventana (con sus valores, brillos y selección) y, al entrar y
  al salir, cada panel de la vista queda centrado en el mismo punto del circuito y con el mismo zoom (si haces zoom o
  mueves la vista justo después, VSim respeta lo que hiciste).
- Al entrar, un aviso arriba dice durante 2 segundos «Modo presentación · Esc o F11 para salir · lleva el puntero a
  un borde para ver sus barras».
- Cada borde guarda sus barras: arriba, el menú, las pestañas y la barra de herramientas; a la izquierda, el árbol del
  circuito y la paleta (con el ancho que tenían); a la derecha, el panel derecho con su tira de íconos. Una barra
  aparece solo si el puntero se queda 1 segundo en su borde (mientras tanto crece una línea de color en el borde), así
  no se abre al pasar de largo, por ejemplo hacia un segundo monitor, ni al arrastrar algo hasta el borde. Entra
  deslizándose por encima del circuito, sin moverlo, y se esconde 0,4 segundos después de que el puntero sale de ella,
  nunca mientras uno de sus menús está abierto o estás escribiendo en uno de sus campos de texto (la búsqueda de la
  paleta o del árbol, un campo de Propiedades); el foco en un árbol, una lista o un encabezado no la mantiene abierta.
  Al entrar, el teclado pasa al circuito. Si después una tecla le da el foco (Alt+2 para la paleta, Alt+3 para
  Propiedades) o abre uno de sus menús (Alt y la letra del menú), aparece de inmediato. La barra de estado no se
  muestra en este modo.
- Si el circuito tiene alguna sonda, el borde de abajo guarda las formas de onda, aunque su panel estuviera cerrado:
  al entrar se esconden de inmediato y suben desde abajo por encima del circuito, a todo el ancho, como las otras
  barras. Su ✕ solo las baja (las sondas siguen y el borde sigue funcionando). En el modo, su barra de
  herramientas muestra un pin («Fijar las formas de onda»; inclinado y gris, o derecho y rojo cuando está apretado):
  apretado, el panel queda abajo fijo y el circuito se acorta para dejarle espacio; soltándolo, el panel vuelve a esconderse cuando el puntero sale de él. VSim recuerda el pin para la
  próxima vez. Abrir el panel en el modo (Ver ▸ Paneles ▸ Formas de onda, su botón de la barra de herramientas, «Ver en formas
  de onda» o un clic en la marca de una sonda) lo muestra un momento desde abajo, o fijo si el pin está apretado;
  cerrarlo con el ítem o el botón lo esconde detrás del borde aunque esté fijado (el pin se sigue recordando). Sin sondas ni el panel abierto, el borde de abajo no hace nada.
- Tampoco se ven las marcas para editar: las reglas de las guías (y su esquina), los «⋮» para dividir la vista y el
  borde que marca el panel activo en una vista dividida. Las guías ya puestas siguen a la vista (según Ver ▸ Cuadrícula y guías ▸ «Mostrar guías») y
  las divisiones que ya tiene la vista se quedan.
- Para salir: F11, Esc, Ver ▸ «Modo presentación (pantalla completa)» (marcado con ✓ mientras está activo) o el botón
  de la barra de herramientas, que queda apretado y cuyo globo dice «Salir del modo presentación (F11 o Esc)». Esc
  sale solo cuando nada más lo usa: antes cierra un menú abierto o la lista de la velocidad, termina la herramienta en
  uso (colocar una pieza, un cable a medias), cierra la barra de búsqueda o la vista de «Mirar adentro», y no borra la
  selección. Con un Terminal o un Teclado capturando el
  teclado, Esc sale del modo y termina la captura, como siempre; F11 va a la pieza si tiene «Flechas como
  secuencias» (que envía las teclas F), y si no, sale del modo.
- Al salir, todo vuelve como estaba: la ventana a su lugar y su tamaño (o maximizada; en GNOME con XWayland a veces
  no vuelve a quedar maximizada, y hay que maximizarla a mano), las barras, los anchos de la
  paleta y del panel derecho y las formas de onda abiertas o cerradas, con la altura que tenían antes de entrar. Es por ventana (cada una en su monitor) y no se recuerda al reiniciar VSim. La ventanita
  de «Presentar» de la IA (ver [Presentar](ia-mcp.md#presentar)) sigue a la vista. El atajo F11 se cambia en
  [Atajos de teclado](#atajos-de-teclado).
- Mientras una ventana está en el modo presentación, la interfaz crece a 150 % (o al tamaño elegido en Preferencias ▸
  Aspecto ▸ «En modo presentación»; nunca se achica) y al salir vuelve a su tamaño; ver
  [Tamaño y letra de la interfaz](#tamaño-y-letra-de-la-interfaz).

## Mostrar los atajos al usarlos

- Ver ▸ Presentar ▸ «Mostrar los atajos al usarlos» (apagado de entrada; se recuerda al reiniciar y vale para todas las
  ventanas). Funciona igual dentro y fuera del [modo presentación](#modo-presentación): sirve para que en una clase o
  un video se vea qué atajo tiene lo que se va haciendo.
- Cada acción que haces con su atajo, con un ítem de menú o con un botón de la barra de herramientas muestra, abajo en
  el centro del circuito, una etiqueta como «Ctrl+Z · Deshacer». Si la acción no tiene atajo, solo su nombre. Dura
  1,5 segundos (aparece y se va suavemente), con hasta tres apiladas, la más nueva abajo. Es grande a propósito (casi el doble que el texto de la interfaz, para un proyector o un video), con cada tecla en su casilla y el nombre de la acción al lado.
- El atajo que se muestra es el que tienes ahora (los cambios de [Atajos de teclado](#atajos-de-teclado) se ven al
  instante), con los nombres de las teclas en tu idioma (en macOS, ⌃ ⌥ ⇧ ⌘ y la tecla: «⌘Z»).
- No muestra nada de lo que escribes en un campo de texto, ni de lo que va a un Terminal o un Teclado que tiene el
  teclado, ni los clics del ratón sobre el circuito. Con una tecla mantenida apretada no repite la misma etiqueta.
  Tampoco la muestran, por ahora, los ítems de las listas que cambian solas: Archivo ▸ Recientes, Archivo ▸ Ejemplos y
  la lista de ventanas abiertas de Ventana.

## Hoja de atajos

- «?» oscurece toda la pestaña, paneles de los lados incluidos (no los menús; el circuito se sigue viendo detrás, más oscuro) y muestra encima
  una tarjeta centrada, de hasta unos 900 px de ancho, con una selección de unos 30 atajos en seis grupos, cada tecla
  dibujada en su casilla («Ctrl» + «Mayús» + «Z») y con letra un poco más chica que la de la interfaz: Archivo (Nuevo, Abrir, Guardar, Guardar como, Copiar captura),
  Editar (Deshacer, Rehacer, Copiar, Cortar, Pegar, Duplicar, Seleccionar todo, Borrar, Rotar, Etiqueta, Ordenar
  circuito, Enmarcar selección, Insertar componente, Siguiente problema, Buscar), Ver (Zoom, Ver todo el circuito, Zoom a la
  selección, Modo presentación y Formas de onda si le diste una tecla), Ventana (Nueva pestaña vacía y Reabrir pestaña cerrada), Simulación (Iniciar o pausar, Avanzar N t, Avanzar al próximo evento, Reiniciar) y Ayuda (Buscar una acción y la propia «?»). Archivo y Editar van a la izquierda y los grupos cortos (Ver, Ventana, Simulación, Ayuda) a la
  derecha. Si la tarjeta no cabe
  (una pantalla de 1366×768, la letra al 125 %), los grupos se desplazan dentro de ella con la rueda y el pie queda a
  la vista. Otra vez «?», Esc o un clic en cualquier parte del circuito oscurecido la cierran, sin hacer nada más (Esc
  la cierra antes que cualquier otra cosa; en el [modo presentación](#modo-presentación) cierra solo la hoja, sin salir
  del modo). Cualquier otra tecla cierra la hoja y hace lo suyo de siempre, así ves el resultado: Supr borra, una
  flecha mueve, Espacio cambia el codo del cable en curso, Ctrl+Z deshace; Ctrl, Mayús o Alt solas no la cierran.
  Mantener «?» apretada no la hace parpadear: abre o cierra una sola vez hasta que sueltas la tecla.
  También se abre y se cierra con Ayuda ▸ «Atajos de teclado», que muestra «?» como su tecla, y aparece en la
  [paleta de comandos](edicion.md#paleta-de-comandos).
- «?» es el carácter escrito, así que es la misma tecla con el teclado español (Mayús+') y con el de EE. UU.
  (Mayús+/), igual en Windows, Linux y macOS. Mientras escribes en un campo de texto (las propiedades, la búsqueda de
  la paleta, la barra Buscar) o un Terminal o un Teclado tiene el teclado, «?» se escribe. Es una tecla fija, como Esc:
  no se cambia en [Atajos de teclado](#atajos-de-teclado).
- Las teclas son las que tienes ahora, con los nombres en tu idioma: si cambias un atajo, la hoja muestra el nuevo al
  instante, y un atajo que dejaste sin tecla sale de la hoja.
- Abajo en la tarjeta, mientras haces un gesto (dibujar un cable, mover piezas, pegar, colocar un componente), una
  franja repite la [frase del gesto](#frase-del-gesto): qué hace el próximo clic y qué teclas sirven ahora. Sin gesto en curso no aparece.
  El circuito conserva el teclado mientras la hoja está abierta: esas teclas cierran la hoja y actúan.
- Al pie de la tarjeta, a la izquierda, el interruptor Sí/No «Mostrar los atajos al usarlos» es la misma opción de
  Ver ▸ Presentar ▸ «Mostrar los atajos al usarlos»: encenderlo aquí la marca en el menú y al revés, y cambiarlo no cierra la
  hoja. Mientras la hoja está abierta no aparecen las etiquetas de
  [Mostrar los atajos al usarlos](#mostrar-los-atajos-al-usarlos), para que no se tapen. Al medio dice «? o Esc
  cierra la hoja», y a la derecha el enlace «Ver y cambiar todos los atajos…» cierra la hoja y abre Preferencias en la
  pestaña «Atajos de teclado».
- Usa los colores del tema (claro u oscuro; en los dos el circuito queda más oscuro detrás) y aparece con un fundido
  breve, salvo con Preferencias ▸ [Animaciones](#animaciones) en «No». Al cerrarla, el teclado vuelve al circuito si
  lo tenía al abrirla.

## Primeros pasos

- Mientras duran, los Primeros pasos viven en el panel derecho, como una sección más con su propio ícono (una
  banderita, «Primeros pasos») en la tira junto a Propiedades, Problemas y Notas: nunca tapan el circuito ni cambian de
  forma. Al empezar, el panel se abre en esa sección (si estaba oculto, se muestra) y se ensancha para que quepan (unos
  340 píxeles, o lo que ya tenía si era más ancho); si arrastras el divisor mientras duran, se respeta. Puedes pasar a
  Propiedades u otra sección y volver con el ícono de los Primeros pasos. Al terminar («Saltar», «Empezar» en la última
  página o la × del encabezado del panel), el ícono se va y el panel vuelve a como estaba: la sección que mostraba, su
  ancho, y oculto si estaba oculto; el teclado vuelve al lienzo, como al cerrar el panel.
- Cuando salen solos (la primera vez que usas VSim) empiezan por una pequeña ventana de bienvenida al centro, un
  mensaje breve sin imagen: «Bienvenido a VSim» en letra grande y una línea que ofrece lo básico en 5 pasos cortos
  (unos 2 minutos). «Empezar ›» (el botón principal, Enter) cierra la ventana y abre el paso 1 en el panel derecho; desde
  ahí, terminarlos cuenta como vistos. «Más tarde» la cierra y la bienvenida vuelve sola en el inicio siguiente, sin
  límite; cerrar la ventana con su X o con Esc es lo mismo que «Más tarde». «No volver a mostrar» (a la izquierda) la
  cierra para siempre. Mientras la bienvenida sigue pendiente no salen las burbujas de novedades ni el consejo del día.
  Quien actualiza desde una versión anterior nunca la recibe sola.
- Cinco páginas cortas, cada una con una imagen de VSim, un título y un texto: poner las piezas, conectarlas con
  cables, simular, mirar cómo se comporta el circuito (la tabla de verdad) y seguir aprendiendo (Ejemplos, la paleta de
  comandos y volver a esta guía). Los atajos del texto son los que tienes ahora, no los de fábrica. Arriba, una barra
  de cinco círculos numerados unidos por una línea dice en qué paso vas, con el nombre corto de cada uno debajo (Piezas,
  Cables, Simula, Tabla, Sigue): los pasos ya vistos y el actual van rellenos con el color de acento (el actual con un
  anillo y el nombre en negrita) y los que faltan solo con el contorno; un clic en un círculo o en su nombre salta a
  ese paso. El encabezado del panel dice «Primeros pasos · 3 de 5» y cambia con la página. Debajo de la barra, la
  imagen al ancho del panel (un clic la muestra en grande sobre el editor, hasta su tamaño real y sin salirse de la
  ventana; otro clic o Esc la cierran), el título, el texto, «◎ Muéstrame dónde», «▸ Pruébalo con este circuito», y
  al final «Saltar» a la izquierda y «‹ Anterior» / «Siguiente ›» a la derecha («Empezar» en la última, que termina).
  Todo se ajusta al ancho del panel, y si la ventana es baja, el panel se desplaza hacia arriba y abajo. Con el
  teclado, mientras el foco está dentro de la página: → y ← cambian de página y Enter aprieta el botón que tiene el
  foco; Tab llega también a cada paso de la barra y a la imagen (con un contorno de foco), donde Enter o la barra
  espaciadora saltan a ese paso o la muestran en grande, y los lectores de pantalla los leen como botones; Esc no hace nada (en un panel terminaría la guía sin querer).
- «◎ Muéstrame dónde» hace parpadear tres veces un anillo naranja alrededor de lo que la página nombra (la Paleta,
  las piezas del lienzo, o el lienzo entero si está vacío, los cuatro botones de simulación, el menú Lógica o el menú
  Archivo) en la pestaña que muestra ahora la ventana; no mueve ni comprueba nada, y con «Animaciones» en «No» el
  anillo queda quieto el mismo rato en vez de parpadear. Si lo que nombra no se ve (la Paleta oculta, los botones que
  no caben en una ventana angosta, el modo presentación), el botón queda apagado, nunca escondido, y su globo explica
  por qué («La Paleta está oculta: Ver ▸ Paneles ▸ Paleta»).
- «▸ Pruébalo con este circuito» carga el circuito que la página muestra (la primera, uno vacío; la segunda, las piezas
  sin cables; las demás, el circuito ya conectado) con el nombre «Mi primer circuito», sin guardar, y hace parpadear
  las piezas cargadas con el anillo naranja (quieto con «Animaciones» en «No»). Usa una pestaña propia por ventana: en
  cada clic reemplaza el contenido de la que abrió antes, mientras siga abierta y no la hayas cambiado; si la cerraste
  o la tocaste, abre otra y esa es la que vuelve a usar, así tu trabajo nunca se pierde. En la primera página queda
  apagado (nunca escondido) si la pestaña que ves ya es un circuito vacío, y su globo lo explica. En la cuarta abre
  además Lógica ▸ Tabla de verdad… de esa pestaña. Los Primeros pasos siguen en el panel derecho de la pestaña nueva
  para que sigas leyendo mientras pruebas, también cuando reemplaza al circuito vacío sin tocar del primer inicio.
- Son de la ventana de VSim, no de una pestaña: hay como mucho unos por ventana, en la misma página aunque cambies de
  pestaña (pasan al panel derecho de la pestaña que ves), siguen aunque cierres la pestaña desde donde los abriste y
  terminan con la ventana. Crecen con el tamaño de la interfaz (también si lo cambias con ellos abiertos). En el
  [modo presentación](#modo-presentación) se esconden con el panel derecho tras el borde de la pantalla y vuelven al
  salir. Las imágenes son del tema claro u oscuro que usas y del idioma (español, o inglés en los demás).
- La bienvenida se abre sola una vez, a quien usa VSim por primera vez, antes que las burbujas de «Qué hay de nuevo» y
  que el consejo del día (que ese día ya no sale); espera a que termine de abrirse la ventana y a que salgas del
  [modo presentación](#modo-presentación) o termine la IA, como ellos. Si abres VSim por primera vez con un archivo
  (desde la línea de comandos o con el sistema), no estorba: sale en el inicio siguiente. Si cierras VSim antes de
  verla, vuelve a salir. Quien ya usaba VSim no la recibe sola: la burbuja de «Qué hay de nuevo» de la 0.10 apunta a
  Ayuda.
- Ayuda ▸ «Primeros pasos» (justo después de «Atajos de teclado»; también en la
  [paleta de comandos](edicion.md#paleta-de-comandos), con «tutorial», «empezar» o «guía») los abre cuando quieras en
  el panel derecho, en la primera página y sin bienvenida; si ya están, vuelve a mostrar su sección en la página donde
  ibas. Al empezar (con este menú o con «Empezar ›» de la bienvenida) los Primeros pasos te dejan un circuito nuevo,
  vacío y llamado «Mi primer circuito», delante para que trabajes en él: si la pestaña de delante ya es un circuito
  vacío sin título, usa esa (le pone el nombre, sin marcarla como modificada); si no, abre una pestaña nueva y no toca
  la tuya. Ese es el circuito que «Pruébalo» reutiliza mientras no lo cambies. Empezar desde este menú cuenta como
  verlos, igual que «Empezar ›»: la bienvenida ya no vuelve a salir sola, y si aún no había salido en este inicio,
  tampoco salen las burbujas encima.

## Qué hay de nuevo

- La primera vez que abres una versión nueva de VSim (a quien ya lo usaba; quien lo instala por primera vez ve antes
  los [Primeros pasos](#primeros-pasos), y las burbujas de esa versión no le salen), unas burbujas te
  muestran, una por una, lo nuevo de esa versión: la ventana se oscurece salvo lo que la burbuja apunta, que queda
  enmarcado en el color de la burbuja, y la flecha de la burbuja apunta a su centro. Cada versión trae las suyas (apuntan a un botón, a un menú o a una opción) y su texto
  se escribe sin suponer que ya conocías la versión anterior. Las mismas burbujas se vuelven a ver con Ayuda ▸
  «Qué hay de nuevo». La burbuja de la hoja de atajos
  («?») muestra siempre esa tecla, porque no se puede cambiar.
- Cada burbuja tiene su título, su texto (las teclas dibujadas como teclas, con los nombres en tu idioma y las que
  tienes ahora) y, cuando lo que apunta tiene atajo, una línea «Atajo» con esa tecla (si lo cambiaste, sale el tuyo);
  si no tiene atajo, la línea dice dónde está («En el menú: Ver ▸ Presentar ▸ Mostrar los atajos al usarlos», «En el menú:
  Archivo ▸ Preferencias ▸ Accesibilidad»). Abajo, «n de m» dice en cuál vas, y «Listo», ‹ y › las recorren; con el teclado,
  → o Enter pasa a la siguiente, ← vuelve y Esc es «Listo». ‹ está apagado en la primera y › en la última termina.
  Los botones de la burbuja no se quedan con el teclado: el circuito lo conserva y lo recupera al terminar.
- «Listo», Esc, › en la última o empezar a editar (cambiar el circuito o hacer un gesto en él) terminan la ronda de
  esa versión: no vuelve a salir sola hasta la próxima versión, que muestra sus propias burbujas. Ayuda ▸ «Qué hay de
  nuevo» (justo después de «Primeros pasos»; también en la [paleta de comandos](edicion.md#paleta-de-comandos)) las
  vuelve a mostrar desde la primera cuando quieras.
- Salen solas solo en la primera ventana, cuando ya se terminó de abrir; nunca en el
  [modo presentación](#modo-presentación) ni mientras la IA está trabajando: esperan a que salgas del modo o a que la
  IA termine. Si cierras VSim antes de verlas, salen la próxima vez. Entrar al modo presentación las termina.
- Si lo que una burbuja apunta no se ve (por ejemplo, un botón que no cabe en una ventana angosta), esa burbuja se
  salta y «n de m» cuenta solo las que se muestran; si desaparece mientras su burbuja está abierta, pasa a la
  siguiente. La burbuja se pone sola donde cabe: bajo la barra de herramientas y los títulos de los menús, sobre la
  barra de estado, a la derecha de la franja izquierda y a la izquierda de la derecha; si no cabe, al otro lado y
  después a los demás, siempre dentro de la ventana y nunca sobre los menús; en una ventana muy chica va centrada y
  sin flecha. Sigue a la ventana cuando cambia de tamaño.
- Usa el color de acento del tema (claro u oscuro) y pasa de un lugar a otro deslizándose; con Preferencias ▸
  [Animaciones](#animaciones) en «No», salta.

## Consejo del día

- Al abrir VSim, como mucho una vez al día, una tarjeta abajo a la derecha del circuito enseña algo que ya existe y
  que no se descubre solo, con un dibujo y tus teclas de verdad. No bloquea nada: puedes seguir trabajando con ella
  abierta, y no se queda con el teclado (un clic en ella se lo da; al cerrarla, el circuito lo recupera).
- Arriba, la ampolleta prendida, «Consejo del día» y ×. Después, el dibujo, el título y el texto, con las teclas
  dibujadas como teclas. Si cambiaste un atajo en Preferencias, el consejo muestra el tuyo, en el texto y en la tecla
  grande del dibujo, al instante; si una acción quedó sin atajo, el texto dice dónde está en los menús
  («Ventana ▸ Dividir ▸ A los lados») y el dibujo no muestra tecla. Abajo, «Mostrar al iniciar», «Probarlo» y ‹ ›.
- Hay cuatro tipos de dibujo: un circuito pequeño que VSim dibuja con tu esquema de colores (claro u oscuro); «antes y
  después», dos dibujos lado a lado y a la misma escala, «Antes → Después» debajo y la tecla grande abajo; un
  circuito en dos paneles con una división, entero a la izquierda y de cerca a
  la derecha, como se ve una vista dividida; o una imagen (una captura de VSim, la misma en todos los idiomas).
  Todos los dibujos de circuitos los hace VSim con tus
  colores y a un tamaño parecido en todos los consejos, y la tecla grande también: nunca viene en una imagen. Las
  teclas tienen el nombre en el color del texto, así se leen en el tema claro y en el oscuro. Un título largo pasa a
  una segunda línea en vez de cortarse.
- «Probarlo» abre el circuito del consejo (o uno vacío) en una pestaña nueva (una copia sin nombre de archivo; el
  circuito que tienes abierto no se toca) y, si el consejo habla de un diálogo o de una acción, la hace ahí («Dividir la vista» lo
  abre ya dividido; «Buscar una acción» abre la búsqueda de acciones). Solo sale en los consejos que tienen algo que
  abrir.
- ‹ y › recorren los consejos y dan la vuelta; la tarjeta nunca dice cuántos hay. VSim recuerda cuáles ya viste (no un
  número): el próximo es el primero de la lista que no has visto, así un consejo que trae una versión nueva no espera
  a que des toda la vuelta. Cuando ya los viste todos, vuelve a empezar desde el primero.
- Se queda hasta que la cierras tú: con ×, o con Esc cuando la tarjeta tiene el foco (si hiciste clic en ella). Editar
  el circuito, hacer clic en él o mover el foco a otra parte u otra ventana no la cierran. Entrar al [modo presentación](#modo-presentación) o cambiar de pestaña también la cierra.
- Sale sola solo en la primera ventana, cuando ya se terminó de abrir, y nunca: la primera vez que abres VSim, el
  mismo día que salen las burbujas de [Qué hay de nuevo](#qué-hay-de-nuevo) (ellas ganan), en el modo presentación ni
  mientras la IA está trabajando (espera a que salgas del modo o a que la IA termine). Si sale, no vuelve a salir sola
  hasta el día siguiente; si cierras VSim antes de que salga, sale la próxima vez.
- «Mostrar al iniciar» la apaga o la prende; es la misma opción que Preferencias ▸ General ▸ «Mostrar el consejo del
  día al iniciar» (cambiar una cambia la otra al instante). Ayuda ▸ «Consejo del día» (justo después de «Qué hay de
  nuevo»; también en la [paleta de comandos](edicion.md#paleta-de-comandos)) la abre cuando quieras.
- Aparece deslizándose y aclarándose; con Preferencias ▸ [Animaciones](#animaciones) en «No», aparece de una vez.
- Por ahora trae cuarenta consejos, en este orden: «Mirar adentro» (Alt sobre un componente tuyo), «Ordenar circuito»
  (Ctrl+Alt+L: un circuito desordenado, con puntas de cable sueltas, y cómo lo deja), «Insertar rápido» (doble clic
  en un lugar vacío abre «Insertar componente»; también Insert), «Cable continuo y el codo» (Espacio), «Doble clic:
  un tramo; triple: la red», «Duplicar sin el portapapeles» (Ctrl+D), «Saltar al próximo problema» (F8 y Mayús+F8),
  «Limpiar cables» (Ctrl+Alt+L también borra puntas sueltas y une tramos; Ctrl+Alt+Mayús+L muestra antes qué
  cambia), «Buscar» (Ctrl+F, F3), «Buscar una acción» (Ctrl+K), «Dividir la vista», «Colocar varias seguidas» (Mayús+clic sigue colocando la misma pieza; Girar la gira antes), «Deslizar un cable de costado» (Alt y arrastrar un cable seleccionado), «Túneles», «Ver todo y la selección» (Mayús+1 y Mayús+2), «Mover con las flechas» (un cuadro; con Mayús, cinco), «Editar el texto en el lugar» (doble clic o F2), «Marcos» (Ctrl+G) y «Notas adhesivas» (Herramientas ▸ Nota adhesiva), «Buses y selector de bits», «El ancho sigue al bus» (Ctrl+Z deshace el cable y el ancho), «Separador y unión de bus» (clic derecho en un pin de bus), «Mostrar como» (Propiedades), «Paso a paso» (F7 y Mayús+F7), «Reiniciar la simulación» (Ctrl+F5), «Punto de parada», «Cortocircuitos», «Formas de onda de una cadena», «Ver retardos», «Entrar a un componente» (doble clic o Enter), «Componentes propios con forma» (Cambiar forma…), «Atajos al usarlos» (en el modo presentación), «Tabla de verdad», «Circuito desde tabla de verdad», «Circuito desde expresiones», «Práctica de Karnaugh», «Importar de Logisim» (Archivo ▸ Importar), «Agranda un trocito con la Lupa», «Mira de dónde viene una señal» y «¿Cerraste una pestaña sin querer?» (Ctrl+Mayús+T, Ventana ▸ «Reabrir pestaña cerrada»).

## Atajos de teclado

- Archivo ▸ Preferencias… ▸ «Atajos de teclado» lista las acciones por menú con su atajo y un buscador. «Cambiar…» (o doble clic) espera la combinación (Esc cancela); si otra acción ya la usa, aparece «Ctrl+S ya lo usa «Guardar».» con «Reasignar» y «Cancelar». «Quitar atajo», «Restaurar» y «Restaurar todos» hacen lo que dicen. Esc, Enter, Espacio, Tab, Mayús+Tab, Retroceso y los atajos fijos del zoom (Ctrl con +, teclado numérico) no se pueden asignar. Los cambios se ven al instante en todas las ventanas y se recuerdan al reiniciar.
- Además de los atajos de siempre se puede dar uno a Selección, Mover vista, los dos modos de Editar ▸ «Dibujar cables», Escribir el zoom…, Centrar circuito, Configurar…, Iniciar, Pausar, Avanzar N t, Preferencias… y Nueva pestaña del mismo circuito. Las teclas del lienzo (Supr, R, Mayús+R, F2, F8, Mayús+F8, Z para la herramienta Zoom, Mayús+1 para «Ver todo el circuito» y Mayús+2 para «Zoom a la selección») también se cambian ahí; Retroceso sigue borrando. Las teclas del lienzo actúan mientras el lienzo tiene el foco, así no molestan al escribir en un campo de texto.

- Las teclas se nombran en el idioma de VSim, igual en todas partes donde se muestra un atajo (la tabla de atajos, la
  [paleta de comandos](edicion.md#paleta-de-comandos), las ayudas de los botones, las etiquetas de
  [Mostrar los atajos al usarlos](#mostrar-los-atajos-al-usarlos)): «Ctrl+Mayús+S», «Supr», «Retroceso», «Espacio»,
  «Insert», «Inicio», «Fin», «RePág», «AvPág» y las flechas «↑ ↓ ← →»; en inglés «Ctrl+Shift+S», «Delete»,
  «Backspace». En macOS se escriben con ⌃ ⌥ ⇧ ⌘ y la tecla, sin «+» («⇧⌘S»). Los atajos que se ven a la derecha de
  los ítems de los menús los escribe el sistema y pueden salir con sus nombres («Shift»).

## Preferencias

- Archivo → Preferencias… (en macOS también VSim 2 → Ajustes…) muestra las opciones en grupos, una lista a la izquierda y la página del grupo a la derecha; el botón «Cerrar» es el único y los cambios valen al instante:
  - **General**: Idioma (con «Se aplica al reiniciar»), Al iniciar (abrir los circuitos de la última sesión, mostrar el consejo del día) y Edición (la tecla para invertir al arrastrar).
  - **Aspecto**: Ventana (el tema, el [tamaño y la letra de la interfaz](#tamaño-y-letra-de-la-interfaz) y cuánto crece en el modo presentación) y Circuito (el esquema de color con «Personalizar…» y «Borrar», y la letra de etiquetas y textos).
  - **Accesibilidad**: Movimiento (el interruptor «Animaciones» y «Animar los movimientos de la vista») y Lupa (su forma, redonda o rectangular, y su tamaño: chica, mediana o grande).
  - **Archivos**: Mis componentes (su carpeta) y Memorias (el editor externo).
  - **Simulación**: «Simular todos los circuitos abiertos» (ver [Pausa en segundo plano](simulacion-y-paso-a-paso.md#pausa-en-segundo-plano)) y Volver atrás («Memoria para la historia», de 8 a 1 024 MB, y «Una foto cada … eventos», de 1 000 a 1 000 000; cada circuito puede tener los suyos en Propiedades; ver [Volver atrás](simulacion-y-paso-a-paso.md#volver-atrás)).
  - **Verilog**: el comando que corre Yosys (el mismo de «Cambiar…» en la ventana de [importar Verilog](importar-y-exportar.md#importar-un-circuito-de-verilog), con «Probar»; vacío busca `yosys` y después `yowasp-yosys`) y «Dibujar como» (Bloques o Compuertas básicas), el nivel que esa ventana recuerda. Se guardan al escribir o elegir, y la ventana de importar ve el comando nuevo la próxima vez que se abre. El buscador la encuentra por «verilog» y por «yosys».
  - Una línea separa estos seis de **Atajos de teclado** y **IA**, que son los de siempre. Cada página pone un título gris a cada sección, seguido de una línea.
- Arriba de la lista está el buscador («Buscar en Preferencias»). Encuentra una opción por su nombre, por los textos de sus valores («oscuro» encuentra Tema, «mayús» encuentra la tecla para invertir) y por otras palabras con que se la busca («carpeta» encuentra la carpeta de Mis componentes, «movimiento» las animaciones), sin importar mayúsculas ni tildes («libreria» encuentra «Mis componentes»). Mientras hay texto, la lista muestra solo los grupos con resultados, cada uno con su cantidad a la derecha; cada página, solo las filas que coinciden (y los títulos de sección que aún tienen alguna), con lo encontrado marcado; si el grupo que mirabas no tiene resultados, pasa al primero que sí. En «Atajos de teclado» la cantidad es la de atajos que su buscador deja (el buscador del diálogo escribe en el suyo, y la cantidad sigue también lo que escribes directamente ahí; el grupo no desaparece de la lista aunque llegue a 0), y «IA» se muestra entera y cuenta las palabras de sus etiquetas que coinciden. Si nada coincide, la lista queda vacía y la derecha dice «Nada coincide con «…»». Al borrar el texto todo vuelve como estaba.
- El diálogo se abre con el cursor en el buscador. Ctrl+F (⌘F en macOS) en cualquier parte del diálogo lleva el foco al buscador y selecciona su texto, salvo mientras «Atajos de teclado» espera una combinación. Esc en el buscador con texto lo borra; con el buscador vacío, Esc cierra el diálogo como siempre. Enter en el buscador lleva el foco al primer control de la página que se ve (no cierra el diálogo; sin coincidencias no hace nada).
- El diálogo se abre en el grupo que mostraba al cerrarlo (la primera vez, General), también desde VSim 2 → Ajustes… en macOS. Las entradas «Preferencias ▸ General», «▸ Aspecto», «▸ Accesibilidad», «▸ Archivos», «▸ Simulación», «▸ Verilog», «▸ Atajos de teclado» y «▸ IA» de la [paleta de comandos](edicion.md#paleta-de-comandos) y el enlace de la [hoja de atajos](#hoja-de-atajos) abren el grupo que dicen, y ese pasa a ser el último visto.
- Las opciones de siempre: tema Claro, Oscuro o Seguir sistema; esquema de colores del circuito (Según el tema, VSim clásico, Claro, Oscuro, los otros esquemas del VSim original: Pastel, CSim y Twilight, Placa, Logisim y Chipmunk); idioma (Sistema, Español, English; se aplica al reiniciar); carpeta de Mis componentes (Elegir… / Restaurar predeterminado). El tema y el esquema cambian al instante en todas las ventanas.
- El esquema «Placa» dibuja el circuito como una placa de circuito impreso: fondo verde de máscara de soldadura, cables de cobre en 0 y dorados brillantes en 1 (Z en celeste lila, conflicto en rosado rojizo, desconocido en gris), contornos, patas y textos en blanco como la serigrafía, pines dorados como los contactos de una placa, piezas negras como los chips, y la cuadrícula como vías: puntos de un verde apenas más claro (las líneas, del mismo verde, muy suaves). Todos los estados de un cable se leen sobre el verde (al menos 3:1) y los textos también (al menos 4.5:1); la selección, el brillo de «Avanzar» y de los cambios de la IA son celestes, distintos de cualquier cable, y los colores de los marcos y de los túneles usan su variante oscura, que se lee sobre la placa. Funciona con el tema claro y el oscuro (la placa es el lienzo; el resto de la ventana sigue al tema). Al imprimir o exportar con «Fondo blanco para imprimir» se usan, como con los otros esquemas oscuros, los colores claros sobre blanco.
- Los esquemas «Logisim» y «Chipmunk» recuerdan los colores de esos simuladores; el dibujo de las piezas sigue siendo el de VSim. «Logisim» toma los colores por defecto de Logisim-evolution: lienzo blanco con puntos grises, piezas negras sobre blanco, 0 en verde oscuro, 1 en verde brillante, Z (cable flotante) en azul, conflicto en rojo y desconocido en gris, y el display de 7 segmentos rojo con los segmentos apagados gris claro. «Chipmunk» toma los de diglog, el simulador digital de Chipmunk: pantalla gris oscuro, compuertas cian, pines rojos, etiquetas amarillo oscuro y selección blanca; diglog dibuja todos los cables verdes, así que un circuito en reposo se ve como en diglog: 0 en su verde, 1 en el rojo de sus LED encendidos y Z en un verde apagado (diglog no tenía colores para conflicto ni desconocido: aquí son magenta y gris claro), y el diagrama de tiempos con la traza amarilla de su osciloscopio. Como en diglog, la cuadrícula casi no se ve. Las notas con fondo de color siguen leyéndose sobre su gris (y sobre cualquier lienzo gris de un esquema propio).
- Los esquemas «VSim clásico», «Pastel» y «Twilight» son los colores de VSim 1 y no se tocaron: tienen poco contraste, y al elegir uno, bajo el selector, una línea en gris lo dice («Los colores de VSim 1: tienen poco contraste.»). Con los otros esquemas la línea no aparece.
- El 0, 1 o Z escrito en un interruptor es blanco, salvo cuando el color del interruptor es tan claro que el blanco no se leería (por ejemplo el dorado del 1 en «Placa», el blanco del 1 en CSim o el verde claro del 1 en Claro y Oscuro): ahí es negro.
- «Editor externo»: el comando que abre los archivos de memoria enlazados (por ejemplo `code` o `gedit`; el archivo va al final); vacío usa el editor del sistema. Ver [Memoria: archivos enlazados](componentes.md#memoria-archivos-enlazados).
- "Seguir sistema" consulta el modo oscuro del sistema al iniciar y al elegir esa opción (macOS, Windows y GNOME); si no puede saberlo, usa el tema claro.
- «Mostrar el consejo del día al iniciar» (encendido de entrada) es la misma opción que «Mostrar al iniciar» de la
  tarjeta del [Consejo del día](#consejo-del-día).
- `-Dvsim.language=en` (o `./gradlew :ui:run -PvsimLanguage=en`) manda sobre el idioma guardado.
- Las preferencias se guardan con `java.util.prefs` (nodo `cl/almejo/vsim2`).
- Preferencias ▸ Aspecto ▸ «Letra de etiquetas y textos» elige la letra (Predeterminada o cualquiera instalada) y el tamaño (8 a 24, 10 por defecto) de las etiquetas de los componentes, los textos libres y los títulos de los marcos (estos en negrita, un punto más grandes hasta llenar la franja del título: con letras grandes dejan de crecer para no cortarse). Cambia al instante en todas las ventanas (una edición en el lugar que esté abierta se confirma), en lo que se puede seleccionar con un clic y en las imágenes exportadas. Si la letra guardada no está instalada en este computador (preferencias copiadas de otro), se usa la predeterminada sin perder la elección. Si la letra no tiene algún carácter (Fira Code no tiene «‑», el guion que no corta la línea), ese carácter se toma de la letra predeterminada en vez de dibujar un cuadradito, en el lienzo, en las imágenes, en el PDF y en papel. El texto dentro de las piezas (como el valor de una Constante) no cambia.
- Esquemas de colores propios: en Preferencias ▸ Aspecto, «Personalizar…» (junto al esquema de color) abre un editor que parte de una copia del esquema elegido (con «Según el tema», del que da el tema actual): un nombre («Oscuro (copia)» por defecto), un botón por cada uno de los 22 colores (muestra y código hexadecimal; abre el selector de colores, con transparencia) y una vista previa con un circuito de muestra, sobre las líneas y los puntos de la cuadrícula, que cambia al instante, dibujada con la misma letra que el lienzo. «Guardar» lo agrega a la lista de esquemas (después de los incluidos, por nombre) y lo elige; «Cancelar» no guarda nada. Con un esquema propio elegido, «Personalizar…» lo edita en su lugar (las ventanas cambian al guardar) y «Borrar» lo elimina después de pedir confirmación; si era el que estaba en uso, se vuelve a «Según el tema». Los esquemas se guardan en las preferencias; un esquema guardado que ya no existe se muestra como «Según el tema». El color «Pines» es el del punto (o el cuadrado, en un bus) que marca cada pin; las patas, los bordes, las uniones de cables y los pines sin conectar usan el del borde de las piezas. Un esquema propio guardado antes de que existiera «Pines» lo toma de su borde, así se ve igual.

## Tamaño y letra de la interfaz

- Preferencias ▸ Aspecto ▸ Ventana ▸ «Tamaño de la interfaz» agranda toda la interfaz: menús, barras, pestañas, paneles, diálogos y sus márgenes (75 %, 100 %, 125 %, 150 %, 175 % o 200 %; 100 % por defecto). Sirve para proyectar en clases, para pantallas de alta resolución, para leer con más comodidad y, con 75 %, para que quepa más circuito en una pantalla chica. Con menos de 100 % solo se achican las letras (los iconos, los márgenes y la barra de herramientas siguen del mismo tamaño), y las letras que ya eran más chicas que las normales, como las de la hoja de atajos, no bajan de 9 px. Cambia al instante en todas las ventanas abiertas, sin reiniciar, y se guarda.
- Es distinto del zoom del lienzo (que acerca o aleja solo el circuito) y de la [lupa](#lupa) (que agranda solo el trocito bajo el puntero): el circuito se ve igual, con su zoom y su «Letra de etiquetas y textos».
- La columna de la izquierda (el árbol del circuito y la paleta) crece con el tamaño de la interfaz: mide 230 px a 100 % y 230 × tamaño / 100 con una interfaz mayor (345 px a 150 %), así que los nombres no se cortan. Los íconos y las filas de la paleta y del árbol crecen igual. Al abrir una ventana o cambiar el tamaño no pasa de 30 % del ancho de la ventana. Si arrastras su borde (o el que separa el árbol de la paleta), VSim recuerda el ancho como el que tendría a 100 % y lo agranda o achica con el tamaño de la interfaz; el arrastre mismo no tiene tope. Solo se recuerda lo que arrastras tú, con el ratón o con F8 y las flechas: achicar la ventana o cambiar el tamaño de la interfaz no cambia lo recordado. El modo presentación devuelve la columna al ancho que tenías.
- «Letra de la interfaz» elige la letra de los menús, paneles y diálogos: Predeterminada (la del tema) o cualquiera instalada. Si la letra guardada no está instalada en este computador, se muestra con su nombre y se usa la predeterminada sin perder la elección.
- «En modo presentación» agranda la interfaz mientras una ventana está en el [modo presentación](#modo-presentación), para que el menú y los paneles que aparecen desde los bordes se lean desde el fondo de la sala: Sin cambio, 125 %, 150 % (por defecto), 175 % o 200 %. Nunca la achica: si «Tamaño de la interfaz» ya es mayor, se queda ese. Crecen todas las ventanas y diálogos de VSim, no solo la que presenta (también las que quedaron en la pantalla del computador). Al salir vuelve al tamaño de siempre.

## Animaciones

- Archivo ▸ Preferencias… ▸ Accesibilidad ▸ «Animaciones» (Sí por defecto) es una sola opción para todas las animaciones de VSim: un interruptor (la pista con su perilla y «Sí» o «No» al lado, el mismo de las propiedades de sí o no de las piezas). Es solo de VSim: no lee ninguna opción del sistema (ni el interruptor de animaciones de GNOME ni otro). Cambia al instante, sin reiniciar: lo que se está moviendo termina de una vez en su estado final.
- «Animar los movimientos de la vista» queda justo debajo y solo cuenta con animaciones: con «No» se ve desactivada (guarda tu elección para cuando vuelvas a «Sí») y la vista salta en vez de [viajar](buscar.md#viaje-suave-de-la-vista). El botón «Viaje suave» de la barra Buscar también queda desactivado, y su ayuda dice por qué.
- Con «No»:
  - la vista salta de una vez (buscar, ir a un problema, «Ver todo el circuito», lo que hizo la IA, entrar a un componente);
  - las barras del [modo presentación](#modo-presentación) aparecen sin deslizarse;
  - el cursor de los Terminales queda encendido fijo, y el cursor y la estrella de Automan quietos;
  - el brillo que se apaga de una Matriz LED se apaga de una vez, y el brillo de una pieza no se desvanece;
  - los avisos sobre el circuito, las etiquetas de [Mostrar los atajos al usarlos](#mostrar-los-atajos-al-usarlos), el globo y el subtítulo de [Presentar](ia-mcp.md#presentar) aparecen y se van sin fundido;
  - plegar un grupo de pestañas es instantáneo y el robot de la IA en la pestaña no se mece (vuelve a mecerse apenas eliges «Sí», si la IA sigue trabajando);
  - las listas, los árboles y los paneles se desplazan con la rueda del mouse de un salto, sin suavizado;
  - lo que informa queda quieto, nunca escondido: un cortocircuito queda en rojo fijo (sin pulso), y lo mismo el resplandor rojo bajo un cable con problema; ir a un problema deja el resaltado fijo 1,5 s en vez de parpadear (también la fila de una sonda en las formas de onda); lo que cambió en un paso a paso queda con un contorno fijo hasta el próximo paso, la próxima edición, «Reiniciar» o hasta que la simulación vuelve a correr, porque desde ahí los valores ya no son los de ese paso; lo que cambió la IA queda fijo 1,5 s y se apaga de una vez; en el modo «Reciente» del [mapa de memoria](simulacion-y-paso-a-paso.md#mapa-de-memoria) cada acceso queda encendido entero un segundo y se apaga de una vez; la captura muestra su destello entero 0,35 s y se va sin desvanecerse;
  - el panel de «Mirar adentro» aparece y se va de una vez, sin crecer ni achicarse (lo que muestra por dentro sigue en vivo);
  - el contorno de la selección, el rectángulo de selección del editor de formas y lo que se marca en los mapas de la [práctica de Karnaugh](tabla-de-verdad-karnaugh-y-expresiones.md#modo-práctica-de-karnaugh) (el grupo elegido, el rectángulo que se dibuja, el cursor del teclado) quedan punteados y quietos: las hormigas no marchan.
- Si eliges «No» mientras algo se desvanece (el brillo de lo que cambió la IA, el de una pieza), se apaga en ese momento: nunca vuelve a encenderse más fuerte.
- Nunca cambia la simulación: los LED, el reloj, las formas de onda que avanzan, lo que escribe un Terminal y lo que muestran «Mirar adentro» y la [Lupa](#lupa) siguen igual. «No» quita adornos y movimiento, nunca valores.

## Acerca de VSim 2

- Ayuda ▸ «Acerca de VSim 2…» abre un diálogo fijo (no se puede redimensionar ni minimizar) titulado «Acerca de VSim 2». Arriba, el logo a la izquierda y a su lado el nombre, la versión y una línea de qué es; debajo, una grilla con Autor (Alejandro Vera), Licencia (GPL 3.0), Código y Versiones (github.com/almejo/vsim2 y su página de versiones), e Historia (JCSim 2001, VSim 2013, VSim 2 2026); y una línea con los créditos de las bibliotecas que usa y de las tipografías incluidas («IBM Plex Mono y VT323, licencia SIL OFL 1.1»). Las dos direcciones son enlaces (color de enlace del tema, subrayados al pasar el mouse) donde el sistema puede abrir un navegador, y texto que se puede seleccionar donde no. Abajo, una franja con «Copiar información» y «Cerrar» (Enter y Esc cierran). Los colores siguen al tema claro u oscuro.
- «Copiar información» copia la versión de VSim, la de Java, el sistema operativo y la apariencia, para pegarlos en un reporte de error.
- En macOS, el mismo diálogo se abre desde «Acerca de» del menú de la aplicación.

## Reportar un problema

- Ayuda ▸ «Reportar un problema…» (después de «Acerca de VSim 2…») abre en el navegador el formulario de problemas de GitHub (`github.com/almejo/vsim2/issues`), sin diálogo intermedio. Va con la versión de VSim, el sistema operativo y el formato de instalación (msi, zip, deb, rpm, appimage, flatpak, snap, dmg o jar) ya escritos; nada más (ni la versión de Java ni tus archivos). Falta escribir qué pasó y, si quieres, adjuntar el circuito.
- El formulario sale en el idioma de VSim: en español si el programa está en español, en inglés en cualquier otro caso. También hay un formulario para proponer ideas, y los issues en blanco están desactivados.
- Los formularios avisan que los circuitos y las capturas pueden tener datos personales (Ley 21.719): sube solo lo necesario.
- Si el sistema no puede abrir un navegador, el comando no hace nada; la dirección de los issues es github.com/almejo/vsim2/issues.
- «Copiar información» de Acerca de VSim 2 ahora incluye también una línea «Formato: …» con cómo se instaló (jar si se ejecuta el .jar suelto).

## Sesión y recuperación

- Cada minuto VSim guarda en silencio una copia de cada circuito con cambios sin guardar, en la carpeta `recovery` dentro de la carpeta de datos de VSim (`~/.local/share/vsim2`, `~/Library/Application Support/VSim2` o `%APPDATA%\VSim2`). Las copias se borran al guardar, al cerrar sin guardar, al deshacer hasta lo guardado y al salir normalmente: solo quedan si VSim se cae o se mata. Mientras pruebas una máquina de estados, la copia lleva también el borrador de la prueba (cada cambio cuenta, aunque el circuito esté guardado), y al recuperarla la máquina vuelve a abrirse en modo prueba como estaba (ver [Modo prueba](componentes.md#modo-prueba)).
- Si la vez anterior VSim no se cerró bien, al iniciar aparece «VSim 2 no se cerró correctamente…» con una fila por circuito («contador — guardado a las 14:32»; «⚠ el archivo cambió después» si el archivo es más nuevo que la copia). «Recuperar» abre los marcados como modificados y con su ruta original (Guardar sobrescribe el original; uno sin nombre pide dónde guardarlo); «Descartar» borra los marcados; «Decidir después» los guarda para el próximo inicio. Una copia dañada dice «no se puede leer» y solo se puede descartar. Las copias de más de 30 días se borran solas.
- Archivo ▸ Recientes (después de «Abrir…») lista los últimos 10 circuitos abiertos o guardados como «nombre — carpeta» (el tooltip muestra la ruta completa), y «Limpiar lista». Un archivo que ya no existe se quita con un aviso. Al abrir un circuito —desde Recientes, Abrir, arrastrándolo o desde la línea de comandos— su ventana vuelve al tamaño, posición, maximizado, zoom y centro que tenía.
- Continuar donde quedaste: al salir (Salir, Cmd+Q o cerrando la última ventana) VSim recuerda cada ventana con sus pestañas de circuitos con archivo: su lugar y tamaño, el orden de los grupos, el zoom y el centro de cada pestaña, la pestaña activa, los grupos plegados, el panel derecho de la ventana (abierto o cerrado, su sección y su ancho) y, en una pestaña de componente, el componente y la pieza cuyos valores mostraba. Al iniciar vuelven las mismas ventanas con las mismas pestañas, y cada pestaña vuelve dividida como estaba (una pestaña de componente recuerda su propia división, aparte de la del circuito). Abrir VSim con un archivo (en la línea de comandos o con un doble clic en un `.vsim`) no pierde la sesión: vuelve igual y el archivo se suma como un grupo nuevo de la ventana activa (la última que vuelve); si el archivo ya estaba en la sesión, solo se enfoca su pestaña. Los archivos que ya no existen y los componentes que ya no están en su circuito se avisan una vez, en un solo mensaje encima de la ventana ya abierta (vacía si no quedó ningún archivo que abrir), y sus pestañas no vuelven; si la pieza cuyos valores mostraba ya no está, la pestaña muestra los de la primera pieza de ese componente, o «Sin valores» si no queda ninguna. Una sesión guardada por una versión anterior abre cada vista en su propia ventana, como antes. Se desactiva en Archivo ▸ Preferencias… ▸ General ▸ «Al iniciar, abrir los circuitos de la última sesión». Los circuitos sin nombre no se recuerdan (vuelven solo por la recuperación).
- Dos VSim abiertos a la vez no se confunden: cada uno guarda sus copias en su propia carpeta y nunca ofrece recuperar las de otro que sigue abierto.
- Un circuito que no se puede escribir (por ejemplo, una pieza propia cuyo componente falta) no puede tener copia de recuperación ni guardarse: la barra de estado de cada pestaña del circuito, en todas sus ventanas, lo dice en rojo («VSim no puede hacer la copia de recuperación de «…» ni guardarlo…») y lo sigue diciendo, aunque lleguen otros avisos, hasta que pulsas «Entendido» en una de ellas. VSim lo reintenta cada minuto: cuando el circuito se puede escribir de nuevo (por ejemplo, quitaste esa pieza), el aviso se va solo, y vuelve si el problema reaparece o si cierras el circuito y lo abres de nuevo.
