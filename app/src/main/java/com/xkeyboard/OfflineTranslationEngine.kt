package com.xkeyboard

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * OfflineTranslationEngine
 * Hybrid natural-language translation engine:
 *  1. When internet is available, uses neural machine translation (zero API key / zero credit limits)
 *     plus background pre-translation while typing for natural, human-sounding local speech.
 *  2. When offline, falls back gracefully to a colloquial phrase, clause-template & lexicon engine
 *     in natural target word order (SOV for Indic scripts).
 */
object OfflineTranslationEngine {

    private val translateExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val memoryCache = object : LruCache<String, String>(256) {}
    private val inFlightKeys = java.util.Collections.synchronizedSet(HashSet<String>())

    // Canonical English phrase -> Map<langCode, natural colloquial translatedPhrase>
    private val phraseTable: LinkedHashMap<String, Map<String, String>> = linkedMapOf(
        "how are you" to mapOf(
            "hi" to "आप कैसे हैं", "bn" to "আপনি কেমন আছেন", "ta" to "நீங்கள் எப்படி இருக்கிறீர்கள்",
            "te" to "మీరు ఎలా ఉన్నారు", "mr" to "तुम्ही कसे आहात", "gu" to "તમે કેમ છો",
            "kn" to "ನೀವು ಹೇಗಿದ್ದೀರಿ", "ml" to "സുഖമാണോ", "pa" to "ਤੁਸੀਂ ਕਿਵੇਂ ਹੋ",
            "es" to "¿cómo estás?", "fr" to "comment allez-vous", "de" to "wie geht es dir",
            "pt" to "como você está", "ru" to "как дела", "ar" to "كيف حالك"
        ),
        "what do you want to eat" to mapOf(
            "hi" to "आप क्या खाना चाहते हैं", "bn" to "আপনি কী খেতে চান", "ta" to "நீங்கள் என்ன சாப்பிட விரும்புகிறீர்கள்",
            "te" to "మీరు ఏమి తినాలనుకుంటున్నారు", "mr" to "तुम्हाला काय खायचे आहे", "gu" to "તમારે શું ખાવું છે",
            "kn" to "ನೀವು ಏನು ತಿನ್ನಲು ಬಯಸುತ್ತೀರಿ", "ml" to "നിങ്ങൾക്ക് എന്താണ് കഴിക്കേണ്ടത്", "pa" to "ਤੁਸੀਂ ਕੀ ਖਾਣਾ ਚਾਹੁੰਦੇ ਹੋ",
            "es" to "¿qué quieres comer?", "fr" to "qu'est-ce que tu veux manger", "de" to "was möchtest du essen",
            "pt" to "o que você quer comer", "ru" to "что ты хочешь поесть", "ar" to "ماذا تريد أن تأكل"
        ),
        "what you want to eat" to mapOf(
            "hi" to "आप क्या खाना चाहते हैं", "bn" to "তুমি কী খেতে চাও", "ta" to "நீங்கள் என்ன சாப்பிட விரும்புகிறீர்கள்",
            "te" to "మీరు ఏమి తినాలనుకుంటున్నారు", "mr" to "तुम्हाला काय खायचे आहे", "gu" to "તમારે શું ખાવું છે",
            "kn" to "ನೀವು ಏನು ತಿನ್ನಲು ಬಯಸುತ್ತೀರಿ", "ml" to "നിങ്ങൾക്ക് എന്താണ് കഴിക്കേണ്ടത്", "pa" to "ਤੁਸੀਂ ਕੀ ਖਾਣਾ ਚਾਹੁੰਦੇ ਹੋ",
            "es" to "¿qué quieres comer?", "fr" to "qu'est-ce que tu veux manger", "de" to "was möchtest du essen",
            "pt" to "o que você quer comer", "ru" to "что ты хочешь поесть", "ar" to "ماذا تريد أن تأكل"
        ),
        "what do you want" to mapOf(
            "hi" to "आपको क्या चाहिए", "bn" to "তোমার কী চাই", "ta" to "உங்களுக்கு என்ன வேண்டும்",
            "te" to "మీకు ఏమి కావాలి", "mr" to "तुम्हाला काय हवे आहे", "gu" to "તમારે શું જોઈએ છે",
            "kn" to "ನಿಮಗೆ ಏನು ಬೇಕು", "ml" to "നിങ്ങൾക്ക് എന്താണ് വേണ്ടത്", "pa" to "ਤੁਹਾਨੂੰ ਕੀ ਚਾਹੀਦਾ ਹੈ",
            "es" to "¿qué quieres?", "fr" to "que veux-tu", "de" to "was möchtest du",
            "pt" to "o que você quer", "ru" to "чего ты хочешь", "ar" to "ماذا تريد"
        ),
        "what are you eating" to mapOf(
            "hi" to "आप क्या खा रहे हैं", "bn" to "তুমি কী খাচ্ছো", "ta" to "நீங்கள் என்ன சாப்பிடுகிறீர்கள்",
            "te" to "మీరు ఏమి తింటున్నారు", "mr" to "तुम्ही काय खात आहात", "gu" to "તમે શું ખાઓ છો",
            "kn" to "ನೀವು ಏನು ತಿನ್ನುತ್ತಿದ್ದೀರಿ", "ml" to "നിങ്ങൾ എന്താണ് കഴിക്കുന്നത്", "pa" to "ਤੁਸੀਂ ਕੀ ਖਾ ਰਹੇ ਹੋ",
            "es" to "¿qué estás comiendo?", "fr" to "qu'est-ce que tu manges", "de" to "was isst du",
            "pt" to "o que você está comendo", "ru" to "что ты ешь", "ar" to "ماذا تأكل"
        ),
        "did you eat" to mapOf(
            "hi" to "क्या आपने खाना खाया", "bn" to "তুমি কি খেয়েছো", "ta" to "நீங்கள் சாப்பிட்டீர்களா",
            "te" to "మీరు తిన్నారా", "mr" to "तुम्ही जेवलात का", "gu" to "તમે જમ્યા કે નહીં",
            "kn" to "ನೀವು ಊಟ ಮಾಡಿದಿರಾ", "ml" to "നിങ്ങൾ ഭക്ഷണം കഴിച്ചോ", "pa" to "ਕੀ ਤੁਸੀਂ ਖਾਣਾ ਖਾਧਾ",
            "es" to "¿ya comiste?", "fr" to "as-tu mangé", "de" to "hast du gegessen",
            "pt" to "você já comeu", "ru" to "ты уже поел", "ar" to "هل أكلت"
        ),
        "have you eaten" to mapOf(
            "hi" to "क्या आपने खाना खा लिया", "bn" to "তুমি কি খেয়ে নিয়েছো", "ta" to "நீங்கள் சாப்பிட்டுவிட்டீர்களா",
            "te" to "మీరు తిన్నారా", "mr" to "तुमचे जेवण झाले का", "gu" to "તમે જમી લીધું",
            "kn" to "ನಿಮ್ಮ ಊಟ ಆಯ್ತಾ", "ml" to "ഭക്ഷണം കഴിച്ചോ", "pa" to "ਕੀ ਤੁਸੀਂ ਖਾਣਾ ਖਾ ਲਿਆ",
            "es" to "¿has comido ya?", "fr" to "as-tu déjà mangé", "de" to "hast du schon gegessen",
            "pt" to "você já comeu", "ru" to "ты уже поел", "ar" to "هل تناولت الطعام"
        ),
        "i am hungry" to mapOf(
            "hi" to "मुझे भूख लगी है", "bn" to "আমার খুব খিদে পেয়েছে", "ta" to "எனக்குப் பசிக்கிறது",
            "te" to "నాకు ఆకలిగా ఉంది", "mr" to "मला भूक लागली आहे", "gu" to "મને ભૂખ લાગી છે",
            "kn" to "ನನಗೆ ಹಸಿವಾಗಿದೆ", "ml" to "എനിക്ക് വിശക്കുന്നു", "pa" to "ਮੈਨੂੰ ਭੁੱਖ ਲੱਗੀ ਹੈ",
            "es" to "tengo hambre", "fr" to "j'ai faim", "de" to "ich habe hunger",
            "pt" to "estou com fome", "ru" to "я голоден", "ar" to "أنا جائع"
        ),
        "let's eat" to mapOf(
            "hi" to "चलो खाना खाते हैं", "bn" to "চলো খাওয়া যাক", "ta" to "வாங்க சாப்பிடலாம்",
            "te" to "రండి తిందాం", "mr" to "चला जेवूया", "gu" to "ચાલો જમીએ",
            "kn" to "ಬನ್ನಿ ಊಟ ಮಾಡೋಣ", "ml" to "നമുക്ക് കഴിക്കാം", "pa" to "ਚੱਲੋ ਖਾਣਾ ਖਾਈਏ",
            "es" to "vamos a comer", "fr" to "allons manger", "de" to "lass uns essen",
            "pt" to "vamos comer", "ru" to "пошли поедим", "ar" to "هيا نأكل"
        ),
        "i am fine" to mapOf(
            "hi" to "मैं ठीक हूँ", "bn" to "আমি ভালো আছি", "ta" to "நான் நலமாக இருக்கிறேன்",
            "te" to "నేను బాగున్నాను", "mr" to "मी बरा आहे", "gu" to "હું મજામાં છું",
            "kn" to "ನಾನು ಚೆನ್ನಾಗಿದ್ದೇನೆ", "ml" to "എനിക്ക് സുഖമാണ്", "pa" to "ਮੈਂ ਠੀਕ ਹਾਂ",
            "es" to "estoy bien", "fr" to "je vais bien", "de" to "mir geht es gut",
            "pt" to "eu estou bem", "ru" to "у меня всё хорошо", "ar" to "أنا بخير"
        ),
        "what are you doing" to mapOf(
            "hi" to "आप क्या कर रहे हैं", "bn" to "তুমি কি করছো", "ta" to "நீங்கள் என்ன செய்கிறீர்கள்",
            "te" to "మీరు ఏమి చేస్తున్నారు", "mr" to "तुम्ही काय करत आहात", "gu" to "તમે શું કરો છો",
            "kn" to "ನೀವು ಏನು ಮಾಡುತ್ತಿದ್ದೀರಿ", "ml" to "നിങ്ങൾ എന്താണ് ചെയ്യുന്നത്", "pa" to "ਤੁਸੀਂ ਕੀ ਕਰ ਰਹੇ ਹੋ",
            "es" to "¿qué estás haciendo?", "fr" to "que fais-tu", "de" to "was machst du",
            "pt" to "o que você está fazendo", "ru" to "что ты делаешь", "ar" to "ماذا تفعل"
        ),
        "where are you going" to mapOf(
            "hi" to "आप कहाँ जा रहे हैं", "bn" to "তুমি কোথায় যাচ্ছো", "ta" to "நீங்கள் எங்கே போகிறீர்கள்",
            "te" to "మీరు ఎక్కడికి వెళ్తున్నారు", "mr" to "तुम्ही कुठे जात आहात", "gu" to "તમે ક્યાં જાઓ છો",
            "kn" to "ನೀವು ಎಲ್ಲಿಗೆ ಹೋಗುತ್ತಿದ್ದೀರಿ", "ml" to "നിങ്ങൾ എവിടെ പോകുന്നു", "pa" to "ਤੁਸੀਂ ਕਿੱਥੇ ਜਾ ਰਹੇ ਹੋ",
            "es" to "¿a dónde vas?", "fr" to "où vas-tu", "de" to "wohin gehst du",
            "pt" to "onde você vai", "ru" to "куда ты идёшь", "ar" to "إلى أين تذهب"
        ),
        "when are you coming" to mapOf(
            "hi" to "आप कब आ रहे हैं", "bn" to "তুমি কখন আসছো", "ta" to "நீங்கள் எப்போது வருகிறீர்கள்",
            "te" to "మీరు ఎప్పుడు వస్తున్నారు", "mr" to "तुम्ही कधी येत आहात", "gu" to "તમે ક્યારે આવો છો",
            "kn" to "ನೀವು ಯಾವಾಗ ಬರುತ್ತಿದ್ದೀರಿ", "ml" to "നിങ്ങൾ എപ്പോൾ വരും", "pa" to "ਤੁਸੀਂ ਕਦੋਂ ਆ ਰਹੇ ਹੋ",
            "es" to "¿cuándo vienes?", "fr" to "quand viens-tu", "de" to "wann kommst du",
            "pt" to "quando você vem", "ru" to "когда ты придёшь", "ar" to "متى ستأتي"
        ),
        "what is your name" to mapOf(
            "hi" to "आपका नाम क्या है", "bn" to "আপনার নাম কী", "ta" to "உங்கள் பெயர் என்ன",
            "te" to "మీ పేరు ఏమిటి", "mr" to "तुमचे नाव काय आहे", "gu" to "તમારું નામ શું છે",
            "kn" to "ನಿಮ್ಮ ಹೆಸರು ಏನು", "ml" to "നിങ്ങളുടെ പേര് എന്താണ്", "pa" to "ਤੁਹਾਡਾ ਨਾਮ ਕੀ ਹੈ",
            "es" to "¿cómo te llamas?", "fr" to "comment tu t'appelles", "de" to "wie heißt du",
            "pt" to "qual é o seu nome", "ru" to "как тебя зовут", "ar" to "ما اسمك"
        ),
        "my name is" to mapOf(
            "hi" to "मेरा नाम", "bn" to "আমার নাম", "ta" to "என் பெயர்",
            "te" to "నా పేరు", "mr" to "माझे नाव", "gu" to "મારું નામ",
            "kn" to "ನನ್ನ ಹೆಸರು", "ml" to "എന്റെ പേര്", "pa" to "ਮੇਰਾ ਨਾਮ",
            "es" to "me llamo", "fr" to "je m'appelle", "de" to "ich heiße",
            "pt" to "meu nome é", "ru" to "меня зовут", "ar" to "اسمي"
        ),
        "good morning" to mapOf(
            "hi" to "सुप्रभात", "bn" to "সুপ্রভাত", "ta" to "காலை வணக்கம்",
            "te" to "శుభోదయం", "mr" to "सुप्रभात", "gu" to "સુપ્રભાત",
            "kn" to "ಶುಭೋದಯ", "ml" to "സുപ്രഭാതം", "pa" to "ਸ਼ੁਭ ਸਵੇਰ",
            "es" to "buenos días", "fr" to "bonjour", "de" to "guten morgen",
            "pt" to "bom dia", "ru" to "доброе утро", "ar" to "صباح الخير"
        ),
        "good afternoon" to mapOf(
            "hi" to "नमस्कार", "bn" to "শুভ অপরাহ্ন", "ta" to "மதிய வணக்கம்",
            "te" to "శుభ మధ్యాహ్నం", "mr" to "शुभ दुपार", "gu" to "શુભ બપોર",
            "kn" to "ಶುಭ ಮಧ್ಯಾಹ್ನ", "ml" to "ശുഭ ഉച്ചയ്ക്ക്", "pa" to "ਸ਼ੁਭ ਦੁਪਹਿਰ",
            "es" to "buenas tardes", "fr" to "bon après-midi", "de" to "guten tag",
            "pt" to "boa tarde", "ru" to "добрый день", "ar" to "مساء الخير"
        ),
        "good night" to mapOf(
            "hi" to "शुभ रात्रि", "bn" to "শুভ রাত্রি", "ta" to "இனிய இரவு",
            "te" to "శుభ రాత్రి", "mr" to "शुभ रात्री", "gu" to "શુભ રાત્રિ",
            "kn" to "ಶುಭ ರಾತ್ರಿ", "ml" to "ശുഭ രാത്രി", "pa" to "ਸ਼ੁਭ ਰਾਤ",
            "es" to "buenas noches", "fr" to "bonne nuit", "de" to "gute nacht",
            "pt" to "boa noite", "ru" to "спокойной ночи", "ar" to "تصبح على خير"
        ),
        "good evening" to mapOf(
            "hi" to "शुभ संध्या", "bn" to "শুভ সন্ধ্যা", "ta" to "மாலை வணக்கம்",
            "te" to "శుభ సాయంత్రం", "mr" to "शुभ संध्या", "gu" to "શુભ સાંજ",
            "kn" to "ಶುಭ ಸಂಜೆ", "ml" to "ശുഭ സായാഹ്നം", "pa" to "ਸ਼ੁਭ ਸ਼ਾਮ",
            "es" to "buenas tardes", "fr" to "bonsoir", "de" to "guten abend",
            "pt" to "boa noite", "ru" to "добрый вечер", "ar" to "مساء الخير"
        ),
        "thank you very much" to mapOf(
            "hi" to "बहुत-बहुत धन्यवाद", "bn" to "অনেক ধন্যবাদ", "ta" to "மிக்க நன்றி",
            "te" to "చాలా ధన్యవాదాలు", "mr" to "खूप खूप धन्यवाद", "gu" to "ખૂબ ખૂબ આભાર",
            "kn" to "ತುಂಬಾ ಧನ್ಯವಾದಗಳು", "ml" to "വളരെ നന്ദി", "pa" to "ਬਹੁਤ ਬਹੁਤ ਧੰਨਵਾਦ",
            "es" to "muchas gracias", "fr" to "merci beaucoup", "de" to "vielen dank",
            "pt" to "muito obrigado", "ru" to "большое спасибо", "ar" to "شكراً جزيلاً"
        ),
        "thank you" to mapOf(
            "hi" to "धन्यवाद", "bn" to "ধন্যবাদ", "ta" to "நன்றி",
            "te" to "ధన్యవాదాలు", "mr" to "धन्यवाद", "gu" to "આભાર",
            "kn" to "ಧನ್ಯವಾದಗಳು", "ml" to "നന്ദി", "pa" to "ਧੰਨਵਾਦ",
            "es" to "gracias", "fr" to "merci", "de" to "danke",
            "pt" to "obrigado", "ru" to "спасибо", "ar" to "شكراً"
        ),
        "see you soon" to mapOf(
            "hi" to "जल्द मिलते हैं", "bn" to "শীঘ্রই দেখা হবে", "ta" to "விரைவில் சந்திப்போம்",
            "te" to "త్వరలో కలుద్దాం", "mr" to "लवकरच भेटू", "gu" to "જલ્દી મળીશું",
            "kn" to "ಬೇಗ ಸಿಗೋಣ", "ml" to "വേഗം കാണാം", "pa" to "ਜਲਦੀ ਮਿਲਦੇ ਹਾਂ",
            "es" to "hasta pronto", "fr" to "à bientôt", "de" to "bis bald",
            "pt" to "até breve", "ru" to "до скорого", "ar" to "أراك قريباً"
        ),
        "see you tomorrow" to mapOf(
            "hi" to "कल मिलते हैं", "bn" to "আগামীকাল দেখা হবে", "ta" to "நாளை சந்திப்போம்",
            "te" to "రేపు కలుద్దాం", "mr" to "उद्या भेटू", "gu" to "કાલે મળીશું",
            "kn" to "ನಾಳೆ ಸಿಗೋಣ", "ml" to "നാളെ കാണാം", "pa" to "ਕੱਲ੍ਹ ਮਿਲਦੇ ਹਾਂ",
            "es" to "hasta mañana", "fr" to "à demain", "de" to "bis morgen",
            "pt" to "até amanhã", "ru" to "увидимся завтра", "ar" to "أراك غداً"
        ),
        "talk to you later" to mapOf(
            "hi" to "बाद में बात करते हैं", "bn" to "পরে কথা হবে", "ta" to "பிறகு பேசுகிறேன்",
            "te" to "తర్వాత మాట్లాడతాను", "mr" to "नंतर बोलूया", "gu" to "પછી વાત કરીએ",
            "kn" to "ಆಮೇಲೆ ಮಾತಾಡೋಣ", "ml" to "പിന്നെ സംസാരിക്കാം", "pa" to "ਬਾਅਦ ਵਿੱਚ ਗੱਲ ਕਰਦੇ ਹਾਂ",
            "es" to "hablamos luego", "fr" to "on se reparle plus tard", "de" to "wir sprechen später",
            "pt" to "falo com você depois", "ru" to "поговорим позже", "ar" to "نتحدث لاحقاً"
        ),
        "call you later" to mapOf(
            "hi" to "बाद में कॉल करता हूँ", "bn" to "পরে কল করছি", "ta" to "பிறகு அழைக்கிறேன்",
            "te" to "తర్వాత కాల్ చేస్తాను", "mr" to "नंतर कॉल करतो", "gu" to "પછી કૉલ કરું છું",
            "kn" to "ಆಮೇಲೆ ಕರೆ ಮಾಡುತ್ತೇನೆ", "ml" to "പിന്നെ വിളിക്കാം", "pa" to "ਬਾਅਦ ਵਿੱਚ ਕਾਲ ਕਰਦਾ ਹਾਂ",
            "es" to "te llamo luego", "fr" to "je t'appelle plus tard", "de" to "ich rufe dich später an",
            "pt" to "te ligo depois", "ru" to "позвоню позже", "ar" to "سأتصل بك لاحقاً"
        ),
        "on my way" to mapOf(
            "hi" to "मैं रास्ते में हूँ", "bn" to "আমি পথে আছি", "ta" to "நான் வரும் வழியில் இருக்கிறேன்",
            "te" to "నేను దారిలో ఉన్నాను", "mr" to "मी वाटेत आहे", "gu" to "હું રસ્તામાં છું",
            "kn" to "ನಾನು ದಾರಿಯಲ್ಲಿದ್ದೇನೆ", "ml" to "ഞാൻ വഴിയിലാണ്", "pa" to "ਮੈਂ ਰਸਤੇ ਵਿੱਚ ਹਾਂ",
            "es" to "estoy en camino", "fr" to "je suis en route", "de" to "ich bin unterwegs",
            "pt" to "estou a caminho", "ru" to "я в пути", "ar" to "أنا في الطريق"
        ),
        "where are you" to mapOf(
            "hi" to "आप कहाँ हैं", "bn" to "তুমি কোথায়", "ta" to "நீங்கள் எங்கே இருக்கிறீர்கள்",
            "te" to "మీరు ఎక్కడ ఉన్నారు", "mr" to "तुम्ही कुठे आहात", "gu" to "તમે ક્યાં છો",
            "kn" to "ನೀವು ಎಲ್ಲಿದ್ದೀರಿ", "ml" to "നിങ്ങൾ എവിടെയാണ്", "pa" to "ਤੁਸੀਂ ਕਿੱਥੇ ਹੋ",
            "es" to "¿dónde estás?", "fr" to "où es-tu", "de" to "wo bist du",
            "pt" to "onde você está", "ru" to "где ты", "ar" to "أين أنت"
        ),
        "call me" to mapOf(
            "hi" to "मुझे कॉल करें", "bn" to "আমাকে কল করো", "ta" to "என்னை அழைக்கவும்",
            "te" to "నాకు కాల్ చేయండి", "mr" to "मला कॉल करा", "gu" to "મને કૉલ કરો",
            "kn" to "ನನಗೆ ಕರೆ ಮಾಡಿ", "ml" to "എന്നെ വിളിക്കൂ", "pa" to "ਮੈਨੂੰ ਕਾਲ ਕਰੋ",
            "es" to "llámame", "fr" to "appelle-moi", "de" to "ruf mich an",
            "pt" to "me liga", "ru" to "позвони мне", "ar" to "اتصل بي"
        ),
        "i love you" to mapOf(
            "hi" to "मैं तुमसे प्यार करता हूँ", "bn" to "আমি তোমায় ভালোবাসি", "ta" to "நான் உன்னை காதலிக்கிறேன்",
            "te" to "నేను నిన్ను ప్రేమిస్తున్నాను", "mr" to "माझे तुझ्यावर प्रेम आहे", "gu" to "હું તને પ્રેમ કરું છું",
            "kn" to "ನಾನು ನಿನ್ನನ್ನು ಪ್ರೀತಿಸುತ್ತೇನೆ", "ml" to "ഞാൻ നിന്നെ സ്നേഹിക്കുന്നു", "pa" to "ਮੈਂ ਤੁਹਾਨੂੰ ਪਿਆਰ ਕਰਦਾ ਹਾਂ",
            "es" to "te quiero", "fr" to "je t'aime", "de" to "ich liebe dich",
            "pt" to "eu te amo", "ru" to "я тебя люблю", "ar" to "أحبك"
        ),
        "wait a minute" to mapOf(
            "hi" to "एक मिनट रुकिए", "bn" to "এক মিনিট অপেক্ষা করুন", "ta" to "ஒரு நிமிடம் இருங்கள்",
            "te" to "ఒక నిమిషం ఆగండి", "mr" to "एक मिनिट थांबा", "gu" to "એક મિનિટ રોકો",
            "kn" to "ಒಂದು ನಿಮಿಷ ಇರಿ", "ml" to "ഒരു മിനിറ്റ് കാത്തിരിക്കൂ", "pa" to "ਇੱਕ ਮਿੰਟ ਰੁਕੋ",
            "es" to "espera un minuto", "fr" to "attends une minute", "de" to "warte eine minute",
            "pt" to "espere um minuto", "ru" to "подожди минуту", "ar" to "انتظر دقيقة"
        ),
        "take care" to mapOf(
            "hi" to "अपना ख्याल रखना", "bn" to "যত্ন নিও", "ta" to "கவனமாக இருங்கள்",
            "te" to "జాగ్రత్త", "mr" to "काळजी घ्या", "gu" to "કાળજી રાખજો",
            "kn" to "ಕಾಳಜಿ ವಹಿಸಿ", "ml" to "ശ്രദ്ധിക്കുക", "pa" to "ਆਪਣਾ ਖਿਆਲ ਰੱਖਣਾ",
            "es" to "cuídate", "fr" to "prends soin de toi", "de" to "pass auf dich auf",
            "pt" to "se cuida", "ru" to "береги себя", "ar" to "اعتن بنفسك"
        ),
        "no problem" to mapOf(
            "hi" to "कोई बात नहीं", "bn" to "কোনো সমস্যা নেই", "ta" to "பிரச்சனை இல்லை",
            "te" to "పర్వాలేదు", "mr" to "काही हरकत नाही", "gu" to "કોઈ વાંધો નહીં",
            "kn" to "ತೊಂದರೆ ಇಲ್ಲ", "ml" to "കുഴപ്പമില്ല", "pa" to "ਕੋਈ ਗੱਲ ਨਹੀਂ",
            "es" to "no hay problema", "fr" to "pas de problème", "de" to "kein problem",
            "pt" to "sem problema", "ru" to "без проблем", "ar" to "لا مشكلة"
        ),
        "i don't know" to mapOf(
            "hi" to "मुझे नहीं पता", "bn" to "আমি জানি না", "ta" to "எனக்குத் தெரியாது",
            "te" to "నాకు తెలియదు", "mr" to "मला माहित नाही", "gu" to "મને ખબર નથી",
            "kn" to "ನನಗೆ ಗೊತ್ತಿಲ್ಲ", "ml" to "എനിക്കറിയില്ല", "pa" to "ਮੈਨੂੰ ਨਹੀਂ ਪਤਾ",
            "es" to "no sé", "fr" to "je ne sais pas", "de" to "ich weiß nicht",
            "pt" to "não sei", "ru" to "я не знаю", "ar" to "لا أعرف"
        ),
        "i am sorry" to mapOf(
            "hi" to "मुझे माफ़ करें", "bn" to "আমি দুঃখিত", "ta" to "என்னை மன்னியுங்கள்",
            "te" to "నన్ను క్షమించండి", "mr" to "मला माफ करा", "gu" to "મને માફ કરશો",
            "kn" to "ನನ್ನನ್ನು ಕ್ಷಮಿಸಿ", "ml" to "ക്ഷമിക്കണം", "pa" to "ਮੈਨੂੰ ਮਾਫ਼ ਕਰੋ",
            "es" to "lo siento", "fr" to "je suis désolé", "de" to "es tut mir leid",
            "pt" to "sinto muito", "ru" to "мне жаль", "ar" to "أنا آسف"
        ),
        "let's go" to mapOf(
            "hi" to "चलो चलते हैं", "bn" to "চলো যাই", "ta" to "போகலாம்",
            "te" to "వెళ్దాం", "mr" to "चला जाऊया", "gu" to "ચાલો જઈએ",
            "kn" to "ಹೋಗೋಣ", "ml" to "പോകാം", "pa" to "ਚੱਲੋ ਚੱਲੀਏ",
            "es" to "vámonos", "fr" to "allons-y", "de" to "lass uns gehen",
            "pt" to "vamos lá", "ru" to "пошли", "ar" to "هيا بنا"
        ),
        "happy birthday" to mapOf(
            "hi" to "जन्मदिन की शुभकामनाएँ", "bn" to "শুভ জন্মদিন", "ta" to "பிறந்தநாள் வாழ்த்துக்கள்",
            "te" to "పుట్టినరోజు శుభాకాంక్షలు", "mr" to "वाढदिवसाच्या शुभेच्छा", "gu" to "જન્મદિવસની શુભેચ્છા",
            "kn" to "ಹುಟ್ಟುಹಬ್ಬದ ಶುಭಾಶಯಗಳು", "ml" to "ജന്മദിനാശംസകൾ", "pa" to "ਜਨਮਦਿਨ ਮੁਬਾਰਕ",
            "es" to "feliz cumpleaños", "fr" to "joyeux anniversaire", "de" to "alles gute zum geburtstag",
            "pt" to "feliz aniversário", "ru" to "с днём рождения", "ar" to "عيد ميلاد سعيد"
        ),
        "how much is this" to mapOf(
            "hi" to "यह कितने का है", "bn" to "এটার দাম কত", "ta" to "இதன் விலை என்ன",
            "te" to "ఇది ఎంత", "mr" to "हे कितीचे आहे", "gu" to "આ કેટલાનું છે",
            "kn" to "ಇದರ ಬೆಲೆ ಎಷ್ಟು", "ml" to "ഇതിന് എത്രയാണ്", "pa" to "ਇਹ ਕਿੰਨੇ ਦਾ ਹੈ",
            "es" to "¿cuánto cuesta esto?", "fr" to "combien coûte ceci", "de" to "wie viel kostet das",
            "pt" to "quanto custa isso", "ru" to "сколько это стоит", "ar" to "كم سعر هذا"
        ),
        "are you free" to mapOf(
            "hi" to "क्या आप अभी फ्री हैं", "bn" to "তুমি কি এখন ফ্রি আছো", "ta" to "நீங்கள் இப்போது ஃப்ரீயா",
            "te" to "మీరు ఖాళీగా ఉన్నారా", "mr" to "तुम्ही मोकळे आहात का", "gu" to "તમે ફ્રી છો",
            "kn" to "ನೀವು ಫ್ರೀ ಇದ್ದೀರಾ", "ml" to "നിങ്ങൾ ഫ്രീ ആണോ", "pa" to "ਕੀ ਤੁਸੀਂ ਫ੍ਰੀ ਹੋ",
            "es" to "¿estás libre?", "fr" to "es-tu libre", "de" to "hast du zeit",
            "pt" to "você está livre", "ru" to "ты свободен", "ar" to "هل أنت متفرغ"
        ),
        "what happened" to mapOf(
            "hi" to "क्या हुआ", "bn" to "কী হয়েছে", "ta" to "என்ன ஆச்சு",
            "te" to "ఏమైంది", "mr" to "काय झाले", "gu" to "શું થયું",
            "kn" to "ಏನಾಯಿತು", "ml" to "എന്തു പറ്റി", "pa" to "ਕੀ ਹੋਇਆ",
            "es" to "¿qué pasó?", "fr" to "que s'est-il passé", "de" to "was ist passiert",
            "pt" to "o que aconteceu", "ru" to "что случилось", "ar" to "ماذا حدث"
        ),
        "i am at home" to mapOf(
            "hi" to "मैं घर पर हूँ", "bn" to "আমি বাড়িতে আছি", "ta" to "நான் வீட்டில் இருக்கிறேன்",
            "te" to "నేను ఇంట్లో ఉన్నాను", "mr" to "मी घरी आहे", "gu" to "હું ઘરે છું",
            "kn" to "ನಾನು ಮನೆಯಲ್ಲಿದ್ದೇನೆ", "ml" to "ഞാൻ വീട്ടിലാണ്", "pa" to "ਮੈਂ ਘਰ ਹਾਂ",
            "es" to "estoy en casa", "fr" to "je suis à la maison", "de" to "ich bin zu hause",
            "pt" to "estou em casa", "ru" to "я дома", "ar" to "أنا في المنزل"
        ),
        "i am at work" to mapOf(
            "hi" to "मैं काम पर हूँ", "bn" to "আমি অফিসে আছি", "ta" to "நான் வேலையில் இருக்கிறேன்",
            "te" to "నేను పనిలో ఉన్నాను", "mr" to "मी कामावर आहे", "gu" to "હું કામ પર છું",
            "kn" to "ನಾನು ಕೆಲಸದಲ್ಲಿದ್ದೇನೆ", "ml" to "ഞാൻ ജോലിയിലാണ്", "pa" to "ਮੈਂ ਕੰਮ 'ਤੇ ਹਾਂ",
            "es" to "estoy en el trabajo", "fr" to "je suis au travail", "de" to "ich bin bei der arbeit",
            "pt" to "estou no trabalho", "ru" to "я на работе", "ar" to "أنا في العمل"
        ),
        "all good" to mapOf(
            "hi" to "सब बढ़िया है", "bn" to "সব ঠিক আছে", "ta" to "எல்லாம் நலம்",
            "te" to "అంతా బాగుంది", "mr" to "सर्व ठीक आहे", "gu" to "બધું બરાબર છે",
            "kn" to "ಎಲ್ಲಾ ಚೆನ್ನಾಗಿದೆ", "ml" to "എല്ലാം ശരിയാണ്", "pa" to "ਸਭ ਵਧੀਆ ਹੈ",
            "es" to "todo bien", "fr" to "tout va bien", "de" to "alles gut",
            "pt" to "tudo bem", "ru" to "всё хорошо", "ar" to "كل شيء بخير"
        )
    )

