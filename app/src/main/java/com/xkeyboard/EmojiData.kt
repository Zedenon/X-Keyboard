package com.xkeyboard

import android.content.Context

/**
 * Persists recently used emojis in most-recent-first order (WhatsApp-style).
 */
object RecentEmojiManager {
    const val MAX_RECENTS = 40
    private const val DELIMITER = "\u001F"
    private val lock = Any()
    private var cachedRecents: List<String>? = null

    fun updateRecentList(
        current: List<String>,
        emoji: String,
        maxSize: Int = MAX_RECENTS
    ): List<String> {
        if (emoji.isBlank()) return current
        val next = ArrayList<String>(minOf(current.size + 1, maxSize))
        next.add(emoji)
        for (item in current) {
            if (item != emoji && item.isNotBlank()) {
                next.add(item)
                if (next.size >= maxSize) break
            }
        }
        return next
    }

    fun encodeRecents(list: List<String>): String {
        return list.filter { it.isNotBlank() }.take(MAX_RECENTS).joinToString(DELIMITER)
    }

    fun decodeRecents(raw: String?): List<String> {
        if (raw.isNullOrEmpty()) return emptyList()
        return raw.split(DELIMITER).filter { it.isNotBlank() }.take(MAX_RECENTS)
    }

    fun getRecents(context: Context): List<String> {
        synchronized(lock) {
            cachedRecents?.let { return it }
            val prefs = context.getSharedPreferences(KeyboardSettings.PREFS_NAME, Context.MODE_PRIVATE)
            val loaded = decodeRecents(prefs.getString(KeyboardPreferenceKeys.KEY_RECENT_EMOJIS, null))
            cachedRecents = loaded
            return loaded
        }
    }

    fun record(context: Context, emoji: String): List<String> {
        synchronized(lock) {
            val current = getRecents(context)
            val updated = updateRecentList(current, emoji, MAX_RECENTS)
            cachedRecents = updated
            val prefs = context.getSharedPreferences(KeyboardSettings.PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KeyboardPreferenceKeys.KEY_RECENT_EMOJIS, encodeRecents(updated)).apply()
            return updated
        }
    }

    fun buildCategoriesWithRecent(context: Context): List<Pair<String, List<String>>> {
        return listOf("Recent" to getRecents(context)) + EmojiData.categories
    }
}

/**
 * Complete Standard Emoji Catalog
 * Contains full emoji categories organized cleanly for quick access.
 */
