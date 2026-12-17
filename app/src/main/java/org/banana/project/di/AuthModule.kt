package org.banana.project.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.banana.project.data.auth.OidcAuthManager
import org.banana.project.data.auth.OidcTokenRefresher
import org.banana.project.data.repository.AuthRepository
import org.banana.project.data.repository.AuthRepositoryImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        authRepositoryImpl: AuthRepositoryImpl
    ): AuthRepository

    @Binds
    @Singleton
    abstract fun bindOidcTokenRefresher(
        oidcAuthManager: OidcAuthManager
    ): OidcTokenRefresher
}
