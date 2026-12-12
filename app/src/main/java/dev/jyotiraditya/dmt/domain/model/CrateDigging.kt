package dev.jyotiraditya.dmt.domain.model

import dev.jyotiraditya.dmt.core.model.Track
import kotlin.random.Random

const val CRATE_BATCH_SIZE = 5

/** Total play count summed across all tracks belonging to [album]. */
fun albumPlayCount(album: Album, counts: Map<Long, Int>): Int =
    album.tracks.sumOf { counts[it.id] ?: 0 }

/** Tracks of [album] ordered for sequential listening from disc 1, track 1. */
fun albumTracksInOrder(album: Album): List<Track> =
    album.tracks.sortedWith(
        compareBy<Track> { it.discNumber }
            .thenBy { it.trackNumber }
            .thenBy { it.title.lowercase() },
    )

/**
 * Picks up to [count] non-empty albums without replacement, favouring unheard and lightly played
 * albums (`1 / (1 + plays * 0.45)`) and avoiding [excludeIds] unless too few fresh albums remain.
 */
fun pickCrateAlbums(
    albums: List<Album>,
    counts: Map<Long, Int>,
    count: Int = CRATE_BATCH_SIZE,
    excludeIds: Set<String> = emptySet(),
    random: Random = Random.Default,
): List<Album> {
    if (count <= 0) return emptyList()
    val nonEmpty = albums.filter { it.tracks.isNotEmpty() }
    if (nonEmpty.isEmpty()) return emptyList()

    val freshPool = nonEmpty.filterNot { it.id in excludeIds }.toMutableList()
    val picked = ArrayList<Album>(minOf(count, nonEmpty.size))

    drawWeighted(freshPool, counts, count, picked, random)

    if (picked.size < count && excludeIds.isNotEmpty()) {
        val pickedIds = picked.mapTo(HashSet()) { it.id }
        val remaining = nonEmpty.filterNot { it.id in pickedIds }.toMutableList()
        drawWeighted(remaining, counts, count - picked.size, picked, random)
    }

    return picked
}

private fun drawWeighted(
    pool: MutableList<Album>,
    counts: Map<Long, Int>,
    needed: Int,
    out: MutableList<Album>,
    random: Random,
) {
    repeat(minOf(needed, pool.size)) {
        val weights = DoubleArray(pool.size) { i ->
            1.0 / (1.0 + albumPlayCount(pool[i], counts) * 0.45)
        }
        val total = weights.sum()
        var target = random.nextDouble() * total
        var chosen = pool.lastIndex
        for (i in weights.indices) {
            target -= weights[i]
            if (target <= 0.0) {
                chosen = i
                break
            }
        }
        out.add(pool.removeAt(chosen))
    }
}