    // Infinitive verb stems for natural conversational template expansion (English -> Indic/Global)
    private val verbInfinitives: Map<String, Map<String, String>> = mapOf(
        "eat" to mapOf("hi" to "खाना", "bn" to "খেতে", "ta" to "சாப்பிட", "te" to "తినడానికి", "mr" to "खायला", "gu" to "ખાવું", "kn" to "ತಿನ್ನಲು", "ml" to "കഴിക്കാൻ", "pa" to "ਖਾਣਾ", "es" to "comer", "fr" to "manger", "de" to "essen", "pt" to "comer", "ru" to "поесть", "ar" to "تأكل"),
        "drink" to mapOf("hi" to "पीना", "bn" to "খেতে", "ta" to "குடிக்க", "te" to "తాగడానికి", "mr" to "प्यायला", "gu" to "પીવું", "kn" to "ಕುಡಿಯಲು", "ml" to "കുടിക്കാൻ", "pa" to "ਪੀਣਾ", "es" to "beber", "fr" to "boire", "de" to "trinken", "pt" to "beber", "ru" to "выпить", "ar" to "تشرب"),
        "go" to mapOf("hi" to "जाना", "bn" to "যেতে", "ta" to "போக", "te" to "వెళ్ళడానికి", "mr" to "जायला", "gu" to "જવું", "kn" to "ಹೋಗಲು", "ml" to "പോകാൻ", "pa" to "ਜਾਣਾ", "es" to "ir", "fr" to "aller", "de" to "gehen", "pt" to "ir", "ru" to "пойти", "ar" to "تذهب"),
        "come" to mapOf("hi" to "आना", "bn" to "আসতে", "ta" to "வர", "te" to "రావడానికి", "mr" to "यायला", "gu" to "આવવું", "kn" to "ಬರಲು", "ml" to "വരാൻ", "pa" to "ਆਉਣਾ", "es" to "venir", "fr" to "venir", "de" to "kommen", "pt" to "vir", "ru" to "прийти", "ar" to "تأتي"),
        "do" to mapOf("hi" to "करना", "bn" to "করতে", "ta" to "செய்ய", "te" to "చేయడానికి", "mr" to "करायला", "gu" to "કરવું", "kn" to "ಮಾಡಲು", "ml" to "ചെയ്യാൻ", "pa" to "ਕਰਨਾ", "es" to "hacer", "fr" to "faire", "de" to "machen", "pt" to "fazer", "ru" to "делать", "ar" to "تفعل"),
        "see" to mapOf("hi" to "देखना", "bn" to "দেখতে", "ta" to "பார்க்க", "te" to "చూడటానికి", "mr" to "पाहायला", "gu" to "જોવું", "kn" to "ನೋಡಲು", "ml" to "കാണാൻ", "pa" to "ਦੇਖਣਾ", "es" to "ver", "fr" to "voir", "de" to "sehen", "pt" to "ver", "ru" to "посмотреть", "ar" to "ترى"),
        "buy" to mapOf("hi" to "खरीदना", "bn" to "কিনতে", "ta" to "வாங்க", "te" to "కొనడానికి", "mr" to "घ्यायला", "gu" to "ખરીદવું", "kn" to "ಖರೀದಿಸಲು", "ml" to "വാങ്ങാൻ", "pa" to "ਖਰੀਦਣਾ", "es" to "comprar", "fr" to "acheter", "de" to "kaufen", "pt" to "comprar", "ru" to "купить", "ar" to "تشتري"),
        "sleep" to mapOf("hi" to "सोना", "bn" to "ঘুমাতে", "ta" to "தூங்க", "te" to "నిద్రపోవడానికి", "mr" to "झोपायला", "gu" to "સૂવું", "kn" to "ಮಲಗಲು", "ml" to "ഉറങ്ങാൻ", "pa" to "ਸੌਣਾ", "es" to "dormir", "fr" to "dormir", "de" to "schlafen", "pt" to "dormir", "ru" to "спать", "ar" to "تنام"),
        "meet" to mapOf("hi" to "मिलना", "bn" to "দেখা করতে", "ta" to "சந்திக்க", "te" to "కలవడానికి", "mr" to "भेटायला", "gu" to "મળવું", "kn" to "ಭೇಟಿಯಾಗಲು", "ml" to "കാണാൻ", "pa" to "ਮਿਲਣਾ", "es" to "quedar", "fr" to "rencontrer", "de" to "treffen", "pt" to "encontrar", "ru" to "встретиться", "ar" to "تقابل"),
        "say" to mapOf("hi" to "कहना", "bn" to "বলতে", "ta" to "சொல்ல", "te" to "చెప్పడానికి", "mr" to "सांगायला", "gu" to "કહેવું", "kn" to "ಹೇಳಲು", "ml" to "പറയാൻ", "pa" to "ਕਹਿਣਾ", "es" to "decir", "fr" to "dire", "de" to "sagen", "pt" to "dizer", "ru" to "сказать", "ar" to "تقول")
    )

