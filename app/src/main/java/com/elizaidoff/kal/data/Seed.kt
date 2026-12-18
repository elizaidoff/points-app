package com.elizaidoff.kal.data

/**
 * Starter food list. Values are typical approximations per 100 g
 * (kcal, protein, carbs, sugar, fat, saturated fat). Marked approx = true.
 */
private data class S(
    val name: String,
    val kcal: Double, val p: Double, val c: Double, val sug: Double, val f: Double, val sat: Double,
    val zero: String = "",
    val servings: List<Pair<String, Double>> = emptyList(),
    val icon: String = "🍽️"
)

private fun fv(name: String, kcal: Double, p: Double, c: Double, sug: Double, f: Double, unit: Pair<String, Double>, icon: String) =
    S(name, kcal, p, c, sug, f, 0.0, "GBP", listOf(unit), icon)

private val SEED = listOf(
    // ---- vegetables (zero on every color)
    fv("מלפפון", 15.0, 0.7, 3.6, 1.7, 0.1, "יחידה" to 120.0, "🥒"),
    fv("עגבנייה", 18.0, 0.9, 3.9, 2.6, 0.2, "יחידה" to 120.0, "🍅"),
    fv("עגבניות שרי", 18.0, 0.9, 3.9, 2.6, 0.2, "כוס" to 150.0, "🍅"),
    fv("גזר", 41.0, 0.9, 9.6, 4.7, 0.2, "יחידה" to 70.0, "🥕"),
    fv("פלפל", 31.0, 1.0, 6.0, 4.2, 0.3, "יחידה" to 150.0, "🫑"),
    fv("חסה", 15.0, 1.4, 2.9, 0.8, 0.2, "מנה" to 50.0, "🥬"),
    fv("כרוב", 25.0, 1.3, 5.8, 3.2, 0.1, "כוס" to 90.0, "🥬"),
    fv("ברוקולי", 34.0, 2.8, 6.6, 1.7, 0.4, "כוס" to 90.0, "🥦"),
    fv("כרובית", 25.0, 1.9, 5.0, 1.9, 0.3, "כוס" to 100.0, "🥦"),
    fv("קישוא", 17.0, 1.2, 3.1, 2.5, 0.3, "יחידה" to 200.0, "🥒"),
    fv("חציל", 25.0, 1.0, 6.0, 3.5, 0.2, "יחידה" to 300.0, "🍆"),
    fv("בצל", 40.0, 1.1, 9.3, 4.2, 0.1, "יחידה" to 110.0, "🧅"),
    fv("פטריות", 22.0, 3.1, 3.3, 2.0, 0.3, "כוס" to 70.0, "🍄"),
    fv("סלק", 43.0, 1.6, 9.6, 6.8, 0.2, "יחידה" to 100.0, "🫒"),
    fv("צנונית", 16.0, 0.7, 3.4, 1.9, 0.1, "יחידה" to 15.0, "🥗"),
    fv("שעועית ירוקה", 31.0, 1.8, 7.0, 3.3, 0.2, "כוס" to 110.0, "🫛"),
    fv("תרד", 23.0, 2.9, 3.6, 0.4, 0.4, "כוס" to 30.0, "🥬"),
    fv("סלט ירקות בלי שמן", 20.0, 0.9, 4.0, 2.5, 0.2, "מנה" to 150.0, "🥗"),
    fv("ירקות מוקפצים בלי שמן", 35.0, 2.0, 6.0, 3.0, 0.3, "מנה" to 200.0, "🥘"),
    // ---- fruit (zero on every color)
    fv("תפוח", 52.0, 0.3, 14.0, 10.0, 0.2, "יחידה" to 180.0, "🍎"),
    fv("בננה", 89.0, 1.1, 23.0, 12.0, 0.3, "יחידה" to 120.0, "🍌"),
    fv("תפוז", 47.0, 0.9, 12.0, 9.0, 0.1, "יחידה" to 150.0, "🍊"),
    fv("קלמנטינה", 53.0, 0.8, 13.0, 10.6, 0.3, "יחידה" to 75.0, "🍊"),
    fv("אשכולית", 42.0, 0.8, 11.0, 7.0, 0.1, "חצי" to 125.0, "🍊"),
    fv("אגס", 57.0, 0.4, 15.0, 10.0, 0.1, "יחידה" to 180.0, "🍐"),
    fv("ענבים", 69.0, 0.7, 18.0, 15.0, 0.2, "כוס" to 150.0, "🍇"),
    fv("אבטיח", 30.0, 0.6, 7.6, 6.2, 0.2, "פרוסה" to 300.0, "🍉"),
    fv("מלון", 34.0, 0.8, 8.2, 7.9, 0.2, "פרוסה" to 200.0, "🍈"),
    fv("תותים", 32.0, 0.7, 7.7, 4.9, 0.3, "כוס" to 150.0, "🍓"),
    fv("אוכמניות", 57.0, 0.7, 14.0, 10.0, 0.3, "כוס" to 150.0, "🫐"),
    fv("מנגו", 60.0, 0.8, 15.0, 14.0, 0.4, "יחידה" to 200.0, "🥭"),
    fv("אפרסק", 39.0, 0.9, 10.0, 8.4, 0.3, "יחידה" to 150.0, "🍑"),
    fv("נקטרינה", 44.0, 1.1, 10.6, 7.9, 0.3, "יחידה" to 140.0, "🍑"),
    fv("שזיף", 46.0, 0.7, 11.0, 10.0, 0.3, "יחידה" to 65.0, "🍑"),
    fv("דובדבנים", 63.0, 1.1, 16.0, 13.0, 0.2, "כוס" to 140.0, "🍒"),
    fv("אננס", 50.0, 0.5, 13.0, 10.0, 0.1, "כוס" to 165.0, "🍍"),
    fv("קיווי", 61.0, 1.1, 15.0, 9.0, 0.5, "יחידה" to 75.0, "🥝"),
    fv("רימון", 83.0, 1.7, 19.0, 14.0, 1.2, "יחידה" to 250.0, "🍎"),
    fv("פירות קפואים לשייק", 50.0, 0.7, 12.0, 9.0, 0.3, "כוס" to 150.0, "🍓"),
    // ---- blue + purple zero
    S("ביצה", 143.0, 12.6, 0.7, 0.4, 9.5, 3.1, "BP", listOf("יחידה" to 55.0), "🥚"),
    S("חביתה (ביצה עם קצת שמן)", 185.0, 12.0, 0.8, 0.4, 15.0, 3.5, "", listOf("ביצה אחת" to 60.0, "שתי ביצים" to 120.0), "🍳"),
    S("חזה עוף", 165.0, 31.0, 0.0, 0.0, 3.6, 1.0, "BP", listOf("מנה" to 150.0), "🍗"),
    S("חזה הודו", 135.0, 30.0, 0.0, 0.0, 1.0, 0.3, "BP", listOf("מנה" to 150.0), "🍗"),
    S("טונה במים", 116.0, 26.0, 0.0, 0.0, 0.8, 0.2, "BP", listOf("קופסה" to 120.0), "🐟"),
    S("טונה בשמן", 198.0, 29.0, 0.0, 0.0, 8.2, 1.5, "", listOf("קופסה" to 120.0), "🐟"),
    S("סלמון", 208.0, 20.0, 0.0, 0.0, 13.0, 3.1, "BP", listOf("מנה" to 150.0), "🐟"),
    S("דג לבן", 105.0, 23.0, 0.0, 0.0, 1.5, 0.3, "BP", listOf("מנה" to 150.0), "🐟"),
    S("יוגורט טבעי 0%", 56.0, 10.0, 4.0, 4.0, 0.2, 0.1, "BP", listOf("גביע" to 200.0), "🥛"),
    S("עדשים מבושלות", 116.0, 9.0, 20.0, 1.8, 0.4, 0.1, "BP", listOf("כוס" to 200.0), "🫘"),
    S("גרגירי חומוס מבושלים", 164.0, 8.9, 27.0, 4.8, 2.6, 0.3, "BP", listOf("כוס" to 160.0), "🫘"),
    S("שעועית מבושלת", 127.0, 8.7, 23.0, 0.3, 0.5, 0.1, "BP", listOf("כוס" to 180.0), "🫘"),
    S("תירס", 96.0, 3.4, 21.0, 4.5, 1.5, 0.2, "BP", listOf("כוס" to 150.0, "קלח" to 100.0), "🌽"),
    S("אפונה", 81.0, 5.4, 14.0, 5.7, 0.4, 0.1, "BP", listOf("כוס" to 150.0), "🫛"),
    S("טופו", 76.0, 8.0, 1.9, 0.6, 4.8, 0.7, "BP", listOf("מנה" to 100.0), "🧊"),
    // ---- purple zero
    S("תפוח אדמה מבושל", 87.0, 1.9, 20.0, 0.9, 0.1, 0.0, "P", listOf("יחידה" to 170.0), "🥔"),
    S("תפוח אדמה אפוי", 93.0, 2.5, 21.0, 1.2, 0.1, 0.0, "P", listOf("יחידה" to 170.0), "🥔"),
    S("בטטה", 90.0, 2.0, 21.0, 6.5, 0.2, 0.0, "P", listOf("יחידה" to 200.0), "🍠"),
    S("אורז מלא מבושל", 112.0, 2.3, 24.0, 0.4, 0.8, 0.2, "P", listOf("כוס" to 195.0), "🍚"),
    S("שיבולת שועל", 389.0, 17.0, 66.0, 1.0, 7.0, 1.2, "P", listOf("3 כפות" to 30.0, "חצי כוס" to 45.0), "🥣"),
    S("קינואה מבושלת", 120.0, 4.4, 21.0, 0.9, 1.9, 0.2, "P", listOf("כוס" to 185.0), "🍚"),
    S("פסטה מקמח מלא מבושלת", 149.0, 6.0, 30.0, 1.0, 1.7, 0.3, "P", listOf("כוס" to 140.0), "🍝"),
    S("כוסמת מבושלת", 92.0, 3.4, 20.0, 0.9, 0.6, 0.1, "P", listOf("כוס" to 170.0), "🍚"),
    // ---- grains & bread
    S("אורז לבן מבושל", 130.0, 2.7, 28.0, 0.1, 0.3, 0.1, "", listOf("כוס" to 160.0, "מנה" to 200.0), "🍚"),
    S("פסטה מבושלת", 158.0, 5.8, 31.0, 0.6, 0.9, 0.2, "", listOf("כוס" to 140.0, "צלחת" to 250.0), "🍝"),
    S("פתיתים מבושלים", 150.0, 5.0, 30.0, 0.5, 1.0, 0.2, "", listOf("כוס" to 150.0), "🍚"),
    S("קוסקוס מבושל", 112.0, 3.8, 23.0, 0.1, 0.2, 0.0, "", listOf("כוס" to 160.0), "🍚"),
    S("לחם לבן", 265.0, 9.0, 49.0, 5.0, 3.2, 0.7, "", listOf("פרוסה" to 30.0), "🍞"),
    S("לחם מלא", 247.0, 13.0, 41.0, 6.0, 3.4, 0.7, "", listOf("פרוסה" to 35.0), "🍞"),
    S("לחם כוסמין", 250.0, 10.0, 45.0, 3.0, 3.0, 0.5, "", listOf("פרוסה" to 35.0), "🍞"),
    S("לחם שיפון", 259.0, 8.5, 48.0, 3.9, 3.3, 0.6, "", listOf("פרוסה" to 32.0), "🍞"),
    S("חלה", 290.0, 8.0, 50.0, 7.0, 6.0, 1.5, "", listOf("פרוסה" to 50.0, "חצי חלה" to 250.0), "🥖"),
    S("חלת כוסמין", 280.0, 9.0, 47.0, 6.0, 6.0, 1.2, "", listOf("פרוסה" to 50.0), "🥖"),
    S("פיתה", 275.0, 9.0, 55.0, 1.5, 1.2, 0.2, "", listOf("יחידה" to 100.0), "🫓"),
    S("לחמנייה", 280.0, 9.0, 52.0, 5.0, 4.0, 1.0, "", listOf("יחידה" to 80.0), "🥯"),
    S("באגט", 270.0, 9.0, 55.0, 3.0, 1.5, 0.3, "", listOf("רבע באגט" to 70.0), "🥖"),
    S("לאפה", 280.0, 8.5, 56.0, 2.0, 2.0, 0.4, "", listOf("יחידה" to 140.0), "🫓"),
    S("טורטייה", 310.0, 8.0, 52.0, 3.0, 7.5, 2.5, "", listOf("יחידה" to 60.0), "🫓"),
    S("מצה", 395.0, 10.0, 84.0, 0.3, 1.4, 0.2, "", listOf("מצה" to 30.0), "🫓"),
    // ---- dairy (generic)
    S("גבינה לבנה 5%", 95.0, 9.0, 4.0, 4.0, 5.0, 3.2, "", listOf("2 כפות" to 40.0, "גביע" to 250.0), "🧀"),
    S("קוטג' 5%", 97.0, 11.0, 3.0, 3.0, 5.0, 3.2, "", listOf("2 כפות" to 50.0, "גביע" to 250.0), "🧀"),
    S("גבינה צהובה", 350.0, 25.0, 1.0, 0.5, 27.0, 17.0, "", listOf("פרוסה" to 20.0), "🧀"),
    S("גבינה בולגרית", 250.0, 17.0, 1.0, 1.0, 20.0, 13.0, "", listOf("מנה" to 50.0), "🧀"),
    S("חלב 3%", 60.0, 3.2, 4.7, 4.7, 3.0, 1.9, "", listOf("כוס" to 240.0), "🥛"),
    S("חלב 1%", 42.0, 3.4, 5.0, 5.0, 1.0, 0.6, "", listOf("כוס" to 240.0), "🥛"),
    S("משקה שקדים לא ממותק", 15.0, 0.5, 0.6, 0.0, 1.2, 0.1, "", listOf("כוס" to 240.0), "🥛"),
    S("יוגורט 3%", 64.0, 3.4, 4.7, 4.7, 3.0, 2.0, "", listOf("גביע" to 200.0), "🥛"),
    S("פרוזן יוגורט ביתי", 90.0, 4.0, 16.0, 13.0, 1.0, 0.6, "", listOf("כוס" to 150.0), "🍦"),
    S("שייק פירות ביתי", 70.0, 2.0, 14.0, 12.0, 1.0, 0.5, "", listOf("כוס" to 300.0), "🥤"),
    // ---- basics, spreads & fats
    S("חומוס (ממרח)", 250.0, 7.0, 14.0, 0.5, 19.0, 2.5, "", listOf("2 כפות" to 40.0, "צלחת" to 150.0), "🥣"),
    S("טחינה מוכנה", 290.0, 8.0, 9.0, 0.5, 25.0, 3.6, "", listOf("2 כפות" to 40.0), "🥣"),
    S("שמן זית", 884.0, 0.0, 0.0, 0.0, 100.0, 14.0, "", listOf("כף" to 13.0, "כפית" to 4.5), "🫒"),
    S("חמאה", 717.0, 0.9, 0.1, 0.1, 81.0, 51.0, "", listOf("כפית" to 5.0), "🧈"),
    S("אבוקדו", 160.0, 2.0, 8.5, 0.7, 15.0, 2.1, "", listOf("חצי" to 70.0), "🥑"),
    S("אגוזי מלך", 654.0, 15.0, 14.0, 2.6, 65.0, 6.1, "", listOf("חופן" to 30.0), "🥜"),
    S("שקדים", 579.0, 21.0, 22.0, 4.4, 50.0, 3.8, "", listOf("חופן" to 30.0), "🥜"),
    S("גרעינים", 580.0, 21.0, 20.0, 2.6, 51.0, 5.0, "", listOf("חופן" to 30.0), "🌻"),
    S("תמר", 277.0, 1.8, 75.0, 66.0, 0.2, 0.0, "", listOf("יחידה" to 24.0), "🌴"),
    S("זיתים", 115.0, 0.8, 6.0, 0.0, 11.0, 1.4, "", listOf("5 זיתים" to 20.0), "🫒"),
    S("סוכר", 400.0, 0.0, 100.0, 100.0, 0.0, 0.0, "", listOf("כפית" to 5.0), "🍬"),
    S("דבש", 304.0, 0.3, 82.0, 82.0, 0.0, 0.0, "", listOf("כפית" to 7.0), "🍯"),
    // ---- meat & cooked food
    S("שניצל עוף", 260.0, 22.0, 12.0, 1.0, 14.0, 2.5, "", listOf("יחידה" to 120.0), "🍗"),
    S("עוף בתנור עם עור", 220.0, 25.0, 0.0, 0.0, 13.0, 3.7, "", listOf("רבע עוף" to 250.0, "שוק" to 150.0), "🍗"),
    S("פרגית צלויה", 190.0, 24.0, 0.0, 0.0, 10.0, 2.8, "", listOf("מנה" to 150.0), "🍗"),
    S("קציצות בשר", 250.0, 15.0, 8.0, 1.5, 17.0, 6.5, "", listOf("קציצה" to 60.0), "🍖"),
    S("בשר בקר צלוי", 250.0, 26.0, 0.0, 0.0, 16.0, 6.5, "", listOf("מנה" to 150.0), "🥩"),
    S("המבורגר בשר", 250.0, 17.0, 0.0, 0.0, 20.0, 8.0, "", listOf("קציצה" to 120.0), "🍔"),
    S("פסטרמה", 120.0, 20.0, 3.0, 1.0, 3.0, 1.0, "", listOf("פרוסה" to 15.0), "🥩"),
    S("נקניקייה", 260.0, 11.0, 3.0, 1.0, 23.0, 8.0, "", listOf("יחידה" to 50.0), "🌭"),
    S("שווארמה עוף", 210.0, 20.0, 3.0, 1.0, 13.0, 3.5, "", listOf("מנה" to 200.0), "🌯"),
    S("פלאפל", 333.0, 13.0, 32.0, 1.0, 18.0, 2.4, "", listOf("כדור" to 17.0), "🧆"),
    S("צ'יפס", 312.0, 3.4, 41.0, 0.3, 15.0, 2.3, "", listOf("מנה" to 150.0), "🍟"),
    S("פירה", 110.0, 2.0, 16.0, 1.5, 4.0, 2.5, "", listOf("כוס" to 210.0), "🥔"),
    S("אורז עם ירקות", 150.0, 3.0, 27.0, 1.0, 3.5, 0.5, "", listOf("כוס" to 180.0), "🍚"),
    S("מג'דרה", 165.0, 6.0, 27.0, 1.0, 4.0, 0.6, "", listOf("כוס" to 200.0), "🍚"),
    S("שקשוקה", 105.0, 6.0, 6.0, 4.0, 6.5, 1.8, "", listOf("מנה" to 300.0), "🍳"),
    S("ממולאים (פלפל ממולא)", 130.0, 6.0, 15.0, 4.0, 5.0, 1.8, "", listOf("יחידה" to 250.0), "🫑"),
    S("מרק עוף עם ירקות", 35.0, 2.5, 3.0, 1.5, 1.5, 0.4, "", listOf("קערה" to 350.0), "🍲"),
    S("מרק ירקות", 35.0, 1.0, 6.0, 2.0, 0.8, 0.1, "", listOf("קערה" to 350.0), "🍲"),
    S("מרק עדשים", 70.0, 4.0, 10.0, 1.5, 1.5, 0.2, "", listOf("קערה" to 350.0), "🍲"),
    S("פיצה", 266.0, 11.0, 33.0, 3.6, 10.0, 4.5, "", listOf("משולש" to 110.0), "🍕"),
    S("בורקס גבינה", 380.0, 9.0, 32.0, 2.0, 24.0, 12.0, "", listOf("יחידה" to 100.0), "🥐"),
    S("בורקס תפוחי אדמה", 360.0, 6.0, 35.0, 1.5, 22.0, 10.0, "", listOf("יחידה" to 100.0), "🥐"),
    S("סלט טונה", 190.0, 15.0, 3.0, 1.5, 13.0, 2.0, "", listOf("2 כפות" to 60.0), "🥗"),
    S("סלט ביצים", 210.0, 9.0, 2.0, 1.0, 18.0, 3.5, "", listOf("2 כפות" to 60.0), "🥗"),
    S("סלט חצילים במיונז", 220.0, 1.5, 7.0, 4.0, 21.0, 3.0, "", listOf("2 כפות" to 40.0), "🍆"),
    S("סלט כרוב במיונז", 150.0, 1.0, 9.0, 6.0, 12.0, 1.8, "", listOf("2 כפות" to 50.0), "🥗"),
    S("מטבוחה", 90.0, 1.5, 9.0, 6.0, 5.5, 0.8, "", listOf("2 כפות" to 40.0), "🍅"),
    S("מיונז", 680.0, 1.0, 1.0, 1.0, 75.0, 11.0, "", listOf("כף" to 15.0), "🥄"),
    // ---- Shabbat
    S("צ'ולנט ביתי", 170.0, 8.0, 17.0, 2.0, 8.0, 2.8, "", listOf("מנה" to 350.0), "🍲"),
    S("קישקע", 300.0, 4.0, 30.0, 1.5, 18.0, 6.0, "", listOf("פרוסה" to 60.0), "🍲"),
    S("קוגל תפוחי אדמה", 210.0, 4.0, 22.0, 1.5, 12.0, 1.8, "", listOf("פרוסה" to 100.0), "🥧"),
    S("קוגל ירושלמי", 250.0, 4.0, 38.0, 14.0, 9.0, 1.5, "", listOf("פרוסה" to 100.0), "🥧"),
    S("גפילטע פיש", 120.0, 9.0, 10.0, 6.0, 4.0, 1.0, "", listOf("פרוסה" to 80.0), "🐟"),
    S("כבד קצוץ", 220.0, 12.0, 5.0, 2.0, 17.0, 4.0, "", listOf("2 כפות" to 50.0), "🥣"),
    S("צימעס", 120.0, 1.0, 25.0, 18.0, 2.0, 0.5, "", listOf("מנה" to 120.0), "🥕"),
    S("עוגת שמרים", 390.0, 6.0, 48.0, 20.0, 19.0, 8.0, "", listOf("פרוסה" to 60.0), "🍰"),
    S("עוגת שיש / בחושה", 400.0, 5.0, 52.0, 30.0, 19.0, 4.0, "", listOf("פרוסה" to 60.0), "🍰"),
    S("יין קידוש מתוק", 160.0, 0.2, 20.0, 20.0, 0.0, 0.0, "", listOf("רביעית" to 90.0, "כוס" to 150.0), "🍷"),
    S("סופגנייה", 400.0, 6.0, 45.0, 15.0, 22.0, 6.0, "", listOf("יחידה" to 90.0), "🍩")
)

