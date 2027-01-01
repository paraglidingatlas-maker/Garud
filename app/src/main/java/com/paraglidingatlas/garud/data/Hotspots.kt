package com.paraglidingatlas.garud.data

// Step 11 (1 Jan 2027): the thermal hotspot map of thermal.kk7.ch as a layer over Garud's maps. The owner has kk7's
// permission. Its tiles are see-through pictures in the TMS scheme: rows are counted from the south, so the row is
// flipped against the map's own. kk7 serves zoom 0 to 12; closer in, the map stretches the zoom 12 picture.
object Hotspots {
    const val MAX_ZOOM = 12
    const val BASE = "https://thermal.kk7.ch/tiles/thermals_all_all/"
    /** kk7 asks each site or app to say who it is. */
    const val SRC = "garud"
    const val CREDIT = "Thermals © thermal.kk7.ch"

    /** The address of the tile at map column [x] and row [y] (rows from the north, as the map counts). */
    fun url(z: Int, x: Int, y: Int): String = BASE + z + "/" + x + "/" + ((1 shl z) - 1 - y) + ".png?src=" + SRC
}
