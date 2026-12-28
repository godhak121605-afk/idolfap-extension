package eu.kanade.tachiyomi.extension.all.idolfap

import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory

class IdolFapFactory : SourceFactory {
    override fun createSources(): List<Source> = listOf(IdolFap())
}
