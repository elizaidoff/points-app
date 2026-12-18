package com.elizaidoff.kal.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class AiException(msg: String, val quota: Boolean = false) : Exception(msg)

/** Settings for AI providers, kept in private SharedPreferences on the phone only. */
class AiSettings(ctx: Context) {
    private val sp = ctx.getSharedPreferences("ai", Context.MODE_PRIVATE)
    var geminiKey: String
        get() = sp.getString("gk", "") ?: ""
        set(v) = sp.edit().putString("gk", v.trim()).apply()
    var geminiModel: String
        get() = sp.getString("gm", "gemini-2.5-flash") ?: "gemini-2.5-flash"
        set(v) = sp.edit().putString("gm", v.trim()).apply()
    var openaiKey: String
        get() = sp.getString("ok", "") ?: ""
        set(v) = sp.edit().putString("ok", v.trim()).apply()
    var openaiBase: String
        get() = sp.getString("ob", "https://api.openai.com/v1") ?: "https://api.openai.com/v1"
        set(v) = sp.edit().putString("ob", v.trim().trimEnd('/')).apply()
    var openaiModel: String
        get() = sp.getString("om", "gpt-4o-mini") ?: "gpt-4o-mini"
        set(v) = sp.edit().putString("om", v.trim()).apply()
    val any get() = geminiKey.isNotBlank() || openaiKey.isNotBlank()
}

data class AiNutr(
    val name: String,
    val kcal: Double, val protein: Double, val carbs: Double, val sugar: Double?, val fat: Double, val satFat: Double?,
    val fiber: Double? = null, val addedSugar: Double? = null, val alcohol: Double? = null
)

/** Physical activity the user described in the chat. */
data class AiActivity(val type: String, val intensity: Int, val minutes: Int, val label: String)

data class LabelResult(val per100: AiNutr, val sizes: List<Pair<String, Double>>, val icon: String)

/** Which plans count a food of this ZeroPoint group as 0 (W = WW today). */
fun zeroLetters(name: String, zeroCat: String): String = if (!com.elizaidoff.kal.logic.ZeroGuard.allowed(name)) "" else when (zeroCat) {
    "FRUIT_VEG" -> "GBPW"
    "EGG", "POULTRY_BREAST", "FISH", "LEGUMES", "CORN_PEAS", "YOGURT0", "TOFU" -> "BPW"
    "POTATO", "OATS" -> "PW"
    "WHOLE_GRAIN" -> "P"
    "POULTRY_DARK", "LEAN_MEAT", "AVOCADO", "POPCORN" -> "W"
    else -> ""
}

/** An ingredient of a dish: its share of the dish weight (%), values per 100 g, and whether it is in the dish by default. */
data class AiIngredient(
    val name: String, val share: Double, val per100: AiNutr, val zeroCat: String,
    val optional: Boolean, val checked: Boolean
) { val zeroColors: String get() = zeroLetters(name, zeroCat) }

/**
 * One thing that was eaten. kind PRODUCT = counted whole by its own values (snacks, packaged, bakery, chain restaurants);
 * DISH = a cooked dish counted by its ingredients (ZeroPoint ones stay 0). nutr = values of the whole portion as one food.
 */
data class AiItem(
    val name: String, val amount: String, val grams: Double, val nutr: AiNutr, val zeroCat: String, val icon: String,
    val kind: String = "PRODUCT", val ingredients: List<AiIngredient> = emptyList()
) {
    /** Which plan colors count this item as ZeroPoint. */
    val zeroColors: String get() = if (kind == "DISH") "" else if (!com.elizaidoff.kal.logic.ZeroGuard.allowed(name)) "" else when (zeroCat) {
        "FRUIT_VEG" -> "GBPW"
        "EGG", "POULTRY_BREAST", "FISH", "LEGUMES", "CORN_PEAS", "YOGURT0", "TOFU" -> "BPW"
        "POTATO", "OATS" -> "PW"
        "WHOLE_GRAIN" -> "P"
        "POULTRY_DARK", "LEAN_MEAT", "AVOCADO", "POPCORN" -> "W"
        else -> ""
    }
}