private data class Opt(val label: String, val kcal: Double, val p: Double, val c: Double, val s: Double, val f: Double, val sat: Double)

private val MILK = listOf(
    Opt("בלי חלב", 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    Opt("חלב 3%", 30.0, 1.6, 2.4, 2.4, 1.5, 1.0),
    Opt("חלב 1%", 21.0, 1.7, 2.5, 2.5, 0.5, 0.3),
    Opt("חלב שקדים", 8.0, 0.3, 0.3, 0.0, 0.6, 0.1)
)
private val SUGAR = listOf(
    Opt("בלי סוכר", 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    Opt("כפית סוכר", 20.0, 0.0, 5.0, 5.0, 0.0, 0.0),
    Opt("2 כפיות", 40.0, 0.0, 10.0, 10.0, 0.0, 0.0),
    Opt("ממתיק", 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
)

/**
 * Generic foods come from Tzameret, the Israeli Ministry of Health national nutrient database
 * (data.gov.il, open licence). Built into assets/tzameret.json at development time.
 */
suspend fun loadTzameret(ctx: android.content.Context, dao: KalDao) {
    val sp = ctx.getSharedPreferences("upgrades", android.content.Context.MODE_PRIVATE)
    if (sp.getInt("tz", 0) == 3) {
        // v4: "WW today" ZeroPoint list (W) and alcohol
        val arr = org.json.JSONArray(ctx.assets.open("tzameret.json").bufferedReader().use { it.readText() })
        val m = HashMap<String, org.json.JSONObject>()
        for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); m[o.getString("n")] = o }
        for (f in dao.allFoods()) {
            val upd = if (f.source == "TZ") {
                val o = m[f.name] ?: continue
                f.copy(zero = o.optString("z"), alcohol = o.optDouble("al", 0.0).takeIf { !it.isNaN() })
            } else {
                val w = f.zero.contains('G') || f.zero.contains('B') ||
                    (f.zero.contains('P') && listOf("תפוח אדמה", "תפוחי אדמה", "בטטה", "שיבולת", "קוואקר").any { f.name.contains(it) })
                if (w && !f.zero.contains('W')) f.copy(zero = f.zero + "W") else f
            }
            if (upd != f) dao.updateFood(upd)
        }
        sp.edit().putInt("tz", 4).putBoolean("recompute_all", true).apply()
        return
    }
    if (sp.getInt("tz", 0) == 2) {
        // v3: fiber and added sugar for the database foods
        val arr = org.json.JSONArray(ctx.assets.open("tzameret.json").bufferedReader().use { it.readText() })
        fun d(o: org.json.JSONObject, k: String): Double? = if (o.isNull(k)) null else o.optDouble(k).takeIf { !it.isNaN() }
        val m = HashMap<String, org.json.JSONObject>()
        for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); m[o.getString("n")] = o }
        for (f in dao.allFoods().filter { it.source == "TZ" }) {
            val o = m[f.name] ?: continue
            dao.updateFood(f.copy(fiber = d(o, "fb"), addedSugar = d(o, "as"), zero = o.optString("z")))
        }
        sp.edit().putInt("tz", 3).putBoolean("recompute_all", true).apply()
        loadTzameret(ctx, dao)   // continue to v4
        return
    }
    if (sp.getInt("tz", 0) == 1) {
        // v2: corrected ZeroPoint tags (juice, ketchup, sauces, dried fruit are not zero)
        val arr = org.json.JSONArray(ctx.assets.open("tzameret.json").bufferedReader().use { it.readText() })
        val z = HashMap<String, String>()
        for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); z[o.getString("n")] = o.optString("z") }
        for (f in dao.allFoods()) {
            val nz = when {
                f.source == "TZ" -> z[f.name] ?: f.zero
                !com.elizaidoff.kal.logic.ZeroGuard.allowed(f.name) -> ""
                else -> f.zero
            }
            if (nz != f.zero) dao.updateFood(f.copy(zero = nz))
        }
        sp.edit().putInt("tz", 2).apply()
        loadTzameret(ctx, dao)   // continue to v3
        return
    }
    if (sp.getInt("tz", 0) >= 4) return
    // retire the old hand-made list (keep drinks with options and anything already logged)
    val used = dao.allLogs().mapNotNull { it.foodId }.toSet() + dao.allMealItems().mapNotNull { it.foodId }
    for (f in dao.allFoods().filter { it.source == "BASE" }) {
        if (dao.groups(f.id).isNotEmpty()) continue
        if (f.id in used) dao.updateFood(f.copy(hidden = true)) else { dao.deleteServings(f.id); dao.deleteFood(f) }
    }
    val text = ctx.assets.open("tzameret.json").bufferedReader().use { it.readText() }
    val arr = org.json.JSONArray(text)
    fun d(o: org.json.JSONObject, k: String): Double? = if (o.isNull(k)) null else o.optDouble(k).takeIf { !it.isNaN() }
    val chunk = 500
    var i = 0
    while (i < arr.length()) {
        val part = (i until minOf(arr.length(), i + chunk)).map { arr.getJSONObject(it) }
        val ids = dao.insertFoods(part.map { o ->
            Food(name = o.getString("n"), kcal = o.getDouble("k"), protein = o.getDouble("p"), carbs = o.getDouble("c"),
                sugar = d(o, "s"), fat = o.getDouble("f"), satFat = d(o, "sf"), zero = o.optString("z"),
                source = "TZ", approx = false, icon = o.optString("i"), fiber = d(o, "fb"), addedSugar = d(o, "as"), alcohol = d(o, "al"))
        })
        val sv = mutableListOf<Serving>()
        part.forEachIndexed { j, o ->
            val v = o.optJSONArray("v") ?: return@forEachIndexed
            for (x in 0 until v.length()) { val e = v.getJSONArray(x); sv += Serving(foodId = ids[j], label = e.getString(0), grams = e.getDouble(1), sort = x) }
        }
        dao.insertServings(sv)
        i += chunk
    }
    sp.edit().putInt("tz", 4).putBoolean("recompute_all", true).apply()
}

