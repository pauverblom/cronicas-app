// Los documentos de quien dirige y sus PDF, en su propia base de datos de IndexedDB: «textos» (clave → texto) y
// «pdf» (SHA-256 → Blob). Los PDF los pinta pdf.js (carpeta pdfjs/), que se carga la primera vez que hace falta.
window.cronicasDocumentos = (function () {
    var abierta = null;
    function abrir() {
        if (!abierta) {
            abierta = new Promise(function (resolver, rechazar) {
                var r = indexedDB.open("cronicas-documentos", 1);
                r.onupgradeneeded = function () { r.result.createObjectStore("textos"); r.result.createObjectStore("pdf"); };
                r.onsuccess = function () { resolver(r.result); };
                r.onerror = function () { abierta = null; rechazar(r.error); };
            });
        }
        return abierta;
    }
    function pedir(almacen, modo, hacer) {
        return abrir().then(function (db) {
            return new Promise(function (resolver, rechazar) {
                var t = db.transaction(almacen, modo), r = hacer(t.objectStore(almacen));
                t.oncomplete = function () { resolver(r.result); };
                t.onerror = t.onabort = function () { rechazar(t.error); };
            });
        });
    }

    var pdfjs = null;
    function cargarPdfjs() {
        if (!pdfjs) {
            var base = new URL("pdfjs/", document.baseURI).href;
            pdfjs = import(base + "pdf.min.mjs").then(function (m) {
                m.GlobalWorkerOptions.workerSrc = base + "pdf.worker.min.mjs";
                return function (datos) {
                    return m.getDocument({
                        data: datos, wasmUrl: base + "wasm/", iccUrl: base + "iccs/", standardFontDataUrl: base + "standard_fonts/",
                        cMapUrl: base + "cmaps/", isEvalSupported: false
                    }).promise;
                };
            });
            pdfjs.catch(function () { pdfjs = null; });
        }
        return pdfjs;
    }

    // Solo uno abierto a la vez: un módulo escaneado puede ocupar mucha memoria
    var actual = { hash: null, doc: null };
    function cerrar() {
        if (actual.doc) actual.doc.then(function (d) { return d.loadingTask.destroy(); }).catch(function () {});
        actual = { hash: null, doc: null };
    }
    function documento(hash) {
        if (actual.hash !== hash) {
            cerrar();
            var doc = Promise.all([cargarPdfjs(), pedir("pdf", "readonly", function (s) { return s.get(hash); })]).then(function (l) {
                if (!l[1]) throw new Error("Falta el PDF");
                return l[1].arrayBuffer().then(function (b) { return l[0](new Uint8Array(b)); });
            });
            actual = { hash: hash, doc: doc };
            doc.catch(function () { if (actual.doc === doc) actual = { hash: null, doc: null }; });
        }
        return actual.doc;
    }

    var elegidos = {}, siguiente = 1;

    async function importar(archivo) {
        var datos = await archivo.arrayBuffer();
        var suma = new Uint8Array(await crypto.subtle.digest("SHA-256", datos));
        var hash = Array.from(suma, function (b) { return b.toString(16).padStart(2, "0"); }).join("");
        // pdf.js se queda con los datos que recibe: el archivo se guarda aparte
        var doc = await (await cargarPdfjs())(new Uint8Array(datos)), medidas = [];
        try {
            for (var i = 1; i <= doc.numPages; i++) {
                var v = (await doc.getPage(i)).getViewport({ scale: 1 });
                medidas.push([v.width, v.height]);
            }
        } finally { doc.loadingTask.destroy(); }
        await pedir("pdf", "readwrite", function (s) { return s.put(new Blob([archivo], { type: "application/pdf" }), hash); });
        return JSON.stringify({ hash: hash, medidas: medidas });
    }

    async function pintar(hash, numero, ancho) {
        var pagina = await (await documento(hash)).getPage(numero + 1);
        var v = pagina.getViewport({ scale: ancho / pagina.getViewport({ scale: 1 }).width });
        var canvas = document.createElement("canvas");
        canvas.width = Math.round(v.width); canvas.height = Math.round(v.height);
        await pagina.render({ canvas: canvas, viewport: v, background: "#ffffff" }).promise;
        pagina.cleanup();
        var url = canvas.toDataURL("image/jpeg", 0.93);
        // iOS tarda en soltar la memoria de un canvas si no se vacía
        canvas.width = canvas.height = 0;
        return url.substring(url.indexOf(",") + 1);
    }

    return {
        leer: function (k) { return pedir("textos", "readonly", function (s) { return s.get(k); }).then(function (v) { return v === undefined ? null : v; }); },
        guardar: function (k, t) { return pedir("textos", "readwrite", function (s) { return s.put(t, k); }).then(function () { return true; }); },
        borrar: function (k) { return pedir("textos", "readwrite", function (s) { return s.delete(k); }).then(function () { return true; }); },
        claves: function () { return pedir("textos", "readonly", function (s) { return s.getAllKeys(); }).then(function (c) { return JSON.stringify(c); }); },
        limpiarPdf: function (enUso) {
            var quedan = JSON.parse(enUso);
            if (actual.hash && quedan.indexOf(actual.hash) < 0) cerrar();
            return pedir("pdf", "readonly", function (s) { return s.getAllKeys(); }).then(function (c) {
                return Promise.all(c.filter(function (h) { return quedan.indexOf(h) < 0; }).map(function (h) {
                    return pedir("pdf", "readwrite", function (s) { return s.delete(h); });
                }));
            }).then(function () { return true; });
        },
        // El PDF como Blob, para nube.js
        leerPdf: function (hash) { return pedir("pdf", "readonly", function (s) { return s.get(hash); }).then(function (v) { return v || null; }); },
        guardarPdf: function (hash, blob) { return pedir("pdf", "readwrite", function (s) { return s.put(blob, hash); }).then(function () { return true; }); },
        tamanoPdf: function (hash) { return pedir("pdf", "readonly", function (s) { return s.get(hash); }).then(function (v) { return v ? v.size : null; }); },
        /** JSON {"nombre", "clave"} o null si se cancela. Hay que llamarlo dentro del toque. */
        elegirPdf: function () {
            return new Promise(function (resolver) {
                var input = document.createElement("input");
                input.type = "file"; input.accept = "application/pdf,.pdf"; input.style.display = "none";
                document.body.appendChild(input);
                input.addEventListener("change", function () {
                    var f = input.files && input.files[0];
                    document.body.removeChild(input);
                    if (!f) { resolver(null); return; }
                    elegidos[siguiente] = f;
                    resolver(JSON.stringify({ nombre: f.name, clave: siguiente++ }));
                });
                input.addEventListener("cancel", function () { document.body.removeChild(input); resolver(null); });
                input.click();
            });
        },
        importarPdf: function (clave) {
            var f = elegidos[clave];
            delete elegidos[clave];
            return importar(f).catch(function (e) { console.warn("PDF", e); return null; });
        },
        paginaPdf: function (hash, numero, ancho) {
            return pintar(hash, numero, ancho).catch(function (e) { console.warn("Página de PDF", e); return null; });
        }
    };
})();