object EmojiData {
    val categories: List<Pair<String, List<String>>> = listOf(
        "Smileys" to listOf(
            "😀","😃","😄","😁","😆","😅","🤣","😂","🙂","🙃","🫠","😉","😊","😇","🥰","😍",
            "🤩","😘","😗","☺️","😚","😙","🥲","😋","😛","😜","🤪","😝","🤑","🤗","🫣","🤭",
            "🫢","🫡","🤫","🫠","🤔","🫡","🤐","🤨","😐","😑","😶","🫥","😏","😒","🙄","😬",
            "🤥","🫨","😌","😔","😪","🤤","😴","😷","🤒","🤕","🤢","🤮","🤧","🥵","🥶","🥴",
            "😵","😵‍💫","🤯","🤠","🥳","🥸","😎","🤓","🧐","😕","🫤","😟","🙁","☹️","😮","😯",
            "😲","😳","🥺","🥹","😦","😧","😨","😰","😥","😢","😭","😱","😖","😣","😞","😓",
            "😩","😫","🥱","😤","😡","😠","🤬","😈","👿","💀","☠️","💩","🤡","👹","👺","👻",
            "👽","👾","🤖","😺","😸","😹","😻","😼","😽","🙀","😿","😾","🙈","🙉","🙊","💋",
            "💌","💘","💝","💖","💗","💓","💞","💕","💟","❣️","💔","❤️‍🔥","❤️‍🩹","❤️","🧡","💛",
            "💚","💙","💜","🤎","🖤","🤍","💯","💢","💥","💫","💦","💨","🕳️","💬","🗨️","🗯️","💭","💤"
        ),
        "People" to listOf(
            "👋","🤚","🖐️","✋","🖖","🫱","🫲","🫳","🫴","🫷","🫸","👌","🤌","🤏","✌️","🤞",
            "🫰","🤟","🤘","🤙","👈","👉","👆","🖕","👇","☝️","🫵","👍","👎","✊","👊","🤛",
            "🤜","👏","🙌","🫶","👐","🤲","🤝","🙏","✍️","💅","🤳","💪","🦾","🦿","🦵","🦶",
            "👂","🦻","👃","🧠","🫀","🫁","🦷","🦴","👀","👁️","👅","👄","🫦","👶","🧒","👦",
            "👧","🧑","👱","👨","🧔","👩","🧓","👴","👵","🙍","🙎","🙅","🙆","💁","🙋","🧏",
            "🙇","🤦","🤷","👮","🕵️","💂","🥷","👷","🤴","👸","👳","👲","🧕","🤵","👰","🤰",
            "🤱","👼","🎅","🤶","🦸","🦹","🧙","🧚","🧛","🧜","🧝","🧞","🧟","💆","💇","🚶",
            "🧍","🧎","🏃","💃","🕺","🕴️","👯","🧖","🧗","🤺","🏇","⛷️","🏂","🏌️","🏄","🚣",
            "🏊","⛹️","🏋️","🚴","🚵","🤸","🤼","🤽","🤾","🤹","🧘","🛀","🛌","👭","👫","👬",
            "💏","💑","👪","🫂"
        ),
        "Nature" to listOf(
            "🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐻‍❄️","🐨","🐯","🦁","🐮","🐷","🐽","🐸",
            "🐵","🐒","🐔","🐧","🐦","🐤","🐣","🐥","🦆","🦅","🦉","🦇","🐺","🐗","🐴","🦄",
            "🐝","🪱","🐛","🦋","🐌","🐞","🐜","🪰","🪲","🪳","🦟","🦗","🕷️","🕸️","🦂","🐢",
            "🐍","🦎","🦖","🦕","🐙","🦑","🦐","🦞","🦀","🐡","🐠","🐟","🐬","🐳","🐋","🦈",
            "🦭","🐊","🐅","🐆","🦓","🦍","🦧","🦣","🐘","🦛","🦏","🐪","🐫","🦒","🦘","🦬",
            "🐃","🐂","🐄","🐎","🐖","🐏","🐑","🦙","🐐","🦌","🐕","🐩","🦮","🐕‍🦺","🐈","🐈‍⬛",
            "🪶","🐓","🦃","🦤","🦚","🦜","🦢","🦩","🕊️","🐇","🦝","🦨","🦡","🦫","🦦","🦥",
            "🐁","🐀","🐿️","🦔","🐾","🐉","🐲","🌵","🎄","🌲","🌳","🌴","🪵","🌱","🌿","☘️",
            "🍀","🎍","🪴","🎋","🍃","🍂","🍁","🍄","🌾","💐","🌷","🌹","🥀","🌺","🌸","🌼",
            "🌻","🌞","🌝","🌛","🌜","🌚","🌕","🌖","🌗","🌘","🌑","🌒","🌓","🌔","🌙","🌎",
            "🌍","🌏","🪐","💫","⭐️","🌟","✨","⚡","☄️","💥","🔥","🌪️","🌈","☀️","🌤️","⛅",
            "🌥️","☁️","🌦️","🌧️","🌨️","🌩️","⛈️","❄️","☃️","⛄","🌬️","💨","💧","💦","🫧","☔","☂️","🌊","🌫️"
        ),
        "Food" to listOf(
            "🍏","🍎","🍐","🍊","🍋","🍌","🍉","🍇","🍓","🫐","🍈","🍒","🍑","🥭","🍍","🥥",
            "🥝","🍅","🍆","🥑","🥦","🥬","🥒","🌶️","🫑","🌽","🥕","🫒","🧄","🧅","🥔","🍠",
            "🥐","🥯","🍞","🥖","🥨","🧀","🥚","🍳","🧈","🥞","🧇","🥓","🥩","🍗","🍖","🦴",
            "🌭","🍔","🍟","🍕","🫓","🥪","🥙","🧆","🌮","🌯","🫔","🥗","🥘","🫕","🥫","🍝",
            "🍜","🍲","🍛","🍣","🍱","🥟","🦪","🍤","🍙","🍚","🍘","🍥","🥠","🥮","🍢","🍡",
            "🍧","🍨","🍦","🥧","🧁","🍰","🎂","🍮","🍭","🍬","🍫","🍿","🍩","🍪","🌰","🥜",
            "🍯","🥛","🍼","🫖","☕","🍵","🧃","🥤","🧋","🍶","🍺","🍻","🥂","🍷","🥃","🍸",
            "🍹","🧉","🍾","🧊","🥄","🍴","🍽️","🥣","🥡","🥢","🧂"
        ),
        "Activity" to listOf(
            "⚽","🏀","🏈","⚾","🥎","🎾","🏐","🏉","🥏","🎱","🪀","🏓","🏸","🏒","🏑","🥍",
            "🏏","🪃","🥅","⛳","🪁","🏹","🎣","🤿","🥊","🥋","🎽","🛹","🛼","🛷","⛸️","🥌",
            "🎿","⛷️","🏂","🪂","🏋️","🤼","🤸","⛹️","🤺","🤾","🏌️","🏇","🧘","🏄","🏊","🤽",
            "🚣","🧗","🚵","🚴","🏆","🥇","🥈","🥉","🏅","🎖️","🏵️","🎗️","🎫","🎟️","🎪","🤹",
            "🎭","🩰","🎨","🎬","🎤","🎧","🎼","🎹","🥁","🪘","🎷","🎺","🪗","🎸","🪕","🎻",
            "🎲","♟️","🎯","🎳","🎮","🎰","🧩"
        ),
        "Travel" to listOf(
            "🚗","🚕","🚙","🚌","🚎","🏎️","🚓","🚑","🚒","🚐","🛻","🚚","🚛","🚜","🦯","🦽",
            "🦼","🛴","🚲","🛵","🏍️","🛺","🚨","🚔","🚍","🚘","🚖","🛞","🚡","🚠","🚟","🚃",
            "🚋","🚞","🚝","🚄","🚅","🚈","🚂","🚆","🚇","🚊","🚉","🚁","🛩️","✈️","🛫","🛬",
            "🪂","💺","🛰️","🚀","🛸","🛶","⛵","🚤","🛥️","🛳️","⛴️","🚢","⚓","🛟","⛽","🚧",
            "🚦","🚥","🚏","🗺️","🗿","🗽","🗼","🏰","🏯","🏟️","🎡","🎢","🎠","⛲","🏖️","🏝️",
            "🏜️","🌋","⛰️","🏔️","🗻","🏕️","⛺","🛖","🏠","🏡","🏘️","🏚️","🏗️","🏭","🏢","🏬",
            "🏣","🏤","🏥","🏦","🏨","🏪","🏫","🏩","💒","🏛️","⛪","🕌","🛕","🕍","⛩️","🕋"
        ),
        "Objects" to listOf(
            "⌚","📱","📲","💻","⌨️","🖥️","🖨️","🖱️","🖲️","🕹️","🗜️","💾","💿","📀","📼","📷",
            "📸","📹","🎥","📽️","🎞️","📞","☎️","📟","📠","📺","📻","🎙️","🎚️","🎛️","🧭","⏱️",
            "⏲️","⏰","🕰️","⌛","⏳","📡","🔋","🪫","🔌","💡","🔦","🕯️","🪔","🧯","🛢️","💸",
            "💵","💴","💶","💷","🪙","💰","💳","💎","⚖️","🪜","🧰","🪛","🔧","🔨","⚒️","🛠️",
            "⛏️","🪚","🔩","⚙️","🪤","🧱","⛓️","🧲","🔫","💣","🧨","🪓","🔪","🗡️","⚔️","🛡️",
            "🚬","⚰️","🪦","⚱️","🏺","🔮","📿","🧿","💈","⚗️","🔭","🔬","🕳️","🩹","🩺","🩻",
            "🩼","💊","💉","🩸","🧬","🦠","🧫","🧪","🌡️","🧹","🪠","🧺","🧻","🚽","🚰","🚿",
            "🛁","🧼","🪥","🪒","🧽","🪣","🧴","🔑","🗝️","🚪","🪑","🛋️","🛏️","🧸","🪆","🖼️",
            "🪞","🪟","🛍️","🛒","🎁","🎈","🎏","🎀","🪄","🪅","🎊","🎉","🎎","🏮","🎐","🧧",
            "✉️","📩","📨","📧","💌","📮","📪","📫","📬","📭","📦","📯","📥","📤","📜","📃",
            "📑","🧾","📊","📈","📉","📄","📅","📆","🗓️","📇","🗃️","🗳️","🗄️","📋","📁","📂",
            "🗂️","🗞️","📰","📓","📕","📗","📘","📙","📚","📖","🔖","🧷","🔗","📎","🖇️","📐",
            "📏","🧮","📌","📍","✂️","🖊️","🖋️","✒️","🖌️","🖍️","📝","✏️","🔍","🔎","🔏","🔐","🔒","🔓"
        ),
        "Symbols" to listOf(
            "❤️","🧡","💛","💚","💙","💜","🖤","🤍","🤎","💔","❤️‍🔥","❤️‍🩹","❣️","💕","💞","💓",
            "💗","💖","💘","💝","💟","☮️","✝️","☪️","🕉️","☸️","✡️","🔯","🕎","☯️","☦️","🛐",
            "⛎","♈","♉","♊","♋","♌","♍","♎","♏","♐","♑","♒","♓","🆔","⚛️","🉑","📴",
            "📳","🈶","🈚","🈸","🈺","🈷️","✴️","🆚","💮","🉐","㊙️","祝","🈴","🈵","🈹","🈲","🅰️",
            "🅱️","🆎","🆑","🅾️","🆘","❌","⭕","🛑","⛔","📛","🚫","💯","💢","♨️","🚷","🚯","🚳",
            "🚱","🔞","📵","🚭","❗","❕","❓","❔","‼️","⁉️","🔅","🔆","〽️","⚠️","🚸","🔱","⚜️",
            "🔰","♻️","✅","🈯","💹","❇️","✳️","❎","🌐","💠","Ⓜ️","🌀","💤","🏧","🚾","♿","🅿️",
            "🈳","🈂️","🛂","🛃","🛄","🛅","🚹","🚺","🚼","⚧️","🚻","🚮","🎦","📶","🈁","🆖","🆗",
            "🆙","🆒","🆕","🆓","0️⃣","1️⃣","2️⃣","3️⃣","4️⃣","5️⃣","6️⃣","7️⃣","8️⃣","9️⃣","🔟","🔢",
            "#️⃣","*️⃣","⏏️","▶️","⏸️","⏯️","⏹️","⏺️","⏭️","⏮️","⏩","⏪","⏫","⏬","◀️","🔼","🔽",
            "➡️","⬅️","⬆️","⬇️","↗️","↘️","↙️","↖️","↕️","↔️","↪️","↩️","⤴️","⤵️","🔀","🔁","🔂",
            "🔄","🔃","🎵","🎶","➕","➖","➗","✖️","🟰","♾️","💲","💱","™️","©️","®️","〰️","➰",
            "➿","🔚","🔙","🔛","🔝","🔜","✔️","☑️","🔘","🔴","🟠","🟡","🟢","🔵","🟣","⚫","⚪",
            "🟤","🔺","🔻","🔸","🔹","🔶","🔷","🔳","🔲","▪️","▫️","◾","◽","◼️","◻️","🟥","🟧",
            "🟨","🟩","🟦","🟪","⬛","⬜","🟫","🔈","🔉","🔊","🔇","🔔","🔕","📣","📢","👁️‍🗨️"
        ),
        "Flags" to listOf(
            "🏁","🚩","🎌","🏴","🏳️","🏳️‍🌈","🏳️‍⚧️","🏴‍☠️","🇮🇳","🇺🇸","🇬🇧","🇨🇦","🇦🇺","🇯🇵","🇩🇪","🇫🇷",
            "🇮🇹","🇧🇷","🇷🇺","🇨🇳","🇰🇷","🇪🇸","🇦🇪","🇸🇦","🇳🇱","🇸🇪","🇨🇭","🇹🇷","🇿🇦","🇲🇽","🇸🇬","🇳🇿",
            "🇦🇷","🇵🇹","🇳🇴","🇩🇰","🇫🇮","🇵🇱","🇬🇷","🇪🇬","🇮🇩","🇵🇭","🇹🇭","🇻🇳","🇲🇾","🇵🇰","🇧🇩","🇳🇵",
            "🇱🇰","🇮🇪","🇳🇬","🇰🇪","🇺🇦","🇮🇱","🇶🇦","🇰🇼","🇧🇭","🇴🇲","🇯🇴","🇱🇧","🇲🇦","🇳🇿","🇿🇼","🇻🇦"
        )
    )
}

