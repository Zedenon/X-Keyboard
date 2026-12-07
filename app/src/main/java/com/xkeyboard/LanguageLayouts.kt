package com.xkeyboard

/**
 * LanguageLayouts
 * Provides offline multilingual keyboard layouts, native currency & punctuation symbols,
 * and localized long-press hint/multi-symbol maps across Indian and global languages.
 */
object LanguageLayouts {

    data class LanguageSpec(
        val code: String,
        val displayName: String,
        val nativeLabel: String,
        val currency: String,
        val currencyOptions: List<String>,
        val commaSymbol: String = ",",
        val periodSymbol: String = ".",
        val questionSymbol: String = "?",
        val semicolonSymbol: String = ";",
        val isLatin: Boolean = true
    )

    val supportedLanguages: List<LanguageSpec> = listOf(
        LanguageSpec("en", "English", "English", "$", listOf("$", "₹", "€", "£", "¥")),
        LanguageSpec("hi", "Hindi (हिन्दी)", "हिन्दी", "₹", listOf("₹", "$", "€", "£", "¥"), periodSymbol = "।", isLatin = false),
        LanguageSpec("bn", "Bengali (বাংলা)", "বাংলা", "₹", listOf("₹", "৳", "$", "€", "£"), periodSymbol = "।", isLatin = false),
        LanguageSpec("ta", "Tamil (தமிழ்)", "தமிழ்", "₹", listOf("₹", "$", "€", "£", "¥"), isLatin = false),
        LanguageSpec("te", "Telugu (తెలుగు)", "తెలుగు", "₹", listOf("₹", "$", "€", "£", "¥"), isLatin = false),
        LanguageSpec("mr", "Marathi (मराठी)", "मराठी", "₹", listOf("₹", "$", "€", "£", "¥"), periodSymbol = "।", isLatin = false),
        LanguageSpec("gu", "Gujarati (ગુજરાતી)", "ગુજરાતી", "₹", listOf("₹", "$", "€", "£", "¥"), isLatin = false),
        LanguageSpec("kn", "Kannada (ಕನ್ನಡ)", "ಕನ್ನಡ", "₹", listOf("₹", "$", "€", "£", "¥"), isLatin = false),
        LanguageSpec("ml", "Malayalam (മലയാളം)", "മലയാളം", "₹", listOf("₹", "$", "€", "£", "¥"), isLatin = false),
        LanguageSpec("pa", "Punjabi (ਪੰਜਾਬੀ)", "ਪੰਜਾਬੀ", "₹", listOf("₹", "$", "€", "£", "¥"), periodSymbol = "।", isLatin = false),
        LanguageSpec("es", "Spanish (Español)", "Español", "€", listOf("€", "$", "£", "¥", "₹")),
        LanguageSpec("fr", "French (Français)", "Français", "€", listOf("€", "$", "£", "¥", "₹")),
        LanguageSpec("de", "German (Deutsch)", "Deutsch", "€", listOf("€", "$", "£", "¥", "₹")),
        LanguageSpec("pt", "Portuguese (Português)", "Português", "€", listOf("€", "$", "£", "¥", "₹")),
        LanguageSpec("ru", "Russian (Русский)", "Русский", "₽", listOf("₽", "€", "$", "£", "¥"), isLatin = false),
        LanguageSpec("ar", "Arabic (العربية)", "العربية", "﷼", listOf("﷼", "$", "€", "£", "₹"), commaSymbol = "،", questionSymbol = "؟", semicolonSymbol = "؛", isLatin = false)
    )

    fun getSpec(code: String): LanguageSpec {
        return supportedLanguages.firstOrNull { it.code == code } ?: supportedLanguages.first()
    }

