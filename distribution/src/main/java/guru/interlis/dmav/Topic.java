package guru.interlis.dmav;

import java.util.Arrays;

/** Short names for the supported DMAV primary models. */
enum Topic {
    Gebaeudeadressen("DMAV_Gebaeudeadressen_V1_1"),
    Bodenbedeckung("DMAV_Bodenbedeckung_V1_1"),
    HoheitsgrenzenAV("DMAV_HoheitsgrenzenAV_V1_0"),
    Rohrleitungen("DMAV_Rohrleitungen_V1_1"),
    Grundstuecke("DMAV_Grundstuecke_V1_1"),
    Einzelobjekte("DMAV_Einzelobjekte_V1_1"),
    Toleranzstufen("DMAV_Toleranzstufen_V1_1"),
    Nomenklatur("DMAV_Nomenklatur_V1_1"),
    FixpunkteKategorie3("DMAV_FixpunkteAVKategorie3_V1_1");

    final String data;

    Topic(String data) {
        this.data = data;
    }

    static Topic named(String name) {
        return Arrays.stream(values()).filter(t -> t.name().equalsIgnoreCase(name) || t.data.equals(name))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Unsupported DMAV topic " + name));
    }
}
