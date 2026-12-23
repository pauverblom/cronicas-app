// Sincronización con Firestore para la versión web: los mismos documentos que la app Android
// (personajes/{codigo} y personajes/{codigo}/retrato/actual). Sin window.FIREBASE_CONFIG no hace nada.
const VERSION = "10.14.1";
const base = "https://www.gstatic.com/firebasejs/" + VERSION + "/";

async function iniciar() {
    const cfg = window.FIREBASE_CONFIG;
    if (!cfg) return null;
    const { initializeApp } = await import(base + "firebase-app.js");
    const { getAuth, signInAnonymously } = await import(base + "firebase-auth.js");
    const fs = await import(base + "firebase-firestore.js");
    const app = initializeApp(cfg);
    const auth = getAuth(app);
    const db = fs.initializeFirestore(app, { localCache: fs.persistentLocalCache() });
    const ref = (codigo) => fs.doc(db, "personajes", codigo);
    const refRetrato = (codigo) => fs.doc(db, "personajes", codigo, "retrato", "actual");
    const refImagen = (codigo, hash) => fs.doc(db, "personajes", codigo, "imagenes", hash);
    const refMesa = (codigo) => fs.doc(db, "mesas", codigo);
    const imagenesMesa = (codigo) => fs.collection(db, "mesas", codigo, "imagenes");
    const ficha = (s) => JSON.stringify({ formato: s.get("formato") ?? 0, datos: s.get("datos") ?? "", retratoHash: s.get("retratoHash") ?? "" });
    const escuchas = new Map();
    let siguiente = 0;

    return {
        // Sesión anónima (se recuerda entre visitas)
        sesion: async () => {
            await auth.authStateReady();
            if (!auth.currentUser) await signInAnonymously(auth);
            return true;
        },
        leer: async (codigo) => {
            const s = await fs.getDocFromServer(ref(codigo));
            return s.exists() ? ficha(s) : null;
        },
        escribir: (codigo, formato, datos, retratoHash) => {
            fs.setDoc(ref(codigo), { formato, datos, retratoHash, actualizado: fs.serverTimestamp() })
                .catch((e) => console.warn("No se pudo subir la ficha", codigo, e));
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
        escribirRetrato: (codigo, hash, imagen) => {
            fs.setDoc(refRetrato(codigo), { hash, imagen: imagen || null })
                .catch((e) => console.warn("No se pudo subir el retrato", codigo, e));
        },

        // ── Imágenes de las notas ──
        subirImagen: async (codigo, hash, imagen) => { await fs.setDoc(refImagen(codigo, hash), { imagen }); return true; },
        bajarImagen: async (codigo, hash) => {
            const s = await fs.getDoc(refImagen(codigo, hash));
            return s.exists() ? s.get("imagen") ?? null : null;
        },

        // ── Mesas (data/mesa/Mesas.kt) ──
        crearMesa: async (codigo, nombre) => {
            await fs.setDoc(refMesa(codigo), { nombre, master: auth.currentUser.uid, creado: fs.serverTimestamp() });
            return true;
        },
        nombreMesa: async (codigo) => {
            const s = await fs.getDocFromServer(refMesa(codigo));
            return s.exists() ? s.get("nombre") ?? "" : null;
        },
        enviarImagen: async (codigo, titulo, imagen, ancho, alto) => {
            await fs.setDoc(fs.doc(imagenesMesa(codigo)), { titulo, imagen, ancho, alto, creado: fs.serverTimestamp() });
            return true;
        },
        borrarImagen: async (codigo, id) => { await fs.deleteDoc(fs.doc(imagenesMesa(codigo), id)); return true; },
        // Las horas van en microsegundos, como en Android
        escucharMesa: (codigo, desde, cb, alFallar) => {
            const id = ++siguiente;
            const hora = new fs.Timestamp(Math.floor(desde / 1e6), (desde % 1e6) * 1000);
            escuchas.set(id, fs.onSnapshot(
                fs.query(imagenesMesa(codigo), fs.where("creado", ">", hora), fs.orderBy("creado")),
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
        // Trae la última ficha del servidor; null si no existe o si hay cambios propios sin confirmar
        leerConfirmada: async (codigo) => {
            const s = await fs.getDocFromServer(ref(codigo));
            return s.exists() && !s.metadata.hasPendingWrites ? ficha(s) : null;
        }
    };
}

iniciar().then(
    (api) => { window.cronicasNube = api; window.__resolverNube(api); },
    (e) => { console.warn("Firebase no disponible", e); window.__resolverNube(null); }
);
