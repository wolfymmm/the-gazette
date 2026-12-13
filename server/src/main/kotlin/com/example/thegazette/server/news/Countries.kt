package com.example.thegazette.server.news

import com.example.thegazette.server.model.Lang
import java.util.Locale

/** Країни й території, які є на карті застосунку (ISO 3166-1 alpha-2), та їхні назви. */
object Countries {

    val supported: List<String> = listOf(
        "AD", "AE", "AF", "AG", "AI", "AL", "AM", "AO", "AQ", "AR", "AT", "AU", "AW", "AX", "AZ", "BA", "BB", "BD",
        "BE", "BF", "BG", "BH", "BI", "BJ", "BN", "BO", "BR", "BS", "BT", "BW", "BY", "BZ", "CA", "CD", "CF", "CG",
        "CH", "CI", "CK", "CL", "CM", "CN", "CO", "CR", "CU", "CV", "CW", "CY", "CZ", "DE", "DJ", "DK", "DM", "DO",
        "DZ", "EC", "EE", "EG", "EH", "ER", "ES", "ET", "FI", "FJ", "FK", "FM", "FO", "FR", "GA", "GB", "GD", "GE",
        "GG", "GH", "GL", "GM", "GN", "GQ", "GR", "GS", "GT", "GU", "GW", "GY", "HK", "HM", "HN", "HR", "HT", "HU",
        "ID", "IE", "IL", "IM", "IN", "IO", "IQ", "IR", "IS", "IT", "JE", "JM", "JO", "JP", "KE", "KG", "KH", "KI",
        "KM", "KN", "KP", "KR", "KW", "KY", "KZ", "LA", "LB", "LC", "LI", "LK", "LR", "LS", "LT", "LU", "LV", "LY",
        "MA", "MD", "ME", "MF", "MG", "MH", "MK", "ML", "MM", "MN", "MP", "MR", "MT", "MU", "MW", "MX", "MY", "MZ",
        "NA", "NC", "NE", "NG", "NI", "NL", "NO", "NP", "NU", "NZ", "OM", "PA", "PE", "PF", "PG", "PH", "PK", "PL",
        "PM", "PR", "PS", "PT", "PY", "QA", "RO", "RS", "RU", "RW", "SA", "SB", "SD", "SE", "SG", "SI", "SK", "SL",
        "SN", "SO", "SR", "SS", "ST", "SV", "SX", "SY", "SZ", "TC", "TD", "TF", "TG", "TH", "TJ", "TL", "TM", "TN",
        "TO", "TR", "TT", "TW", "TZ", "UA", "UG", "US", "UY", "UZ", "VC", "VE", "VI", "VN", "VU", "WF", "WS", "XK",
        "YE", "ZA", "ZM", "ZW"
    )

    private val supportedSet = supported.toSet()

    fun isSupported(code: String) = code.uppercase() in supportedSet

    /** Назви, для яких стандартні назви Java незручні для пошуку новин. */
    private val searchOverrides = mapOf(
        Lang.EN to mapOf(
            "US" to "United States", "GB" to "United Kingdom", "CD" to "DR Congo", "CG" to "Republic of the Congo",
            "CI" to "Ivory Coast", "PS" to "Palestine", "XK" to "Kosovo", "EH" to "Western Sahara",
            "BA" to "Bosnia and Herzegovina", "CZ" to "Czech Republic", "MK" to "North Macedonia",
            "TT" to "Trinidad and Tobago", "SZ" to "Eswatini", "RU" to "Russia", "GM" to "Gambia",
            "KR" to "South Korea", "KP" to "North Korea", "TW" to "Taiwan", "HK" to "Hong Kong", "MO" to "Macau",
            "LA" to "Laos", "SY" to "Syria", "IR" to "Iran", "VN" to "Vietnam", "BO" to "Bolivia", "TZ" to "Tanzania",
            "MD" to "Moldova", "FM" to "Micronesia", "VA" to "Vatican"
        ),
        Lang.UK to mapOf(
            "US" to "США", "GB" to "Велика Британія", "CD" to "ДР Конго", "CG" to "Республіка Конго",
            "CI" to "Кот-д'Івуар", "PS" to "Палестина", "XK" to "Косово", "EH" to "Західна Сахара",
            "BA" to "Боснія і Герцеговина", "MK" to "Північна Македонія", "TT" to "Тринідад і Тобаго",
            "SZ" to "Есватіні", "RU" to "Росія",
            "KR" to "Південна Корея", "KP" to "Північна Корея", "HK" to "Гонконг"
        )
    )

    /** Назва країни мовою [lang]. */
    fun displayName(code: String, lang: Lang): String {
        val iso = code.uppercase()
        searchOverrides[lang]?.get(iso)?.let { return it }
        val name = runCatching {
            Locale.Builder().setRegion(iso).build().getDisplayCountry(Locale.forLanguageTag(lang.code))
        }.getOrNull()
        return if (name.isNullOrBlank() || name == iso) iso else name
    }

    /** Назва для пошукового запиту (без спецсимволів). */
    fun searchName(code: String, lang: Lang): String =
        displayName(code, lang).replace("&", "and").replace("’", "'")
}
