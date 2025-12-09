package com.barrientos.analizadordedb

import android.content.Context
import androidx.room.Database
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

// 1. ENTIDAD (LA TABLA)
@Entity(tableName = "tabla_mediciones")
data class Medicion(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val decibeles: Double,
    val fecha: String,
    val hora: String,
    val timestamp: Long // <<--- CAMPO AÑADIDO PARA FILTRAR
)

// 2. DAO (ACCIONES DE LA BASE DE DATOS)
@Dao
interface MedicionDao {
    @Insert
    suspend fun insertar(medicion: Medicion)

    @Query("SELECT * FROM tabla_mediciones ORDER BY timestamp DESC")
    fun obtenerTodas(): Flow<List<Medicion>>

    @Query("DELETE FROM tabla_mediciones")
    suspend fun borrarTodo()
}

// 3. BASE DE DATOS (EL CONTENEDOR)
@Database(entities = [Medicion::class], version = 2) // <<--- VERSIÓN INCREMENTADA
abstract class AppDatabase : RoomDatabase() {
    abstract fun medicionDao(): MedicionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "db_ruido"
                )
                .fallbackToDestructiveMigration() // <<--- PERMITE LA RECONSTRUCCIÓN
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