    // Core high-frequency single-word dictionary: English word -> Map<langCode, word>
    private val wordTable: Map<String, Map<String, String>> = mapOf(
        "hello" to mapOf("hi" to "नमस्ते", "bn" to "নমস্কার", "ta" to "வணக்கம்", "te" to "నమస్కారం", "mr" to "नमस्कार", "gu" to "નમસ્તે", "kn" to "ನಮಸ್ಕಾರ", "ml" to "നമസ്കാരം", "pa" to "ਸਤ ਸ੍ਰੀ ਅਕਾਲ", "es" to "hola", "fr" to "bonjour", "de" to "hallo", "pt" to "olá", "ru" to "привет", "ar" to "مرحبا"),
        "hi" to mapOf("hi" to "नमस्ते", "bn" to "হ্যালো", "ta" to "வணக்கம்", "te" to "హలో", "mr" to "नमस्कार", "gu" to "હેલો", "kn" to "ಹಲೋ", "ml" to "ഹലോ", "pa" to "ਹੈਲੋ", "es" to "hola", "fr" to "salut", "de" to "hallo", "pt" to "oi", "ru" to "привет", "ar" to "أهلا"),
        "yes" to mapOf("hi" to "हाँ", "bn" to "হ্যাঁ", "ta" to "ஆம்", "te" to "అవును", "mr" to "होय", "gu" to "હા", "kn" to "ಹೌದು", "ml" to "അതെ", "pa" to "ਹਾਂ", "es" to "sí", "fr" to "oui", "de" to "ja", "pt" to "sim", "ru" to "да", "ar" to "نعم"),
        "no" to mapOf("hi" to "नहीं", "bn" to "না", "ta" to "இல்லை", "te" to "కాదు", "mr" to "नाही", "gu" to "ના", "kn" to "ಇಲ್ಲ", "ml" to "ഇല്ല", "pa" to "ਨਹੀਂ", "es" to "no", "fr" to "non", "de" to "nein", "pt" to "não", "ru" to "нет", "ar" to "لا"),
        "ok" to mapOf("hi" to "ठीक है", "bn" to "ঠিক আছে", "ta" to "சரி", "te" to "సరే", "mr" to "ठीक आहे", "gu" to "બરાબર", "kn" to "ಸರಿ", "ml" to "ശരി", "pa" to "ਠੀਕ ਹੈ", "es" to "vale", "fr" to "d'accord", "de" to "okay", "pt" to "tudo bem", "ru" to "хорошо", "ar" to "حسنا"),
        "okay" to mapOf("hi" to "ठीक है", "bn" to "ঠিক আছে", "ta" to "சரி", "te" to "సరే", "mr" to "ठीक आहे", "gu" to "બરાબર", "kn" to "ಸರಿ", "ml" to "ശരി", "pa" to "ਠੀਕ ਹੈ", "es" to "vale", "fr" to "d'accord", "de" to "okay", "pt" to "ok", "ru" to "хорошо", "ar" to "حسنا"),
        "please" to mapOf("hi" to "कृपया", "bn" to "দয়া করে", "ta" to "தயவுசெய்து", "te" to "దయచేసి", "mr" to "कृपया", "gu" to "મહેરબાની કરીને", "kn" to "ದಯವಿಟ್ಟು", "ml" to "ദയവായി", "pa" to "ਕਿਰਪਾ ਕਰਕੇ", "es" to "por favor", "fr" to "s'il vous plaît", "de" to "bitte", "pt" to "por favor", "ru" to "пожалуйста", "ar" to "من فضلك"),
        "sorry" to mapOf("hi" to "माफ़ कीजिए", "bn" to "দুঃখিত", "ta" to "மன்னிக்கவும்", "te" to "క్షమించండి", "mr" to "माफ करा", "gu" to "માફ કરશો", "kn" to "ಕ್ಷಮಿಸಿ", "ml" to "ക്ഷമിക്കണം", "pa" to "ਮਾਫ਼ ਕਰਨਾ", "es" to "perdón", "fr" to "pardon", "de" to "entschuldigung", "pt" to "desculpe", "ru" to "извини", "ar" to "آسف"),
        "thanks" to mapOf("hi" to "शुक्रिया", "bn" to "ধন্যবাদ", "ta" to "நன்றி", "te" to "ధన్యవాదాలు", "mr" to "धन्यवाद", "gu" to "આભાર", "kn" to "ಧನ್ಯವಾದ", "ml" to "നന്ദി", "pa" to "ਧੰਨਵਾਦ", "es" to "gracias", "fr" to "merci", "de" to "danke", "pt" to "obrigado", "ru" to "спасибо", "ar" to "شكراً"),
        "i" to mapOf("hi" to "मैं", "bn" to "আমি", "ta" to "நான்", "te" to "నేను", "mr" to "मी", "gu" to "હું", "kn" to "ನಾನು", "ml" to "ഞാൻ", "pa" to "ਮੈਂ", "es" to "yo", "fr" to "je", "de" to "ich", "pt" to "eu", "ru" to "я", "ar" to "أنا"),
        "me" to mapOf("hi" to "मुझे", "bn" to "আমাকে", "ta" to "என்னை", "te" to "నన్ను", "mr" to "मला", "gu" to "મને", "kn" to "ನನಗೆ", "ml" to "എന്നെ", "pa" to "ਮੈਨੂੰ", "es" to "me", "fr" to "moi", "de" to "mir", "pt" to "me", "ru" to "мне", "ar" to "لي"),
        "my" to mapOf("hi" to "मेरा", "bn" to "আমার", "ta" to "என்", "te" to "నా", "mr" to "माझे", "gu" to "મારું", "kn" to "ನನ್ನ", "ml" to "എന്റെ", "pa" to "ਮੇਰਾ", "es" to "mi", "fr" to "mon", "de" to "mein", "pt" to "meu", "ru" to "мой", "ar" to "لي"),
        "you" to mapOf("hi" to "आप", "bn" to "তুমি", "ta" to "நீங்கள்", "te" to "మీరు", "mr" to "तुम्ही", "gu" to "તમે", "kn" to "ನೀವು", "ml" to "നിങ്ങൾ", "pa" to "ਤੁਸੀਂ", "es" to "tú", "fr" to "vous", "de" to "du", "pt" to "você", "ru" to "ты", "ar" to "أنت"),
        "your" to mapOf("hi" to "आपका", "bn" to "তোমার", "ta" to "உங்கள்", "te" to "మీ", "mr" to "तुमचे", "gu" to "તમારું", "kn" to "ನಿಮ್ಮ", "ml" to "നിങ്ങളുടെ", "pa" to "ਤੁਹਾਡਾ", "es" to "tu", "fr" to "votre", "de" to "dein", "pt" to "seu", "ru" to "твой", "ar" to "لك"),
        "we" to mapOf("hi" to "हम", "bn" to "আমরা", "ta" to "நாம்", "te" to "మేము", "mr" to "आम्ही", "gu" to "અમે", "kn" to "ನಾವು", "ml" to "ഞങ്ങൾ", "pa" to "ਅਸੀਂ", "es" to "nosotros", "fr" to "nous", "de" to "wir", "pt" to "nós", "ru" to "мы", "ar" to "نحن"),
        "they" to mapOf("hi" to "वे", "bn" to "তারা", "ta" to "அவர்கள்", "te" to "వారు", "mr" to "ते", "gu" to "તેઓ", "kn" to "ಅವರು", "ml" to "അവർ", "pa" to "ਉਹ", "es" to "ellos", "fr" to "ils", "de" to "sie", "pt" to "eles", "ru" to "они", "ar" to "هم"),
        "he" to mapOf("hi" to "वह", "bn" to "সে", "ta" to "அவன்", "te" to "అతను", "mr" to "तो", "gu" to "તે", "kn" to "ಅವನು", "ml" to "അവൻ", "pa" to "ਉਹ", "es" to "él", "fr" to "il", "de" to "er", "pt" to "ele", "ru" to "он", "ar" to "هو"),
        "she" to mapOf("hi" to "वह", "bn" to "সে", "ta" to "அவள்", "te" to "ఆమె", "mr" to "ती", "gu" to "તેણી", "kn" to "ಅವಳು", "ml" to "അവൾ", "pa" to "ਉਹ", "es" to "ella", "fr" to "elle", "de" to "sie", "pt" to "ela", "ru" to "она", "ar" to "هي"),
        "name" to mapOf("hi" to "नाम", "bn" to "নাম", "ta" to "பெயர்", "te" to "పేరు", "mr" to "नाव", "gu" to "નામ", "kn" to "ಹೆಸರು", "ml" to "പേര്", "pa" to "ਨਾਮ", "es" to "nombre", "fr" to "nom", "de" to "name", "pt" to "nome", "ru" to "имя", "ar" to "اسم"),
        "is" to mapOf("hi" to "है", "bn" to "হয়", "ta" to "ஆகும்", "te" to "ఉంది", "mr" to "आहे", "gu" to "છે", "kn" to "ಇದೆ", "ml" to "ആണ്", "pa" to "ਹੈ", "es" to "es", "fr" to "est", "de" to "ist", "pt" to "é", "ru" to "есть", "ar" to "هو"),
        "am" to mapOf("hi" to "हूँ", "bn" to "আছি", "ta" to "இருக்கிறேன்", "te" to "ఉన్నాను", "mr" to "आहे", "gu" to "છું", "kn" to "ಇದ್ದೇನೆ", "ml" to "ആണ്", "pa" to "ਹਾਂ", "es" to "estoy", "fr" to "suis", "de" to "bin", "pt" to "estou", "ru" to "я", "ar" to "أنا"),
        "are" to mapOf("hi" to "हैं", "bn" to "আছো", "ta" to "இருக்கிறீர்கள்", "te" to "ఉన్నారు", "mr" to "आहात", "gu" to "છો", "kn" to "ಇದ್ದೀರಿ", "ml" to "ആണ്", "pa" to "ਹੋ", "es" to "estás", "fr" to "êtes", "de" to "bist", "pt" to "está", "ru" to "вы", "ar" to "أنت"),
        "want" to mapOf("hi" to "चाहते", "bn" to "চাই", "ta" to "வேண்டும்", "te" to "కావాలి", "mr" to "पाहिजे", "gu" to "જોઈએ", "kn" to "ಬೇಕು", "ml" to "വേണം", "pa" to "ਚਾਹੁੰਦੇ", "es" to "quiero", "fr" to "veux", "de" to "will", "pt" to "quero", "ru" to "хочу", "ar" to "أريد"),
        "eat" to mapOf("hi" to "खाना", "bn" to "খাওয়া", "ta" to "சாப்பிடு", "te" to "తిను", "mr" to "खाणे", "gu" to "ખાવું", "kn" to "ತಿನ್ನು", "ml" to "കഴിക്കുക", "pa" to "ਖਾਣਾ", "es" to "comer", "fr" to "manger", "de" to "essen", "pt" to "comer", "ru" to "есть", "ar" to "أكل"),
        "drink" to mapOf("hi" to "पीना", "bn" to "পান করা", "ta" to "குடி", "te" to "తాగు", "mr" to "पिणे", "gu" to "પીવું", "kn" to "ಕುಡಿ", "ml" to "കുടിക്കുക", "pa" to "ਪੀਣਾ", "es" to "beber", "fr" to "boire", "de" to "trinken", "pt" to "beber", "ru" to "пить", "ar" to "شرب"),
        "good" to mapOf("hi" to "अच्छा", "bn" to "ভালো", "ta" to "நல்ல", "te" to "మంచి", "mr" to "चांगला", "gu" to "સારું", "kn" to "ಒಳ್ಳೆಯ", "ml" to "നല്ല", "pa" to "ਚੰਗਾ", "es" to "bueno", "fr" to "bon", "de" to "gut", "pt" to "bom", "ru" to "хороший", "ar" to "جيد"),
        "bad" to mapOf("hi" to "बुरा", "bn" to "খারাপ", "ta" to "கெட்ட", "te" to "చెడ్డ", "mr" to "वाईट", "gu" to "ખરાબ", "kn" to "ಕೆಟ್ಟ", "ml" to "മോശം", "pa" to "ਮਾੜਾ", "es" to "malo", "fr" to "mauvais", "de" to "schlecht", "pt" to "mau", "ru" to "плохой", "ar" to "سيء"),
        "today" to mapOf("hi" to "आज", "bn" to "আজ", "ta" to "இன்று", "te" to "ఈరోజు", "mr" to "आज", "gu" to "આજે", "kn" to "ಇಂದು", "ml" to "ഇന്ന്", "pa" to "ਅੱਜ", "es" to "hoy", "fr" to "aujourd'hui", "de" to "heute", "pt" to "hoje", "ru" to "сегодня", "ar" to "اليوم"),
        "tonight" to mapOf("hi" to "आज रात", "bn" to "আজ রাতে", "ta" to "இன்று இரவு", "te" to "ఈ రాత్రి", "mr" to "आज रात्री", "gu" to "આજે રાત્રે", "kn" to "ಇಂದು ರಾತ್ರಿ", "ml" to "ഇന്ന് രാത്രി", "pa" to "ਅੱਜ ਰਾਤ", "es" to "esta noche", "fr" to "ce soir", "de" to "heute abend", "pt" to "hoje à noite", "ru" to "сегодня вечером", "ar" to "الليلة"),
        "tomorrow" to mapOf("hi" to "कल", "bn" to "আগামীকাল", "ta" to "நாளை", "te" to "రేపు", "mr" to "उद्या", "gu" to "આવતીકાલે", "kn" to "ನಾಳೆ", "ml" to "നാളെ", "pa" to "ਕੱਲ੍ਹ", "es" to "mañana", "fr" to "demain", "de" to "morgen", "pt" to "amanhã", "ru" to "завтра", "ar" to "غداً"),
        "yesterday" to mapOf("hi" to "कल", "bn" to "গতকাল", "ta" to "நேற்று", "te" to "నిన్న", "mr" to "काल", "gu" to "ગઈકાલે", "kn" to "ನಿನ್ನೆ", "ml" to "ഇന്നലെ", "pa" to "ਕੱਲ੍ਹ", "es" to "ayer", "fr" to "hier", "de" to "gestern", "pt" to "ontem", "ru" to "вчера", "ar" to "أمس"),
        "now" to mapOf("hi" to "अभी", "bn" to "এখন", "ta" to "இப்போது", "te" to "ఇప్పుడు", "mr" to "आता", "gu" to "હવે", "kn" to "ಈಗ", "ml" to "ഇപ്പോൾ", "pa" to "ਹੁਣ", "es" to "ahora", "fr" to "maintenant", "de" to "jetzt", "pt" to "agora", "ru" to "сейчас", "ar" to "الآن"),
        "later" to mapOf("hi" to "बाद में", "bn" to "পরে", "ta" to "பிறகு", "te" to "తర్వాత", "mr" to "नंतर", "gu" to "પછી", "kn" to "ಆಮೇಲೆ", "ml" to "പിന്നെ", "pa" to "ਬਾਅਦ ਵਿੱਚ", "es" to "luego", "fr" to "plus tard", "de" to "später", "pt" to "depois", "ru" to "позже", "ar" to "لاحقاً"),
        "here" to mapOf("hi" to "यहाँ", "bn" to "এখানে", "ta" to "இங்கே", "te" to "ఇక్కడ", "mr" to "येथे", "gu" to "અહીં", "kn" to "ಇಲ್ಲಿ", "ml" to "ഇവിടെ", "pa" to "ਇੱਥੇ", "es" to "aquí", "fr" to "ici", "de" to "hier", "pt" to "aqui", "ru" to "здесь", "ar" to "هنا"),
        "there" to mapOf("hi" to "वहाँ", "bn" to "ওখানে", "ta" to "அங்கே", "te" to "అక్కడ", "mr" to "तेथे", "gu" to "ત્યાં", "kn" to "ಅಲ್ಲಿ", "ml" to "അവിടെ", "pa" to "ਉੱਥੇ", "es" to "allí", "fr" to "là", "de" to "dort", "pt" to "lá", "ru" to "там", "ar" to "هناك"),
        "home" to mapOf("hi" to "घर", "bn" to "বাড়ি", "ta" to "வீடு", "te" to "ఇల్లు", "mr" to "घर", "gu" to "ઘર", "kn" to "ಮನೆ", "ml" to "വീട്", "pa" to "ਘਰ", "es" to "casa", "fr" to "maison", "de" to "zuhause", "pt" to "casa", "ru" to "дом", "ar" to "البيت"),
        "work" to mapOf("hi" to "काम", "bn" to "কাজ", "ta" to "வேலை", "te" to "పని", "mr" to "काम", "gu" to "કામ", "kn" to "ಕೆಲಸ", "ml" to "ജോലി", "pa" to "ਕੰਮ", "es" to "trabajo", "fr" to "travail", "de" to "arbeit", "pt" to "trabalho", "ru" to "работа", "ar" to "عمل"),
        "food" to mapOf("hi" to "खाना", "bn" to "খাবার", "ta" to "உணவு", "te" to "ఆహారం", "mr" to "जेवण", "gu" to "ખોરાક", "kn" to "ಆಹಾರ", "ml" to "ഭക്ഷണം", "pa" to "ਖਾਣਾ", "es" to "comida", "fr" to "nourriture", "de" to "essen", "pt" to "comida", "ru" to "еда", "ar" to "طعام"),
        "lunch" to mapOf("hi" to "दोपहर का खाना", "bn" to "দুপুরের খাবার", "ta" to "மதிய உணவு", "te" to "భోజనం", "mr" to "दुपारचे जेवण", "gu" to "બપોરનું ભોજન", "kn" to "ಮಧ್ಯಾಹ್ನದ ಊಟ", "ml" to "ഉച്ചഭക്ഷണം", "pa" to "ਦੁਪਹਿਰ ਦਾ ਖਾਣਾ", "es" to "almuerzo", "fr" to "déjeuner", "de" to "mittagessen", "pt" to "almoço", "ru" to "обед", "ar" to "غداء"),
        "dinner" to mapOf("hi" to "रात का खाना", "bn" to "রাতের খাবার", "ta" to "இரவு உணவு", "te" to "రాత్రి భోజనం", "mr" to "रात्रीचे जेवण", "gu" to "રાત્રિભોજન", "kn" to "ರಾತ್ರಿಯ ಊಟ", "ml" to "അത്താഴം", "pa" to "ਰਾਤ ਦਾ ਖਾਣਾ", "es" to "cena", "fr" to "dîner", "de" to "abendessen", "pt" to "jantar", "ru" to "ужин", "ar" to "عشاء"),
        "tea" to mapOf("hi" to "चाय", "bn" to "চা", "ta" to "தேநீர்", "te" to "టీ", "mr" to "चहा", "gu" to "ચા", "kn" to "ಚಹಾ", "ml" to "ചായ", "pa" to "ਚਾਹ", "es" to "té", "fr" to "thé", "de" to "tee", "pt" to "chá", "ru" to "чай", "ar" to "شاي"),
        "coffee" to mapOf("hi" to "कॉफ़ी", "bn" to "কফি", "ta" to "காபி", "te" to "కాఫీ", "mr" to "कॉफी", "gu" to "કૉફી", "kn" to "ಕಾಫಿ", "ml" to "കാപ്പി", "pa" to "ਕਾਫ਼ੀ", "es" to "café", "fr" to "café", "de" to "kaffee", "pt" to "café", "ru" to "кофе", "ar" to "قهوة"),
        "water" to mapOf("hi" to "पानी", "bn" to "জল", "ta" to "தண்ணீர்", "te" to "నీరు", "mr" to "पाणी", "gu" to "પાણી", "kn" to "ನೀರು", "ml" to "വെള്ളം", "pa" to "ਪਾਣੀ", "es" to "agua", "fr" to "eau", "de" to "wasser", "pt" to "água", "ru" to "вода", "ar" to "ماء"),
        "time" to mapOf("hi" to "समय", "bn" to "সময়", "ta" to "நேரம்", "te" to "సమయం", "mr" to "वेळ", "gu" to "સમય", "kn" to "ಸಮಯ", "ml" to "സമയം", "pa" to "ਸਮਾਂ", "es" to "tiempo", "fr" to "temps", "de" to "zeit", "pt" to "tempo", "ru" to "время", "ar" to "وقت"),
        "friend" to mapOf("hi" to "दोस्त", "bn" to "বন্ধু", "ta" to "நண்பர்", "te" to "స్నేహితుడు", "mr" to "मित्र", "gu" to "મિત્ર", "kn" to "ಸ್ನೇಹಿತ", "ml" to "സുഹൃത്ത്", "pa" to "ਦੋਸਤ", "es" to "amigo", "fr" to "ami", "de" to "freund", "pt" to "amigo", "ru" to "друг", "ar" to "صديق"),
        "family" to mapOf("hi" to "परिवार", "bn" to "পরিবার", "ta" to "குடும்பம்", "te" to "కుటుంబం", "mr" to "कुटुंब", "gu" to "પરિવાર", "kn" to "ಕುಟುಂಬ", "ml" to "കുടുംബം", "pa" to "ਪਰਿਵਾਰ", "es" to "familia", "fr" to "famille", "de" to "familie", "pt" to "família", "ru" to "семья", "ar" to "عائلة"),
        "love" to mapOf("hi" to "प्यार", "bn" to "ভালোবাসা", "ta" to "அன்பு", "te" to "ప్రేమ", "mr" to "प्रेम", "gu" to "પ્રેમ", "kn" to "ಪ್ರೀತಿ", "ml" to "സ്നേഹം", "pa" to "ਪਿਆਰ", "es" to "amor", "fr" to "amour", "de" to "liebe", "pt" to "amor", "ru" to "любовь", "ar" to "حب"),
        "happy" to mapOf("hi" to "खुश", "bn" to "খুশি", "ta" to "மகிழ்ச்சி", "te" to "సంతోషం", "mr" to "आनंदी", "gu" to "ખુશ", "kn" to "ಸಂತೋಷ", "ml" to "സന്തോഷം", "pa" to "ਖੁਸ਼", "es" to "feliz", "fr" to "heureux", "de" to "glücklich", "pt" to "feliz", "ru" to "счастливый", "ar" to "سعيد"),
        "hungry" to mapOf("hi" to "भूखा", "bn" to "ক্ষুধার্ত", "ta" to "பசி", "te" to "ఆకలి", "mr" to "भूक", "gu" to "ભૂખ્યો", "kn" to "ಹಸಿವು", "ml" to "വിശപ്പ്", "pa" to "ਭੁੱਖ", "es" to "hambriento", "fr" to "affamé", "de" to "hungrig", "pt" to "com fome", "ru" to "голодный", "ar" to "جائع"),
        "help" to mapOf("hi" to "मदद", "bn" to "সাহায্য", "ta" to "உதவி", "te" to "సహాయం", "mr" to "मदत", "gu" to "મદદ", "kn" to "ಸಹಾಯ", "ml" to "സഹായം", "pa" to "ਮਦਦ", "es" to "ayuda", "fr" to "aide", "de" to "hilfe", "pt" to "ajuda", "ru" to "помощь", "ar" to "مساعدة"),
        "come" to mapOf("hi" to "आइए", "bn" to "আসো", "ta" to "வா", "te" to "రా", "mr" to "या", "gu" to "આવો", "kn" to "ಬಾ", "ml" to "വരൂ", "pa" to "ਆਓ", "es" to "ven", "fr" to "viens", "de" to "komm", "pt" to "vem", "ru" to "приходи", "ar" to "تعال"),
        "go" to mapOf("hi" to "जाइए", "bn" to "যাও", "ta" to "போ", "te" to "వెళ్ళు", "mr" to "जा", "gu" to "જાઓ", "kn" to "ಹೋಗು", "ml" to "പോകൂ", "pa" to "ਜਾਓ", "es" to "ve", "fr" to "va", "de" to "geh", "pt" to "vai", "ru" to "иди", "ar" to "اذهب"),
        "busy" to mapOf("hi" to "व्यस्त", "bn" to "ব্যস্ত", "ta" to "வேலையாக", "te" to "బిజీగా", "mr" to "व्यस्त", "gu" to "વ્યસ્ત", "kn" to "ಬ್ಯುಸಿ", "ml" to "തിരക്കിലാണ്", "pa" to "ਰੁਝਿਆ", "es" to "ocupado", "fr" to "occupé", "de" to "beschäftigt", "pt" to "ocupado", "ru" to "занят", "ar" to "مشغول"),
        "where" to mapOf("hi" to "कहाँ", "bn" to "কোথায়", "ta" to "எங்கே", "te" to "ఎక్కడ", "mr" to "कुठे", "gu" to "ક્યાં", "kn" to "ಎಲ್ಲಿ", "ml" to "എവിടെ", "pa" to "ਕਿੱਥੇ", "es" to "dónde", "fr" to "où", "de" to "wo", "pt" to "onde", "ru" to "где", "ar" to "أين"),
        "when" to mapOf("hi" to "कब", "bn" to "কখন", "ta" to "எப்போது", "te" to "ఎప్పుడు", "mr" to "कधी", "gu" to "ક્યારે", "kn" to "ಯಾವಾಗ", "ml" to "എപ്പോൾ", "pa" to "ਕਦੋਂ", "es" to "cuándo", "fr" to "quand", "de" to "wann", "pt" to "quando", "ru" to "когда", "ar" to "متى"),
        "what" to mapOf("hi" to "क्या", "bn" to "কী", "ta" to "என்ன", "te" to "ఏమిటి", "mr" to "काय", "gu" to "શું", "kn" to "ಏನು", "ml" to "എന്ത്", "pa" to "ਕੀ", "es" to "qué", "fr" to "quoi", "de" to "was", "pt" to "o quê", "ru" to "что", "ar" to "ماذا"),
        "why" to mapOf("hi" to "क्यों", "bn" to "কেন", "ta" to "ஏன்", "te" to "ఎందుకు", "mr" to "का", "gu" to "કેમ", "kn" to "ಏಕೆ", "ml" to "എന്തുകൊണ്ട്", "pa" to "ਕਿਉਂ", "es" to "por qué", "fr" to "pourquoi", "de" to "warum", "pt" to "por quê", "ru" to "почему", "ar" to "لماذا"),
        "how" to mapOf("hi" to "कैसे", "bn" to "কেমন", "ta" to "எப்படி", "te" to "ఎలా", "mr" to "कसे", "gu" to "કેવી રીતે", "kn" to "ಹೇಗೆ", "ml" to "എങ്ങനെ", "pa" to "ਕਿਵੇਂ", "es" to "cómo", "fr" to "comment", "de" to "wie", "pt" to "como", "ru" to "как", "ar" to "كيف"),
        "and" to mapOf("hi" to "और", "bn" to "এবং", "ta" to "மற்றும்", "te" to "మరియు", "mr" to "आणि", "gu" to "અને", "kn" to "ಮತ್ತು", "ml" to "കൂടാതെ", "pa" to "ਅਤੇ", "es" to "y", "fr" to "et", "de" to "und", "pt" to "e", "ru" to "и", "ar" to "و"),
        "or" to mapOf("hi" to "या", "bn" to "অথবা", "ta" to "அல்லது", "te" to "లేదా", "mr" to "किंवा", "gu" to "અથવા", "kn" to "ಅಥವಾ", "ml" to "അല്ലെങ്കിൽ", "pa" to "ਜਾਂ", "es" to "o", "fr" to "ou", "de" to "oder", "pt" to "ou", "ru" to "или", "ar" to "أو"),
        "in" to mapOf("hi" to "में", "bn" to "মধ্যে", "ta" to "உள்ளே", "te" to "లో", "mr" to "मध्ये", "gu" to "માં", "kn" to "ಒಳಗೆ", "ml" to "ഉള്ളിൽ", "pa" to "ਵਿੱਚ", "es" to "en", "fr" to "dans", "de" to "in", "pt" to "em", "ru" to "в", "ar" to "في"),
        "to" to mapOf("hi" to "को", "bn" to "কে", "ta" to "க்கு", "te" to "కు", "mr" to "ला", "gu" to "ને", "kn" to "ಗೆ", "ml" to "ലേക്ക്", "pa" to "ਨੂੰ", "es" to "a", "fr" to "à", "de" to "zu", "pt" to "para", "ru" to "к", "ar" to "إلى"),
        "morning" to mapOf("hi" to "सुबह", "bn" to "সকাল", "ta" to "காலை", "te" to "ఉదయం", "mr" to "सकाळ", "gu" to "સવાર", "kn" to "ಬೆಳಿಗ್ಗೆ", "ml" to "രാവിലെ", "pa" to "ਸਵੇਰ", "es" to "mañana", "fr" to "matin", "de" to "morgen", "pt" to "manhã", "ru" to "утро", "ar" to "صباح"),
        "night" to mapOf("hi" to "रात", "bn" to "রাত", "ta" to "இரவு", "te" to "రాత్రి", "mr" to "रात्र", "gu" to "રાત", "kn" to "ರಾತ್ರಿ", "ml" to "രാത്രി", "pa" to "ਰਾਤ", "es" to "noche", "fr" to "nuit", "de" to "nacht", "pt" to "noite", "ru" to "ночь", "ar" to "ليل"),
        "india" to mapOf("hi" to "भारत", "bn" to "ভারত", "ta" to "இந்தியா", "te" to "భారతదేశం", "mr" to "भारत", "gu" to "ભારત", "kn" to "ಭಾರತ", "ml" to "ഇന്ത്യ", "pa" to "ਭਾਰਤ", "es" to "India", "fr" to "Inde", "de" to "Indien", "pt" to "Índia", "ru" to "Индия", "ar" to "الهند"),
        "money" to mapOf("hi" to "पैसे", "bn" to "টাকা", "ta" to "பணம்", "te" to "డబ్బు", "mr" to "पैसे", "gu" to "પૈસા", "kn" to "ಹಣ", "ml" to "പണം", "pa" to "ਪੈਸੇ", "es" to "dinero", "fr" to "argent", "de" to "geld", "pt" to "dinheiro", "ru" to "деньги", "ar" to "مال"),
        "phone" to mapOf("hi" to "फ़ोन", "bn" to "ফোন", "ta" to "தொலைபேசி", "te" to "ఫోన్", "mr" to "फोन", "gu" to "ફોન", "kn" to "ಫೋನ್", "ml" to "ഫോൺ", "pa" to "ਫ਼ੋਨ", "es" to "teléfono", "fr" to "téléphone", "de" to "telefon", "pt" to "telefone", "ru" to "телефон", "ar" to "هاتف"),
        "message" to mapOf("hi" to "संदेश", "bn" to "বার্তা", "ta" to "செய்தி", "te" to "సందేశం", "mr" to "संदेश", "gu" to "સંદેશ", "kn" to "ಸಂದೇಶ", "ml" to "സന്ദേശം", "pa" to "ਸੁਨੇਹਾ", "es" to "mensaje", "fr" to "message", "de" to "nachricht", "pt" to "mensagem", "ru" to "сообщение", "ar" to "رسالة"),
        "welcome" to mapOf("hi" to "स्वागत है", "bn" to "স্বাগতম", "ta" to "நல்வரவு", "te" to "స్వాగతం", "mr" to "स्वागत आहे", "gu" to "સ્વાગત છે", "kn" to "ಸ್ವಾಗತ", "ml" to "സ്വാഗതം", "pa" to "ਜੀ ਆਇਆਂ ਨੂੰ", "es" to "bienvenido", "fr" to "bienvenue", "de" to "willkommen", "pt" to "bem-vindo", "ru" to "добро пожаловать", "ar" to "أهلا وسهلا"),
        "meeting" to mapOf("hi" to "मीटिंग", "bn" to "মিটিং", "ta" to "கூட்டம்", "te" to "సమావేశం", "mr" to "मीटिंग", "gu" to "મીટિંગ", "kn" to "ಸಭೆ", "ml" to "മീറ്റിംഗ്", "pa" to "ਮੀਟਿੰਗ", "es" to "reunión", "fr" to "réunion", "de" to "treffen", "pt" to "reunião", "ru" to "встреча", "ar" to "اجتماع"),
        "ready" to mapOf("hi" to "तैयार", "bn" to "প্রস্তুত", "ta" to "தயார்", "te" to "సిద్ధం", "mr" to "तयार", "gu" to "તૈયાર", "kn" to "ಸಿದ್ಧ", "ml" to "തയ്യാർ", "pa" to "ਤਿਆਰ", "es" to "listo", "fr" to "prêt", "de" to "bereit", "pt" to "pronto", "ru" to "готов", "ar" to "جاهز"),
        "done" to mapOf("hi" to "हो गया", "bn" to "হয়ে গেছে", "ta" to "முடிந்தது", "te" to "పూర్తయింది", "mr" to "झाले", "gu" to "થઈ ગયું", "kn" to "ಆಯಿತು", "ml" to "കഴിഞ്ഞു", "pa" to "ਹੋ ਗਿਆ", "es" to "hecho", "fr" to "fait", "de" to "fertig", "pt" to "feito", "ru" to "готово", "ar" to "تم")
    )

