package io.github.marcbalastegui.busybusiness.core.life;

import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * Names for villagers, in a style for each biome (DESIGN.md 6). They are made up and the same in every language.
 * Biomes without their own style use the plains'.
 */
public final class Names {
    private Names() {}

    public static final String PLAINS = "plains";

    private record Style(List<String> given, List<String> surnames) {}

    private static Style style(String given, String surnames) {
        return new Style(List.of(given.split(" ")), List.of(surnames.split(" ")));
    }

    private static final Map<String, Style> STYLES = Map.of(
            PLAINS, style("Alba Bruno Celia Dario Elma Fabio Gala Hugo Iria Jano Lena Marlo Nela Otto Petra Quino Rosa "
                            + "Silvo Tilda Urso Vera Wilmo Alda Beno Clara Duna Emilo Flora Gildo Irma",
                    "Trigal Molina Pradera Zarzal Corral Campo Espiga Vallejo Pajar Surco Hinojo Roble Arroyo Cebada "
                            + "Tapia Colmena Huerta Ribera Olmo Retama"),
            "desert", style("Azmar Belis Cadir Dalia Eshan Farah Galim Hadra Izel Jamar Kalia Lazir Mirza Nahar Omira "
                            + "Qadim Rashel Samir Tahira Umar Yazmo Zaira Asfar Bahira Dunas Halim Karima Nadir Sahra Zoram",
                    "Almazor Benduna Calizar Adobar Oasim Palmar Sirocco Arenal Zocar Datilar Alcazaz Nuradin "
                            + "Cantarim Medanor Salitral Azulej Qantar Jarifa Simumar Tamarix"),
            "savanna", style("Abeni Bako Chima Dayo Ekene Fola Goma Hasani Imani Jabo Keba Lindo Mosi Nala Oba Panya "
                            + "Rudo Sanaa Tendo Uzuri Wema Yaro Zola Asha Bomani Dalila Kito Maru Neema Simo",
                    "Acaciar Barobo Lomaseca Termitar Baobal Herbalta Marabor Ocrear Tamboro Solano Cabrial "
                            + "Espinar Polvazar Sabanero Tierrarroja Vientoalto Zancar Calabazo Mijar Sombral"),
            "snowy", style("Aska Bjorn Dagna Eirik Freya Gunnar Hilda Ivar Jorun Kettil Liv Magnar Norna Olaf Ragna "
                            + "Sigurd Torva Ulf Vigga Yrsa Arvid Brenna Einar Gerda Halvar Inga Leif Runa Sten Tyra",
                    "Nevasur Hielmar Ventisker Glaciar Fjordal Escarchel Aludar Osblanc Renoval Trineor Carambar "
                            + "Inverniz Auroral Pelliza Ballenar Narvalo Copober Ventisco Lobogris Zorronev"),
            "taiga", style("Anouk Boris Cedra Danil Elka Fedor Greta Hanno Ilsa Janek Katia Lev Milena Nikol Olga Pavel "
                            + "Rada Stani Tanya Uliana Vadim Yelka Zoran Alisa Bogdan Dasha Goran Irina Marek Sonya",
                    "Abetal Pinoch Musgar Setal Resinar Osmar Bayal Helechar Cornamus Humedal Tocones Lenar Zarpar "
                            + "Neblinar Alcesio Raigosa Turbal Grosell Hongal Serbal"),
            // The people of the west (Marc, 27 Dec), which is no biome's.
            "west", style("Abel Benita Cleto Delia Eliseo Fermina Gaspar Honoria Isaura Jacinto Lucinda Macario Nicasia Olegario "
                            + "Perla Remigio Socorro Tobias Ursina Virgilio Amparo Baldomero Carmelo Dorotea Evaristo Ines Leandro "
                            + "Matilda Rufino Zenon",
                    "Herrada Polvareda Lazo Espuela Rancher Minero Carreta Barranco Coyotera Galope Vaquero Montura Pepita "
                            + "Tranquera Chaparro Yunquera Cantera Alforja Potrero Riendas"),
            // The people of the rich village: a proposal.
            "rich", style("Adelaida Alonso Aurelia Bernarda Casimiro Clotilde Constanza Diego Eleonora Ernesto Eugenia Federico "
                            + "Genoveva Gonzalo Hortensia Ignacio Isabela Leopoldo Leonor Lorenzo Mariana Maximo Octavia Patricio "
                            + "Rafaela Rodrigo Teodora Ulises Victoria Ximena",
                    "Altamira Belmonte Casanova Condal Duquesne Escudero Florida Galante Marqués Miraflor Montenegro Palacios "
                            + "Peñalta Quintana Solariega Torrealba Valdeoro Villamayor Vistahermosa Monteclaro"),
            // The people of the tribe, made up as they are: a proposal.
            "tribe", style("Arual Bimo Brisa Cacao Cuya Doru Eluma Fronda Guaco Hojita Ibula Jambo Liana Lumo Milo Nilu Orqui "
                            + "Pluma Quena Ramo Rocio Savia Semi Tuca Umbela Vaina Yema Zumo Lirio Bruma",
                    "Hojaverde Ramalta Bambuar Lianera Plumarroja Riohondo Tamboril Cacaotal Barrofino Guacamar Raizlarga "
                            + "Nidoalto Aguaclara Copaverde Semillar Brumal Cortezal Luciernar Helechal Troncoso"));