/**
 * Fast offline keyword search index for emojis (supports exact, prefix, and multi-word matching).
 */
object EmojiSearchIndex {
    private data class Entry(val emoji: String, val keywords: List<String>)

    private val entries: List<Entry> by lazy {
        rawKeywordMap.map { (emoji, kwStr) ->
            Entry(emoji, kwStr.split(' ').filter { it.isNotBlank() })
        }
    }

    private val rawKeywordMap: List<Pair<String, String>> = listOf(
        // Fire / Heat / Explosion / Sparkles
        "🔥" to "fire flame hot lit burn blaze heat",
        "❤️‍🔥" to "fire heart passion love burn",
        "🧯" to "fire extinguisher safety",
        "🚒" to "fire truck engine rescue",
        "🎆" to "fireworks celebration party sky",
        "🎇" to "sparkler fireworks party light",
        "🧨" to "firecracker cracker boom dynamite",
        "💥" to "boom explosion collision bang",
        "🕯️" to "candle fire light flame",
        "☀️" to "sun sunny hot bright daylight",
        "🌶️" to "chili hot spicy pepper",
        "🥵" to "hot sweat heat spicy",

        // Smileys & Emotions
        "😀" to "smile happy grin joy face",
        "😃" to "smile happy grin open",
        "😄" to "smile happy laugh grin",
        "😁" to "grin teeth smile happy",
        "😆" to "laugh haha xd happy",
        "😅" to "sweat laugh relief nervous",
        "🤣" to "rofl laugh lol haha crying",
        "😂" to "laugh lol haha tears joy cry",
        "🙂" to "smile slightly happy calm",
        "🙃" to "upside down silly sarcasm",
        "🫠" to "melt melting awkward hot",
        "😉" to "wink flirt joke",
        "😊" to "blush smile happy warm",
        "😇" to "angel halo innocent good",
        "🥰" to "love hearts adore affection",
        "😍" to "love heart eyes crush adore",
        "🤩" to "star struck excited wow amazing",
        "😘" to "kiss love heart blow",
        "😋" to "yum delicious tasty tongue",
        "😛" to "tongue playful silly",
        "😜" to "wink tongue crazy silly",
        "🤪" to "crazy goofy wild zany",
        "🤑" to "money rich dollar cash",
        "🤗" to "hug warm comfort",
        "🫣" to "peek shy hide eyes",
        "🤭" to "giggle oops shy hand",
        "🫡" to "salute respect yes sir",
        "🤫" to "shh quiet secret hush silent",
        "🤔" to "think thinking hmm wonder question",
        "🤐" to "zip mouth secret silent quiet",
        "🤨" to "eyebrow suspicious doubt",
        "😐" to "neutral blank meh flat",
        "😑" to "expressionless annoyed done",
        "😶" to "speechless blank silent",
        "😏" to "smirk sly cool",
        "😒" to "unamused annoyed side eye",
        "🙄" to "eyeroll bored annoyed",
        "😬" to "grimace awkward cringe yikes",
        "😌" to "relieved peace calm sigh",
        "😔" to "sad pensive down sorry",
        "😪" to "sleepy tired drowsy",
        "🤤" to "drool hungry yum want",
        "😴" to "sleep sleeping zzz tired night bed",
        "😷" to "mask sick flu doctor ill",
        "🤒" to "sick fever thermometer ill",
        "🤕" to "hurt bandage injured head",
        "🤢" to "sick nausea green gross",
        "🤮" to "vomit sick puke barf",
        "🤧" to "sneeze cold tissue sick",
        "🥶" to "cold freezing ice winter chill",
        "🥴" to "woozy drunk dizzy",
        "😵‍💫" to "dizzy spiral confused hypnotized",
        "🤯" to "mind blown explode shock wow",
        "🤠" to "cowboy hat yeehaw",
        "🥳" to "party birthday celebrate hooray",
        "🥸" to "disguise incognito glasses mustache",
        "😎" to "cool sunglasses swag chill awesome",
        "🤓" to "nerd geek smart glasses study",
        "🧐" to "monocle inspect detective hmm",
        "😕" to "confused unsure sad",
        "😟" to "worried concern anxious",
        "🙁" to "frown sad unhappy",
        "😮" to "wow surprise gasp oh",
        "😲" to "astonished shocked omg wow",
        "😳" to "flushed shocked embarrassed blush",
        "🥺" to "pleading puppy eyes please cute",
        "🥹" to "tears proud emotional touch",
        "😢" to "cry sad tear upset",
        "😭" to "cry sob crying loud sad tears",
        "😱" to "scream fear scared omg horror",
        "😫" to "tired exhausted whine",
        "🥱" to "yawn sleepy tired bored",
        "😤" to "angry huff mad frustrated",
        "😡" to "angry mad rage red fury",
        "😠" to "angry mad upset",
        "🤬" to "swear curse angry mad",
        "😈" to "devil evil purple naughty",
        "💀" to "skull dead skeleton rip lol",
        "💩" to "poop shit funny",
        "🤡" to "clown joke circus funny",
        "👻" to "ghost boo halloween spooky",
        "👽" to "alien ufo space",
        "🤖" to "robot ai bot tech machine",
        "🙈" to "monkey see no evil shy oops",
        "🙉" to "monkey hear no evil",
        "🙊" to "monkey speak no evil secret",
        "💯" to "100 hundred perfect score agree",
        "💢" to "anger symbol mad",
        "💫" to "dizzy star sparkle",
        "💦" to "sweat water drops splash",
        "💨" to "dash fast wind fart smoke",
        "💬" to "chat speech bubble talk message",
        "💤" to "zzz sleep nap snore",

        // Hearts & Love
        "❤️" to "heart love red romance like",
        "🧡" to "orange heart love",
        "💛" to "yellow heart love friend",
        "💚" to "green heart love",
        "💙" to "blue heart love trust",
        "💜" to "purple heart love",
        "🖤" to "black heart dark love",
        "🤍" to "white heart pure love",
        "🤎" to "brown heart love",
        "💔" to "broken heart sad breakup hurt",
        "❤️‍🩹" to "healing heart mend care",
        "💖" to "sparkle heart love pink",
        "💗" to "growing heart love pink",
        "💓" to "beating heart love",
        "💞" to "revolving hearts love",
        "💕" to "two hearts love cute",
        "💘" to "cupid arrow heart love",
        "💝" to "gift heart love",
        "💋" to "kiss lips lipstick love",

        // Hands, People & Gestures
        "👋" to "wave hi hello bye hey",
        "🤚" to "hand stop high five",
        "✋" to "hand stop high five",
        "👌" to "ok okay nice good perfect",
        "🤌" to "italian chef kiss pinch",
        "🤏" to "pinch small tiny little",
        "✌️" to "peace victory two",
        "🤞" to "fingers crossed luck hope",
        "🫰" to "finger heart snap love money",
        "🤟" to "love you hand rock",
        "🤘" to "rock metal horns",
        "🤙" to "call me shaka chill",
        "👈" to "point left direction",
        "👉" to "point right direction",
        "👆" to "point up direction",
        "👇" to "point down direction",
        "👍" to "thumbs up yes like good ok agree",
        "👎" to "thumbs down no dislike bad",
        "✊" to "fist power punch",
        "👊" to "punch fist bump bro",
        "👏" to "clap applause bravo congrats",
        "🙌" to "celebrate hands praise hooray",
        "🫶" to "heart hands love care",
        "🤝" to "handshake deal agree meet",
        "🙏" to "pray please thanks thank you namaste sorry hope",
        "✍️" to "write writing pen note sign",
        "💅" to "nails beauty sass",
        "🤳" to "selfie photo phone",
        "💪" to "muscle strong gym flex power workout",
        "👀" to "eyes look watch see stare",
        "🧠" to "brain smart mind think iq",
        "👶" to "baby child infant cute",
        "👦" to "boy kid child",
        "👧" to "girl kid child",
        "👨" to "man guy male",
        "👩" to "woman lady female",
        "👴" to "old man grandpa",
        "👵" to "old woman grandma",
        "👮" to "police cop officer",
        "🕵️" to "detective spy search",
        "👷" to "worker builder construction",
        "🤴" to "prince king royal",
        "👸" to "princess queen royal",
        "🦸" to "superhero hero",
        "💃" to "dance dancer woman party",
        "🕺" to "dance dancer man party",
        "🏃" to "run running jog fast",
        "🧘" to "yoga meditate calm peace",
        "👪" to "family home parents kids",
        "🫂" to "hug care comfort friends",

        // Animals, Nature & Weather
        "🐶" to "dog puppy pet woof",
        "🐱" to "cat kitty pet meow",
        "🐭" to "mouse rat",
        "🐰" to "rabbit bunny pet",
        "🦊" to "fox animal",
        "🐻" to "bear teddy animal",
        "🐼" to "panda bear cute",
        "🐨" to "koala bear",
        "🐯" to "tiger cat wild",
        "🦁" to "lion king wild",
        "🐮" to "cow moo farm",
        "🐷" to "pig oink",
        "🐸" to "frog ribbit",
        "🐵" to "monkey ape",
        "🐔" to "chicken hen",
        "🐧" to "penguin bird cold",
        "🐦" to "bird tweet fly",
        "🦅" to "eagle bird fly",
        "🦉" to "owl night wise",
        "🐝" to "bee honey buzz",
        "🦋" to "butterfly nature",
        "🐢" to "turtle slow",
        "🐍" to "snake reptile",
        "🦖" to "dino dinosaur trex",
        "🐙" to "octopus sea",
        "🐬" to "dolphin sea ocean",
        "🐳" to "whale ocean sea",
        "🦈" to "shark sea fish",
        "🐘" to "elephant big",
        "🦄" to "unicorn magic horse",
        "🐉" to "dragon fire",
        "🐾" to "paw print animal dog cat",
        "🌵" to "cactus desert plant",
        "🎄" to "christmas tree xmas holiday",
        "🌳" to "tree nature forest green",
        "🌱" to "plant sprout seed grow",
        "🍀" to "clover luck four leaf",
        "🍂" to "leaf autumn fall",
        "🌹" to "rose flower love red",
        "🌺" to "hibiscus flower",
        "🌸" to "cherry blossom flower pink",
        "🌻" to "sunflower yellow flower",
        "💐" to "bouquet flowers gift",
        "🌍" to "earth world globe planet",
        "🌙" to "moon night crescent sleep",
        "⭐" to "star rating favorite",
        "🌟" to "star glow bright",
        "✨" to "sparkles magic clean shine ai",
        "⚡" to "lightning thunder bolt electric fast energy",
        "🌈" to "rainbow pride color",
        "☁️" to "cloud sky weather",
        "🌧️" to "rain weather wet monsoon",
        "❄️" to "snow cold ice winter",
        "💧" to "water drop tear",
        "🌊" to "wave ocean sea water",

        // Food & Drink
        "🍎" to "apple red fruit",
        "🍊" to "orange fruit citrus",
        "🍋" to "lemon sour yellow",
        "🍌" to "banana fruit",
        "🍉" to "watermelon summer fruit",
        "🍇" to "grapes fruit wine",
        "🍓" to "strawberry berry red fruit",
        "🥭" to "mango fruit summer",
        "🍍" to "pineapple fruit",
        "🥥" to "coconut water",
        "🥑" to "avocado healthy",
        "🍅" to "tomato red veggie",
        "🥕" to "carrot veggie",
        "🌽" to "corn",
        "🍞" to "bread toast",
        "🥐" to "croissant bakery",
        "🧀" to "cheese",
        "🥚" to "egg breakfast",
        "🍳" to "egg fry breakfast cooking",
        "🥞" to "pancakes breakfast",
        "🍗" to "chicken leg food meat",
        "🌭" to "hotdog food",
        "🍔" to "burger hamburger fast food",
        "🍟" to "fries french fast food",
        "🍕" to "pizza slice food party",
        "🥪" to "sandwich lunch",
        "🌮" to "taco food",
        "🥗" to "salad healthy green",
        "🍝" to "pasta spaghetti noodles",
        "🍜" to "ramen noodles soup bowl hot",
        "🍛" to "curry biryani rice indian food",
        "🍚" to "rice bowl food",
        "🥟" to "dumpling momos food",
        "🍦" to "ice cream dessert cold sweet",
        "🍰" to "cake slice dessert sweet",
        "🎂" to "birthday cake party candles",
        "🧁" to "cupcake dessert",
        "🍫" to "chocolate candy sweet",
        "🍿" to "popcorn movie snack",
        "🍩" to "donut doughnut sweet",
        "🍪" to "cookie biscuit sweet",
        "🥛" to "milk glass",
        "☕" to "coffee tea chai hot morning mug cafe",
        "🍵" to "tea green matcha",
        "🧃" to "juice box drink",
        "🥤" to "soda drink cup straw",
        "🧋" to "boba bubble tea",
        "🍺" to "beer drink pub",
        "🍻" to "cheers beer drinks party",
        "🥂" to "cheers champagne toast",
        "🍷" to "wine glass drink",
        "🍾" to "champagne bottle celebrate",

        // Activity & Sports
        "⚽" to "football soccer ball sport",
        "🏀" to "basketball ball sport",
        "🏏" to "cricket bat ball sport",
        "🎾" to "tennis ball sport",
        "🏸" to "badminton shuttle sport",
        "🥊" to "boxing glove fight",
        "🏆" to "trophy win winner cup award",
        "🥇" to "gold medal first winner",
        "🎯" to "target bullseye goal aim",
        "🎮" to "game gaming controller play",
        "🎲" to "dice luck board game",
        "♟️" to "chess game strategy",
        "🎨" to "art paint draw palette color",
        "🎬" to "movie cinema film action",
        "🎤" to "mic microphone sing karaoke voice",
        "🎧" to "headphones music audio listen",
        "🎵" to "music note song",
        "🎶" to "music notes song melody",
        "🎹" to "piano keyboard music",
        "🎸" to "guitar music rock",
        "🥁" to "drum beat music",

        // Travel & Places
        "🚗" to "car drive vehicle auto",
        "🚕" to "taxi cab ride",
        "🚌" to "bus transit",
        "🏎️" to "race car fast f1",
        "🚓" to "police car siren",
        "🚑" to "ambulance medical emergency",
        "🚲" to "bike bicycle cycle",
        "🛵" to "scooter vespa ride",
        "🏍️" to "motorcycle bike ride",
        "🛺" to "auto rickshaw tuktuk",
        "🚆" to "train rail travel",
        "🚇" to "metro subway train",
        "✈️" to "plane airplane flight travel trip",
        "🚀" to "rocket launch space fast startup",
        "🛸" to "ufo alien space",
        "⛵" to "boat sail",
        "⛽" to "fuel petrol gas",
        "🚦" to "traffic light signal",
        "🗺️" to "map world travel",
        "🏠" to "home house",
        "🏢" to "office building work",
        "🏥" to "hospital medical doctor",
        "🏦" to "bank money",
        "🏨" to "hotel stay",
        "🏫" to "school college study",
        "🛕" to "temple hindu",
        "🕌" to "mosque islam",
        "⛪" to "church",
        "🏖️" to "beach vacation sea",
        "🏔️" to "mountain snow hike",

        // Objects & Tech
        "⌚" to "watch time smartwatch",
        "📱" to "phone mobile smartphone cell",
        "💻" to "laptop computer pc mac work",
        "⌨️" to "keyboard type",
        "📷" to "camera photo picture",
        "📹" to "video camera record",
        "📺" to "tv television watch",
        "🔋" to "battery power charge",
        "🔌" to "plug electric power",
        "💡" to "bulb light idea smart",
        "🔦" to "flashlight torch light",
        "🪔" to "diya lamp diwali light",
        "💸" to "money flying spend cash",
        "💵" to "money cash dollar bill",
        "🪙" to "coin money gold",
        "💰" to "money bag rich cash",
        "💳" to "credit card pay bank",
        "💎" to "diamond gem jewel ring",
        "🔧" to "wrench tool fix repair",
        "🔨" to "hammer tool build",
        "⚙️" to "gear settings config",
        "💣" to "bomb explode",
        "🛡️" to "shield protect privacy guard",
        "💊" to "pill medicine tablet capsule health",
        "💉" to "syringe injection vaccine",
        "🔑" to "key unlock password",
        "🔒" to "lock secure private",
        "🔓" to "unlock open",
        "🛒" to "cart shop shopping buy",
        "🎁" to "gift present birthday surprise",
        "🎈" to "balloon party birthday",
        "🎉" to "party confetti celebrate congrats",
        "🎊" to "confetti celebrate party",
        "✉️" to "mail email letter message",
        "📦" to "box package delivery parcel",
        "📅" to "calendar date schedule",
        "📊" to "chart graph data stats",
        "📚" to "books study read library",
        "📖" to "book read open",
        "📝" to "note memo write text",
        "✏️" to "pencil draw edit write",
        "📌" to "pin save",
        "📍" to "location pin map place",
        "✂️" to "scissors cut",
        "🔍" to "search find zoom",

        // Symbols & Indicators
        "✅" to "check tick done yes green ok pass",
        "✔️" to "check tick done ok",
        "☑️" to "check box tick",
        "❌" to "cross x wrong no cancel fail delete",
        "⭕" to "circle o",
        "🛑" to "stop halt",
        "⚠️" to "warning alert caution danger",
        "❗" to "exclamation alert important bang",
        "❓" to "question ask help what",
        "‼️" to "exclamation double",
        "♻️" to "recycle green eco",
        "🌐" to "globe web internet language",
        "🔔" to "bell alert notify ring notification",
        "🔕" to "mute silent bell",
        "🔊" to "volume loud sound speaker",
        "🔇" to "mute quiet silent",
        "▶️" to "play start video",
        "⏸️" to "pause stop",
        "➡️" to "right arrow next forward",
        "⬅️" to "left arrow back",
        "⬆️" to "up arrow",
        "⬇️" to "down arrow",
        "🔄" to "refresh reload sync repeat",
        "➕" to "plus add math",
        "➖" to "minus subtract",
        "♾️" to "infinity forever loop",
        "🔴" to "red circle dot",
        "🟠" to "orange circle dot",
        "🟡" to "yellow circle dot",
        "🟢" to "green circle dot",
        "🔵" to "blue circle dot",
        "🟣" to "purple circle dot",
        "⚫" to "black circle dot",
        "⚪" to "white circle dot",

        // Flags
        "🏁" to "flag finish race",
        "🚩" to "red flag warning",
        "🏳️‍🌈" to "rainbow pride flag",
        "🇮🇳" to "india indian bharat flag tiranga",
        "🇺🇸" to "usa us america flag",
        "🇬🇧" to "uk britain england flag",
        "🇨🇦" to "canada flag",
        "🇦🇺" to "australia flag",
        "🇯🇵" to "japan flag",
        "🇩🇪" to "germany flag",
        "🇫🇷" to "france flag",
        "🇮🇹" to "italy flag",
        "🇧🇷" to "brazil flag",
        "🇨🇳" to "china flag",
        "🇰🇷" to "korea south flag",
        "🇪🇸" to "spain flag",
        "🇦🇪" to "uae dubai flag",
        "🇸🇦" to "saudi arabia flag",
        "🇸🇬" to "singapore flag",
        "🇳🇵" to "nepal flag",
        "🇵🇰" to "pakistan flag",
        "🇧🇩" to "bangladesh flag",
        "🇱🇰" to "sri lanka flag"
    )

    fun search(query: String, fallbackRecents: List<String> = emptyList(), maxResults: Int = 48): List<String> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            if (fallbackRecents.isNotEmpty()) return fallbackRecents.take(maxResults)
            return listOf("😀", "😂", "😍", "🥰", "🤔", "😎", "😭", "🥺", "🔥", "❤️", "👍", "🙏", "🎉", "✨", "💯", "🥳")
        }

        val tokens = q.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val scored = ArrayList<Pair<String, Int>>()

        for (entry in entries) {
            var totalScore = 0
            var matchedAll = true
            for (tok in tokens) {
                var bestTokScore = 0
                for (kw in entry.keywords) {
                    val s = when {
                        kw == tok -> 100
                        kw.startsWith(tok) -> 70
                        tok.length >= 2 && kw.contains(tok) -> 35
                        else -> 0
                    }
                    if (s > bestTokScore) bestTokScore = s
                }
                if (bestTokScore == 0) {
                    matchedAll = false
                    break
                }
                totalScore += bestTokScore
            }
            if (matchedAll && totalScore > 0) {
                scored.add(entry.emoji to totalScore)
            }
        }

        return scored
            .sortedByDescending { it.second }
            .map { it.first }
            .distinct()
            .take(maxResults)
    }
}
