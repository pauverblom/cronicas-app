package io.github.pauverblom.cronicas.data.cronica

/*
 * Vermigor. Su mapa no trae cuadrícula: la dibuja scripts/generar_vermigor.py, colocada para que cada ciudad y cada
 * castillo caiga en el centro de su hexágono. Lo que hay en cada uno se sacó una vez de la imagen, por los colores y
 * calcando fronteras, ríos y montañas; los bosques y los montes van con su nombre.
 */
internal val LEYENDA_VERMIGOR by lazy {
    Leyenda(
        Mapa.VERMIGOR,
        terrenos = listOf(
            "Llanura", "Alta mar", "Aguas costeras", "Desierto de Azmatara", "Montes Garvai", "Bosque de Hardyff",
            "Bosque de Machwynn", "Cadena montañosa", "Montes Bathely", "Bosque de Glavan", "Bosque de Brithwell",
            "Montes Morbythe", "Montes Iastovast", "Bosque de Baljesti", "Bosque de Orasti", "Bosque de Galanest",
            "Montes Ingaresti", "Montes Glengoeven", "Bosque de Gourie", "Lago", "Colinas", "Montaña",
            "Bosque de Halweed", "Bosque de Corbu", "Bosque de Sanzel"
        ),
        pasos = listOf(listOf("Costa"), listOf("Costa", "Río"), listOf("Río"), listOf("Lago")),
        reinos = listOf(
            "Kyrinnea", "Mourntall", "Osmandur", "Svarog", "Svaria", "Vasarov", "Khavarshar"
        ),
        sitios = listOf(
            "Ciudad" to "538,13 543,12 535,17 538,17 565,16 546,18 546,21 542,21 553,21 557,23 563,24 538,26 533,24 525,22 524,25 532,28 516,27 521,30 525,32 518,34 528,34 515,38 522,40 549,29 547,31 538,32 550,34 538,35 540,36 560,35 562,36 558,39 565,29",
            "Castillo" to "540,15 557,22 550,25 532,27 548,28 542,34 543,37",
            "Alcázar" to "563,18 551,35",
            "Fortaleza" to "564,23 554,25 527,36 520,38",
            "Monasterio" to "536,38",
            "Oasis" to "559,30"
        ),
        terreno = ".476B16.35B17.34B14C2.26B21C5.25B14C4BC5A4C4.19B13C9A9C2B.17B12C3A2C3A5L2A4C2.18B12C2A11L3A4C2.17B11C2AGA3GA" +
            "5L5A3C.18B11C2AG2A9L5A2C2.17B10C2AG5A10L2A2C.18B10C2AG7A4KAK3LA3C.17B10C2G8A4K4A5.18B10C2A3GAG4A4K4A5.17B10C" +
            "2A14K3A4.18B11C2A6FAF2A3K3A5.17B11C3A4F5A2K3A5.18B12C3A2F6AVAKA7.17B13C3AF5A2VA8.18B14C2A2F3A13.17B13C2A2F4A" +
            "2I3A7.18B7C3B3C3AF4AI5A6C.17B6C4B2C4A5I5A6C.18B6C2AC2BC2A2CA4I4AE2A3C3.17B5C2AC5A7I3A2E4A2C2.18B5C2A2C6A5I2A" +
            "2JAE4AC2B.17B5C2SA2C5A5IAJ3E4A2C2.18B2C5S2AC2BC3A6J3AE4A2C2.17BC5ASAC2BC2A7J3AE5AC2.18BC2A7C4A7J3AE5A2C2.17C" +
            "2A7C4A7J3A2E5AC2.18C2AWA4C5A4UA3J3AE6AC2.17C2WA4C5A4UA3JA4EAE3AC2.18C2A3C8A4UA2J2AJA2EAEAEC2B.17CAR2AC5A5OA6" +
            "YTA3E2AC3.18C2AR2C2BC2A5O2A2XA3T2A3EA2C3.17C2RC3B2C2A4O3A2XAP2A4E2A3C.18BC5B2C2A5O2A5PA5EA4C.17BC3B2C3A5O2A3" +
            "QAP2A9C.18B6C3A6OHA2QAP2A9C2.17B5C2A7H3A14C2.18B5C2A5H5A2QA3M3A6C2.17B4C2A4H6A3QAM4A7C.18B5C2A3H5A4QAM3A8C2." +
            "17B5C2A2H4A2HA2QAM2A10C.18B6C3A3NA2HA3QAMA4D2A4C2.17B6C2A3N3A8D6A4C.18B6C2A2N4AHA5D8A3C2.17B6C3AN3A4D12A2C2." +
            "18B7C3AN2A4D5TD7A2C2.17B7C3A6D13A2C2.18B6C4A7D12A3C2.17B5C3A8D12A3C2.18B5C2A10D12A3C2.17B5C2A11D5AD4A3C2.18B" +
            "5C2A12D2A5D2A4C2.17B5C3A24C.18B6C2A12CA11C2.17B5C2A12CA8C.22B5C2A12C2A4C5.21B4C2A7C8A3C5.31C13A2C2B4.30C5B6C" +
            "5B4.32B11C4B5.421",
        pasa = ".693A4.A3.43A.7A.34A5BA.10A.33A.4C.43A.6C2.10A.31A.8C.10A.39C.51C.9A.29A.9C2.9A.30A.10C.39A.10C.51C.40A.8C2." +
            "6C.34A.14C3.46C2.37A.11C2.35A.11C2.4A.33A.11C.4A.49A.26A2.5A2.15A.25A.A.4A.A2.13A.28A.5A.16A.25A4.5AC5.36A2." +
            "2A.4A2.14A.22A3.2CA.3A.17A.21A.2A.2CA.4A.37A.4C2A.3A2.17A.21A.2C2A2.22A.20A.4A.5A.40A.2A2.4A.A.17A.20A.2A.4A" +
            ".14D.4A2.22A3.4A.13C.7A.20A3.5A.12CD.7A.22A.6A.11C.5C.3A.27A.11C3.2C5B.28A.11C.C4.2C.28A2.11C.10A.39C2.35A.1" +
            "2C.11A.25A.11C2.12A.25A.7C3.13A.27A.23A.49A.27A.22A.40D2.8A.50A.29A.20A.28A2.20A.26A.23A.26A.23A.25A.24A.76A" +
            "2.12A.10A.38A.A.9A.25A.11A.7A3.28A.10A2.6A.34A7.4A.2A.36A.12A2.529",
        reino = ".695B4.45B9.35B2.3B11.34B18.32B19.32B19.31B20.31B21.30B21.30B22.29B21.31B21.31B19.33B18F.33B14F3.34B14F4.32B" +
            "14F4.34B12F5.34B11F5.27A.5B2.B9F5.27A.5B11EF6.27A2.6B9E2F5.27A3.5B7E3F6.27A3.6C3B2E4F7.25A3.5C5E6F6.23A7.4C6" +
            "E5F7.21A7.4C6E5F7.22A6.5C6E6F7.21A5.5C6E6F7.22A3.8C6E6F6.21A4.5C8E7F5.23A3.5C9E7F5.22A.7C8E8F6.29C8E8F7.27C9" +
            "E8F6.28C9E9F5.26C10DE9G4.27C10D2E8G5.25C10D4E4G8.26C8D5E3G9.26C5D8E2G10.28C2D9E2G10.27D12G12.27D10G14.28D7G1" +
            "5.30D6G16.29D5G16.30G22.27G23.27G25.26G24.27G25.27G24.27G12.G11.26G12.G8.30G12.2G4.32G7.8G3.49G2.529"
    )
}