data class EstimateResult(
    val items: List<AiItem>,
    val name: String,
    val amount: String,
    val grams: Double,
    val total: AiNutr,
    val confidence: String,
    val note: String,
    val question: String?,
    val sizes: List<Pair<String, Double>>,
    val icon: String,
    val activities: List<AiActivity> = emptyList(),
    /** a whole recipe that is divided into servings */
    val isRecipe: Boolean = false,
    val servings: Int? = null,
    /** coach answer to a question / request for advice */
    val reply: String? = null
)

object Ai {
    private const val SYSTEM = """אתה מומחה תזונה שעובד בתוך אפליקציית מעקב נקודות בעברית למשתמש ישראלי חרדי.
אתה מכיר היטב אוכל ישראלי, אוכל יהודי ואוכל שבת (חלה, צ'ולנט, קוגל, גפילטע, קידוש, סלטים), מוצרים ישראליים מהסופר (אסם, שטראוס, תנובה, עלית, אוסם ועוד), מנות של מסעדות, טייק אווי וקייטרינג כשר בישראל.
אתה תמיד מחזיר JSON תקין בלבד, בלי טקסט נוסף, בדיוק במבנה שהתבקש. כל הערכים המספריים הם מספרים (לא מחרוזות). שמות בעברית.
כשאין לך נתון מדויק, אתה נותן הערכה סבירה למנה טיפוסית ולא שואל שאלות, אלא אם בלי תשובה ההערכה תהיה חסרת משמעות (למשל לא ברור בכלל מה המאכל)."""

    // ---------- public tasks

    suspend fun readLabel(s: AiSettings, image: File, hint: String?): LabelResult {
        val prompt = """בתמונה יש סימון תזונתי (ואולי גם האריזה). קרא את הערכים ל-100 גרם (או 100 מ"ל).
אם רשום רק למנה, חשב ל-100 גרם. ${if (!hint.isNullOrBlank()) "שם המוצר לפי המשתמש: $hint." else ""}
החזר JSON:
{"name": "שם המוצר בעברית כפי שמופיע או כמו שאנשים קוראים לו",
 "icon": "אימוג'י אחד שמתאים למוצר",
 "per100": {"kcal": מספר, "protein": מספר, "carbs": מספר, "sugar": מספר או null, "fat": מספר, "satFat": מספר או null,
            "fiber": מספר או null, "addedSugar": מספר},
 "sizes": [{"label": "שקית 55 גרם", "grams": 55}, ...]}
addedSugar = סוכר מוסף ל-100 גרם. אם לא רשום בתווית, הערך אותו לפי רשימת הרכיבים: סוכר מפרי, ירק או לקטוז מחלב אינו מוסף; סוכר, סילאן, דבש, סירופ, גלוקוזה ותרכיז מיץ הם מוספים. במוצר חלב ממותק, המוסף הוא הסוכר פחות כ-4.7 גרם לקטוז.
ב-sizes רשום את גודל האריזה שבתמונה ואת הגדלים הנפוצים האחרים של אותו מוצר בישראל, וגם מנה טיפוסית אם רלוונטי. null רק אם השדה באמת לא מופיע."""
        val j = ask(s, prompt, image)
        return LabelResult(parseNutr(j.getJSONObject("per100"), j.optString("name", hint ?: "")), parseSizes(j), j.optString("icon", "🍽️"))
    }

