package rs.taksiglas.zajecar

import java.text.Normalizer

/**
 * Spisak ulica naselja Zaječar (486 naziva, izvor: Adresni registar RGZ)
 * i pretraga po delu imena. Radi bez interneta.
 */
object UliceZajecar {

    /** Sve ulice, onim redom kojim su u spisku. */
    val SVE: List<String> = """
1. maja
13. maja
1300 Kaplara
14. srpske udarne brigade
22. decembra
23. divizije
25. maja
27. marta
29. novembra
5. Ofanzive
7. jula
7. septembra
7. srpske udarne brigade
8. marta
9. srpske udarne brigade
A. Nova 1.
A. Nova 3.
Ajnštajnova
Albanske Spomenice
Aleksandra Velikog
Američka
Ante Bojovića
Aranđelovačka
Argentinska
Arsenija Spasića
Arčibalda Rajsa
Avalska
Avnojska
Balkanska
Banatska
Banjalučka
Bačka
Begejska
Belopalanačka
Belorečka
Beogradska
Bežanijska
Bihaćka
Bilećka
Bistrička
Bitoljska
Bjelovarska
Blagoja Parovića
Bledska
Bokeljska
Boljevačka
Bore Milića
Bore Stankovića
Borivoja Colovića
Borovačka
Borska
Boška Buhe
Božina Jovanovića
Branka Perića
Branka Radičevića
Branka Ćopića
Branke Dinić
Bratstva i jedinstva
Bratujevačka
Braće Jugovića
Braće Ribnikar
Braće Taskovića
Bregalnička
Brestovačka
Brionska
Brusnička
Bulevar Dr Zorana Đinđića
Cara Dušana
Cara Uroša
Celjska
Cerska
Cetinjska
Crnogorska
Crnorečka
Crnotravska
Crnovrška
Crvene armije
Cvetka Cakovića
Cvećarska
Cvijićeva
Dalmatinska
Daruvarska
Deli Jovana
Deligradska
Dečanska
Dimitrija Popovića Mitketa
Dimitrija Tucovića
Dimitrovgradska
Dobrice Milutinovića
Dobrivoja Bobija Radosavljevića
Dojranska
Donja
Dositejeva
Dostojevskog
Dr Dragiše Mišovića
Dr Gruje Milutinovića
Dr Hadžića
Dr Ivka Đolovića
Dr Koste Abraševića
Dr Laze Ilića
Dr Ljubinskog
Dr Mladena Stojanovića
Dr Vlastimira Jankovića
Dragojla Dudića
Dragoslava Srejovića
Dravska
Drinska
Drvarska
Dubljanska
Dubrovačka
Dunavska
Durmitorska
Dušana Jerkovića
Dženerova
Fakultetska
Feliksa Kanica
Filipa Kljajića
Filipa Višnjića
Flemingova
Franerova
Fruškogorska
Gajeva
Gamzigradska
Gavrila Principa
Generala Gambete
Glamočka
Goce Delčeva
Gornja
Gočka
Graničarska
Grliška
Grljanska
Grljanski put
Grljanski put Nova 1
Grljanski put Nova 2
Grljanski put Nova 3
Grljanski put Nova 4
Grljanski put Nova 5
Grljanski put Nova 6
Grljanski put Nova 7
Grljanski put Nova 8
Grmečka
Grobljanska
Gundulićeva
Hajduk Stankova
Hajduk Veljkova
Hilandarska
Homoljska
Husinska
Ibarska
Igmanska
Ilije Milkića
Istarska
Ivana Gorana Kovačića
Ivana Mažuranića
Ivana Milutinovića
Ive Andrića
Izvorski put
Jadarska
Jadranska
Jagodinska
Jakšićeva
Janka Jovanovića
Janka Lisjaka
Janka Mišića
Janka Veselinovića
Jastrebačka
Javorska
Jedrenska
Jelene Majstorović
Jeremije Ilića
Jeremije Živanovića
Josipa Kolumba
Jugovićeva
Jurija Gagarina
Kablovska
Kajmakčalanska
Karadžićeva
Karađorđeva
Katanićeva
Kavadarska
Kecman Jovana
Keramičarska
Kladovska
Kneginje Ljubice
Kneza Lazara
Knežpoljska
Knjaz Mihajlova
Knjaževačka
Kolubarska
Kopaonička
Koprivnička
Kordunska
Koruška
Korčaginova
Kosančićev venac
Kosmajska
Kosovska
Kostadina Kostadinovića Čauša
Kostolačka
Kotorska
Kozaračka
Kozjačka
Kragujevačka
Krajinska
Krajiške brigade
Kralja Aleksandra
Kraljevačka
Kraljevića Marka
Kratka
Krfska
Krivovirska
Krste Radivojevića
Kruševačka
Kumanovska
Kumrovačka
Kupreška
Kurir Miše
Kursulina
Kutinska
Kvarnerska
Lakomička
Lazara Živkovića
Lazarevačka
Laze Lazarevića
Lenjinova
Leskovačka
Livnička
Lička
Ljube Didića
Ljube Nešića
Ljubice Radosavljević
Ljubljanska
Ljubomira Nenadovića
Ljubotenska
Ljutice Bogdana
Lole Ribara
Lovćenska
Loznička
Lubnički put
Majevačka
Makedonska
Maksima Gorkog
Malojasenovačka
Mariborska
Marije Bursać
Marička
Marka Leka
Matije Gubca
Mačvanska
Međumurska
Mihajla Pupina
Mije Oreškovića
Mije Stanimirovića
Milana Cvetičanina
Milana Miljkovića
Milana Rakića
Milentija Popovića
Miletina
Mileve Ajnštajn
Milovana Glišića
Miloša Obilića
Miloša Velikog
Miluna Minića
Minićevska
Miročka
Mitrovačka
Mišarska
Mojkovačka
Moskovska
Moslovačka
Mostarska
Narodne republike
Narodnih heroja
Narodnog fronta
Naselje Ključ
Naselje Kraljevica
Naselje Plaža
Naselje Vlačić
Naserova
Negotinska
Negotinski put
Nehruova
Nemanjina
Nevesinjska
Neznanog junaka
Nikole Colovića
Nikole Kopernika
Nikole Pašića
Nikoletine Bursaća
Niška
Njegoševa
Novice Popovića
Novosadska
Nušićeva
Obilićev venac
Obodna
Oktobarske revolucije
Olimpijska
Omladinska
Omladinskih brigada
Opatijska
Otona Župančića
Ozrenska
Paje Marganovića
Pana Đukića
Pančevačka
Pančićeva
Paraćinska
Pariske Komune
Partizanska
Pasterova
Patrisa Lumumbe
Pavla Ilića Veljka
Pekarska
Pere Radovanovića
Petra Dobrnjca
Petra Kočića
Petra Lekovića
Pećka
Pikova
Pionirska
Pirotska
Plavska
Plitvička
Podgorička
Podgorska
Podgrmečka
Pohorska
Pop Lukina
Porečka
Požarevačka
Prespanska
Pribojska
Prijedorska
Prilepska
Prizrenska
Prokupačka
Proleterskih brigada
Prote Mateje
Put Mira
Puškinova
Radmile Mocić
Radnička
Radoja Domanovića
Radomira Vasiljevića
Ratka Pavlovića
Ratnih Vojnih Invalida
Raška
Resavska
Rgotska
Rifata Burdževića
Riječka
Roberta Koha
Rtanjska
Rudnička
Ruđera Boškovića
Salaška
Sarajevska
Save Kovačevića
Savska
Sime Lozanića
Sinjska
Sinđelićeva
Sitnička
Sićevačka
Skadarska
Skerlićeva
Skojevska
Skopljanska
Slavka Rodića
Slavonska
Slobodana Penezića Krcuna
Slovenska
Smederevska
Sokače
Sokobanjska
Sokolovička
Somborska
Splitska
Sremska
Stajkov Potok
Staklarska
Stanka Paunovića
Stanoja Gačića
Stanoja Glavaša
Stara mačvanska
Starog Vujadina
Stevana Mokranjca
Stevana Sremca
Streljačka
Strumička
Studenska
Subotička
Sutjeska
Svetogorska
Svetozara Markovića
Tanaska Rajića
Teslina
Tetovska
Timočka
Timočke Bune
Timočke divizije
Timočki kej
Timočkih episkopa
Timočkih partizana
Topličina
Travnička
Trg Karađorđev venac
Trg oslobođenja
Triglavska
Tržička
Tunerova
Udarnička
Uskočka
Ustanička
Užička
Valjevska
Vardarska
Varšavska
Vase Pelagića
Vasilija Đurovića Žarkog
Velebitska
Veljka Dugoševića
Veselina Masleše
Viktora Bubnja
Vinodolska
Vinska
Višegradska
Vladimira Nazora
Vladimira Rolovića
Vlasinska
Vojnička
Vojvode Mišića
Vojvode Putnika
Vojvode Stepe
Vojvođanska
Vranjska
Vratarnička
Vražogrnačka
Vrbaska
Zadarska
Zagorska
Zeleni Vrh
Zemunska
Zenička
Zetska
Zlatiborska
Zlatka Šnajdera
Zlotska
Zmajeva
Zorana Radmilovića
Zrenjaninska
Zvezdanska
Zvečanska
Zvornička
Ćirila i Metodija
Čarapićeva
Čarlsa Darvina
Čačanska
Čegarska
Čupićeva
Čučuk Stanina
Đerdapska
Đorđa Andrejevića Kuna
Đorđa Simeonovića
Đorđa Stanojevića
Đure Pucara
Đure Salaja
Đure Đakovića
Šantićeva
Šarplaninska
Šavnička
Šekspirova
Šibenička
Školska
Šljivarski put
Španskih boraca
Štipska
Šumadijska
Šumarska
Šumatovačka
Žarka Zrenjanina
Železnička
Žikice Jovanovića Španca
Živojina Pavlovića
""".trimIndent().lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** Ulica i njen "očišćen" oblik (mala slova, bez kvačica) za pretragu. */
    private val INDEKS: List<Pair<String, String>> = SVE.map { it to normalizuj(it) }

