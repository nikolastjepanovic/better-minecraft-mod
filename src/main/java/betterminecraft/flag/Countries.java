package betterminecraft.flag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Every country of the world: the 193 members of the United Nations and those that are recognized by many of them. */
public final class Countries {
    public enum Continent {
        EUROPE("Europe", """
            al Albania|ad Andorra|at Austria|by Belarus|be Belgium|ba Bosnia and Herzegovina|bg Bulgaria|hr Croatia|cy Cyprus|cz Czechia|dk Denmark
            |ee Estonia|fi Finland|fr France|de Germany|gr Greece|hu Hungary|is Iceland|ie Ireland|it Italy|xk Kosovo|lv Latvia|li Liechtenstein
            |lt Lithuania|lu Luxembourg|mt Malta|md Moldova|mc Monaco|me Montenegro|nl Netherlands|mk North Macedonia|no Norway|pl Poland|pt Portugal
            |ro Romania|ru Russia|sm San Marino|rs Serbia|sk Slovakia|si Slovenia|es Spain|se Sweden|ch Switzerland|ua Ukraine|gb United Kingdom
            |va Vatican City"""),
        ASIA("Asia", """
            af Afghanistan|am Armenia|az Azerbaijan|bh Bahrain|bd Bangladesh|bt Bhutan|bn Brunei|kh Cambodia|cn China|ge Georgia|in India|id Indonesia
            |ir Iran|iq Iraq|il Israel|jp Japan|jo Jordan|kz Kazakhstan|kw Kuwait|kg Kyrgyzstan|la Laos|lb Lebanon|my Malaysia|mv Maldives|mn Mongolia
            |mm Myanmar|np Nepal|kp North Korea|om Oman|pk Pakistan|ps Palestine|ph Philippines|qa Qatar|sa Saudi Arabia|sg Singapore|kr South Korea
            |lk Sri Lanka|sy Syria|tw Taiwan|tj Tajikistan|th Thailand|tl Timor-Leste|tr Turkey|tm Turkmenistan|ae United Arab Emirates|uz Uzbekistan
            |vn Vietnam|ye Yemen"""),
        AFRICA("Africa", """
            dz Algeria|ao Angola|bj Benin|bw Botswana|bf Burkina Faso|bi Burundi|cv Cape Verde|cm Cameroon|cf Central African Republic|td Chad|km Comoros
            |cg Republic of the Congo|cd DR Congo|dj Djibouti|eg Egypt|gq Equatorial Guinea|er Eritrea|sz Eswatini|et Ethiopia|ga Gabon|gm Gambia|gh Ghana
            |gn Guinea|gw Guinea-Bissau|ci Ivory Coast|ke Kenya|ls Lesotho|lr Liberia|ly Libya|mg Madagascar|mw Malawi|ml Mali|mr Mauritania|mu Mauritius
            |ma Morocco|mz Mozambique|na Namibia|ne Niger|ng Nigeria|rw Rwanda|st Sao Tome and Principe|sn Senegal|sc Seychelles|sl Sierra Leone|so Somalia
            |za South Africa|ss South Sudan|sd Sudan|tz Tanzania|tg Togo|tn Tunisia|ug Uganda|zm Zambia|zw Zimbabwe"""),
        NORTH_AMERICA("North America", """
            ag Antigua and Barbuda|bs Bahamas|bb Barbados|bz Belize|ca Canada|cr Costa Rica|cu Cuba|dm Dominica|do Dominican Republic|sv El Salvador|gd Grenada
            |gt Guatemala|ht Haiti|hn Honduras|jm Jamaica|mx Mexico|ni Nicaragua|pa Panama|kn Saint Kitts and Nevis|lc Saint Lucia
            |vc Saint Vincent and the Grenadines|tt Trinidad and Tobago|us United States"""),
        SOUTH_AMERICA("South America", """
            ar Argentina|bo Bolivia|br Brazil|cl Chile|co Colombia|ec Ecuador|gy Guyana|py Paraguay|pe Peru|sr Suriname|uy Uruguay|ve Venezuela"""),
        OCEANIA("Oceania", """
            au Australia|fj Fiji|ki Kiribati|mh Marshall Islands|fm Micronesia|nr Nauru|nz New Zealand|pw Palau|pg Papua New Guinea|ws Samoa|sb Solomon Islands
            |to Tonga|tv Tuvalu|vu Vanuatu""");

        public final String title;
        public final List<Country> countries;

        Continent(String title, String list) {
            this.title = title;
            List<Country> all = new ArrayList<>();
            for (String entry : list.replace("\n", "").split("\\|")) {
                all.add(new Country(entry.trim().substring(0, 2), entry.trim().substring(3)));
            }
            countries = Collections.unmodifiableList(all);
        }
    }

    /** @param code the two letters of ISO 3166, which are also the name of the picture */
    public record Country(String code, String name) {
        /** For the block and its item. */
        public String id() {
            return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", "_") + "_flag";
        }
    }

    private Countries() {
    }

    public static List<Country> all() {
        List<Country> all = new ArrayList<>();
        for (Continent continent : Continent.values()) {
            all.addAll(continent.countries);
        }
        return all;
    }
}