    private val reverseToEnglish: Map<String, String> by lazy {
        val map = HashMap<String, String>()
        for ((enPhrase, translations) in phraseTable) {
            for ((_, tr) in translations) {
                map.putIfAbsent(tr.lowercase(), enPhrase)
            }
        }
        for ((enWord, translations) in wordTable) {
            for ((_, tr) in translations) {
                map.putIfAbsent(tr.lowercase(), enWord)
            }
        }
        map
    }

    private fun cacheKey(text: String, sourceLang: String, targetLang: String): String {
        return "$sourceLang|$targetLang|${text.trim()}"
    }

    fun getCachedTranslation(text: String, sourceLang: String, targetLang: String): String? {
        if (text.isBlank() || sourceLang == targetLang) return null
        return memoryCache.get(cacheKey(text, sourceLang, targetLang))
    }

    /**
     * Synchronous best-effort translation: returns cached NMT output if ready,
     * otherwise returns our natural offline conversational engine output.
     */
    fun translate(text: String, sourceLang: String, targetLang: String): String {
        if (text.isBlank()) return text
        if (sourceLang == targetLang) return text
        memoryCache.get(cacheKey(text, sourceLang, targetLang))?.let { return it }
        return translateOffline(text, sourceLang, targetLang)
    }

    /**
     * Quietly pre-translates the composer buffer on a background thread while the user types
     * so tapping the Translate pill delivers instant human-quality neural translation.
     */
    fun prefetchAsync(context: Context?, text: String, sourceLang: String, targetLang: String) {
        if (text.isBlank() || sourceLang == targetLang || text.length > 600) return
        val key = cacheKey(text, sourceLang, targetLang)
        if (memoryCache.get(key) != null) return
        if (!isNetworkAvailable(context)) return
        if (!inFlightKeys.add(key)) return

        translateExecutor.execute {
            try {
                val online = translateOnlineBlocking(text, sourceLang, targetLang)
                if (!online.isNullOrBlank()) {
                    memoryCache.put(key, online)
                }
            } catch (_: Throwable) {
                // Silent offline fallback stays active
            } finally {
                inFlightKeys.remove(key)
            }
        }
    }