/** Los lugares con nombre de Vermigor, en el centro de su hexágono. */
internal val LUGARES_VERMIGOR: List<Lugar> = listOf(
    Lugar("Dumbougth", 1602f, 631f, false, "", Mapa.VERMIGOR),
    Lugar("Thelur", 1811f, 606f, false, "", Mapa.VERMIGOR),
    Lugar("Feldy", 1476f, 849f, false, "", Mapa.VERMIGOR),
    Lugar("Crieff", 1602f, 824f, false, "", Mapa.VERMIGOR),
    Lugar("Castillo de Berwick", 1686f, 727f, false, "", Mapa.VERMIGOR),
    Lugar("Ramadeh", 2734f, 800f, false, "", Mapa.VERMIGOR),
    Lugar("Alcázar de Qasalpur", 2650f, 897f, false, "", Mapa.VERMIGOR),
    Lugar("Traicova", 1937f, 873f, false, "", Mapa.VERMIGOR),
    Lugar("Golesh", 1937f, 1018f, false, "", Mapa.VERMIGOR),
    Lugar("Stejaru", 1769f, 1018f, false, "", Mapa.VERMIGOR),
    Lugar("Slovovia", 2231f, 1042f, false, "", Mapa.VERMIGOR),
    Lugar("Castillo de Ildikó", 2398f, 1091f, false, "", Mapa.VERMIGOR),
    Lugar("Argovei", 2398f, 1139f, false, "", Mapa.VERMIGOR),
    Lugar("Fortaleza de Banahadar", 2692f, 1115f, false, "", Mapa.VERMIGOR),
    Lugar("Dasthera", 2650f, 1187f, false, "", Mapa.VERMIGOR),
    Lugar("Castillo de Bradvari", 2105f, 1212f, false, "", Mapa.VERMIGOR),
    Lugar("Fortaleza de Braveni", 2272f, 1212f, false, "", Mapa.VERMIGOR),
    Lugar("Garatescu", 1602f, 1260f, false, "", Mapa.VERMIGOR),
    Lugar("Swasul", 1392f, 1187f, false, "", Mapa.VERMIGOR),
    Lugar("Dryfond", 1057f, 1091f, false, "", Mapa.VERMIGOR),
    Lugar("Trecwnham", 1015f, 1212f, false, "", Mapa.VERMIGOR),
    Lugar("Castillo Lawestry", 1350f, 1308f, false, "", Mapa.VERMIGOR),
    Lugar("Creiwich", 1350f, 1357f, false, "", Mapa.VERMIGOR),
    Lugar("Clatterwyd", 680f, 1308f, false, "", Mapa.VERMIGOR),
    Lugar("Morowen", 889f, 1478f, false, "", Mapa.VERMIGOR),
    Lugar("Borthwyth", 1057f, 1575f, false, "", Mapa.VERMIGOR),
    Lugar("Haversford", 763f, 1647f, false, "", Mapa.VERMIGOR),
    Lugar("Armanby", 1183f, 1647f, false, "", Mapa.VERMIGOR),
    Lugar("Fortaleza Cribyter", 1141f, 1768f, false, "", Mapa.VERMIGOR),
    Lugar("Fortaleza Gorlech", 847f, 1841f, false, "", Mapa.VERMIGOR),
    Lugar("Puerto Trimwell", 638f, 1865f, false, "", Mapa.VERMIGOR),
    Lugar("Gwanvil", 931f, 1938f, false, "", Mapa.VERMIGOR),
    Lugar("Castillo Ferencz", 2021f, 1357f, false, "", Mapa.VERMIGOR),
    Lugar("Gärgovi", 2063f, 1429f, false, "", Mapa.VERMIGOR),
    Lugar("Varsag", 1979f, 1526f, false, "", Mapa.VERMIGOR),
    Lugar("Ostrea", 1602f, 1550f, false, "", Mapa.VERMIGOR),
    Lugar("Ditröu", 2105f, 1647f, false, "", Mapa.VERMIGOR),
    Lugar("Castillo de Varania", 1769f, 1647f, false, "", Mapa.VERMIGOR),
    Lugar("Galärasi", 1602f, 1696f, false, "", Mapa.VERMIGOR),
    Lugar("Stroni", 1686f, 1744f, false, "", Mapa.VERMIGOR),
    Lugar("Monasterio de la Luz", 1518f, 1841f, false, "", Mapa.VERMIGOR),
    Lugar("Castillo de Staro", 1811f, 1817f, false, "", Mapa.VERMIGOR),
    Lugar("Alcázar de Khand", 2147f, 1720f, false, "", Mapa.VERMIGOR),
    Lugar("Panagare", 2524f, 1696f, false, "", Mapa.VERMIGOR),
    Lugar("Khundatta", 2608f, 1744f, false, "", Mapa.VERMIGOR),
    Lugar("Chamtahara", 2440f, 1889f, false, "", Mapa.VERMIGOR),
    Lugar("Shinkwar", 2734f, 1429f, false, "", Mapa.VERMIGOR),
    Lugar("Oasis de Adadara", 2482f, 1478f, false, "", Mapa.VERMIGOR),
    Lugar("Lacul Dragan", 1853f, 1550f, false, "", Mapa.VERMIGOR)
)
