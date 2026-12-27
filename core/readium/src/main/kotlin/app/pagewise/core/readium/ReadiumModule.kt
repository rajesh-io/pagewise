package app.pagewise.core.readium

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ReadiumModule {
    @Binds
    @Singleton
    abstract fun bindPublicationEngine(impl: ReadiumPublicationEngine): PublicationEngine
}