    /**
     * Asynchronous best-effort translation for tapping the Translate button:
     * returns cached NMT synchronously if warm, otherwise queries online NMT on a background thread
     * and falls back seamlessly to natural offline translation if offline/unreachable.
     */
    fun translateBestAsync(
        context: Context?,
        text: String,
        sourceLang: String,
        targetLang: String,
        callback: (translated: String, usedOnlineNmt: Boolean) -> Unit
    ) {
        if (text.isBlank() || sourceLang == targetLang) {
            callback(text, false)
            return
        }
        val key = cacheKey(text, sourceLang, targetLang)
        memoryCache.get(key)?.let { cached ->
            callback(cached, true)
            return
        }

        val networkOk = isNetworkAvailable(context)
        translateExecutor.execute {
            var onlineResult: String? = null
            if (networkOk) {
                onlineResult = try {
                    translateOnlineBlocking(text, sourceLang, targetLang)
                } catch (_: Throwable) {
                    null
                }
            }
            if (!onlineResult.isNullOrBlank()) {
                memoryCache.put(key, onlineResult)
                mainHandler.post { callback(onlineResult, true) }
            } else {
                val offlineResult = translateOffline(text, sourceLang, targetLang)
                mainHandler.post { callback(offlineResult, false) }
            }
        }
    }

