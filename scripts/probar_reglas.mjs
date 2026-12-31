// Prueba firestore.rules contra el emulador de Firestore, sin tocar la base de datos de verdad:
//   java -jar cloud-firestore-emulator.jar --port 8080     (necesita Java 25)
//   node scripts/probar_reglas.mjs
import { readFileSync } from "node:fs";

const BASE = `http://${process.env.FIRESTORE_EMULATOR_HOST ?? "127.0.0.1:8080"}`;
const DB = "projects/demo-cronicas/databases/(default)";
const DOCS = `${DB}/documents`;
const HORA = Symbol("hora del servidor");

const b64 = (o) => Buffer.from(JSON.stringify(o)).toString("base64url");
/** El emulador acepta tokens sin firmar. */
const token = (uid) => (uid === "admin" ? "owner" : `${b64({ alg: "none", typ: "JWT" })}.${b64({ sub: uid, user_id: uid, aud: "demo-cronicas" })}.`);
const pedir = (ruta, uid, cuerpo, method = cuerpo ? "POST" : "GET") => fetch(BASE + ruta, {
    method, headers: uid ? { authorization: `Bearer ${token(uid)}` } : {}, body: cuerpo && JSON.stringify(cuerpo)
});

const valor = (v) => v === null ? { nullValue: null } : Buffer.isBuffer(v) ? { bytesValue: v.toString("base64") } : typeof v === "boolean" ? { booleanValue: v }
    : typeof v === "object" ? { mapValue: { fields: Object.fromEntries(Object.entries(v).map(([k, x]) => [k, valor(x)])) } }
    : typeof v === "number" ? { integerValue: String(v) } : { stringValue: v };
const escritura = ([op, ruta, datos]) => {
    const name = `${DOCS}/${ruta}`;
    if (op === "borra") return { delete: name };
    const normales = Object.entries(datos).filter(([, v]) => v !== HORA);
    return {
        update: { name, fields: Object.fromEntries(normales.map(([k, v]) => [k, valor(v)])) },
        // «pone» sustituye el documento; «cambia» solo toca estos campos
        ...(op === "cambia" ? { updateMask: { fieldPaths: normales.map(([k]) => k) } } : {}),
        updateTransforms: Object.entries(datos).filter(([, v]) => v === HORA).map(([k]) => ({ fieldPath: k, setToServerValue: "REQUEST_TIME" }))
    };
};
/** Todas las escrituras de una vez, como un lote de la app. */
const escribe = (uid, ...ops) => pedir(`/v1/${DOCS}:commit`, uid, { writes: ops.map(escritura) });
const lee = (uid, ruta) => pedir(`/v1/${DOCS}/${ruta}`, uid);
const lista = (uid, padre, coleccion, campo, igual) => pedir(`/v1/${DOCS}${padre}:runQuery`, uid, {
    structuredQuery: {
        from: [{ collectionId: coleccion }],
        ...(campo ? { where: { fieldFilter: { field: { fieldPath: campo }, op: "EQUAL", value: valor(igual) } } } : {})
    }
});

let fallos = 0, hechas = 0;
async function comprueba(esperado, nombre, respuesta, denegado = 403) {
    const r = await respuesta;
    // Leer un documento que no existe da 404 si está permitido
    const permitido = r.ok || r.status === 404;
    const texto = await r.text();
    hechas++;
    if (permitido === esperado && (permitido || r.status === denegado)) return;
    fallos++;
    console.log(`MAL: ${nombre}: ${r.status} ${texto.slice(0, 300)}`);
}
const si = (nombre, r) => comprueba(true, nombre, r);
const no = (nombre, r) => comprueba(false, nombre, r);

const P = "PERSONAJE222", V = "VIEJO2222222", C = "CAMPANA22222", OTRA = "OTRA22222222", H = "a".repeat(64);
const ficha = (dueno, campana, mas = {}) => ({ formato: 1, datos: "{}", retratoHash: "", campana, dueno, actualizado: HORA, ...mas });
const cambios = (campana, mas = {}) => ({ formato: 1, datos: "{1}", retratoHash: "", campana, actualizado: HORA, ...mas });
const vieja = { formato: 1, datos: "{}", retratoHash: "", actualizado: HORA };
const campana = (master) => ({ nombre: "Jueves", icono: "gema", color: null, imagen: null, master, creado: HORA });
const inscrito = (dueno) => ({ nombre: "Ghitano", jugador: "", dueno, actualizado: HORA });
const retrato = { hash: "h", imagen: "AA" };

