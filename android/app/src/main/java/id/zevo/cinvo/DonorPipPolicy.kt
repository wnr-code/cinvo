package id.zevo.cinvo

/** Fail closed: a background or manual PiP attempt needs every condition. */
internal fun canEnterDonorPip(sdk:Int,systemSupported:Boolean,allowed:Boolean,playing:Boolean):Boolean =
    sdk>=26 && systemSupported && allowed && playing
