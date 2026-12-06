package app.podstash.core.data.db

import androidx.room.TypeConverter
import app.podstash.core.model.AutoQueueMode
import app.podstash.core.model.DownloadState
import app.podstash.core.model.PlayState
import app.podstash.core.model.PodcastKind
import app.podstash.core.model.SkipSegmentKind
import app.podstash.core.model.SkipSegmentSource
import app.podstash.core.model.TrimSilence

/** Enums are stored by name (stable across reorderings, readable in the database). */
class Converters {
    @TypeConverter fun playState(v: PlayState): String = v.name

    @TypeConverter fun playState(v: String): PlayState = PlayState.valueOf(v)

    @TypeConverter fun downloadState(v: DownloadState): String = v.name

    @TypeConverter fun downloadState(v: String): DownloadState = DownloadState.valueOf(v)

    @TypeConverter fun kind(v: PodcastKind): String = v.name

    @TypeConverter fun podcastKind(v: String): PodcastKind = PodcastKind.valueOf(v)

    @TypeConverter fun autoQueue(v: AutoQueueMode): String = v.name

    @TypeConverter fun autoQueue(v: String): AutoQueueMode = AutoQueueMode.valueOf(v)

    @TypeConverter fun trim(v: TrimSilence?): String? = v?.name

    @TypeConverter fun trim(v: String?): TrimSilence? = v?.let(TrimSilence::valueOf)

    @TypeConverter fun kind(v: SkipSegmentKind): String = v.name

    @TypeConverter fun kind(v: String): SkipSegmentKind = SkipSegmentKind.valueOf(v)

    @TypeConverter fun source(v: SkipSegmentSource): String = v.name

    @TypeConverter fun source(v: String): SkipSegmentSource = SkipSegmentSource.valueOf(v)
}
