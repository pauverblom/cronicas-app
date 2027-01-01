// Firebase para la versión web: la cuenta de Google y los mismos documentos de Firestore que la app Android. Sin window.FIREBASE_CONFIG no hace nada.
const VERSION = "10.14.1";
const base = "https://www.gstatic.com/firebasejs/" + VERSION + "/";

async function iniciar() {
    const cfg = window.FIREBASE_CONFIG;
    if (!cfg) return null;
    const { initializeApp } = await import(base + "firebase-app.js");
    const fa = await import(base + "firebase-auth.js");
    const fs = await import(base + "firebase-firestore.js");
    const app = initializeApp(cfg);
    const auth = fa.getAuth(app);
    const db = fs.initializeFirestore(app, { localCache: fs.persistentLocalCache() });
    const ref = (codigo) => fs.doc(db, "personajes", codigo);
    const refRetrato = (codigo) => fs.doc(db, "personajes", codigo, "retrato", "actual");
    const refImagen = (codigo, hash) => fs.doc(db, "personajes", codigo, "imagenes", hash);
    const refCampana = (codigo) => fs.doc(db, "campanas", codigo);
    const imagenesCampana = (codigo) => fs.collection(db, "campanas", codigo, "imagenes");
    const susurros = (codigo) => fs.collection(db, "personajes", codigo, "susurros");
    const personajesCampana = (codigo) => fs.collection(db, "campanas", codigo, "personajes");
    const relatos = fs.collection(db, "relatos");
    const mapaCronica = fs.doc(db, "cronica", "mapa");
    // Lo que es solo de la cuenta: cuentas/{uid}
    const mio = (...ruta) => fs.doc(db, "cuentas", yo(), ...ruta);
    const PARTE = 900000;
    const yo = () => auth.currentUser?.uid ?? null;
    const campana = (s) => ({
        codigo: s.id, nombre: s.get("nombre") ?? "", icono: s.get("icono") ?? "", color: s.get("color") ?? null, imagen: s.get("imagen") ?? null,
        dirigida: s.get("master") === yo(), ambiente: s.get("ambiente") ?? null
    });
    // Las horas van en microsegundos, como en Android
    const micros = (h) => h ? h.seconds * 1e6 + Math.floor(h.nanoseconds / 1000) : 0;
    const ficha = (s) => JSON.stringify({
        formato: s.get("formato") ?? 0, datos: s.get("datos") ?? "", retratoHash: s.get("retratoHash") ?? "",
        borrado: s.get("borrado") === true, dueno: s.get("dueno") ?? null, esMio: s.get("dueno") === yo(),
        hora: micros(s.get("actualizado"))
    });
    // En un lote o en una transacción. El dueño solo se escribe al crearla: después no cambia
    const ponerFicha = (t, codigo, escritura, nueva) => {
        const { formato, datos, retratoHash, campana, retrato } = JSON.parse(escritura);
        if (retrato) t.set(refRetrato(codigo), { hash: retrato.hash ?? "", imagen: retrato.imagen ?? null });
        const cambios = { formato, datos, retratoHash, campana: campana ?? null, actualizado: fs.serverTimestamp() };
        t.set(ref(codigo), nueva ? { ...cambios, dueno: yo() } : cambios, { merge: true });
    };
    const escuchas = new Map();
    let siguiente = 0;
    let avisarSesion = () => {};
    // Los usuarios anónimos son de antes de las cuentas. Cuando uno pasa a ser el de Google, Firebase no pone su nombre
    // ni avisa del cambio
    const contarSesion = () => {
        const u = auth.currentUser;
        const dato = (k) => u[k] || u.providerData.map((p) => p[k]).find((v) => v) || "";
        avisarSesion(u && !u.isAnonymous ? JSON.stringify({ uid: u.uid, nombre: dato("displayName"), correo: dato("email") }) : "");
    };

    return {
        // ── La cuenta (data/cuenta/Cuenta.kt) ──
        conSesion: () => auth.currentUser !== null,
        escucharSesion: (cb) => { avisarSesion = cb; fa.onAuthStateChanged(auth, contarSesion); },
        // Sin nada asíncrono antes de abrir la ventana: el navegador solo la deja abrir dentro del toque
        entrar: () => {
            const google = new fa.GoogleAuthProvider();
            google.setCustomParameters({ prompt: "select_account" });
            const u = auth.currentUser;
            // El usuario anónimo de este navegador pasa a ser el de Google, y sigue dirigiendo sus campañas
            const entrada = u && u.isAnonymous ? fa.linkWithPopup(u, google) : fa.signInWithPopup(auth, google);
            return entrada.catch((e) => {
                // Con esa cuenta ya se ha entrado en otro dispositivo
                const credencial = e.code === "auth/credential-already-in-use" ? fa.GoogleAuthProvider.credentialFromError(e) : null;
                if (!credencial) throw e;
                return fa.signInWithCredential(auth, credencial);
            }).then(
                () => { contarSesion(); return null; },
                (e) => { console.warn("No se pudo entrar", e); return e.code || String(e); }
            );
        },
        salir: async () => { await fa.signOut(auth); return true; },
        olvidar: async () => {
            try {
                await fs.terminate(db);
                await fs.clearIndexedDbPersistence(db);
            } catch (e) {
                console.warn("No se pudo borrar la copia local de Firestore", e);
            }
            location.reload();
            return true;
        },
        escucharMisPersonajes: (cb, alFallar) => {
            const id = ++siguiente;
            const mios = fs.query(fs.collection(db, "personajes"), fs.where("dueno", "==", yo()));
            escuchas.set(id, fs.onSnapshot(mios, { includeMetadataChanges: true }, (s) => {
                if (!s.metadata.fromCache) cb(JSON.stringify(Object.fromEntries(s.docs.map((d) => [d.id, d.get("borrado") === true]))));
            }, (e) => alFallar(String(e))));
            return id;
        },
        reclamar: async (codigo, campana) => { await fs.updateDoc(ref(codigo), { dueno: yo(), campana: campana ?? null }); return true; },
        borrarPersonaje: (codigo, imagenes) => {
            fs.writeBatch(db)
                .update(ref(codigo), { borrado: true, datos: "", retratoHash: "", actualizado: fs.serverTimestamp() })
                .delete(refRetrato(codigo))
                .commit().catch((e) => console.warn("No se pudo borrar", codigo, e));
            for (const hash of JSON.parse(imagenes)) {
                fs.deleteDoc(refImagen(codigo, hash)).catch((e) => console.warn("No se pudo borrar la imagen", hash, e));
            }
            // Con la ficha borrada ya no los lee nadie más; aquí se quitan del todo
            fs.getDocs(susurros(codigo)).then((s) => Promise.all(s.docs.map((d) => fs.deleteDoc(d.ref))))
                .catch((e) => console.warn("No se pudieron borrar los susurros", e));
        },
        esperarEnvios: async () => { await fs.waitForPendingWrites(db); return true; },

        // ── Fichas (data/sync/Sincronizador.kt) ──
        leer: async (codigo) => {
            const s = await fs.getDocFromServer(ref(codigo));
            return s.exists() ? ficha(s) : null;
        },
        // Sin esperar: sin conexión, Firestore la guarda y la envía al volver
        crearFicha: (codigo, escritura) => {
            const lote = fs.writeBatch(db);
            ponerFicha(lote, codigo, escritura, true);
            lote.commit().catch((e) => console.warn("No se pudo crear la ficha", codigo, e));
        },
        // cambio: de la ficha del servidor (o null) a lo que se escribe (o null). Se repite si otro dispositivo la cambia en medio
        modificarFicha: async (codigo, cambio) => {
            await fs.runTransaction(db, async (t) => {
                const s = await t.get(ref(codigo));
                const escritura = cambio(s.exists() ? ficha(s) : null);
                if (escritura) ponerFicha(t, codigo, escritura, !s.exists());
            });
            return true;
        },
        // Solo cambios confirmados de otros dispositivos: los propios aún pendientes ya están aplicados
        escuchar: (codigo, cb) => {
            const id = ++siguiente;
            escuchas.set(id, fs.onSnapshot(ref(codigo), (s) => {
                if (s.exists() && !s.metadata.hasPendingWrites) cb(ficha(s));
            }, (e) => console.warn("Error escuchando", codigo, e)));
            return id;
        },
        dejar: (id) => {
            const f = escuchas.get(id);
            if (f) { f(); escuchas.delete(id); }
        },
        leerRetrato: async (codigo) => {
            const s = await fs.getDoc(refRetrato(codigo));
            return s.exists() ? JSON.stringify({ hash: s.get("hash") ?? "", imagen: s.get("imagen") ?? null }) : null;
        },

        // ── Imágenes de las notas ──
        subirImagen: async (codigo, hash, imagen) => { await fs.setDoc(refImagen(codigo, hash), { imagen }); return true; },
        bajarImagen: async (codigo, hash) => {
            const s = await fs.getDoc(refImagen(codigo, hash));
            return s.exists() ? s.get("imagen") ?? null : null;
        },

        // ── Campañas (data/campana/Campanas.kt) ──
        crearCampana: async (codigo, datos) => {
            await fs.setDoc(refCampana(codigo), { ...JSON.parse(datos), master: yo(), creado: fs.serverTimestamp() });
            return true;
        },
        actualizarCampana: async (codigo, datos) => { await fs.updateDoc(refCampana(codigo), JSON.parse(datos)); return true; },
        ambientar: async (codigo, ambiente) => { await fs.updateDoc(refCampana(codigo), { ambiente: ambiente ?? null }); return true; },
        // La campaña, al final: mientras existe, las reglas saben quién la dirige
        borrarCampana: async (codigo) => {
            for (const c of [imagenesCampana(codigo), personajesCampana(codigo)]) {
                for (const d of (await fs.getDocsFromServer(c)).docs) await fs.deleteDoc(d.ref);
            }
            await fs.deleteDoc(refCampana(codigo));
            return true;
        },
        leerCampana: async (codigo) => {
            const s = await fs.getDocFromServer(refCampana(codigo));
            return s.exists() ? JSON.stringify(campana(s)) : null;
        },
        // Con los cambios de metadatos: así avisa cuando el servidor confirma que no existe
        escucharCampana: (codigo, cb, alFallar) => {
            const id = ++siguiente;
            escuchas.set(id, fs.onSnapshot(refCampana(codigo), { includeMetadataChanges: true }, (s) => {
                if (s.exists()) cb(JSON.stringify(campana(s)));
                else if (!s.metadata.fromCache) cb("");
            }, (e) => alFallar(String(e))));
            return id;
        },
        escucharDirigidas: (cb, alFallar) => {
            const id = ++siguiente;
            const mias = fs.query(fs.collection(db, "campanas"), fs.where("master", "==", yo()));
            escuchas.set(id, fs.onSnapshot(mias, { includeMetadataChanges: true }, (s) => {
                if (!s.metadata.fromCache) cb(JSON.stringify(s.docs.map(campana)));
            }, (e) => alFallar(String(e))));
            return id;
        },
        inscribir: async (codigo, personaje, nombre, jugador) => {
            await fs.setDoc(fs.doc(personajesCampana(codigo), personaje), { nombre, jugador, dueno: yo(), actualizado: fs.serverTimestamp() });
            return true;
        },
        darDeBaja: async (codigo, personaje) => { await fs.deleteDoc(fs.doc(personajesCampana(codigo), personaje)); return true; },
        escucharPersonajes: (codigo, cb, alFallar) => {
            const id = ++siguiente;
            escuchas.set(id, fs.onSnapshot(personajesCampana(codigo), { includeMetadataChanges: true }, (s) => {
                if (!s.metadata.fromCache) cb(JSON.stringify(s.docs.filter((d) => d.get("dueno") !== yo()).map((d) => d.id)));
            }, (e) => alFallar(String(e))));
            return id;
        },
        enviarImagen: async (codigo, titulo, imagen, ancho, alto) => {
            await fs.setDoc(fs.doc(imagenesCampana(codigo)), { titulo, imagen, ancho, alto, creado: fs.serverTimestamp() });
            return true;
        },
        borrarImagen: async (codigo, id) => { await fs.deleteDoc(fs.doc(imagenesCampana(codigo), id)); return true; },
        // Las horas van en microsegundos, como en Android
        escucharImagenes: (codigo, desde, cb, alFallar) => {
            const id = ++siguiente;
            const hora = new fs.Timestamp(Math.floor(desde / 1e6), (desde % 1e6) * 1000);
            escuchas.set(id, fs.onSnapshot(
                fs.query(imagenesCampana(codigo), fs.where("creado", ">", hora), fs.orderBy("creado")),
                (s) => cb(JSON.stringify(s.docs.map((d) => {
                    const t = d.get("creado");
                    return {
                        id: d.id, titulo: d.get("titulo") ?? "", imagen: d.get("imagen") ?? "", ancho: d.get("ancho") ?? 0, alto: d.get("alto") ?? 0,
                        creado: t ? t.seconds * 1e6 + Math.floor(t.nanoseconds / 1000) : 0
                    };
                }))),
                (e) => alFallar(String(e))
            ));
            return id;
        },

        // ── Susurros (data/campana/Susurros.kt): lo mismo que NubeCampanasFirestore.kt ──
        susurrar: async (codigo, susurro) => {
            const { id, campana, deDm, texto, objeto, imagen, ancho, alto } = JSON.parse(susurro);
            await fs.setDoc(fs.doc(susurros(codigo), id), {
                campana, autor: deDm ? "dm" : "jugador", texto: texto ?? "", objeto: objeto ?? null, imagen: imagen ?? null, ancho: ancho ?? 0, alto: alto ?? 0,
                creado: fs.serverTimestamp(), leido: null, cogido: null, cogidoPor: null
            });
            return true;
        },
        // El filtro no es solo para quien juega: las reglas solo dejan a quien dirige listar los de su campaña
        escucharSusurros: (codigo, campana, cb, alFallar) => {
            const id = ++siguiente;
            escuchas.set(id, fs.onSnapshot(fs.query(susurros(codigo), fs.where("campana", "==", campana)), (s) => cb(JSON.stringify(s.docs.map((d) => {
                // Lo que aún no ha confirmado el servidor lleva la hora de aquí
                const hora = (campo) => {
                    const t = d.get(campo, { serverTimestamps: "estimate" });
                    return t ? t.seconds * 1e6 + Math.floor(t.nanoseconds / 1000) : null;
                };
                return {
                    id: d.id, campana, deDm: d.get("autor") === "dm", texto: d.get("texto") ?? "", objeto: d.get("objeto") ?? null, imagen: d.get("imagen") ?? null,
                    ancho: d.get("ancho") ?? 0, alto: d.get("alto") ?? 0, creado: hora("creado") ?? 0, leido: hora("leido"), cogido: hora("cogido"),
                    cogidoPor: d.get("cogidoPor") ?? null, pendiente: !d.get("creado")
                };
            }))), (e) => alFallar(String(e))));
            return id;
        },
        susurroLeido: async (codigo, id) => { await fs.updateDoc(fs.doc(susurros(codigo), id), { leido: fs.serverTimestamp() }); return true; },
        // Una transacción: si otro dispositivo lo coge a la vez, se repite y ve la marca del otro
        cogerSusurro: (codigo, id, marca) => fs.runTransaction(db, async (t) => {
            const r = fs.doc(susurros(codigo), id), d = await t.get(r);
            if (d.get("cogido")) return d.get("cogidoPor") === marca;
            t.update(r, { cogido: fs.serverTimestamp(), cogidoPor: marca });
            return true;
        }),

        // ── Documentos y PDF de la cuenta (data/documento): lo mismo que NubeDocumentosFirestore.kt ──
        escribirDocumento: async (clave, texto) => { await fs.setDoc(mio("documentos", clave), { texto, actualizado: fs.serverTimestamp() }); return true; },
        borrarDocumento: async (clave) => { await fs.deleteDoc(mio("documentos", clave)); return true; },
        escucharDocumentos: (desde, cb, alFallar) => {
            const id = ++siguiente;
            const hora = new fs.Timestamp(Math.floor(desde / 1e6), (desde % 1e6) * 1000);
            const q = fs.query(fs.collection(db, "cuentas", yo(), "documentos"), fs.where("actualizado", ">", hora), fs.orderBy("actualizado"));
            escuchas.set(id, fs.onSnapshot(q, (s) => {
                cb(JSON.stringify(s.docChanges().filter((c) => c.type !== "removed" && !c.doc.metadata.hasPendingWrites).map((c) => {
                    const t = c.doc.get("actualizado");
                    return { clave: c.doc.id, texto: c.doc.get("texto") ?? "", hora: t ? t.seconds * 1e6 + Math.floor(t.nanoseconds / 1000) : 0 };
                })));
            }, (e) => alFallar(String(e))));
            return id;
        },
        pdfs: async () => {
            const s = await fs.getDocsFromServer(fs.collection(db, "cuentas", yo(), "pdf"));
            return JSON.stringify(Object.fromEntries(s.docs.map((d) => [d.id, d.get("tamano") ?? 0])));
        },
        subirPdf: async (hash, avance) => {
            const pdf = await window.cronicasDocumentos.leerPdf(hash);
            const partes = Math.ceil(pdf.size / PARTE);
            for (let n = 0; n < partes; n++) {
                const trozo = new Uint8Array(await pdf.slice(n * PARTE, (n + 1) * PARTE).arrayBuffer());
                await fs.setDoc(mio("pdf", hash, "partes", String(n)), { datos: fs.Bytes.fromUint8Array(trozo) });
                avance((n + 1) / partes);
            }
            // Al final: mientras no está, para los demás el PDF no ha llegado
            await fs.setDoc(mio("pdf", hash), { tamano: pdf.size, partes, creado: fs.serverTimestamp() });
            return true;
        },
        bajarPdf: async (hash, avance) => {
            const cabecera = await fs.getDocFromServer(mio("pdf", hash));
            if (!cabecera.exists()) return false;
            const partes = cabecera.get("partes"), trozos = [];
            for (let n = 0; n < partes; n++) {
                trozos.push((await fs.getDocFromServer(mio("pdf", hash, "partes", String(n)))).get("datos").toUint8Array());
                avance((n + 1) / partes);
            }
            const pdf = new Blob(trozos, { type: "application/pdf" });
            const suma = new Uint8Array(await crypto.subtle.digest("SHA-256", await pdf.arrayBuffer()));
            if (Array.from(suma, (b) => b.toString(16).padStart(2, "0")).join("") !== hash) throw new Error("El PDF no ha llegado entero");
            await window.cronicasDocumentos.guardarPdf(hash, pdf);
            return true;
        },
        borrarPdf: async (hash) => {
            const cabecera = await fs.getDocFromServer(mio("pdf", hash));
            if (!cabecera.exists()) return true;
            for (let n = 0; n < cabecera.get("partes"); n++) await fs.deleteDoc(mio("pdf", hash, "partes", String(n)));
            await fs.deleteDoc(mio("pdf", hash));
            return true;
        },
        subirImagenCuenta: async (hash, imagen) => { await fs.setDoc(mio("imagenes", hash), { imagen }); return true; },
        bajarImagenCuenta: async (hash) => (await fs.getDoc(mio("imagenes", hash))).get("imagen") ?? null,

        // ── Crónica (data/cronica/Cronica.kt): los mismos documentos que NubeCronicaFirestore.kt ──
        escucharCronica: (cb, alFallar) => {
            const id = ++siguiente;
            let historias, mapa;
            const contar = () => {
                if (!historias || !mapa) return;
                const vivo = (d) => d.get("borrado") !== true;
                const campos = ["campana", "titulo", "texto", "pos", "sesion", "orden", "anio", "autor", "fecha", "uid"];
                cb(JSON.stringify({
                    entradas: historias.docs.filter(vivo).map((d) => ({ id: d.id, ...Object.fromEntries(campos.map((c) => [c, d.get(c) ?? null])) })),
                    borrados: historias.docs.filter((d) => !vivo(d)).map((d) => d.id),
                    campanas: mapa.get("campanas") ?? {}, lugares: mapa.get("lugares") ?? {},
                    confirmada: !historias.metadata.fromCache && !mapa.metadata.fromCache
                }));
            };
            const mal = (e) => alFallar(String(e));
            const dejar = [
                fs.onSnapshot(relatos, { includeMetadataChanges: true }, (s) => { historias = s; contar(); }, mal),
                fs.onSnapshot(mapaCronica, { includeMetadataChanges: true }, (s) => { mapa = s; contar(); }, mal)
            ];
            escuchas.set(id, () => dejar.forEach((f) => f()));
            return id;
        },
        subirCronica: async (diario) => {
            const { entradas, campanas, lugares } = JSON.parse(diario);
            const firma = { editor: yo(), actualizado: fs.serverTimestamp() };
            // Un mapa vacío borraría lo que hay
            const nombres = {
                ...(Object.keys(campanas).length ? { campanas } : {}), ...(Object.keys(lugares).length ? { lugares } : {})
            };
            if (Object.keys(nombres).length) await fs.setDoc(mapaCronica, { ...nombres, ...firma }, { merge: true });
            // Un lote admite 500 escrituras
            for (let i = 0; i < entradas.length; i += 400) {
                const lote = fs.writeBatch(db);
                for (const { id, campana, titulo, texto, pos, sesion, orden, anio, autor, fecha, uid } of entradas.slice(i, i + 400)) {
                    lote.set(fs.doc(relatos, id), {
                        campana, titulo, texto, pos, sesion: Number(sesion), orden: Number(orden), anio: Number(anio), autor, fecha,
                        uid: uid ?? null, borrado: false, ...firma
                    });
                }
                await lote.commit();
            }
            return true;
        },
        borrarRelato: async (id) => { await fs.updateDoc(fs.doc(relatos, id), { borrado: true, editor: yo(), actualizado: fs.serverTimestamp() }); return true; },
    };
}

iniciar().then(
    (api) => { window.cronicasNube = api; window.__resolverNube(api); },
    (e) => { console.warn("Firebase no disponible", e); window.__resolverNube(null); }
);
