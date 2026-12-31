package id.zevo.cinvo

import kotlin.math.abs

internal fun weTVEpisodeSwipe(dx: Float, dy: Float, startY: Float, height: Float, density: Float): Int? {
    if(height<=0f || density<=0f || startY<height*.08f || startY>height*.92f) return null
    if(abs(dy)<80f*density || abs(dy)<abs(dx)*1.5f) return null
    return if(dy<0f) 1 else -1
}
