package com.example.testapp_001

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Entity

@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val muscleGroup: String
)

@Entity(tableName = "workouts")
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateEpochDay: Long,
    val isCompleted: Boolean
)

@Entity(tableName = "workout_exercises")
data class WorkoutExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val workoutId: Int,
    val exerciseId: Int,
    val sets: Int,
    val reps: Int
)

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises")
    fun getAll(): List<ExerciseEntity>

    @Query("DELETE FROM exercises WHERE id = :id")
    fun deleteById(id: Int)

    @Insert
    fun insert(entity: ExerciseEntity): Long

    @Delete
    fun delete(entity: ExerciseEntity)
}

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workouts")
    fun getAll(): List<WorkoutEntity>

    @Query("SELECT * FROM workouts WHERE dateEpochDay = :dateEpochDay LIMIT 1")
    fun findByDate(dateEpochDay: Long): WorkoutEntity?

    @Query("SELECT * FROM workouts WHERE id = :id LIMIT 1")
    fun findById(id: Int): WorkoutEntity?

    @Insert
    fun insert(entity: WorkoutEntity): Long

    @Update
    fun update(entity: WorkoutEntity)

    @Delete
    fun delete(entity: WorkoutEntity)
}

@Dao
interface WorkoutExerciseDao {
    @Query("SELECT * FROM workout_exercises")
    fun getAll(): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM workout_exercises WHERE workoutId = :workoutId")
    fun getForWorkout(workoutId: Int): List<WorkoutExerciseEntity>

    @Query("DELETE FROM workout_exercises WHERE id = :id")
    fun deleteById(id: Int)

    @Insert
    fun insert(entity: WorkoutExerciseEntity): Long

    @Delete
    fun delete(entity: WorkoutExerciseEntity)

    @Query("DELETE FROM workout_exercises WHERE workoutId = :workoutId")
    fun deleteForWorkout(workoutId: Int)

    @Query("DELETE FROM workout_exercises WHERE exerciseId = :exerciseId")
    fun deleteByExerciseId(exerciseId: Int)
}

@Database(
    entities = [ExerciseEntity::class, WorkoutEntity::class, WorkoutExerciseEntity::class],
    version = 1
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun workoutExerciseDao(): WorkoutExerciseDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "workout_tracker.db"
                )
                    // Для простоты разрешаем запросы на главном потоке.
                    // В реальном приложении лучше использовать корутины.
                    .allowMainThreadQueries()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