    private fun isNetworkAvailable(context: Context?): Boolean {
        if (context == null) return false
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Throwable) {
            true
        }
    }

    private fun expandCasualShorthand(input: String, sourceLang: String): String {
        if (sourceLang != "en") return input
        var s = input
        val replacements = listOf(
            Regex("\\bwanna\\b", RegexOption.IGNORE_CASE) to "want to",
            Regex("\\bgonna\\b", RegexOption.IGNORE_CASE) to "going to",
            Regex("\\bgotta\\b", RegexOption.IGNORE_CASE) to "got to",
            Regex("\\blemme\\b", RegexOption.IGNORE_CASE) to "let me",
            Regex("\\bgimme\\b", RegexOption.IGNORE_CASE) to "give me",
            Regex("\\bidk\\b", RegexOption.IGNORE_CASE) to "I don't know",
            Regex("\\bplz\\b|\\bpls\\b", RegexOption.IGNORE_CASE) to "please",
            Regex("\\bthx\\b|\\bty\\b", RegexOption.IGNORE_CASE) to "thank you",
            Regex("\\bu\\b") to "you",
            Regex("\\bur\\b") to "your",
            Regex("\\br\\b") to "are",
            Regex("\\bwhat you want to\\b", RegexOption.IGNORE_CASE) to "what do you want to"
        )
        for ((regex, rep) in replacements) {
            s = regex.replace(s, rep)
        }
        return s
    }

    private fun translateOnlineBlocking(text: String, sourceLang: String, targetLang: String): String? {
        val cleanInput = expandCasualShorthand(text, sourceLang)
        fetchGoogleGtx(cleanInput, sourceLang, targetLang)?.let { return it }
        fetchMyMemory(cleanInput, sourceLang, targetLang)?.let { return it }
        return null
    }

    private fun fetchGoogleGtx(text: String, sourceLang: String, targetLang: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val sl = if (sourceLang.isBlank()) "auto" else sourceLang
            val q = URLEncoder.encode(text, "UTF-8")
            val urlStr = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=$targetLang&dt=t&q=$q"
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2400
                readTimeout = 2800
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
            }
            if (conn.responseCode !in 200..299) return null
            val body = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8")).use { it.readText() }
            val root = JSONArray(body)
            val segments = root.optJSONArray(0) ?: return null
            val sb = StringBuilder()
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                val piece = seg.optString(0, "")
                if (piece.isNotEmpty() && piece != "null") {
                    sb.append(piece)
                }
            }
            val result = sb.toString().trim()
            if (result.isBlank()) null else result
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchMyMemory(text: String, sourceLang: String, targetLang: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val sl = if (sourceLang.isBlank()) "en" else sourceLang
            val q = URLEncoder.encode(text, "UTF-8")
            val urlStr = "https://api.mymemory.translated.net/get?q=$q&langpair=$sl|$targetLang"
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2400
                readTimeout = 2800
                requestMethod = "GET"
            }
            if (conn.responseCode !in 200..299) return null
            val body = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8")).use { it.readText() }
            val json = JSONObject(body)
            val data = json.optJSONObject("responseData") ?: return null
            val translated = data.optString("translatedText", "").trim()
            if (translated.isBlank() || translated.equals("null", ignoreCase = true)) null else translated
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Offline natural-language fallback (zero network required).
     */
    fun translateOffline(text: String, sourceLang: String, targetLang: String): String {
        if (text.isBlank()) return text
        if (sourceLang == targetLang) return text
        val normalized = expandCasualShorthand(text, sourceLang)
        return normalized.split("\n").joinToString("\n") { line ->
            translateLineOffline(line, sourceLang, targetLang)
        }
    }

    private fun translateLineOffline(line: String, sourceLang: String, targetLang: String): String {
        if (line.isBlank()) return line

        val sb = StringBuilder()
        var cursor = 0
        val punctRegex = Regex("[.?!।؟]+")
        for (match in punctRegex.findAll(line)) {
            val seg = line.substring(cursor, match.range.first)
            if (seg.isNotEmpty()) {
                sb.append(translateSegmentOffline(seg, sourceLang, targetLang))
            }
            sb.append(localizePunctuation(match.value, targetLang))
            cursor = match.range.last + 1
        }
        if (cursor < line.length) {
            sb.append(translateSegmentOffline(line.substring(cursor), sourceLang, targetLang))
        }
        return sb.toString()
    }

    private fun localizePunctuation(punct: String, targetLang: String): String {
        val spec = LanguageLayouts.getSpec(targetLang)
        return punct
            .replace(".", spec.periodSymbol)
            .replace("?", spec.questionSymbol)
            .replace(",", spec.commaSymbol)
            .replace(";", spec.semicolonSymbol)
    }

    private fun translateSegmentOffline(segment: String, sourceLang: String, targetLang: String): String {
        val leadingWs = segment.takeWhile { it.isWhitespace() }
        val trailingWs = segment.takeLastWhile { it.isWhitespace() }
        val core = segment.trim()
        if (core.isEmpty()) return segment

        val workingEnglish = if (sourceLang == "en") core else toEnglishPivot(core)
        if (targetLang == "en") return leadingWs + workingEnglish + trailingWs

        val lower = workingEnglish.lowercase().replace(Regex("\\s+"), " ")
        phraseTable[lower]?.get(targetLang)?.let { exact ->
            return leadingWs + matchLeadingCase(core, exact) + trailingWs
        }

        // Conversational grammar/clause pattern matcher for natural SOV phrasing offline
        matchConversationalTemplate(lower, targetLang)?.let { natural ->
            return leadingWs + matchLeadingCase(core, natural) + trailingWs
        }

        // Greedy phrase replacement inside longer text, then dictionary token lookup
        val words = workingEnglish.split(Regex("\\s+"))
        val outWords = mutableListOf<String>()
        var i = 0
        while (i < words.size) {
            var matchedPhrase = false
            for (len in minOf(6, words.size - i) downTo 2) {
                val candidate = words.subList(i, i + len).joinToString(" ").lowercase()
                    .trim(',', ';', ':')
                val tr = phraseTable[candidate]?.get(targetLang)
                if (tr != null) {
                    outWords.add(tr)
                    i += len
                    matchedPhrase = true
                    break
                }
            }
            if (!matchedPhrase) {
                outWords.add(translateSingleTokenOffline(words[i], targetLang))
                i++
            }
        }
        return leadingWs + matchLeadingCase(core, outWords.joinToString(" ")) + trailingWs
    }

    private fun matchConversationalTemplate(lower: String, targetLang: String): String? {
        // Pattern 1: "what (do )?you want to <verb>"
        Regex("^what\\s+(?:do\\s+)?you\\s+want\\s+to\\s+(\\w+)$").matchEntire(lower)?.let { m ->
            val v = m.groupValues[1]
            val inf = verbInfinitives[v]?.get(targetLang) ?: wordTable[v]?.get(targetLang)
            if (inf != null) {
                return when (targetLang) {
                    "hi" -> "आप क्या $inf चाहते हैं"
                    "bn" -> "তুমি কী $inf চাও"
                    "mr" -> "तुम्हाला काय $inf आहे"
                    "gu" -> "તમારે શું $inf છે"
                    "pa" -> "ਤੁਸੀਂ ਕੀ $inf ਚਾਹੁੰਦੇ ਹੋ"
                    "ta" -> "நீங்கள் என்ன $inf விரும்புகிறீர்கள்"
                    "te" -> "మీరు ఏమి $inf అనుకుంటున్నారు"
                    "kn" -> "ನೀವು ಏನು $inf ಬಯಸುತ್ತೀರಿ"
                    "ml" -> "നിങ്ങൾക്ക് എന്താണ് $inf വേണ്ടത്"
                    "es" -> "¿qué quieres $inf?"
                    "fr" -> "qu'est-ce que tu veux $inf"
                    "de" -> "was möchtest du $inf"
                    "pt" -> "o que você quer $inf"
                    "ru" -> "что ты хочешь $inf"
                    "ar" -> "ماذا تريد أن $inf"
                    else -> null
                }
            }
        }

        // Pattern 2: "i want to <verb>"
        Regex("^i\\s+want\\s+to\\s+(\\w+)$").matchEntire(lower)?.let { m ->
            val v = m.groupValues[1]
            val inf = verbInfinitives[v]?.get(targetLang) ?: wordTable[v]?.get(targetLang)
            if (inf != null) {
                return when (targetLang) {
                    "hi" -> "मैं $inf चाहता हूँ"
                    "bn" -> "আমি $inf চাই"
                    "mr" -> "मला $inf आहे"
                    "pa" -> "ਮੈਂ $inf ਚਾਹੁੰਦਾ ਹਾਂ"
                    "es" -> "quiero $inf"
                    "fr" -> "je veux $inf"
                    "de" -> "ich möchte $inf"
                    "pt" -> "eu quero $inf"
                    "ru" -> "я хочу $inf"
                    else -> null
                }
            }
        }

        // Pattern 3: "i am <adj/noun>"
        Regex("^i\\s+(?:am|'m)\\s+(\\w+)$").matchEntire(lower)?.let { m ->
            val adj = wordTable[m.groupValues[1]]?.get(targetLang)
            if (adj != null) {
                return when (targetLang) {
                    "hi" -> "मैं $adj हूँ"
                    "bn" -> "আমি $adj"
                    "mr" -> "मी $adj आहे"
                    "pa" -> "ਮੈਂ $adj ਹਾਂ"
                    "es" -> "estoy $adj"
                    "fr" -> "je suis $adj"
                    "de" -> "ich bin $adj"
                    else -> null
                }
            }
        }

        return null
    }

    private fun toEnglishPivot(text: String): String {
        val lower = text.lowercase()
        reverseToEnglish[lower]?.let { return it }
        return text.split(Regex("\\s+")).joinToString(" ") { tok ->
            val clean = tok.trim(',', ';', ':', '"', '\'')
            val prefix = tok.takeWhile { !it.isLetterOrDigit() }
            val suffix = tok.takeLastWhile { !it.isLetterOrDigit() }
            val mapped = reverseToEnglish[clean.lowercase()] ?: clean
            prefix + mapped + suffix
        }
    }

    private fun translateSingleTokenOffline(token: String, targetLang: String): String {
        if (token.startsWith("http") || token.startsWith("@") || token.contains("@")) return token
        val prefix = token.takeWhile { !it.isLetterOrDigit() }
        val suffix = token.takeLastWhile { !it.isLetterOrDigit() }
        val core = token.substring(prefix.length, (token.length - suffix.length).coerceAtLeast(prefix.length))
        if (core.isEmpty()) return token

        val dict = wordTable[core.lowercase()]?.get(targetLang)
        if (dict != null) {
            return prefix + matchLeadingCase(core, dict) + localizePunctuation(suffix, targetLang)
        }

        // Preserve numbers, proper nouns, and unknown tokens cleanly instead of mangling them into phonetic gibberish
        return prefix + core + localizePunctuation(suffix, targetLang)
    }

    private fun matchLeadingCase(original: String, translated: String): String {
        if (original.isEmpty() || translated.isEmpty()) return translated
        return if (original[0].isUpperCase() && translated[0].isLowerCase()) {
            translated.replaceFirstChar { it.uppercaseChar() }
        } else {
            translated
        }
    }
}