/** Deja la base de datos con ana (dueña de P, que está en la campaña C), dm (dirige C y OTRA) y un personaje sin dueño. */
async function preparar() {
    await pedir(`/emulator/v1/${DOCS}`, "admin", undefined, "DELETE");
    const r = await escribe("admin",
        ["pone", `campanas/${C}`, campana("dm")], ["pone", `campanas/${OTRA}`, campana("dm")],
        ["pone", `personajes/${P}`, ficha("ana", C)], ["pone", `personajes/${P}/retrato/actual`, retrato], ["pone", `personajes/${P}/imagenes/${H}`, { imagen: "AA" }],
        ["pone", `campanas/${C}/personajes/${P}`, inscrito("ana")],
        ["pone", `personajes/${V}`, vieja], ["pone", `personajes/${V}/retrato/actual`, retrato]);
    if (!r.ok) throw new Error(await r.text());
}

const reglas = await pedir("/emulator/v1/projects/demo-cronicas:securityRules", "admin",
    { rules: { files: [{ name: "firestore.rules", content: readFileSync(new URL("../firestore.rules", import.meta.url), "utf8") }] } }, "PUT");
if (!reglas.ok) throw new Error(`Reglas no válidas: ${await reglas.text()}`);

await preparar();
// ── Leer personajes
await si("la dueña lee su ficha", lee("ana", `personajes/${P}`));
await si("quien dirige la lee", lee("dm", `personajes/${P}`));
await no("otra cuenta no, aunque sepa el código", lee("eva", `personajes/${P}`));
await no("sin sesión no", lee(null, `personajes/${P}`));
await si("leer uno que no existe", lee("eva", "personajes/NADIE2222222"));
await si("la dueña lista los suyos", lista("ana", "", "personajes", "dueno", "ana"));
await no("nadie lista los de otra", lista("eva", "", "personajes", "dueno", "ana"));
// Sin filtro, la regla no encuentra «dueno»: no se devuelve nada, pero el emulador lo cuenta como un error 500
await comprueba(false, "nadie los lista todos", lista("ana", "", "personajes"), 500);
for (const doc of ["retrato/actual", `imagenes/${H}`]) {
    await si(`la dueña lee ${doc}`, lee("ana", `personajes/${P}/${doc}`));
    await si(`quien dirige lee ${doc}`, lee("dm", `personajes/${P}/${doc}`));
    await no(`otra cuenta no lee ${doc}`, lee("eva", `personajes/${P}/${doc}`));
}

// ── Crear y cambiar personajes
await si("crear con retrato", escribe("ana", ["pone", "personajes/NUEVO2222222/retrato/actual", retrato], ["cambia", "personajes/NUEVO2222222", ficha("ana", null)]));
await no("crear a nombre de otra", escribe("eva", ["cambia", "personajes/NUEVO3333333", ficha("ana", null)]));
await no("crear con campos de más", escribe("ana", ["cambia", "personajes/NUEVO4444444", ficha("ana", null, { x: 1 })]));
await si("la dueña cambia la ficha y el retrato", escribe("ana", ["pone", `personajes/${P}/retrato/actual`, retrato], ["cambia", `personajes/${P}`, cambios(C)]));
await si("quien dirige cambia la ficha y el retrato", escribe("dm", ["pone", `personajes/${P}/retrato/actual`, retrato], ["cambia", `personajes/${P}`, cambios(C)]));
await no("otra cuenta no la cambia", escribe("eva", ["cambia", `personajes/${P}`, cambios(C)]));
await no("ni su retrato", escribe("eva", ["pone", `personajes/${P}/retrato/actual`, retrato]));
await no("otra cuenta no se la queda", escribe("eva", ["cambia", `personajes/${P}`, { dueno: "eva" }]));
await no("quien dirige no se la queda", escribe("dm", ["cambia", `personajes/${P}`, { dueno: "dm" }]));
await no("quien dirige no la borra", escribe("dm", ["cambia", `personajes/${P}`, { borrado: true, datos: "" }]));
await no("quien dirige no la pasa a otra campaña", escribe("dm", ["cambia", `personajes/${P}`, cambios(OTRA)]));
await no("la dueña no la regala", escribe("ana", ["cambia", `personajes/${P}`, { dueno: "eva" }]));
await no("una versión 0.7 no le quita la dueña", escribe("ana", ["pone", `personajes/${P}`, vieja]));
await si("la dueña sube una imagen", escribe("ana", ["pone", `personajes/${P}/imagenes/${"b".repeat(64)}`, { imagen: "AA" }]));
await no("otra cuenta no", escribe("eva", ["pone", `personajes/${P}/imagenes/${"c".repeat(64)}`, { imagen: "AA" }]));
await si("quien dirige la saca de la campaña", escribe("dm", ["cambia", `personajes/${P}`, cambios(null)]));
await no("y deja de poder leerla", lee("dm", `personajes/${P}`));
await no("y de cambiarla", escribe("dm", ["cambia", `personajes/${P}`, cambios(null)]));

