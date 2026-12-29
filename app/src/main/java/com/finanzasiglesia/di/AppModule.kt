package com.finanzasiglesia.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.finanzasiglesia.data.dao.AuditDao
import com.finanzasiglesia.data.dao.AuthDao
import com.finanzasiglesia.data.dao.BackupDao
import com.finanzasiglesia.data.dao.CategoryDao
import com.finanzasiglesia.data.dao.ChurchDao
import com.finanzasiglesia.data.dao.DepartmentDao
import com.finanzasiglesia.data.dao.DepartmentMemberDao
import com.finanzasiglesia.data.dao.FundDao
import com.finanzasiglesia.data.dao.PeriodDao
import com.finanzasiglesia.data.dao.PermissionDao
import com.finanzasiglesia.data.dao.ReceiptDao
import com.finanzasiglesia.data.dao.SyncDao
import com.finanzasiglesia.data.dao.TransactionDao
import com.finanzasiglesia.data.database.AppDatabase
import com.finanzasiglesia.data.repositories.AuditRepositoryImpl
import com.finanzasiglesia.data.repositories.AuthRepositoryImpl
import com.finanzasiglesia.data.repositories.CategoryRepositoryImpl
import com.finanzasiglesia.data.repositories.ChurchRepositoryImpl
import com.finanzasiglesia.data.repositories.DepartmentRepositoryImpl
import com.finanzasiglesia.data.repositories.FundRepositoryImpl
import com.finanzasiglesia.data.repositories.PeriodRepositoryImpl
import com.finanzasiglesia.data.repositories.SessionRepositoryImpl
import com.finanzasiglesia.data.repositories.TransactionRepositoryImpl
import com.finanzasiglesia.data.repositories.UserRepositoryImpl
import com.finanzasiglesia.data.security.AndroidKeystoreReceiptKeyProvider
import com.finanzasiglesia.data.security.Pbkdf2PasswordHasher
import com.finanzasiglesia.data.security.ReceiptKeyProvider
import com.finanzasiglesia.data.security.ReceiptStorageFactory
import com.finanzasiglesia.domain.repository.AuditRepository
import com.finanzasiglesia.domain.repository.AuthRepository
import com.finanzasiglesia.domain.repository.CategoryRepository
import com.finanzasiglesia.domain.repository.ChurchRepository
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.FundRepository
import com.finanzasiglesia.domain.repository.PeriodRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.repository.TransactionRepository
import com.finanzasiglesia.domain.repository.UserRepository
import com.finanzasiglesia.domain.security.PasswordHasher
import com.finanzasiglesia.domain.security.ReceiptStorage
import com.finanzasiglesia.util.Constants
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = false
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, Constants.DATABASE_NAME)
            .addCallback(AppDatabase.callback)
            .build()

    @Provides
    fun provideChurchDao(db: AppDatabase): ChurchDao = db.churchDao()

    @Provides
    fun provideAuthDao(db: AppDatabase): AuthDao = db.authDao()

    @Provides
    fun providePermissionDao(db: AppDatabase): PermissionDao = db.permissionDao()

    @Provides
    fun provideDepartmentDao(db: AppDatabase): DepartmentDao = db.departmentDao()

    @Provides
    fun provideDepartmentMemberDao(db: AppDatabase): DepartmentMemberDao = db.departmentMemberDao()

    @Provides
    fun provideFundDao(db: AppDatabase): FundDao = db.fundDao()

    @Provides
    fun provideCategoryDao(db: AppDatabase): CategoryDao = db.categoryDao()

    @Provides
    fun providePeriodDao(db: AppDatabase): PeriodDao = db.periodDao()

    @Provides
    fun provideTransactionDao(db: AppDatabase): TransactionDao = db.transactionDao()

    @Provides
    fun provideReceiptDao(db: AppDatabase): ReceiptDao = db.receiptDao()

    @Provides
    fun provideAuditDao(db: AppDatabase): AuditDao = db.auditDao()

    @Provides
    fun provideSyncDao(db: AppDatabase): SyncDao = db.syncDao()

    @Provides
    fun provideBackupDao(db: AppDatabase): BackupDao = db.backupDao()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile(Constants.DATASTORE_NAME) }
        )

    @Provides
    @Singleton
    fun provideReceiptKeyProvider(impl: AndroidKeystoreReceiptKeyProvider): ReceiptKeyProvider = impl

    @Provides
    @Singleton
    fun provideReceiptStorage(
        @ApplicationContext context: Context,
        keyProvider: ReceiptKeyProvider
    ): ReceiptStorage = ReceiptStorageFactory.create(context, keyProvider)

    @Provides
    @Singleton
    fun providePasswordHasher(impl: Pbkdf2PasswordHasher): PasswordHasher = impl
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindings {

    @Binds
    @Singleton
    abstract fun bindSessionRepository(impl: SessionRepositoryImpl): SessionRepository

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindUserRepository(impl: UserRepositoryImpl): UserRepository

    @Binds
    @Singleton
    abstract fun bindChurchRepository(impl: ChurchRepositoryImpl): ChurchRepository

    @Binds
    @Singleton
    abstract fun bindDepartmentRepository(impl: DepartmentRepositoryImpl): DepartmentRepository

    @Binds
    @Singleton
    abstract fun bindFundRepository(impl: FundRepositoryImpl): FundRepository

    @Binds
    @Singleton
    abstract fun bindCategoryRepository(impl: CategoryRepositoryImpl): CategoryRepository

    @Binds
    @Singleton
    abstract fun bindPeriodRepository(impl: PeriodRepositoryImpl): PeriodRepository

    @Binds
    @Singleton
    abstract fun bindAuditRepository(impl: AuditRepositoryImpl): AuditRepository

    @Binds
    @Singleton
    abstract fun bindTransactionRepository(impl: TransactionRepositoryImpl): TransactionRepository
}