suspend fun seedIfEmpty(dao: KalDao) {
    if (dao.foodCount() > 0) return
    for (s in emptyList<S>()) {
        val id = dao.insertFood(
            Food(
                name = s.name, kcal = s.kcal, protein = s.p, carbs = s.c, sugar = s.sug, fat = s.f,
                satFat = s.sat, zero = s.zero, source = "BASE", approx = true, icon = s.icon
            )
        )
        s.servings.forEachIndexed { i, (label, g) -> dao.insertServing(Serving(foodId = id, label = label, grams = g, sort = i)) }
    }
    // drinks with options (base is almost nothing; options add milk / sugar)
    suspend fun optionDrink(name: String, servings: List<Pair<String, Double>>, groups: List<Pair<String, List<Opt>>>) {
        val id = dao.insertFood(
            Food(name = name, kcal = 1.0, protein = 0.1, carbs = 0.0, sugar = 0.0, fat = 0.0, satFat = 0.0, source = "BASE", approx = true, icon = "☕")
        )
        servings.forEachIndexed { i, (l, g) -> dao.insertServing(Serving(foodId = id, label = l, grams = g, sort = i)) }
        groups.forEachIndexed { gi, (gname, opts) ->
            val gid = dao.insertGroup(OptionGroup(foodId = id, name = gname, sort = gi))
            opts.forEachIndexed { oi, o ->
                dao.insertChoice(OptionChoice(groupId = gid, label = o.label, kcal = o.kcal, protein = o.p, carbs = o.c, sugar = o.s, fat = o.f, satFat = o.sat, sort = oi))
            }
        }
    }
    optionDrink("כוס קפה", listOf("כוס" to 200.0, "ספל גדול" to 300.0), listOf("חלב" to MILK, "סוכר" to SUGAR))
    optionDrink("אייס קפה ביתי", listOf("כוס" to 300.0), listOf("חלב" to MILK, "סוכר" to SUGAR))
    optionDrink("תה", listOf("כוס" to 200.0), listOf("סוכר" to SUGAR))
}