// ── Borrar
await preparar();
await si("la dueña la borra", escribe("ana", ["cambia", `personajes/${P}`, { borrado: true, datos: "", retratoHash: "", actualizado: HORA }], ["borra", `personajes/${P}/retrato/actual`]));
await si("y sus imágenes", escribe("ana", ["borra", `personajes/${P}/imagenes/${H}`]));
await no("borrada ya no se cambia", escribe("ana", ["cambia", `personajes/${P}`, cambios(C, { borrado: false })]));
await no("quien dirige tampoco", escribe("dm", ["cambia", `personajes/${P}`, cambios(C)]));
await si("la dueña la quita de la campaña", escribe("ana", ["borra", `campanas/${C}/personajes/${P}`]));

// ── Los de antes de las cuentas
await preparar();
await si("se lee con el código", lee("ana", `personajes/${V}`));
await si("y su retrato", lee("ana", `personajes/${V}/retrato/actual`));
await si("la versión 0.7 lo sigue cambiando", escribe("eva", ["pone", `personajes/${V}`, vieja]));
await si("la versión 0.7 crea uno: primero el retrato", escribe("eva", ["pone", "personajes/VIEJO3333333/retrato/actual", retrato]));
await si("y después la ficha", escribe("eva", ["pone", "personajes/VIEJO3333333", vieja]));
await no("no se listan", lista("ana", "", "personajes", "dueno", null));
await no("nadie lo pone a nombre de otra", escribe("eva", ["cambia", `personajes/${V}`, { dueno: "ana", campana: null }]));
await si("ana lo pone a su nombre", escribe("ana", ["cambia", `personajes/${V}`, { dueno: "ana", campana: null }]));
await no("eva ya no puede", escribe("eva", ["cambia", `personajes/${V}`, { dueno: "eva", campana: null }]));
await no("ni cambiarlo con la 0.7", escribe("eva", ["pone", `personajes/${V}`, vieja]));
await no("ni leerlo", lee("eva", `personajes/${V}`));

