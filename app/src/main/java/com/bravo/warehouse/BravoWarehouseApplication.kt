package com.bravo.warehouse

import android.app.Application
import android.content.Context
import com.bravo.warehouse.data.AppDatabase
import com.bravo.warehouse.data.DatabaseProvider
import com.bravo.warehouse.data.repository.DocumentRepository
import com.bravo.warehouse.data.repository.ItemRepository
import com.bravo.warehouse.data.repository.SettingsAndSecurityRepository
import com.bravo.warehouse.data.repository.StockMovementRepository
import com.bravo.warehouse.data.repository.WarehouseRepository
import com.bravo.warehouse.util.ThemePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppContainer(private val context: Context) {
    private val _isDarkMode = MutableStateFlow(ThemePreferences.isDarkMode(context))
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    fun setDarkMode(enabled: Boolean) {
        ThemePreferences.setDarkMode(context, enabled)
        _isDarkMode.value = enabled
    }

    val database: AppDatabase
        get() = DatabaseProvider.getDatabase(context)

    val itemRepository: ItemRepository
        get() = ItemRepository(database)

    val warehouseRepository: WarehouseRepository
        get() = WarehouseRepository(database)

    val stockMovementRepository: StockMovementRepository
        get() = StockMovementRepository(database)

    val documentRepository: DocumentRepository
        get() = DocumentRepository(database)

    val settingsRepository: SettingsAndSecurityRepository
        get() = SettingsAndSecurityRepository(database)
}

class BravoWarehouseApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    fun resetContainer() {
        container = AppContainer(this)
    }
}
