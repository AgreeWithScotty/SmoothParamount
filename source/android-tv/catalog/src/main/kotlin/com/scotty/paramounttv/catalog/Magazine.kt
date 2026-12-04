package com.scotty.paramounttv.catalog

/**
 * Artwork URLs for one carousel or genre, in the order a tile should try them.
 * Each title’s hero comes first. A title’s own thumbnail is only a later choice,
 * so a repeated hero skips to the next title before it repeats a still.
 */
fun artCandidates(items: List<Entry>): List<String> {
    val urls = ArrayList<String>()
    for (item in items) {
        val hero = item.backdrop.ifEmpty { item.image }
        if (hero.isNotEmpty() && hero !in urls) urls.add(hero)
    }
    for (item in items) {
        if (item.image.isNotEmpty() && item.image !in urls) urls.add(item.image)
    }
    return urls
}

/**
 * One image per tile. Earlier tiles keep their first choice. A later tile whose
 * first image is already used takes the next unused candidate. If every candidate
 * is used, the first image is kept so the tile is not blank.
 */
fun assignArt(choices: List<List<String>>): List<String> {
    val used = HashSet<String>()
    return choices.map { options ->
        val pick = options.firstOrNull { it.isNotEmpty() && it !in used }
            ?: options.firstOrNull { it.isNotEmpty() }.orEmpty()
        if (pick.isNotEmpty()) used.add(pick)
        pick
    }
}

/** One tile in a 12-column magazine spread. `x`/`y` are grid units, not pixels. */
data class Slot(val index: Int, val x: Int, val y: Int, val w: Int, val h: Int)

enum class Direction { Left, Right, Up, Down }

/**
 * Repeating spread: a wide feature, two tiles stacked on its right, then three smaller tiles.
 * Index 0 is the feature. Index 1 is the top-right tile. Index 3 is the first tile under the feature.
 */
fun spreadSlots(count: Int): List<Slot> {
    val out = ArrayList<Slot>(count)
    var y = 0
    var index = 0
    while (index < count) {
        val band = arrayOf(
            intArrayOf(0, y, 7, 2),
            intArrayOf(7, y, 5, 1),
            intArrayOf(7, y + 1, 5, 1),
            intArrayOf(0, y + 2, 4, 1),
            intArrayOf(4, y + 2, 4, 1),
            intArrayOf(8, y + 2, 4, 1),
        )
        for (cell in band) {
            if (index >= count) break
            out.add(Slot(index, cell[0], cell[1], cell[2], cell[3]))
            index += 1
        }
        y += 3
    }
    return out
}

/**
 * D-pad neighbor. A tile counts only when its edge is past the current tile's edge in that direction,
 * so a tile beside a tall feature is not "down" and a tile under it is not "right".
 * Among those, the closest center wins. Equal scores take the lower index. There is no wrap.
 */
fun neighbor(slots: List<Slot>, index: Int, direction: Direction): Int? {
    val here = slots.getOrNull(index) ?: return null
    val cx = here.x + here.w / 2.0
    val cy = here.y + here.h / 2.0
    var best: Int? = null
    var bestScore = Double.MAX_VALUE
    for (slot in slots) {
        if (slot.index == index) continue
        val fits = when (direction) {
            Direction.Right -> slot.x >= here.x + here.w - 0.01
            Direction.Left -> slot.x + slot.w <= here.x + 0.01
            Direction.Down -> slot.y >= here.y + here.h - 0.01
            Direction.Up -> slot.y + slot.h <= here.y + 0.01
        }
        if (!fits) continue
        val sx = slot.x + slot.w / 2.0
        val sy = slot.y + slot.h / 2.0
        val score = kotlin.math.abs(sx - cx) + kotlin.math.abs(sy - cy)
        if (score < bestScore - 0.001 || (kotlin.math.abs(score - bestScore) < 0.001 && (best == null || slot.index < best!!))) {
            bestScore = score
            best = slot.index
        }
    }
    return best
}