    /**
     * Returns the 3 letter rows (Row 1, Row 2, Row 3 letters without Shift/Delete).
     */
    fun getLetterRowStrings(langCode: String, layoutType: String, isShifted: Boolean): Triple<String, String, String> {
        return when (langCode) {
            // Devanagari (Hindi / Marathi) — matras + common consonants on primary, vowels + aspirates on Shift
            "hi", "mr" -> if (!isShifted) {
                Triple("ौैाीूबहमजद", "ोे्िुप्रकतच", "ंमनवलसय")
            } else {
                Triple("औऐआईऊभङघधझ", "ओएअइउफखथछठ", "ँणनशषऑऋ")
            }
            // Bengali
            "bn" -> if (!isShifted) {
                Triple("ৌৈাীূবহগদজ", "োে্িুপরকতচ", "ংমনবলসয")
            } else {
                Triple("ঔঐআইঊভঙঘধঝ", "ওএঅইউফখথছঠ", "ঁণনশষড়ঢ়")
            }
            // Tamil
            "ta" -> if (!isShifted) {
                Triple("ௌைாீூபஹகதச", "ோே்ிுறரனடம", "ஙவலளழய")
            } else {
                Triple("ஔஐஆஈஊஸஷஜஶண", "ஓஏஅஇஉஞநழறன", "ஃஎஒறழள")
            }
            // Telugu
            "te" -> if (!isShifted) {
                Triple("ౌైాీూబహగదజ", "ోే్ిుపరకతచ", "ంమనవలసయ")
            } else {
                Triple("ఔఐఆఈఊభఙఘధఝ", "ఓఏఅఇఉఫఖథఛఠ", "ఃణశషళఱఋ")
            }
            // Gujarati
            "gu" -> if (!isShifted) {
                Triple("ૌૈાીૂબહગદજ", "ોે્િુપરકતચ", "ંમનવલસય")
            } else {
                Triple("ઔઐઆઈઊભઙઘધઝ", "ઓએઅઇઉફખથછઠ", "ઁણળશષઑઋ")
            }
            // Kannada
            "kn" -> if (!isShifted) {
                Triple("ೌೈಾೀೂಬಹಗದಜ", "ೋೇ್ಿುಪರಕತಚ", "ಂಮನವಲಸಯ")
            } else {
                Triple("ಔಐಆಈಊಭಙಘಧಝ", "ಓಏಅಇಉಫಖಥಛಠ", "ಃಣಳಶಷಱಋ")
            }
            // Malayalam
            "ml" -> if (!isShifted) {
                Triple("ൌൈാീൂബഹഗദജ", "ോേ്ിുപരകതച", "ംമനവലസയ")
            } else {
                Triple("ഔഐആഈഊഭങഘധഝ", "ഓഏഅഇഉഫഖഥഛഠ", "ഃണളശഷഴറ")
            }
            // Punjabi (Gurmukhi)
            "pa" -> if (!isShifted) {
                Triple("ੌੈਾੀੂਬਹਗਦਜ", "ੋੇ੍ਿੁਪਰਕਤਚ", "ਂਮਨਵਲਸਯ")
            } else {
                Triple("ਔਐਆਈਊਭਙਘਧਝ", "ਓਏਅਇਉਫਖਥਛਠ", "ੰਣਲ਼ਸ਼ਖ਼ਜ਼")
            }
            // Russian (ЙЦУКЕН)
            "ru" -> {
                val base = Triple("йцукенгшщз", "фывапролдж", "ячсмитб")
                if (isShifted) {
                    Triple(base.first.uppercase(), base.second.uppercase(), base.third.uppercase())
                } else {
                    base
                }
            }
            // Arabic
            "ar" -> if (!isShifted) {
                Triple("ضصثقفغعهخح", "شسيبلاتنمك", "ئءؤرلىةوز")
            } else {
                Triple("ًٌَُّْإأآج", "ٍِـ،؛؟طظدذ", "ئءؤآلاىةظ")
            }
            // Latin (English, Spanish, French, German, Portuguese)
            else -> {
                val base = when {
                    layoutType == "AZERTY" -> Triple("azertyuiop", "qsdfghjklm", "wxcvbn")
                    else -> Triple("qwertyuiop", "asdfghjkl", "zxcvbnm")
                }
                if (isShifted) {
                    Triple(base.first.uppercase(), base.second.uppercase(), base.third.uppercase())
                } else {
                    base
                }
            }
        }
    }

