package app.neifur.data.a365

import org.jsoup.Jsoup

/**
 * Parsers for the Anime 365 pages that have no JSON counterpart. Pure functions over HTML,
 * so they are tested against saved pages and fail soft (empty result) when the markup shifts.
 */
internal object SitePages {
    /** Any page the site serves to a signed-out visitor carries the login form. */
    fun isSignedOut(html: String): Boolean =
        html.contains("Вход по паролю") || html.contains("Вход или регистрация") || html.contains("Вход - Anime 365")

    fun loginFailed(html: String): Boolean = html.contains("Неверный E-mail или пароль")

    fun profile(html: String, base: String): Profile? {
        if (isSignedOut(html)) return null
        val id = Regex("""ID аккаунта:\s*(\d+)""").find(html)?.groupValues?.get(1)?.toLongOrNull() ?: return null
        val doc = Jsoup.parse(html, base)
        val name = doc.selectFirst("content .m-small-title")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: doc.selectFirst(".m-small-title")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Профиль"
        val avatar = (doc.selectFirst("content .card-image.hide-on-small-and-down img") ?: doc.selectFirst(".card-image img"))
            ?.absUrl("src")?.takeIf { it.isNotEmpty() }
        // The "Подписка" card: "Не оплачена." without one, the paid period ("Оплачена до 01.03.2027.") otherwise.
        val subCard = doc.select("h2").firstOrNull { it.text().trim() == "Подписка" }?.parent()?.text()
        val subscribed = subCard?.let { !it.contains("Не оплачена", ignoreCase = true) }
        val subscribedUntil = if (subscribed == true) parseSubscriptionUntil(subCard) else null
        return Profile(id, name, avatar, subscribed, subscribedUntil)
    }

    /** Extracts a user avatar from a public `/users/<id>` page when the private profile lacks web cookies. */
    fun publicAvatar(html: String, base: String): String? {
        val doc = Jsoup.parse(html, base)
        return (doc.selectFirst("content .card-image.hide-on-small-and-down img")
            ?: doc.selectFirst(".card-image img"))
            ?.absUrl("src")
            ?.takeIf { it.isNotBlank() && !it.contains("syncCookies", ignoreCase = true) }
    }

    private val RU_MONTHS = mapOf(
        "янв" to 1, "фев" to 2, "мар" to 3, "апр" to 4, "май" to 5, "мая" to 5, "июн" to 6,
        "июл" to 7, "авг" to 8, "сен" to 9, "окт" to 10, "ноя" to 11, "дек" to 12,
    )

    /** Extracts a subscription end date from the profile card text and normalises it to ISO `yyyy-MM-dd`. */
    internal fun parseSubscriptionUntil(text: String): String? {
        Regex("""(\d{1,2})\.(\d{1,2})\.(\d{4})""").find(text)?.let { m ->
            val (d, mo, y) = m.destructured
            return runCatching { java.time.LocalDate.of(y.toInt(), mo.toInt(), d.toInt()).toString() }.getOrNull()
        }
        Regex("""(\d{4})-(\d{2})-(\d{2})""").find(text)?.let { m ->
            return runCatching { java.time.LocalDate.parse(m.value).toString() }.getOrNull()
        }
        Regex("""(\d{1,2})\s+([а-яА-ЯёЁ]{3,})\.?\s+(\d{4})""").find(text)?.let { m ->
            val (d, mon, y) = m.destructured
            val month = RU_MONTHS[mon.lowercase().take(3)] ?: return null
            return runCatching { java.time.LocalDate.of(y.toInt(), month, d.toInt()).toString() }.getOrNull()
        }
        return null
    }

    /** `/catalog/<slug>-<seriesId>` (with or without an episode segment) → the series id. */
    fun seriesId(href: String): Long? {
        val parts = href.substringBefore('?').substringBefore('#').trim('/').split('/')
        val i = parts.indexOf("catalog").takeIf { it >= 0 } ?: return null
        return parts.getOrNull(i + 1)?.substringAfterLast('-')?.toLongOrNull()
    }

    /** `/catalog/<slug>-<seriesId>/<slug>-<episodeId>` → the two ids. */
    fun ids(href: String): Pair<Long, Long>? {
        val parts = href.substringBefore('?').substringBefore('#').trim('/').split('/')
        val i = parts.indexOf("catalog").takeIf { it >= 0 } ?: return null
        val series = parts.getOrNull(i + 1)?.substringAfterLast('-')?.toLongOrNull() ?: return null
        val episode = parts.getOrNull(i + 2)?.substringAfterLast('-')?.toLongOrNull() ?: return null
        return series to episode
    }

    fun resolve(base: String, url: String): String = when {
        url.startsWith("http") -> url
        url.startsWith("//") -> "https:$url"
        else -> base.trimEnd('/') + "/" + url.trimStart('/')
    }
}
