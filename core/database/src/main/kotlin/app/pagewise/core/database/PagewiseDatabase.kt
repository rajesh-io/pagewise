package app.pagewise.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        BookEntity::class,
        BookPositionEntity::class,
        HighlightEntity::class,
        BookmarkEntity::class,
        CollectionEntity::class,
        BookCollectionCrossRef::class,
        ReadingSessionEntity::class,
        VocabularyEntity::class,
        OpdsCatalogEntity::class,
        BookOverrideEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class PagewiseDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun positionDao(): PositionDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun collectionDao(): CollectionDao
    abstract fun statsDao(): StatsDao
    abstract fun opdsDao(): OpdsDao
    abstract fun bookOverrideDao(): BookOverrideDao

    companion object {
        const val DATABASE_NAME = "pagewise.db"
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PagewiseDatabase =
        Room.databaseBuilder(
            context,
            PagewiseDatabase::class.java,
            PagewiseDatabase.DATABASE_NAME,
        ).build()

    @Provides fun provideBookDao(db: PagewiseDatabase): BookDao = db.bookDao()
    @Provides fun providePositionDao(db: PagewiseDatabase): PositionDao = db.positionDao()
    @Provides fun provideAnnotationDao(db: PagewiseDatabase): AnnotationDao = db.annotationDao()
    @Provides fun provideCollectionDao(db: PagewiseDatabase): CollectionDao = db.collectionDao()
    @Provides fun provideStatsDao(db: PagewiseDatabase): StatsDao = db.statsDao()
    @Provides fun provideOpdsDao(db: PagewiseDatabase): OpdsDao = db.opdsDao()
    @Provides fun provideBookOverrideDao(db: PagewiseDatabase): BookOverrideDao = db.bookOverrideDao()
}
