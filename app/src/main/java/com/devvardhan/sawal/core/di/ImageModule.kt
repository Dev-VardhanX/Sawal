package com.devvardhan.sawal.core.di

import com.devvardhan.sawal.data.image.AndroidImageCompressor
import com.devvardhan.sawal.domain.image.ImageCompressor
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ImageModule {

    @Binds
    @Singleton
    abstract fun bindImageCompressor(impl: AndroidImageCompressor): ImageCompressor
}
