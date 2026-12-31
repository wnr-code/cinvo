package id.zevo.cinvo

internal fun nextEpisodePage(endedPage: Int, settledPage: Int, currentPage: Int, pageCount: Int, scrolling: Boolean): Int? {
    if (scrolling || endedPage < 0 || endedPage != settledPage || endedPage != currentPage || endedPage >= pageCount - 1) return null
    return endedPage + 1
}