    /**
     * Localized primary & secondary symbols pages adapted to the active language.
     */
    fun getSymbolRows(langCode: String, isPage2: Boolean): List<List<String>> {
        val spec = getSpec(langCode)
        val c = spec.currency
        val comma = spec.commaSymbol
        val period = spec.periodSymbol
        val qMark = spec.questionSymbol
        val semi = spec.semicolonSymbol

        return if (!isPage2) {
            listOf(
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                listOf("@", "#", c, "_", "&", "-", "+", "(", ")", "/"),
                listOf("*", "\"", "'", ":", semi, "!", qMark),
                listOf(comma, period)
            )
        } else {
            val nativeDigitsOrExtras = when (langCode) {
                "hi", "mr" -> listOf("१", "२", "३", "४", "५", "६", "७", "८", "९", "०")
                "bn" -> listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০")
                "ta" -> listOf("௧", "௨", "௩", "௪", "௫", "௬", "௭", "௮", "௯", "௦")
                "te" -> listOf("౧", "౨", "౩", "౪", "౫", "౬", "౭", "౮", "౯", "౦")
                "gu" -> listOf("૧", "૨", "૩", "૪", "૫", "૬", "૭", "૮", "૯", "૦")
                "kn" -> listOf("೧", "೨", "೩", "೪", "೫", "೬", "೭", "೮", "೯", "೦")
                "ml" -> listOf("൧", "൨", "൩", "൪", "൫", "൬", "൭", "൮", "൯", "൦")
                "pa" -> listOf("੧", "੨", "੩", "੪", "੫", "੬", "੭", "੮", "੯", "੦")
                "ar" -> listOf("١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩", "٠")
                else -> listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "Δ")
            }
            val row2Extras = when (langCode) {
                "es" -> listOf("¡", "¿", "ñ", "€", "$", "^", "°", "=", "{", "}")
                "fr" -> listOf("«", "»", "ç", "€", "$", "^", "°", "=", "{", "}")
                "de" -> listOf("„", "“", "ß", "€", "$", "^", "°", "=", "{", "}")
                "ru" -> listOf("«", "»", "№", "₽", "€", "^", "°", "=", "{", "}")
                "ar" -> listOf("«", "»", "٪", "﷼", "$", "^", "°", "=", "{", "}")
                else -> listOf("£", "€", "¥", "₹", "^", "°", "=", "{", "}", "\\")
            }
            listOf(
                nativeDigitsOrExtras,
                row2Extras,
                listOf("%", "©", "®", "™", "[", "]", "—"),
                listOf("<", ">")
            )
        }
    }

    /**
     * Language-aware top-hint and hold-callout symbols for any key label.
     */
    fun getExtraHoldSymbols(
        langCode: String,
        keyLabel: String,
        rowIdx: Int,
        colIdx: Int,
        firstLetterRowIdx: Int,
        baseHintMap: Map<Char, String>,
        baseMultiMap: Map<Char, List<String>>
    ): Pair<String?, List<String>?> {
        val spec = getSpec(langCode)
        val ch = keyLabel.lowercase().firstOrNull() ?: return null to null

        // For non-Latin scripts, map positionally on Row 1 to digits 1..0 + native digit,
        // and Row 2/3 to essential punctuation/currency so hold-to-symbol always works cleanly!
        if (!spec.isLatin) {
            val digitRow1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
            if (rowIdx == firstLetterRowIdx && colIdx in digitRow1.indices) {
                val d = digitRow1[colIdx]
                return d to listOf(d)
            }
            val row2PosHints = listOf("@", spec.currency, "_", "(", ")", ":", "\"", "<", "!", "?")
            val row2PosMulti = listOf(
                listOf("@", "~", "&", "§"),
                spec.currencyOptions,
                listOf("_", "-", "—"),
                listOf("(", "[", "{", "<"),
                listOf(")", "]", "}", ">"),
                listOf(":", spec.semicolonSymbol),
                listOf("\"", "'", "`", "^"),
                listOf("<", ">", "≤", "≥"),
                listOf("!", spec.questionSymbol, "¡", "¿"),
                listOf(spec.questionSymbol, "!")
            )
            if (rowIdx == firstLetterRowIdx + 1 && colIdx in row2PosHints.indices) {
                return row2PosHints[colIdx] to row2PosMulti[colIdx]
            }
            val row3PosHints = listOf("*", "/", "+", "=", "%", "#", spec.periodSymbol)
            val row3PosMulti = listOf(
                listOf("*", "×", "•", "°"),
                listOf("/", "\\", "÷"),
                listOf("+", "±", "="),
                listOf("=", "≠", "≈", "π", "∞"),
                listOf("%", "‰", "^"),
                listOf("#", "|", "§"),
                listOf(spec.periodSymbol, spec.commaSymbol, "…", "_")
            )
            if (rowIdx == firstLetterRowIdx + 2 && colIdx in 1..row3PosHints.size) {
                val idx = colIdx - 1
                return row3PosHints[idx] to row3PosMulti[idx]
            }
            return null to null
        }

        // Latin languages (English, Spanish, French, German, Portuguese)
        val baseHint = baseHintMap[ch]
        val baseList = baseMultiMap[ch] ?: return baseHint to null
        val localizedList = when {
            ch == 's' -> spec.currencyOptions
            ch == 'a' -> when (langCode) {
                "es", "pt" -> listOf("@", "á", "à", "â", "ã", "~", "&")
                "fr" -> listOf("@", "à", "â", "æ", "~", "&")
                "de" -> listOf("@", "ä", "~", "&")
                else -> baseList
            }
            ch == 'e' -> when (langCode) {
                "es" -> listOf("3", "é")
                "fr" -> listOf("3", "é", "è", "ê", "ë")
                "pt" -> listOf("3", "é", "ê")
                else -> baseList
            }
            ch == 'i' -> when (langCode) {
                "es", "pt" -> listOf("8", "í")
                "fr" -> listOf("8", "î", "ï")
                else -> baseList
            }
            ch == 'o' -> when (langCode) {
                "es" -> listOf("9", "ó")
                "fr" -> listOf("9", "ô", "œ")
                "de" -> listOf("9", "ö")
                "pt" -> listOf("9", "ó", "ô", "õ")
                else -> baseList
            }
            ch == 'u' -> when (langCode) {
                "es" -> listOf("7", "ú", "ü")
                "fr" -> listOf("7", "ù", "û", "ü")
                "de" -> listOf("7", "ü")
                "pt" -> listOf("7", "ú")
                else -> baseList
            }
            ch == 'n' && langCode == "es" -> listOf("#", "ñ", "|", "§")
            ch == 'c' && (langCode == "fr" || langCode == "pt") -> listOf("+", "ç", "±", "=")
            ch == 'l' && langCode == "es" -> listOf("!", "¡", "?", "¿")
            else -> baseList
        }
        val finalHint = if (ch == 's') spec.currency else baseHint
        return finalHint to localizedList
    }
}