    suspend fun estimate(s: AiSettings, text: String, image: File?, history: List<Pair<String, String>>, context: String = ""): EstimateResult {
        val hist = (if (context.isBlank()) "" else "מצב המשתמש באפליקציה (WW Points):\n$context\n\n") +
            if (history.isEmpty()) "" else "היסטוריית השיחה:\n" + history.joinToString("\n") { (r, t) -> "$r: $t" } + "\n\n"
        val acts = com.elizaidoff.kal.logic.Points.TYPES.joinToString(", ") { it.code + "=" + it.name }
        val prompt = """${hist}המשתמש כותב: "$text"
אם הוא מתאר פעילות גופנית (הליכה, ריצה, חדר כושר וכו'), רשום אותה ב-activities: type אחד מ: $acts; intensity 0=קלה 1=בינונית 2=גבוהה (לפי התיאור, ברירת מחדל 1; "מהר"/"מאומץ" = 2); minutes מספר; label תיאור קצר בעברית. אם אין פעילות, activities ריק. אם יש רק פעילות ואין אוכל, items ריק.
אתה גם המאמן שלו, בסגנון מאמני WW: אם הוא שואל שאלה או מבקש עצה (מה לאכול עם הנקודות שנשארו, למה לא ירד, איך להתמודד עם אירוע, מוטיבציה), ענה ב-reply: תשובה קצרה, חמה, מעשית ובגובה העיניים, לפי מצב המשתמש. נקודות לפי WW Points; מזונות 0 לפי רשימת WW של 2025. אם אין שאלה, reply = null.
אם זה מתכון (רשימת מצרכים או הוראות הכנה למאכל שלם שמתחלק למנות, טקסט או תמונה של מתכון, או תוכן של דף מתכון), קבע "recipe": {"servings": מספר המנות כפי שכתוב במתכון, או null אם לא כתוב}, ו-items הם כל המצרכים בכמות של המתכון כולו (כל מצרך בנפרד, כולל שמן וסוכר). אחרת recipe = null.
אם הוא מתאר מה הוא אכל, כל דבר נפרד שאכל הוא פריט ב-items (למשל "חמין וסלט ושתיתי קולה" = 3 פריטים). לכל פריט קבע kind לפי הכלל של WW:
PRODUCT = נספר כמאכל אחד לפי הערכים שלו: מוצר ארוז או עם תווית/ברקוד; חטיף, ממתק, מאפה, לחם, עוגה, עוגייה, דגני בוקר, קרקר; מאכל שהרכיב שלו הפך למשהו אחר (תירס שהפך לדוריטוס או צ'יפס תירס, תפוח אדמה שהפך לצ'יפס קפוא/של מסעדה או לבמבה, פרי שהפך לפרי יבש, ריבה או מיץ, גרגרי חומוס שהפכו לממרח חומוס); מנה של רשת שמפרסמת ערכים (מקדונלד'ס וכו'); מזון בודד פשוט (תפוח, ביצה, פרוסת לחם). גם אם המשתמש מתאר מוצר ברכיבים שלו (למשל "משולשי תירס אפויים עם תבלינים"), זה עדיין מוצר.
DISH = מנה מבושלת או מורכבת שרואים בה את הרכיבים כפי שהיו לפני הבישול, ביתית או קנויה או ממסעדה שכונתית: חמין/טשולנט, תבשילים, מרקים, סלטים, שקשוקה, מוקפץ, פאד תאי, אורז או פסטה עם תוספות, קציצות, בשר או עוף עם תוספות, צ'יפס ביתי מתפוחי אדמה טריים.
לכל פריט: grams = משקל המנה שנאכלה (הערכה סבירה למנה טיפוסית אם לא נאמר), amount = תיאור הכמות, וערכים תזונתיים (kcal וכו') של המנה כולה כמאכל אחד.
ל-DISH הוסף גם ingredients: כל הרכיבים האפשריים של המנה, כל אחד עם share = אחוז ממשקל המנה (הרכיבים הרגילים מסתכמים בערך ל-100), ערכים ל-100 גרם (kcal, protein, carbs, sugar, fat, satFat, fiber, addedSugar, alcohol) ו-zeroCat, optional = true לרכיב שלפעמים יש ולפעמים אין (קישקע, גריסים, ביצה חמה, בשר שומני מול רזה, טחינה, רוטב), checked = האם להניח שהוא במנה (רכיבים רגילים true; רכיבים אופציונליים לפי מה שנפוץ, ומה שהמשתמש אמר שאין = false, מה שאמר שיש = true).
שמן ושומן הם רכיב נפרד ב-DISH, בכמות האמיתית לפי שיטת ההכנה: טיגון עמוק סופג הרבה (בערך 10-15% ממשקל המטוגן), טיגון במחבת בערך 5%, צלייה או אפייה עם שמן בערך 3%, בישול בסיר לפי מה שנכנס (חמין: שומן הבשר והשמן). במנה קנויה או ממסעדה הנח שמן נדיב יותר מבבית (בערך פי 1.5). אל תניח בשר רזה אלא אם המשתמש אמר; בשר בחמין או בתבשיל רגיל הוא בשר שומני (בקר עם שומן), ואם אמר "בלי שומן" או "רזה" – בשר רזה.
שייקים, מיצים ומשקאות: פרי או ירק טחון/סחוט אינו ZeroPoint אף פעם (zeroCat NONE). הסוכר מפרי ומחלב נרשם ב-sugar ולא ב-addedSugar; רק סוכר, דבש, סירופ, ממתיק עם קלוריות ותרכיז נרשמים ב-addedSugar.
carbs = פחמימות בלי סיבים תזונתיים (כמו בתווית ישראלית). alcohol = גרם אלכוהול (יין, בירה, משקה חריף; אחרת 0).
כשאתה לא בטוח: בקלוריות, שומן רווי וסוכר מוסף קח את אמצע ההערכה שלך. בסיבים ובחלבון קח את הצד הגבוה של הערכה זהירה והגיונית (לא מוגזם).
addedSugar = סוכר מוסף בלבד: סוכר מפרי, ממיץ טבעי סחוט או לקטוז מחלב אינו מוסף; סוכר, סירופ, דבש, סילאן, ריבה ומשקה ממותק הם מוספים.
לכל רכיב קבע zeroCat, רק עבור רכיב טהור ולא מעובד שאפשר לזהות כך:
FRUIT_VEG = פרי או ירק טרי/קפוא בלי שמן ובלי סוכר (לא תפוח אדמה, לא אבוקדו, לא פרי מיובש, לא מיץ)
EGG = ביצה (בלי שמן טיגון)
POULTRY_BREAST = חזה עוף או הודו בלי עור
FISH = דג או פירות ים (בלי ציפוי ובלי שמן)
LEGUMES = קטניות מבושלות (עדשים, חומוס גרגרים, שעועית) לא חומוס ממרח
CORN_PEAS = תירס או אפונה
YOGURT0 = יוגורט טבעי 0% בלי סוכר
TOFU = טופו
POTATO = תפוח אדמה או בטטה בלי שמן
OATS = שיבולת שועל / דייסת קוואקר במים, בלי סוכר
WHOLE_GRAIN = אורז מלא, קינואה, פסטה מחיטה מלאה, כוסמת
POULTRY_DARK = עוף או הודו שאינו חזה (שוק, ירך, כנף, פרגית) בלי עור, בלי שמן ובלי רוטב
LEAN_MEAT = בקר, עגל או כבש רזה (נתח רזה או טחון 90% רזה ומעלה) בלי שמן ובלי רוטב
AVOCADO = אבוקדו טרי
POPCORN = פופקורן מותפח באוויר בלי שמן, חמאה או סוכר
NONE = כל השאר: כל מה שמטוגן, ברוטב, עם שמן, מעובד או מאכל מורכב. מיץ (גם טבעי וסחוט), קטשופ, רטבים, ממרחים, פירות יבשים, ריבה, משקאות ושייקים הם תמיד NONE, גם אם הם עשויים מפירות או ירקות.
ברכיב של DISH, zeroCat מתאר את הרכיב עצמו לפני ההוספות (תפוח אדמה בחמין = POTATO, שעועית = LEGUMES), כי השמן נספר כרכיב נפרד.
question: שאל שאלה אחת קצרה רק אם פרט שלא ידוע ישנה את התוצאה ב-2 נקודות או יותר ואי אפשר לכסות אותו ברשימת הרכיבים לסימון (למשל לא ברור בכלל מה המאכל או מה גודל המנה). אחרת question = null והנח את המצב הנפוץ.
החזר JSON:
{"name": "שם קצר לכל הארוחה, למשל טוסט עם ירקות",
 "icon": "אימוג'י אחד",
 "items": [{"name": "שם הרכיב", "icon": "אימוג'י", "amount": "כמות, למשל 2 פרוסות", "grams": מספר,
            "kcal": מספר, "protein": מספר, "carbs": מספר, "sugar": מספר, "fat": מספר, "satFat": מספר,
            "fiber": מספר, "addedSugar": מספר, "alcohol": מספר, "zeroCat": "...", "kind": "PRODUCT" או "DISH",
            "ingredients": [{"name": "...", "share": מספר, "optional": true/false, "checked": true/false, "zeroCat": "...",
                             "kcal": ל-100 גרם, "protein": ..., "carbs": ..., "sugar": ..., "fat": ..., "satFat": ..., "fiber": ..., "addedSugar": ..., "alcohol": ...}]}],
 "activities": [{"type": "WALK", "intensity": 1, "minutes": 40, "label": "הליכה"}],
 "recipe": null או {"servings": מספר או null},
 "reply": null או "תשובת המאמן",
 "confidence": "גבוה" או "בינוני" או "נמוך",
 "note": "משפט קצר על ההנחות",
 "question": null או שאלה אחת קצרה רק אם בלי תשובה אי אפשר להעריך}"""
        val j = ask(s, prompt, image)
        val q = if (j.isNull("question")) null else j.optString("question").takeIf { it.isNotBlank() && it != "null" }
        val arr = j.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val nm = o.optString("name", "")
            val ia = o.optJSONArray("ingredients") ?: JSONArray()
            val ings = (0 until ia.length()).mapNotNull { k ->
                val g = ia.optJSONObject(k) ?: return@mapNotNull null
                val gn = g.optString("name", "")
                if (gn.isBlank()) null else AiIngredient(gn, g.optDouble("share", 0.0).let { if (it.isNaN()) 0.0 else it }, parseNutr(g, gn),
                    g.optString("zeroCat", "NONE"), g.optBoolean("optional", false), g.optBoolean("checked", true))
            }
            val kind = if (o.optString("kind", "PRODUCT") == "DISH" && ings.isNotEmpty()) "DISH" else "PRODUCT"
            if (nm.isBlank()) null else AiItem(nm, o.optString("amount", ""), o.optDouble("grams", 0.0).let { if (it.isNaN()) 0.0 else it },
                parseNutr(o, nm), o.optString("zeroCat", "NONE"), o.optString("icon", "🍽️"), kind, ings)
        }
        val tot = items.fold(AiNutr(j.optString("name", text), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)) { acc, it ->
            acc.copy(kcal = acc.kcal + it.nutr.kcal, protein = acc.protein + it.nutr.protein, carbs = acc.carbs + it.nutr.carbs,
                sugar = (acc.sugar ?: 0.0) + (it.nutr.sugar ?: 0.0), fat = acc.fat + it.nutr.fat, satFat = (acc.satFat ?: 0.0) + (it.nutr.satFat ?: 0.0),
                fiber = (acc.fiber ?: 0.0) + (it.nutr.fiber ?: 0.0), addedSugar = (acc.addedSugar ?: 0.0) + (it.nutr.addedSugar ?: 0.0))
        }
        val aa = j.optJSONArray("activities") ?: JSONArray()
        val activities = (0 until aa.length()).mapNotNull { i ->
            val o = aa.optJSONObject(i) ?: return@mapNotNull null
            val m = o.optInt("minutes", 0)
            if (m <= 0) null else AiActivity(o.optString("type", "OTHER"), o.optInt("intensity", 1).coerceIn(0, 2), m, o.optString("label", ""))
        }
        val rec = j.optJSONObject("recipe")
        val reply = if (j.isNull("reply")) null else j.optString("reply").takeIf { it.isNotBlank() && it != "null" }
        return EstimateResult(
            isRecipe = rec != null, servings = rec?.optInt("servings", 0)?.takeIf { it > 0 }, reply = reply,
            activities = activities,
            items = items, name = j.optString("name", text), amount = "", grams = items.sumOf { it.grams },
            total = tot, confidence = j.optString("confidence", ""), note = j.optString("note", ""), question = q,
            sizes = emptyList(), icon = j.optString("icon", "🍽️")
        )
    }

    /** Estimate fiber and added sugar per 100 g for foods saved before these fields existed. */
    suspend fun enrich(s: AiSettings, foods: List<com.elizaidoff.kal.data.Food>): Map<Long, Pair<Double, Double>> {
        val list = foods.joinToString("\n") { f ->
            "${f.id}: ${f.name} | ל-100 גרם: ${f.kcal.toInt()} קלוריות, פחמימות ${f.carbs}, סוכר ${f.sugar ?: "?"}, חלבון ${f.protein}"
        }
        val prompt = """לכל מאכל ברשימה הערך ל-100 גרם: סיבים תזונתיים (fiber) וסוכר מוסף (addedSugar).
סוכר מפרי, ממיץ טבעי סחוט או לקטוז מחלב אינו מוסף. סוכר, סירופ, דבש, סילאן, ריבה ומשקה ממותק הם מוספים.
כשאתה לא בטוח: בסוכר מוסף קח את אמצע ההערכה, בסיבים את הצד הגבוה של הערכה זהירה והגיונית.
$list
החזר JSON: {"items": [{"id": מספר, "fiber": מספר, "addedSugar": מספר}]}"""
        val j = ask(s, prompt, null)
        val a = j.optJSONArray("items") ?: return emptyMap()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val f = o.optDouble("fiber"); val ad = o.optDouble("addedSugar")
            if (f.isNaN() || ad.isNaN()) null else o.optLong("id") to (maxOf(0.0, f) to maxOf(0.0, ad))
        }.toMap()
    }

    /** Pick up to 3 foods from the user's list that match a package photo. */
    suspend fun matchPackage(s: AiSettings, image: File, foods: List<Pair<Long, String>>): List<Long> {
        val list = foods.joinToString("\n") { "${it.first}: ${it.second}" }
        val prompt = """בתמונה אריזה של מוצר מזון. הנה רשימת המוצרים השמורים של המשתמש (מזהה: שם):
$list
החזר JSON: {"ids": [עד 3 מזהים מהרשימה, מהמתאים ביותר], "guess": "מה לדעתך המוצר בתמונה"}
אם אין התאמה, החזר ids ריק."""
        val j = ask(s, prompt, image)
        val a = j.optJSONArray("ids") ?: JSONArray()
        return (0 until a.length()).mapNotNull { a.optLong(it).takeIf { id -> foods.any { f -> f.first == id } } }
    }

    // ---------- transport

    private suspend fun ask(s: AiSettings, prompt: String, image: File?): JSONObject = withContext(Dispatchers.IO) {
        val img = image?.let { encode(it) }
        var last: Exception? = null
        var quota = false
        if (s.geminiKey.isNotBlank()) {
            try { return@withContext parseJson(gemini(s, prompt, img)) } catch (e: AiException) { last = e; quota = quota || e.quota } catch (e: Exception) { last = e }
        }
        if (s.openaiKey.isNotBlank()) {
            try { return@withContext parseJson(openai(s, prompt, img)) } catch (e: AiException) { last = e; quota = quota || e.quota } catch (e: Exception) { last = e }
        }
        if (!s.any) throw AiException("לא הוגדר מפתח AI. אפשר להוסיף בהגדרות.")
        throw AiException(last?.message ?: "שגיאה בחיבור ל-AI", quota)
    }

    private fun gemini(s: AiSettings, prompt: String, img: String?): String {
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        if (img != null) parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", img)))
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0.2))
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${s.geminiModel}:generateContent"
        val resp = post(url, body.toString(), mapOf("x-goog-api-key" to s.geminiKey))
        val j = JSONObject(resp)
        val c = j.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw AiException("תשובה ריקה מ-Gemini")
        val sb = StringBuilder()
        for (i in 0 until c.length()) sb.append(c.optJSONObject(i)?.optString("text") ?: "")
        return sb.toString()
    }

    private fun openai(s: AiSettings, prompt: String, img: String?): String {
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", prompt))
        if (img != null) content.put(
            JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$img"))
        )
        val body = JSONObject()
            .put("model", s.openaiModel)
            .put("temperature", 0.2)
            .put("response_format", JSONObject().put("type", "json_object"))
            .put(
                "messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", SYSTEM))
                    .put(JSONObject().put("role", "user").put("content", content))
            )
        val resp = post("${s.openaiBase}/chat/completions", body.toString(), mapOf("Authorization" to "Bearer ${s.openaiKey}"))
        return JSONObject(resp).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    }

    private fun post(url: String, body: String, headers: Map<String, String>): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 20000
        c.readTimeout = 90000
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (code == 429) throw AiException("נגמרה המכסה של ה-AI להיום", quota = true)
        if (code !in 200..299) throw AiException("שגיאת AI ($code): " + text.take(200))
        return text
    }

    private fun parseJson(t: String): JSONObject {
        val s = t.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val start = s.indexOf('{'); val end = s.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiException("לא התקבלה תשובה תקינה")
        return JSONObject(s.substring(start, end + 1))
    }

    private fun num(o: JSONObject, k: String): Double? =
        if (!o.has(k) || o.isNull(k)) null else o.optDouble(k).takeIf { !it.isNaN() }

    private fun parseNutr(o: JSONObject, name: String) = AiNutr(
        name = name,
        kcal = num(o, "kcal") ?: 0.0, protein = num(o, "protein") ?: 0.0, carbs = num(o, "carbs") ?: 0.0,
        sugar = num(o, "sugar"), fat = num(o, "fat") ?: 0.0, satFat = num(o, "satFat"),
        fiber = num(o, "fiber"), addedSugar = num(o, "addedSugar"), alcohol = num(o, "alcohol")
    )

    private fun parseSizes(j: JSONObject): List<Pair<String, Double>> {
        val a = j.optJSONArray("sizes") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val g = o.optDouble("grams", 0.0)
            val l = o.optString("label", "")
            if (g > 0 && l.isNotBlank()) l to g else null
        }.distinctBy { it.first }.take(6)
    }

    /** Downscale to max 1280 px, JPEG 85, base64. */
    private fun encode(f: File): String {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, opts)
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / sample > 2560) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw AiException("לא הצלחתי לקרוא את התמונה")
        val scale = 1280.0 / maxOf(bmp.width, bmp.height)
        val b = if (scale < 1) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        val out = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}