// ── Campañas
await preparar();
await si("cualquiera lee una con su código", lee("eva", `campanas/${C}`));
await si("quien dirige lista las suyas", lista("dm", "", "campanas", "master", "dm"));
await no("los demás no", lista("eva", "", "campanas", "master", "dm"));
await si("crear una", escribe("eva", ["pone", "campanas/NUEVA2222222", campana("eva")]));
await no("crear una a nombre de otro", escribe("eva", ["pone", "campanas/NUEVA3333333", campana("dm")]));
await si("quien dirige le cambia el nombre", escribe("dm", ["cambia", `campanas/${C}`, { nombre: "Viernes" }]));
await no("los demás no", escribe("ana", ["cambia", `campanas/${C}`, { nombre: "Viernes" }]));
await si("quien dirige le pone una ambientación", escribe("dm", ["cambia", `campanas/${C}`, { ambiente: "batalla" }]));
await si("y le cambia el nombre con ella puesta", escribe("dm", ["cambia", `campanas/${C}`, { nombre: "Sábado" }]));
await si("y la quita", escribe("dm", ["cambia", `campanas/${C}`, { ambiente: null }]));
await no("no vale cualquier cosa", escribe("dm", ["cambia", `campanas/${C}`, { ambiente: "x".repeat(21) }]));
await no("los jugadores no la ponen", escribe("ana", ["cambia", `campanas/${C}`, { ambiente: "batalla" }]));
await no("nadie se la queda", escribe("eva", ["cambia", `campanas/${C}`, { master: "eva" }]));
await si("quien dirige ve sus personajes", lista("dm", `/campanas/${C}`, "personajes"));
await no("los demás no", lista("ana", `/campanas/${C}`, "personajes"));
await si("ana apunta el suyo", escribe("ana", ["pone", `campanas/${C}/personajes/${P}`, inscrito("ana")]));
await no("eva no apunta el de ana", escribe("eva", ["pone", `campanas/${C}/personajes/${P}`, inscrito("eva")]));
await no("ni ana en una campaña que no dice su ficha", escribe("ana", ["pone", `campanas/${OTRA}/personajes/${P}`, inscrito("ana")]));
await no("eva no lo da de baja", escribe("eva", ["borra", `campanas/${C}/personajes/${P}`]));
await si("quien dirige sí", escribe("dm", ["borra", `campanas/${C}/personajes/${P}`]));
const imagen = { titulo: "Mapa", imagen: "AA", ancho: 1, alto: 1, creado: HORA };
await si("quien dirige envía una imagen", escribe("dm", ["pone", `campanas/${C}/imagenes/i1`, imagen]));
await no("los demás no", escribe("ana", ["pone", `campanas/${C}/imagenes/i2`, imagen]));
await si("los jugadores las reciben", lista("ana", `/campanas/${C}`, "imagenes"));
await no("solo quien dirige borra la campaña", escribe("ana", ["borra", `campanas/${C}`]));
await si("quien dirige la borra", escribe("dm", ["borra", `campanas/${C}`]));

// Lo de cada cuenta es solo suyo
const mio = (ruta) => `cuentas/ana/${ruta}`;
const documento = { texto: "{}", actualizado: HORA };
await si("ana guarda un documento", escribe("ana", ["pone", mio("documentos/doc-1"), documento]));
await si("y lo lista", lista("ana", "/cuentas/ana", "documentos"));
await si("y lo borra", escribe("ana", ["borra", mio("documentos/doc-1")]));
await no("eva no lo lee", lee("eva", mio("documentos/doc-1")));
await no("ni lo lista", lista("eva", "/cuentas/ana", "documentos"));
await no("ni lo escribe", escribe("eva", ["pone", mio("documentos/doc-2"), documento]));
await no("sin cuenta no", lee(null, mio("documentos/doc-1")));
// Lo que prepara quien dirige (monstruos, índice, notas, mapa e imágenes) va ahí: ni los jugadores de su campaña lo ven
const delDm = `cuentas/dm/documentos/dm-${C}-0123456789abcdef`;
await si("quien dirige guarda un monstruo", escribe("dm", ["pone", delDm, documento]));
await si("lo cambia", escribe("dm", ["pone", delDm, { ...documento, texto: '{"type":"monstruo"}' }]));
await si("y lo lee", lista("dm", "/cuentas/dm", "documentos"));
await no("un jugador no lo lee", lee("ana", delDm));
await no("ni lista lo que hay", lista("ana", "/cuentas/dm", "documentos"));
await no("ni lo cambia", escribe("ana", ["pone", delDm, documento]));
await no("ni lo borra", escribe("ana", ["borra", delDm]));
await si("quien dirige prepara una imagen", escribe("dm", ["pone", `cuentas/dm/imagenes/${H}`, { imagen: "AA" }]));
await no("un jugador no la ve hasta que se envía", lee("ana", `cuentas/dm/imagenes/${H}`));
await no("ni campos de más", escribe("ana", ["pone", mio("documentos/doc-2"), { ...documento, otro: 1 }]));
const trozo = { datos: Buffer.from("trozo") };
await si("ana sube un trozo de un PDF", escribe("ana", ["pone", mio(`pdf/${H}/partes/0`), trozo]));
await si("y el PDF", escribe("ana", ["pone", mio(`pdf/${H}`), { tamano: 5, partes: 1, creado: HORA }]));
await si("y lo baja", lee("ana", mio(`pdf/${H}/partes/0`)));
await no("eva no lo baja", lee("eva", mio(`pdf/${H}/partes/0`)));
await no("ni lo cambia", escribe("eva", ["pone", mio(`pdf/${H}/partes/0`), trozo]));
await no("un PDF enorme no", escribe("ana", ["pone", mio(`pdf/${H}`), { tamano: 104857601, partes: 1, creado: HORA }]));
await no("ni más trozos de la cuenta", escribe("ana", ["pone", mio(`pdf/${H}/partes/120`), trozo]));
await si("ana sube una foto", escribe("ana", ["pone", mio(`imagenes/${H}`), { imagen: "AA" }]));
await no("eva no la ve", lee("eva", mio(`imagenes/${H}`)));