    /** Village names (DESIGN.md 6: "nombres propios para aldeas"), two halves in the biome's style. */
    private static final Map<String, List<List<String>>> PLACES = Map.of(
            PLAINS, List.of(List.of("Val", "Fuente", "Campo", "Vega", "Monte", "Prado", "Robledo", "Villa", "Olmeda", "Trigue"),
                    List.of("hondo", "clara", "llano", "verde", "rubio", "alto", " del Río", "serena", " de Arriba", "ral")),
            "desert", List.of(List.of("Al", "Bena", "Cala", "Medi", "Zar", "Qasa", "Dura", "Sali", "Tama", "Oas"),
                    List.of("mazar", "duna", "rif", "nar", "hara", "bir", "zul", "mira", "dir", "ira")),
            "savanna", List.of(List.of("Baoba", "Acacia", "Mara", "Tembo", "Simba", "Zawa", "Koro", "Lomba", "Ngo", "Seca"),
                    List.of("lta", "nde", "roja", "wi", "ra", "ndo", "zi", "mbe", "ta", "lona")),
            "snowy", List.of(List.of("Nev", "Hiel", "Frost", "Glac", "Blanc", "Isk", "Vind", "Skar", "Norr", "Kald"),
                    List.of("heim", "vik", "dal", "fjord", "holm", "ness", "berg", "stad", "lund", "mark")),
            "taiga", List.of(List.of("Pin", "Abet", "Bor", "Kedr", "Sosn", "Mus", "Lis", "Ryab", "Yel", "Tuman"),
                    List.of("ovka", "ar", "ograd", "ino", "ovo", "osk", "ets", "ava", "evo", "yar")),
            "west", List.of(List.of("Polvo", "Barranco", "Arroyo", "Cerro", "Pozo", "Rancho", "Mesa", "Paso", "Llano", "Cruce"),
                    List.of(" Seco", " Rojo", " Quemado", " del Coyote", " Perdido", " del Cuervo", " Hondo", " de la Plata", " Largo", " del Yunque")),
            "rich", List.of(List.of("Palacio", "Jardines", "Real", "Villa", "Quinta", "Alameda", "Corte", "Monte", "Fuente", "Mirador"),
                    List.of(" del Rey", " de la Reina", " del Conde", " de Plata", " de Oro", " Alta", " del Duque", " de la Rosa", " del Cisne", " de Marfil")),
            "tribe", List.of(List.of("Arua", "Bimba", "Cuya", "Lumo", "Morla", "Nili", "Orqui", "Sulua", "Tambo", "Yema"),
                    List.of("ra", "bo", "la", " Alto", " del Agua", "mi", " Verde", "ru", "ta", " de las Ramas")));

    /** A village's name, the same for the same seed. */
    public static String place(String culture, long seed) {
        List<List<String>> parts = PLACES.getOrDefault(culture, PLACES.get(PLAINS));
        java.util.Random random = new java.util.Random(seed);
        String first = parts.get(0).get(random.nextInt(parts.get(0).size()));
        String second = parts.get(1).get(random.nextInt(parts.get(1).size()));
        return (first + second).replace("lll", "ll"); // Vall and llano
    }

    public static String given(String culture, RandomGenerator random) {
        List<String> all = of(culture).given;
        return all.get(random.nextInt(all.size()));
    }

    public static String surname(String culture, RandomGenerator random) {
        List<String> all = of(culture).surnames;
        return all.get(random.nextInt(all.size()));
    }

    private static Style of(String culture) { return STYLES.getOrDefault(culture, STYLES.get(PLAINS)); }
}
