package app.ourdays.memories

import android.app.Application
import android.content.Context
import app.ourdays.memories.daily.DailyReceiver
import app.ourdays.memories.data.Daily
import app.ourdays.memories.data.Gallery
import app.ourdays.memories.data.HueIndexer
import app.ourdays.memories.data.Store
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class OurDays : Application(), SingletonImageLoader.Factory {
    val store by lazy { Store(this) }
    val gallery by lazy { Gallery(this, store) }
    val daily by lazy { Daily(store, gallery) }
    val hueIndexer by lazy { HueIndexer(this, store) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        DailyReceiver.schedule(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context).components { add(VideoFrameDecoder.Factory()) }.crossfade(true).build()
}

val Context.ourDays: OurDays get() = applicationContext as OurDays