    /** Mala slova, bez kvačica (č ć š ž đ), bez tačaka i zareza: "Đorđa" postaje "djordja". */
    fun normalizuj(tekst: String): String {
        val bezDj = tekst.lowercase().replace("đ", "dj")
        val bezZnakova = Normalizer.normalize(bezDj, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return bezZnakova
            .replace(Regex("[^a-z0-9 ]"), " ")
            .trim()
            .replace(Regex(" +"), " ")
    }

    /**
     * Ulice koje odgovaraju upitu. Svaka ukucana reč mora biti početak neke reči u imenu ulice
     * (na primer "durm" nalazi "Durmitorska"). Ako takvih nema, traži i usred reči.
     */
    fun trazi(upit: String): List<String> {
        val q = normalizuj(upit)
        if (q.isEmpty()) return SVE
        val reci = q.split(' ')
        val poPrefiksu = INDEKS.filter { (_, n) ->
            val reciUlice = n.split(' ')
            reci.all { r -> reciUlice.any { it.startsWith(r) } }
        }
        val pogodci = if (poPrefiksu.isNotEmpty()) {
            poPrefiksu
        } else {
            INDEKS.filter { (_, n) -> reci.all { n.contains(it) } }
        }
        return pogodci.sortedBy { (_, n) -> if (n.startsWith(q)) 0 else 1 }.map { it.first }
    }
}
