package app.tandem.data

/** A game that arrived from outside the app, and how it got here. [game] is null when the code couldn't be read. */
data class LoadedGame(val game: DesignedGame?, val fromQr: Boolean)

/**
 * A game as a link, so a phone's camera can open it. The game sits after the #, which browsers
 * never send to a website: the page it names only offers to open Tandem.
 *
 *     https://chiral-code.github.io/tandem-app/play.html?qr#TANDEMG1...   in QR pictures
 *     tandem://game/TANDEMG1...?qr                                        from that page's button
 */
object GameLink {
    const val PAGE = "https://chiral-code.github.io/tandem-app/play.html"
    private const val QR = "?qr"

    /** What a QR picture holds. No dashes, so the picture has fewer, bigger squares. */
    fun forQr(code: String): String = "$PAGE$QR#${code.replace("-", "")}"

    fun forSharing(code: String): String = "$PAGE#${code.replace("-", "")}"

    /** Null when [link] isn't one of ours. */
    fun open(link: String): LoadedGame? {
        if (!link.startsWith("$PAGE#", ignoreCase = true) && !link.startsWith("$PAGE$QR#", ignoreCase = true) && !link.startsWith("tandem://game/", ignoreCase = true)) return null
        return LoadedGame(GameCode.decode(link), fromQr = link.contains(QR, ignoreCase = true))
    }
}