// La crónica es de todos
const relato = (uid, mas = {}) => ({
    campana: "Una", titulo: "T", texto: "Algo", pos: "107,60", sesion: 1, orden: 1, anio: 622, autor: "Ana", fecha: "30/12/2026", uid: null,
    borrado: false, editor: uid, actualizado: HORA, ...mas
});
await si("ana escribe una historia", escribe("ana", ["pone", "relatos/r1", relato("ana")]));
await si("eva la lee", lista("eva", "", "relatos"));
await si("eva la cambia", escribe("eva", ["cambia", "relatos/r1", { texto: "Otra cosa", editor: "eva", actualizado: HORA }]));
await si("eva la borra", escribe("eva", ["cambia", "relatos/r1", { borrado: true, editor: "eva", actualizado: HORA }]));
await si("y se recupera", escribe("ana", ["pone", "relatos/r1", relato("ana")]));
await no("nadie la elimina del todo", escribe("ana", ["borra", "relatos/r1"]));
await no("nadie firma por otro", escribe("eva", ["pone", "relatos/r2", relato("ana")]));
await no("sin cuenta no se lee", lista(null, "", "relatos"));
await no("sin cuenta no se escribe", escribe(null, ["pone", "relatos/r2", relato("ana")]));
await no("ni un texto enorme", escribe("ana", ["pone", "relatos/r2", relato("ana", { texto: "x".repeat(100001) })]));
await no("ni campos de más", escribe("ana", ["pone", "relatos/r2", relato("ana", { otro: 1 })]));
await no("ni un sitio que no lo es", escribe("ana", ["pone", "relatos/r2", relato("ana", { pos: "aquí" })]));
const mapa = (uid, campanas, lugares) => ({ ...(campanas ? { campanas } : {}), ...(lugares ? { lugares } : {}), editor: uid, actualizado: HORA });
await si("ana crea una campaña", escribe("ana", ["pone", "cronica/mapa", mapa("ana", { Una: "#ff0000" })]));
await si("eva añade otra y recoloca un lugar", escribe("eva", ["pone", "cronica/mapa", mapa("eva", { Una: "#ff0000", Dos: "#00ff00" }, { Robleda: "10,10" })]));
await si("y todos lo leen", lee("ana", "cronica/mapa"));
await no("nadie quita una campaña", escribe("ana", ["pone", "cronica/mapa", mapa("ana", { Una: "#ff0000" }, { Robleda: "10,10" })]));
await no("ni los lugares", escribe("ana", ["pone", "cronica/mapa", mapa("ana", { Una: "#ff0000", Dos: "#00ff00" })]));
await no("ni lo elimina", escribe("ana", ["borra", "cronica/mapa"]));
await no("sin cuenta no se lee", lee(null, "cronica/mapa"));
await no("no hay más documentos", escribe("ana", ["pone", "cronica/otro", mapa("ana", { Una: "#ff0000" })]));

console.log(fallos ? `${fallos} de ${hechas} comprobaciones mal` : `${hechas} comprobaciones, todas bien`);
process.exit(fallos ? 1 : 0);
