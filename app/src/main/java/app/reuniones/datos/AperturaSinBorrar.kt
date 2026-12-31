package app.reuniones.datos

import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory

/**
 * Abre la base como siempre, pero si Android la encuentra dañada no la borra. Por defecto la borra y crea una vacía:
 * el usuario vería una Lista vacía y se perderían las Reuniones. Así, en cambio, la apertura falla y los archivos quedan.
 */
internal object AperturaSinBorrar : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper =
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
                .name(configuration.name)
                .callback(SinBorrar(configuration.callback))
                .noBackupDirectory(configuration.useNoBackupDirectory)
                .allowDataLossOnRecovery(false)
                .build(),
        )

    private class SinBorrar(private val deRoom: SupportSQLiteOpenHelper.Callback) : SupportSQLiteOpenHelper.Callback(deRoom.version) {
        override fun onConfigure(db: SupportSQLiteDatabase) = deRoom.onConfigure(db)
        override fun onCreate(db: SupportSQLiteDatabase) = deRoom.onCreate(db)
        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = deRoom.onUpgrade(db, oldVersion, newVersion)
        override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = deRoom.onDowngrade(db, oldVersion, newVersion)
        override fun onOpen(db: SupportSQLiteDatabase) = deRoom.onOpen(db)
        override fun onCorruption(db: SupportSQLiteDatabase) {
            Log.e("BaseDeDatos", "La base está dañada. No se borra: ${db.path}")
        }
    }
}
