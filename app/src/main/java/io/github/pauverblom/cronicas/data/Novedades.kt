package io.github.pauverblom.cronicas.data

/*
 * Historial de cambios que se ve dentro de la app (Ajustes → Novedades, y una vez tras cada actualización).
 * Lo comparte la web. Al publicar una versión, añade su entrada arriba del todo con la misma etiqueta (sin la «v»).
 */

/** Lo que trajo una versión: [cambios] son frases cortas para quien juega, no para quien programa. */
data class Novedad(val version: String, val fecha: String, val cambios: List<String>)

object Novedades {
    val lista: List<Novedad> = listOf(
        Novedad(
            "1.2.6", "01/01/2027", listOf(
                "Si cambias una ficha en dos dispositivos, o la cambiáis el DM y tú a la vez, ahora se juntan los cambios en vez de perderse unos.",
                "Copias de seguridad: la app las guarda sola en cada dispositivo. Recupéralas desde Ajustes o desde el menú de la ficha, aunque hayas eliminado al personaje.",
                "Las copias no llevan el retrato y se borran al cerrar sesión.",
                "Actualizad todos los de la mesa: una versión anterior todavía puede pisar los cambios de los demás."
            )
        ),
        Novedad(
            "1.2.5", "01/01/2027", listOf(
                "43 monstruos nuevos, los de Visirtán, en «Manuales» del panel Monstruos. Ya son 191, y puedes ver solo los de Visirtán.",
                "Visirtán es de un reglamento anterior: cada ficha lo avisa, por si quieres ajustar sus datos.",
                "Al buscar un monstruo ya no importan los apóstrofos: «easef» encuentra a ‘Easef."
            )
        ),
        Novedad(
            "1.2.4", "01/01/2027", listOf(
                "Susurros: el DM manda mensajes, objetos e imágenes en secreto a cada personaje. Se abre tocando su ficha en la cabecera de la campaña.",
                "Si tienes un susurro, sale un punto morado en tu retrato. Tócalo y mantén el dedo encima del mensaje para leerlo sin que lo vea nadie más.",
                "Puedes contestar en secreto, coger el objeto y guardar la imagen en tus notas.",
                "Los susurros solo se ven desde esta versión: actualizad todos los de la mesa."
            )
        ),
        Novedad(
            "1.2.3", "01/01/2027", listOf(
                "Los monstruos del DM son ahora fichas de consulta: la CA, los puntos de golpe, los ataques con su daño y las habilidades especiales, todo a la vista. Toca una para ver lo demás.",
                "Cada enemigo sale una sola vez: cuántos hay y la vida de cada uno los llevas tú en tu hoja. Para hacer una variante, duplícalo y cámbialo.",
                "Las habilidades especiales y los dados de golpe tienen su propio campo, también en los que apuntas a mano.",
                "Lo que tuvieras en escena no se borra; solo deja de verse."
            )
        ),
        Novedad(
            "1.2.2", "01/01/2027", listOf(
                "Monstruos de los manuales: en la campaña del DM, «Buscar en los manuales» trae 148 criaturas del reglamento y de la caja roja, casi todas con su dibujo. Añade las que quieras y cambia sus datos a tu gusto.",
                "Las páginas de los PDF ya no se quedan en blanco al pasarlas deprisa: se preparan antes de que llegues y las últimas se recuerdan.",
                "La página tiene más inercia: con el mismo gesto llega más lejos."
            )
        ),
        Novedad(
            "1.2.1", "01/01/2027", listOf(
                "Los PDF y las notas a mano tienen inercia: suelta la página deprisa y sigue sola; tócala y se para.",
                "Ampliar con dos dedos va más fino: desplazar la página con los dos ya no la amplía sin querer, y lo que tienes entre los dedos no se mueve de ahí.",
                "Con la mano, dos toques seguidos ajustan la página al ancho. En el ordenador, la rueda y el panel táctil avanzan y amplían a su ritmo.",
                "El subrayado es más suave y su opacidad se cambia al lado del grosor. Lo que ya estaba subrayado se ve igual.",
                "Campaña del DM: los paneles que dejas abiertos siguen ahí al volver, sin fijarlos. Para ver a los personajes, toca a uno de ellos arriba.",
                "El mapa de batalla se retira por ahora. Lo que tuvieras puesto en él no se borra."
            )
        ),
        Novedad(
            "1.2.0", "31/12/2026", listOf(
                "La campaña del DM es ahora un centro de control: el PDF en medio y lo demás en paneles a los lados, que se abren sin taparlo. Pensado para ordenador y tableta.",
                "Arriba, siempre a la vista, el grupo: los PG y la CA de cada personaje.",
                "Varios PDF abiertos en pestañas; cada uno recuerda su página. Con sitio, se ven dos páginas a la vez.",
                "Monstruos: apunta los tuyos con su CA, sus PG y sus ataques, y saca a escena las copias que hagan falta.",
                "Batalla: un mapa de casillas que solo ve el DM. Arrastra las fichas y toca una para ver a qué distancia están las demás.",
                "Índice: marca una página del PDF como lugar, PNJ o marca y vuelve a ella de un toque.",
                "Notas del DM, escritas o a mano, e imágenes preparadas para enviarlas en el momento. Los jugadores no ven nada hasta que lo envías.",
                "Todo se guarda en tu cuenta de Google y llega a tus otros dispositivos. Actualízalos todos: la versión anterior no lo enseña."
            )
        ),
        Novedad(
            "1.1.2", "31/12/2026", listOf(
                "Las notas a mano van por páginas: al llegar abajo, sigue tirando y suelta para añadir otra. El contador de páginas las enseña todas, para ordenarlas, duplicarlas o borrarlas.",
                "PDF para el DM: añade los módulos en su campaña, subráyalos, escribe encima y mete páginas en blanco. Solo los ves tú, en todos los dispositivos con tu cuenta.",
                "Notitas: una marca en la página que abre un texto al tocarla.",
                "Desde el PDF, el botón Personajes enseña al lado la CA, los PG y las características de los jugadores.",
                "Actualizad todos los dispositivos: si la versión anterior cambia una nota a mano, le quita las páginas y las notitas."
            )
        ),
        Novedad(
            "1.1.1", "31/12/2026", listOf(
                "Crónica tiene un segundo mapa: Vermigor, con hexágonos y cada ciudad y cada castillo en el centro del suyo. Abajo a la izquierda se cambia entre La Marca y Vermigor.",
                "En Vermigor también puedes escribir historias, buscar («castillos en Svarog») y ver las naciones por colores.",
                "La crónica se abre en el mapa de la última historia que se ha escrito, y al elegir una campaña o una historia va al suyo.",
                "Actualizad todos los dispositivos: la versión anterior no enseña las historias de Vermigor."
            )
        ),
        Novedad(
            "1.1.0", "30/12/2026", listOf(
                "Crónica: un botón nuevo en el inicio con el diario del grupo sobre el mapa de la Marca. Toca un hexágono para leer qué pasó allí o para contarlo. Lo compartimos todos: cualquiera puede leer, escribir y corregir.",
                "Las historias del diario de siempre ya están dentro. Se ven en el mapa o en una lista, por campañas, y una línea une los sitios por los que habéis pasado.",
                "Cada hexágono dice qué hay en él (ruinas, bosque, río, camino…) y de qué reino es, con su escudo.",
                "Buscador: encuentra lugares e historias, y también tipos de sitio, terrenos y reinos. Prueba con «ruinas en Ofir» y recórrelas una a una.",
                "Vista por naciones: cambia entre Mapa y Naciones para ver cada reino de un color."
            )
        ),
        Novedad(
            "1.0.0", "29/12/2026", listOf(
                "Rueda de ambientación para el DM: desde su campaña elige Batalla (llamas y chispas), Oscuridad (sombras que se cierran) o Bosque feérico (niebla y luciérnagas), y las fichas de los jugadores cambian al momento. Al quitarla, cada ficha recupera su tema.",
                "El lápiz ahora es un lápiz: deja grafito en el grano del papel y se oscurece al apretar o repasar. Lo que ya tenías dibujado a lápiz también se ve así.",
                "Grosores de un pelo a media página para la pluma, el lápiz, el subrayador y la goma, con una barra que enseña el tamaño real mientras lo eliges.",
                "Tu propia paleta: toca el color elegido para cambiarlo, o el botón de la paleta para añadir y quitar colores.",
                "Botón de guardar en las notas a mano, que dice si lo escrito ya está guardado. Se sigue guardando solo.",
                "La web tiene el icono de la app en la pestaña del navegador y en la pantalla de inicio."
            )
        ),
        Novedad(
            "0.9.0", "29/12/2026", listOf(
                "Fotos en las notas: el botón de la imagen, en Notas, crea una nota con una foto tuya.",
                "También dentro de las notas a mano: con la herramienta de fotos las añades, las mueves, las giras y cambias su tamaño, con los dedos o desde sus esquinas. Lo que escribes queda siempre por encima.",
                "Las imágenes que envía el DM también se pueden mover, girar y ampliar en su nota.",
                "Expulsar a un personaje de una campaña ya no se deshace si el jugador lo estaba cambiando en ese momento.",
                "Actualizad todos los dispositivos: la versión anterior enseña las fotos arriba del todo y no donde las has colocado, aunque no pierde su sitio."
            )
        ),
        Novedad(
            "0.8.1", "29/12/2026", listOf(
                "La campaña ya no es obligatoria: al crear un personaje, o al abrir uno que no la tiene, puedes «Continuar sin campaña». Más tarde se la puedes poner desde su menú, en la lista de personajes."
            )
        ),
        Novedad(
            "0.8.0", "29/12/2026", listOf(
                "Entra con tu cuenta de Google: tus personajes y tus campañas están en todos tus dispositivos, al día y sin códigos. Los que ya tenías pasan a tu cuenta al entrar.",
                "Al abrir la app eliges entre la vista de jugador, con tus personajes, y la de DM, con las campañas que diriges.",
                "Campañas: quien dirige crea una con su nombre, icono y color, y pasa su código a los jugadores. Cada personaje pertenece a una.",
                "En cada campaña, el DM ve las fichas de los jugadores al momento, puede cambiarlas y les envía imágenes. Las notas del jugador no aparecen en la vista de DM.",
                "Carpetas para las notas: créalas con el botón de la carpeta y arrastra las notas dentro o fuera (en el móvil, mantén pulsada la nota). También puedes moverlas desde su menú.",
                "En el ordenador, todas las pantallas aprovechan el ancho: la ficha en tres columnas, y las especies, las clases y el catálogo a la vista de una vez.",
                "Al eliminar un personaje se borra de tu cuenta y de todos tus dispositivos.",
                "Los textos y los botones se ven enteros en móviles estrechos, con letra grande y en los que tienen la cámara dentro de la pantalla.",
                "Actualizad todos los dispositivos: las versiones anteriores ya no reciben los cambios. Las mesas de juego pasan a ser campañas con el mismo código."
            )
        ),
        Novedad(
            "0.7.0", "23/12/2026", listOf(
                "Notas a mano: el botón del lápiz abre una página para escribir y dibujar con pluma, lápiz, subrayador y goma. Con un lápiz digital, el trazo sigue la presión.",
                "Mesas de juego: quien dirige crea una mesa y envía imágenes; a los jugadores les aparecen en pantalla y se guardan en sus notas.",
                "Para unirte a una mesa: menú del personaje → «Mesa de juego…» y el código que te den. Sobre las imágenes recibidas también se puede dibujar."
            )
        ),
        Novedad(
            "0.6.1", "9/12/2026", listOf(
                "Aviso de versiones nuevas: en Android llega una notificación aunque la app esté cerrada; en la web aparece un aviso para recargar.",
                "Historial de cambios dentro de la app: Ajustes → Novedades. Tras actualizar se muestra una vez lo nuevo."
            )
        ),
        Novedad(
            "0.6.0", "5/12/2026", listOf(
                "La app se actualiza desde dentro: un aviso en la pantalla de inicio y «Ajustes → Actualizaciones».",
                "Nuevo identificador de la app (para registrarla en Google): se instala aparte de la anterior. Pasa tus personajes con «Vincular» o exportándolos."
            )
        ),
        Novedad(
            "0.5.5", "2/12/2026", listOf(
                "Contador − / + en las municiones del inventario: gastar una flecha es un toque.",
                "Las notas se reordenan manteniéndolas pulsadas y arrastrándolas.",
                "Bonificadores de característica con su motivo (un cinturón mágico, una bendición…) en lugar de modificadores puestos a mano."
            )
        ),
        Novedad(
            "0.5.4", "31/10/2026", listOf(
                "La carga media resta 2 también a las salvaciones de Destreza.",
                "Si los PX no llegan al nivel actual, la barra de PX lo explica en vez de quedarse vacía."
            )
        ),
        Novedad(
            "0.5.3", "30/10/2026", listOf("Deslizar entre las pestañas de la ficha ya no da tirones.")
        ),
        Novedad(
            "0.5.2", "29/10/2026", listOf("Abrir una ficha es más fluido: se construye después de la animación.")
        ),
        Novedad(
            "0.5.1", "29/10/2026", listOf(
                "Web en iPhone y iPad: aparece el teclado, se puede seleccionar, copiar y pegar, y la app llena la pantalla.",
                "Animación al abrir un personaje: el retrato y el nombre pasan a la ficha."
            )
        ),
        Novedad(
            "0.5.0", "29/10/2026", listOf(
                "Cada personaje puede tener su propio tema, también con los colores de su retrato.",
                "Tema personalizado de tres colores con selector de color.",
                "Diseño adaptado a tabletas y portátiles."
            )
        ),
        Novedad(
            "0.4.0", "28/10/2026", listOf(
                "Sincroniza personajes entre dispositivos con un código («Sincronizar» y «Vincular»).",
                "Campañas para agrupar personajes en la pantalla de inicio.",
                "Versión web: la misma app en el navegador."
            )
        ),
        Novedad(
            "0.3.0", "26/10/2026", listOf("Interfaz más rápida, cielo nocturno animado e icono de la app.")
        ),
        Novedad(
            "0.2.0", "26/10/2026", listOf(
                "Nuevo diseño de fantasía oscura.",
                "La app pasa a ser una ficha de personaje completa, con asistente de creación ilustrado y catálogo de equipo.",
                "Pergaminos con conjuro guardado y la clase Armónico de Hueso."
            )
        ),
        Novedad("0.1.5", "25/10/2026", listOf("Primeras versiones."))
    )

    /** La versión más reciente del historial. */
    val ultima: String get() = lista.first().version

    /**
     * Lo que hay que enseñar tras actualizar: las entradas posteriores a [vista] (la última que se vio). Sin
     * [vista] (nunca se ha visto ninguna) solo la última. Vacía si ya se vio la última.
     */
    fun desde(vista: String?): List<Novedad> {
        if (vista == ultima) return emptyList()
        val i = lista.indexOfFirst { it.version == vista }
        return if (i < 0) lista.take(1) else lista.take(i)
    }
}
