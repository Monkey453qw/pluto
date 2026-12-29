package app.pluto.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.scale
import app.pluto.ui.theme.LocalIsDark
import app.pluto.ui.theme.LocalReduceAnimation
import app.pluto.ui.theme.LocalWash
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** The picture a page takes its light from; null for a plain page. */
val LocalAmbient = compositionLocalOf<String?> { null }

/** Pictures blurred down to a few pixels, by URL. */
private object AmbientCache {
    private val seen = object : LinkedHashMap<String, ImageBitmap>(0, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, ImageBitmap>) = size > 24
    }

    @Synchronized operator fun get(url: String): ImageBitmap? = seen[url]
    @Synchronized operator fun set(url: String, image: ImageBitmap) { seen[url] = image }
}

private const val SIDE = 24

/**
 * The page's light: [url]'s picture spread out behind the top of the page and gone by a screen
 * further down. The picture is blurred once, at [SIDE] px, and stretched as it's drawn, so a
 * frame costs one small bitmap. [scrolled] (px down the page) is read while drawing.
 */
@Composable
fun AmbientLight(
    url: String?,
    page: Color,
    scrolled: () -> Float,
    modifier: Modifier = Modifier,
    fadeRight: Boolean = false,
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val strength = (if (dark) 0.62f else 0.42f) * LocalWash.current
    var image by remember { mutableStateOf(url?.let { AmbientCache[it] }) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    val fade = remember { Animatable(if (image != null) 1f else 0f) }
    val reduce = LocalReduceAnimation.current
    LaunchedEffect(url) {
        val next = url?.let { AmbientCache[it] ?: load(context, it)?.also { b -> AmbientCache[url] = b } } ?: return@LaunchedEffect
        if (next === image) return@LaunchedEffect
        before = image
        image = next
        fade.snapTo(if (reduce) 1f else 0f)
        fade.animateTo(1f, tween(600))
        before = null
    }
    Spacer(
        modifier.fillMaxSize().clipToBounds().drawWithCache {
            val h = minOf(size.width * 1.5f, size.height)
            val out = Brush.verticalGradient(0f to page.copy(alpha = 0f), 0.28f to page.copy(alpha = 0f), 0.62f to page.copy(alpha = 0.62f), 1f to page, endY = h)
            val rightFade = rightFadeBrush(fadeRight, page, size.width)
            val spread = IntSize((size.width * 1.2f).toInt(), (h * 1.05f).toInt())
            onDrawBehind {
                val y = scrolled()
                val now = image
                if (y >= h || strength <= 0f || now == null) return@onDrawBehind
                translate(0f, -y) {
                    val at = IntOffset((-size.width * 0.1f).toInt(), 0)
                    before?.let { drawImage(it, IntOffset.Zero, IntSize(it.width, it.height), at, spread, alpha = strength) }
                    drawImage(now, IntOffset.Zero, IntSize(now.width, now.height), at, spread, alpha = strength * fade.value)
                    drawRect(out, size = Size(size.width, h * 1.06f))
                }
                drawRect(rightFade)
            }
        },
    )
}

/**
 * Soft blurred light behind a landscape fullscreen video, so side bars are not solid black. The
 * poster's picture shows first, then the light follows the frames actually on screen.
 */
@Composable
fun LandscapeAmbient(url: String?, modifier: Modifier = Modifier) {
    Box(modifier) {
        PosterGlow(url)
        LiveGlow()
        Spacer(Modifier.fillMaxSize().drawWithCache { onDrawBehind { drawRect(EDGE_DARK) } })
    }
}

/** How often the light takes a fresh look at the picture, and how long it takes to settle there. */
private const val GLOW_STEP_MS = 750L
private const val GLOW_FADE_MS = 1_150

private val EDGE_DARK = Brush.horizontalGradient(
    0f to Color.Black.copy(alpha = 0.34f),
    0.14f to Color.Transparent,
    0.86f to Color.Transparent,
    1f to Color.Black.copy(alpha = 0.34f),
)

@Composable
private fun landscapeStrength(): Float {
    val dark = LocalIsDark.current
    return (if (dark) 0.78f else 0.56f) * LocalWash.current
}

@Composable
private fun PosterGlow(url: String?) {
    val context = LocalContext.current
    val strength = landscapeStrength()
    var image by remember { mutableStateOf(url?.let { AmbientCache[it] }) }
    LaunchedEffect(url) {
        val next = url?.let { AmbientCache[it] ?: load(context, it)?.also { b -> AmbientCache[url] = b } } ?: return@LaunchedEffect
        if (next !== image) image = next
    }
    Spacer(
        Modifier.fillMaxSize().clipToBounds().drawWithCache {
            onDrawBehind {
                val now = image ?: return@onDrawBehind
                val dst = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
                drawImage(now, IntOffset.Zero, IntSize(now.width, now.height), IntOffset.Zero, dst, alpha = strength)
            }
        },
    )
}

/**
 * The light of the frames now playing. The player's own picture view is read at a few frames a
 * second, shrunk and blurred, and each new look fades in over the last one, so the bars move
 * with the video without any jump.
 */
@Composable
private fun LiveGlow() {
    val host = LocalView.current
    val strength = landscapeStrength()
    val reduce = LocalReduceAnimation.current
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    var lastPixels by remember { mutableStateOf<IntArray?>(null) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(host) {
        while (isActive) {
            delay(GLOW_STEP_MS)
            val frame = samplePicture(host) ?: continue
            // A paused or stopped picture gives the same colours again: keep the light still.
            val pixels = lastPixels
            if (pixels != null && pixels.contentEquals(frame.pixels)) continue
            lastPixels = frame.pixels
            before = shown
            shown = frame.image
            fade.snapTo(if (reduce) 1f else 0f)
            fade.animateTo(1f, tween(GLOW_FADE_MS))
            before = null
        }
    }
    Spacer(
        Modifier.fillMaxSize().clipToBounds().drawWithCache {
            onDrawBehind {
                val now = shown ?: return@onDrawBehind
                val dst = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
                before?.let { drawImage(it, IntOffset.Zero, IntSize(it.width, it.height), IntOffset.Zero, dst, alpha = strength) }
                drawImage(now, IntOffset.Zero, IntSize(now.width, now.height), IntOffset.Zero, dst, alpha = strength * fade.value)
            }
        },
    )
}

/** The picture now on screen, shrunk to [SIDE] px and blurred, with its pixels to spot a still frame. */
private data class GlowFrame(val image: ImageBitmap, val pixels: IntArray)

private suspend fun samplePicture(host: View): GlowFrame? {
    val view = largestPicture(host.rootView) ?: return null
    val raw = withContext(Dispatchers.Main.immediate) { runCatching { view.getBitmap(SIDE, SIDE) }.getOrNull() } ?: return null
    return withContext(Dispatchers.Default) {
        val copy = runCatching { raw.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull() ?: return@withContext null
        val soft = soften(copy)
        val pixels = IntArray(SIDE * SIDE).also { soft.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
        GlowFrame(soft.asImageBitmap(), pixels)
    }
}

/** A view that is a picture ready to be read, with a size to read it at. */
private fun readyPicture(view: View): TextureView? =
    (view as? TextureView)?.takeIf { it.isAvailable && it.width > 0 && it.height > 0 }

/** The biggest picture in the window, which is the video the light should follow. */
private fun largestPicture(root: View): TextureView? {
    var best: TextureView? = null
    var bestArea = 0
    fun walk(view: View) {
        val picture = readyPicture(view)
        if (picture != null) {
            val area = picture.width * picture.height
            if (area > bestArea) { bestArea = area; best = picture }
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) walk(view.getChildAt(i))
        }
    }
    walk(root)
    return best
}

private fun rightFadeBrush(enabled: Boolean, page: Color, width: Float): Brush =
    if (!enabled) Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Transparent, endX = width)
    else Brush.horizontalGradient(
        0f to Color.Transparent,
        0.48f to Color.Transparent,
        0.74f to page.copy(alpha = 0.58f),
        1f to page.copy(alpha = 0.94f),
        endX = width,
    )

private suspend fun load(context: Context, url: String): ImageBitmap? {
    val request = ImageRequest.Builder(context).data(url).size(SIDE * 2).allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).build()
    val bitmap = ((SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image as? BitmapImage)?.bitmap ?: return null
    return withContext(Dispatchers.Default) { soften(bitmap).asImageBitmap() }
}

/** Shrunk to [SIDE] px and box-blurred twice, wide enough that no shape in it is left. */
private fun soften(source: Bitmap): Bitmap {
    val small = source.scale(SIDE, SIDE).copy(Bitmap.Config.ARGB_8888, true)
    var px = IntArray(SIDE * SIDE).also { small.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
    repeat(2) { px = blurred(blurred(px, 1, SIDE), SIDE, 1) }
    small.setPixels(px, 0, SIDE, 0, 0, SIDE, SIDE)
    return small
}

private const val REACH = 4

private fun blurred(px: IntArray, step: Int, line: Int): IntArray {
    val out = IntArray(px.size)
    for (l in 0 until SIDE) for (i in 0 until SIDE) {
        var r = 0
        var g = 0
        var b = 0
        for (k in -REACH..REACH) {
            val p = px[l * line + (i + k).coerceIn(0, SIDE - 1) * step]
            r += (p shr 16) and 0xFF
            g += (p shr 8) and 0xFF
            b += p and 0xFF
        }
        val n = 2 * REACH + 1
        out[l * line + i * step] = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
    }
    return out
}

/** How far a list has been scrolled, from the heights of the rows gone by. Call it while drawing. */
class ScrollMeter(private val state: LazyListState) {
    private val heights = HashMap<Int, Int>()

    fun px(): Float {
        val info = state.layoutInfo
        info.visibleItemsInfo.forEach { if (it.index < ROWS) heights[it.index] = it.size }
        val first = state.firstVisibleItemIndex
        if (first > ROWS) return Float.MAX_VALUE
        var y = state.firstVisibleItemScrollOffset.toFloat()
        for (i in 0 until first) y += heights[i] ?: return Float.MAX_VALUE
        return y
    }

    private companion object { const val ROWS = 16 }
}
