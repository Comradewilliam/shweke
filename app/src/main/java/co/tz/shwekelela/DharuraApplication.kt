package com.example

import android.app.Application
import com.example.data.DharuraRepository
import com.example.data.local.ConfigPrefs
import com.example.data.local.DharuraDatabase
import com.example.dispatch.DispatchCoordinator
import com.example.sms.DualSimHelper
import com.example.sms.RealCarrierSmsDispatcher
import com.example.widget.SosHomeWidgetProvider

class DharuraApplication : Application() {

    lateinit var database: DharuraDatabase
        private set

    lateinit var configPrefs: ConfigPrefs
        private set

    lateinit var repository: DharuraRepository
        private set

    lateinit var dualSimHelper: DualSimHelper
        private set

    lateinit var dispatchCoordinator: DispatchCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        database = DharuraDatabase.getInstance(this)
        configPrefs = ConfigPrefs(this)
        dualSimHelper = DualSimHelper(this)
        repository = DharuraRepository(
            contactDao = database.contactDao(),
            historyDao = database.alertHistoryDao(),
            configPrefs = configPrefs,
            onWidgetSyncRequired = { SosHomeWidgetProvider.requestWidgetUpdate(this) }
        )
        dispatchCoordinator = DispatchCoordinator(
            repository = repository,
            smsGateway = RealCarrierSmsDispatcher(this)
        )
    }
}