/** Open Food Facts lookup by barcode (free, no key). */
object OpenFoodFacts {
    suspend fun lookup(code: String): Pair<String, AiNutr>? = withContext(Dispatchers.IO) {
        try {
            val c = URL("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=product_name,product_name_he,nutriments,quantity")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 10000; c.readTimeout = 15000
            c.setRequestProperty("User-Agent", "Kal-personal-app/1.0")
            if (c.responseCode != 200) return@withContext null
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            if (j.optInt("status") != 1) return@withContext null
            val p = j.getJSONObject("product")
            val n = p.optJSONObject("nutriments") ?: return@withContext null
            fun v(k: String): Double? = if (n.has(k)) n.optDouble(k).takeIf { !it.isNaN() } else null
            val kcal = v("energy-kcal_100g") ?: return@withContext null
            val name = p.optString("product_name_he").ifBlank { p.optString("product_name") }.ifBlank { "מוצר $code" }
            name to AiNutr(name, kcal, v("proteins_100g") ?: 0.0, v("carbohydrates_100g") ?: 0.0, v("sugars_100g"), v("fat_100g") ?: 0.0, v("saturated-fat_100g"),
                v("fiber_100g"), v("added-sugars_100g"), v("alcohol_100g")?.let { it * 0.789 })
        } catch (e: Exception) { null }
    }
}


/** Text of a web page (for recipe links): scripts and tags removed, trimmed. */
object WebText {
    suspend fun fetch(url: String): String? = withContext(Dispatchers.IO) {
        try {
            val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 10000; c.readTimeout = 15000; c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Kal")
            if (c.responseCode !in 200..299) return@withContext null
            val html = c.inputStream.bufferedReader().use { it.readText() }.take(800_000)
            // recipe sites usually carry the ingredients in JSON-LD; keep it if present
            val ld = Regex("<script[^>]*application/ld\\+json[^>]*>(.*?)</script>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .findAll(html).map { it.groupValues[1] }.filter { it.contains("recipeIngredient", true) }.joinToString("\n")
            val body = html.replace(Regex("<(script|style|noscript)[^>]*>.*?</\\1>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), " ")
                .replace(Regex("<[^>]+>"), " ").replace(Regex("&nbsp;|&#160;"), " ").replace(Regex("\\s+"), " ").trim()
            (if (ld.isNotBlank()) ld.take(6000) + "\n" else "") + body.take(8000)
        } catch (e: Exception) { null }
    }
}
